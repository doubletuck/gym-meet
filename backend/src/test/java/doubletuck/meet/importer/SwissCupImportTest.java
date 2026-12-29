package doubletuck.meet.importer;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.dto.CompetitionResultsResponse;
import doubletuck.meet.dto.EventDetailResponse.CompetitionOutcome;
import doubletuck.meet.dto.EventDetailResponse.Placing;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusTotal;
import doubletuck.meet.dto.CompetitionResultsResponse.MemberScore;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamRow;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.CompetitionResultsService;
import doubletuck.meet.service.CompetitionService;
import doubletuck.meet.service.EventOutcomes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 2026 Swiss Cup Zürich (competition-models.md §8.8), from the real files: preliminary rounds summed into
 * one Competition I with one score a team counted twice, then a knockout of two matches, a semi-final and a
 * final, scores reset each round. Every vault is two averaged, and the team counts the average.
 */
@DataJpaTest
@ActiveProfiles("test")
@Import({ EventImporter.class, EntrantImporter.class, ScoreImporter.class, RankingImporter.class, FormatChecker.class,
        JudgeImporter.class, ResultReconciler.class, AthleteMatcher.class, CompetitionService.class, ImportLog.class,
        CompetitionResultsService.class })
class SwissCupImportTest {

    private static final String MIX = "2026-SWISS-CUP-MIX-SR-IMPORT.json";

    @Autowired
    private EventImporter eventImporter;

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private TeamResultRepository teamResultRepository;

    @Autowired
    private TeamResultScoreRepository teamResultScoreRepository;

    @Autowired
    private CompetitionResultsService competitionResultsService;

    @Autowired
    private ScoreRepository scoreRepository;

    @Test
    void testImport_PreliminaryRoundsThenAKnockoutInMatches_NamedAsPrinted() {
        assertEquals(List.of(), eventImporter.importManifest(fixture(), false).getWarnings());

        assertEquals(List.of("C1 null null Preliminary Rounds", "C4 1 1 Knockout Round 2 vs 5",
                "C4 1 2 Knockout Round 3 vs 4", "C4 2 null Semi-finals", "C4 3 null Final"),
                competitionRepository.findAll().stream()
                        .sorted(Comparator.comparing(Competition::getType)
                                .thenComparing(competition -> Objects.requireNonNullElse(competition.getRound(), 0))
                                .thenComparing(competition -> Objects.requireNonNullElse(competition.getMatch(), 0)))
                        .map(competition -> competition.getType() + " " + competition.getRound() + " "
                                + competition.getMatch() + " " + competition.getName())
                        .toList());
    }

    @Test
    void testImport_DoubledScoreAndTwoVaultAverage_StoredAsCountedScores() {
        eventImporter.importManifest(fixture(), false);
        TeamResult switzerland = teamResult(ranking(CompetitionType.C1, null), "SUI");

        // LANGENEGGER's vault, 14.050 and 13.550 averaging 13.800, counted twice: 27.600
        assertEquals(List.of("105 PH null", "105 VT 27.6", "106 HB null", "205 BB null", "206 BB null",
                "206 FX null"), links(switzerland));
        // DRUSCH's one valid vault, 13.500, and an invalid second: 6.750
        assertTrue(links(teamResult(ranking(CompetitionType.C1, null), "USA")).contains("209 VT 6.75"));
    }

    @Test
    void testImport_KnockoutMatches_EachRankedAsPrinted() {
        eventImporter.importManifest(fixture(), false);

        List<Ranking> knockout = rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getCompetitions().stream()
                        .allMatch(competition -> Objects.equals(competition.getRound(), 1)))
                .sorted(Comparator.comparing(ranking -> ranking.getCompetitions().iterator().next().getMatch()))
                .toList();
        assertEquals(List.of(List.of("FRA 1", "CHN 2"), List.of("GER 1", "USA 2")), knockout.stream()
                .map(ranking -> teamResultRepository.findByRanking(ranking).stream()
                        .sorted(Comparator.comparing(TeamResult::getRank))
                        .map(result -> result.getTeam().getNoc() + " " + result.getRank())
                        .toList())
                .toList());
        assertTrue(knockout.stream().allMatch(ranking -> ranking.getCompetitions().size() == 1
                && ranking.getPurpose() == RankingPurpose.QUALIFYING && ranking.getRankBasis() == RankBasis.PRINTED));
    }

    @Test
    void testFindResults_KnockoutMatch_ListsItsOwnTeams() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of(List.of("FRA 1", "CHN 2"), List.of("GER 1", "USA 2")), List.of(1, 2).stream()
                .map(match -> matchResults(match).teams().stream()
                        .map(row -> row.noc() + " " + row.rank())
                        .toList())
                .toList());
    }

    @Test
    void testImport_TeamsGoingOn_LinkedToTheirNextCompetition() {
        eventImporter.importManifest(fixture(), false);

        // The preliminary winner skips the knockout; the losers of a match and the third semi-finalist go no further
        assertEquals(List.of("C1 CHN Knockout Round 2 vs 5", "C1 FRA Knockout Round 2 vs 5",
                "C1 GER Knockout Round 3 vs 4", "C1 SUI Semi-finals", "C1 USA Knockout Round 3 vs 4",
                "C4 1 FRA Semi-finals", "C4 1 GER Semi-finals", "C4 2 FRA Final", "C4 2 GER Final"),
                teamResultRepository.findAll().stream()
                        .filter(result -> result.getNextCompetition() != null)
                        .map(result -> {
                            Competition from = result.getRanking().getCompetitions().iterator().next();
                            return from.getType() + (from.getRound() != null ? " " + from.getRound() : "") + " "
                                    + result.getTeam().getNoc() + " " + result.getNextCompetition().getName();
                        })
                        .sorted()
                        .toList());
    }

    @Test
    void testImport_NextRoundHeldInMatches_WithoutTheMatch_Fails(@TempDir Path dir) throws IOException {
        assertTrue(failureReplacing(dir, "89.800,Q,1,1", "89.800,Q,1,").contains("name 2 competitions"));
    }

    @Test
    void testImport_NextRoundForATeamNotMarkedQ_Fails(@TempDir Path dir) throws IOException {
        assertTrue(failureReplacing(dir, "27.050,,,", "27.050,,3,").contains("isn't marked Q"));
    }

    @Test
    void testImport_NextRoundIsTheRowsOwn_Fails(@TempDir Path dir) throws IOException {
        assertTrue(failureReplacing(dir, "27.200,Q,3,", "27.200,Q,2,").contains("name the competition this row ranks"));
    }

    @Test
    void testImport_TeamWithNoScoresWhereItGoesOnTo_Warns(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        replaceInQualifying(dir, "91.150,Q,2,", "91.150,Q,3,");

        List<String> warnings = eventImporter.importManifest(dir.resolve(MIX), false).getWarnings();

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("SUI has no scores in the competition it is said to go on to"),
                warnings.getFirst());
    }

    @Test
    void testImport_PreliminaryRotations_StoredOnTheScores() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("1 106 HB", "1 206 FX", "2 105 VT", "2 205 BB", "3 105 PH", "3 206 BB"),
                scoreRepository.findAll().stream()
                        .filter(score -> score.getCompetition().getType() == CompetitionType.C1
                                && score.getEntrant().getNoc().equals("SUI"))
                        .map(score -> score.getRotation() + " " + score.getEntrant().getBibNumber() + " "
                                + score.getApparatus())
                        .sorted()
                        .toList());
        assertTrue(scoreRepository.findAll().stream()
                .filter(score -> score.getCompetition().getType() == CompetitionType.C4)
                .allMatch(score -> score.getRotation() == null));
    }

    @Test
    void testImport_Replacing_LoadsTheTeamsAndTheirNextCompetitionsAgain() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of(), eventImporter.importManifest(fixture(), true).getWarnings());

        assertEquals(5, competitionRepository.count());
        assertEquals(9, teamResultRepository.findAll().stream()
                .filter(result -> result.getNextCompetition() != null).count());
    }

    @Test
    void testImport_RulesSummary_StoredOnTheDivision() {
        eventImporter.importManifest(fixture(), false);

        assertTrue(competitionRepository.findAll().getFirst().getDivision().getRules()
                .startsWith("Each team has two men and two women"));
    }

    @Test
    void testOutcome_KnockoutMatch_LedByItsOwnBestTeam() {
        eventImporter.importManifest(fixture(), false);
        List<Competition> competitions = competitionRepository.findAll();
        EventOutcomes outcomes = new EventOutcomes(competitions, rankingRepository.findAll(),
                scoreRepository.findAll(), teamResultRepository.findAll(), List.of(), List.of());

        assertEquals(List.of("1 FRA 2", "2 GER 2"), competitions.stream()
                .filter(competition -> competition.getMatch() != null)
                .sorted(Comparator.comparing(Competition::getMatch))
                .map(competition -> {
                    CompetitionOutcome outcome = outcomes.of(competition);
                    return competition.getMatch() + " " + outcome.standings().stream()
                            .flatMap(standing -> standing.placings().stream())
                            .map(Placing::noc)
                            .collect(Collectors.joining(",")) + " " + outcome.participation().teams();
                })
                .toList());
    }

    @Test
    void testImport_WrongCountedScore_Warns(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        Path file = dir.resolve("2026-SWISS-CUP-MIX-SR-SCORES-C1-MAG-VT.csv");
        Files.writeString(file, Files.readString(file).replace(",COUNTING,27.600", ",COUNTING,27.500"));

        List<String> warnings = eventImporter.importManifest(dir.resolve(MIX), false).getWarnings();

        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.getFirst().contains("MAG VT scores add up to 27.500, not the published 27.6"),
                warnings.getFirst());
    }

    @Test
    void testImport_CountedScoreOnAScoreNotCounting_Fails(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        Path file = dir.resolve("2026-SWISS-CUP-MIX-SR-SCORES-C1-MAG-VT.csv");
        Files.writeString(file, Files.readString(file).replace(",COUNTING,27.600", ",DROPPED,27.600"));

        ImportException e = assertThrows(ImportException.class,
                () -> eventImporter.importManifest(dir.resolve(MIX), false));
        assertTrue(e.getMessage().contains("only on a COUNTING score"), e.getMessage());
    }

    @Test
    void testResults_PreliminaryTeams_ApparatusTotalsAddTheCountedScores() {
        eventImporter.importManifest(fixture(), false);
        CompetitionResultsResponse results = results(CompetitionType.C1, null);

        TeamRow switzerland = results.teams().getFirst();
        assertEquals("SUI", switzerland.team());
        // Two women on beam, both counting; the doubled vault at its counted 27.600
        assertEquals(List.of("MAG PH 13.95", "MAG VT 27.6", "MAG HB 13.75", "WAG BB 23.75", "WAG FX 12.1"),
                switzerland.apparatusTotals().stream().map(SwissCupImportTest::text).toList());
        MemberScore vault = switzerland.members().stream()
                .flatMap(member -> member.scores().stream())
                .filter(score -> score.discipline() == Discipline.MAG && score.apparatus() == Apparatus.VT)
                .findFirst().orElseThrow();
        assertEquals(14.05, vault.score());
        assertEquals(27.6, vault.countedScore());
    }

    @Test
    void testResults_Final_ListsTheTeamsEarlierRoundsEliminated_EveryMatch() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("FRA 1 null", "GER 2 null", "SUI 3 2", "USA null 1", "CHN null 1"),
                results(CompetitionType.C4, 3).teams().stream()
                        .map(row -> row.team() + " " + row.rank() + " " + row.round())
                        .toList());
    }

    @Test
    void testResults_Stages_MatchesShareTheWordsTheirNamesShare() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("Preliminary Rounds null null", "Knockout Round 1 2 vs 5", "Knockout Round 2 3 vs 4",
                "Semi-finals null null", "Final null null"), Stream.of(results(CompetitionType.C1, null), matchResults(1),
                        matchResults(2), results(CompetitionType.C4, 2), results(CompetitionType.C4, 3))
                .map(CompetitionResultsResponse::competition)
                .map(summary -> summary.stage() + " " + summary.match() + " " + summary.matchName())
                .toList());
    }

    @Test
    void testResults_Final_EliminatedTeamsNameTheirStage() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("FRA null", "GER null", "SUI Semi-finals", "USA Knockout Round", "CHN Knockout Round"),
                results(CompetitionType.C4, 3).teams().stream().map(row -> row.team() + " " + row.stage()).toList());
    }

    @Test
    void testResults_Preliminary_EachTeamsNextCompetition() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("SUI team-final-round-2 Semi-finals", "FRA team-final-round-1-match-1 Knockout Round 2 vs 5",
                "GER team-final-round-1-match-2 Knockout Round 3 vs 4",
                "USA team-final-round-1-match-2 Knockout Round 3 vs 4",
                "CHN team-final-round-1-match-1 Knockout Round 2 vs 5"),
                results(CompetitionType.C1, null).teams().stream()
                        .map(row -> row.team() + " " + row.nextCompetition().slug() + " " + row.nextCompetition().name())
                        .toList());
        // The losers of a match go no further
        assertNull(matchResults(1).teams().getLast().nextCompetition());
    }

    @Test
    void testResults_ScoreCountedTwice_MarkedInTheTeamAndTheApparatus() {
        eventImporter.importManifest(fixture(), false);
        CompetitionResultsResponse results = results(CompetitionType.C1, null);

        // One a team; a two-vault average counted once (USA's 6.750) isn't
        assertEquals(List.of("SUI VT 13.8 27.6", "FRA PB 13.7 27.4", "GER PH 12.95 25.9", "USA PB 14.5 29.0",
                "CHN HB 11.6 23.2"), results.teams().stream()
                .flatMap(row -> row.members().stream().flatMap(member -> member.scores().stream())
                        .filter(score -> score.doubled() != null)
                        .map(score -> row.team() + " " + score.apparatus() + " " + score.doubled() + " "
                                + score.countedScore()))
                .toList());
        assertEquals(List.of("SUI VT 13.8", "FRA PB 13.7", "GER PH 12.95", "USA PB 14.5", "CHN HB 11.6"),
                results.teams().stream()
                        .flatMap(row -> row.apparatusTotals().stream().filter(total -> total.doubled() != null)
                                .map(total -> row.team() + " " + total.apparatus() + " " + total.doubled()))
                        .toList());
        assertEquals(List.of("12.95 25.9", "13.8 27.6", "13.7 27.4", "14.5 29.0", "11.6 23.2").stream().sorted().toList(),
                results.apparatus().stream().flatMap(list -> list.scores().stream())
                        .filter(row -> row.doubledScore() != null)
                        .map(row -> row.total() + " " + row.doubledScore())
                        .sorted().toList());
    }

    @Test
    void testResults_MemberScores_SayTheirRotation() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("PH 3", "VT 2", "HB 1", "BB 2", "BB 3", "FX 1"),
                results(CompetitionType.C1, null).teams().getFirst().members().stream()
                        .flatMap(member -> member.scores().stream())
                        .map(score -> score.apparatus() + " " + score.rotation())
                        .toList());
    }

    private void replaceInQualifying(Path dir, String target, String replacement) throws IOException {
        Path file = dir.resolve("2026-SWISS-CUP-MIX-SR-RANKING-QUAL-TEAM.csv");
        String text = Files.readString(file);
        assertTrue(text.contains(target), target);
        Files.writeString(file, text.replace(target, replacement));
    }

    private String failureReplacing(Path dir, String target, String replacement) throws IOException {
        copyFixtures(dir);
        replaceInQualifying(dir, target, replacement);
        return assertThrows(ImportException.class, () -> eventImporter.importManifest(dir.resolve(MIX), false))
                .getMessage();
    }

    private static String text(ApparatusTotal total) {
        return total.discipline() + " " + total.apparatus() + " " + total.total();
    }

    private CompetitionResultsResponse matchResults(int match) {
        Competition competition = competitionRepository.findAll().stream()
                .filter(candidate -> Objects.equals(candidate.getMatch(), match))
                .findFirst().orElseThrow();
        return competitionResultsService.findResults(competition.getId()).orElseThrow();
    }

    private CompetitionResultsResponse results(CompetitionType type, Integer round) {
        Competition competition = competitionRepository.findAll().stream()
                .filter(candidate -> candidate.getType() == type && Objects.equals(candidate.getRound(), round))
                .findFirst().orElseThrow();
        return competitionResultsService.findResults(competition.getId()).orElseThrow();
    }

    private Ranking ranking(CompetitionType type, Integer round) {
        return rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getType() == RankingType.TEAM && ranking.getCompetitions().stream()
                        .allMatch(competition -> competition.getType() == type
                                && Objects.equals(competition.getRound(), round)))
                .findFirst()
                .orElseThrow();
    }

    private TeamResult teamResult(Ranking ranking, String noc) {
        return teamResultRepository.findByRanking(ranking).stream()
                .filter(result -> result.getTeam().getNoc().equals(noc))
                .findFirst()
                .orElseThrow();
    }

    /** The team result's linked scores, as "bib apparatus counted score", in order. */
    private List<String> links(TeamResult result) {
        return teamResultScoreRepository.findByTeamResultIn(List.of(result)).stream()
                .map(link -> link.getScore().getEntrant().getBibNumber() + " " + link.getScore().getApparatus() + " "
                        + link.getCountedScore())
                .sorted()
                .toList();
    }

    private Path fixture() {
        try {
            return Path.of(getClass().getResource("/import/swiss/" + MIX).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private void copyFixtures(Path dir) throws IOException {
        try (var files = Files.list(fixture().getParent())) {
            for (Path file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
    }
}
