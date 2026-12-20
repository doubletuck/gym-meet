package doubletuck.meet.importer;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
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
import doubletuck.meet.service.RankingResultsService;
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
import java.util.Set;
import java.util.stream.Collectors;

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
        CompetitionResultsService.class, RankingResultsService.class })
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
    private RankingResultsService rankingResultsService;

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
    void testImport_KnockoutMatches_RankedTogether() {
        eventImporter.importManifest(fixture(), false);
        Ranking knockout = ranking(CompetitionType.C4, 1);

        assertEquals(Set.of(1, 2), knockout.getCompetitions().stream().map(Competition::getMatch)
                .collect(Collectors.toSet()));
        assertEquals(RankingPurpose.QUALIFYING, knockout.getPurpose());
        assertEquals(List.of("FRA 1", "GER 2", "USA 3", "CHN 4"), teamResultRepository.findByRanking(knockout).stream()
                .sorted(Comparator.comparing(TeamResult::getRank))
                .map(result -> result.getTeam().getNoc() + " " + result.getRank())
                .toList());
    }

    @Test
    void testFindResults_KnockoutMatch_ListsItsOwnTeamsAtTheirKnockoutPlaces() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of(List.of("FRA 1", "CHN 4"), List.of("GER 2", "USA 3")), List.of(1, 2).stream()
                .map(match -> matchResults(match).teams().stream()
                        .map(row -> row.noc() + " " + row.rank())
                        .toList())
                .toList());
    }

    @Test
    void testFindResults_KnockoutRankingOfMatches_NotAPageOfItsOwn() {
        eventImporter.importManifest(fixture(), false);

        assertTrue(rankingResultsService.findResults(ranking(CompetitionType.C4, 1).getId()).isEmpty());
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

        assertEquals(List.of("FRA 1 null", "GER 2 null", "SUI 3 2", "USA 3 1", "CHN 4 1"),
                results(CompetitionType.C4, 3).teams().stream()
                        .map(row -> row.team() + " " + row.rank() + " " + row.round())
                        .toList());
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
