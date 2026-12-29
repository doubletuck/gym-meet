package doubletuck.meet.importer;

import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionJudge;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.TeamContributionRole;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.dto.CompetitionResultsResponse;
import doubletuck.meet.dto.EventDetailResponse.CompetitionOutcome;
import doubletuck.meet.repository.CompetitionJudgeRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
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
 * The 2026 DTB Pokal Stuttgart Mixed Cup (data-model.md §6), from the real files: a meet that is only a
 * mixed team, with a qualification of its own whose pairs' scores both count, and a final held as two
 * matches side by side, the Gold Final and the Bronze Final, placed together 1-4.
 */
@DataJpaTest
@ActiveProfiles("test")
@Import({ EventImporter.class, EntrantImporter.class, ScoreImporter.class, RankingImporter.class, FormatChecker.class,
        JudgeImporter.class, ResultReconciler.class, AthleteMatcher.class, CompetitionService.class, ImportLog.class,
        CompetitionResultsService.class, RankingResultsService.class })
class MatchImportTest {

    private static final String MIX = "2026-DTB-POKAL-MIXED-CUP-MIX-SR-IMPORT.json";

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
    private DivisionEntrantRepository entrantRepository;

    @Autowired
    private CompetitionJudgeRepository seatRepository;

    @Autowired
    private CompetitionResultsService competitionResultsService;

    @Autowired
    private RankingResultsService rankingResultsService;

    @Autowired
    private ScoreRepository scoreRepository;

    @Test
    void testImport_QualificationAndTwoMatches_NamedAsPrinted() {
        assertEquals(List.of(), eventImporter.importManifest(fixture(), false).getWarnings());

        List<Competition> competitions = competitionRepository.findAll().stream()
                .sorted(Comparator.comparing(Competition::getType)
                        .thenComparing(competition -> Objects.requireNonNullElse(competition.getMatch(), 0)))
                .toList();
        assertEquals(List.of("C1 null null", "C4 1 Gold Final", "C4 2 Bronze Final"), competitions.stream()
                .map(competition -> competition.getType() + " " + competition.getMatch() + " " + competition.getName())
                .toList());
    }

    @Test
    void testFindResults_GoldAndBronzeFinals_EachListsItsOwnTeams() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of(List.of("GER 1", "SUI 2"), List.of("AUS 3", "CAN 4")), List.of(1, 2).stream()
                .map(match -> competitionResultsService.findResults(match(match).getId()).orElseThrow().teams()
                        .stream()
                        .map(row -> row.noc() + " " + row.rank())
                        .toList())
                .toList());
    }

    @Test
    void testFindResults_GoldAndBronzeFinals_OneStage_RanksAdjusted() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("Final Gold ADJUSTED", "Final Bronze ADJUSTED"), List.of(1, 2).stream()
                .map(match -> competitionResultsService.findResults(match(match).getId()).orElseThrow())
                .map(results -> results.competition().stage() + " " + results.competition().matchName() + " "
                        + results.teamRankBasis())
                .toList());
    }

    @Test
    void testOutcome_BronzeFinal_ItsBronzeMedallistOnly() {
        eventImporter.importManifest(fixture(), false);
        EventOutcomes outcomes = new EventOutcomes(competitionRepository.findAll(), rankingRepository.findAll(),
                scoreRepository.findAll(), teamResultRepository.findAll(), List.of(), List.of());

        assertEquals(List.of("GER 1", "SUI 2"), placings(outcomes.of(match(1))));
        assertEquals(List.of("AUS 3"), placings(outcomes.of(match(2))));
    }

    private static List<String> placings(CompetitionOutcome outcome) {
        return outcome.standings().stream()
                .flatMap(standing -> standing.placings().stream())
                .map(placing -> placing.noc() + " " + placing.rank())
                .toList();
    }

    private Competition match(int match) {
        return competitionRepository.findAll().stream()
                .filter(competition -> Objects.equals(competition.getMatch(), match))
                .findFirst().orElseThrow();
    }

    @Test
    void testImport_FinalPlacings_RankBothMatchesTogether() {
        eventImporter.importManifest(fixture(), false);
        Ranking placings = teamRanking(RankingPurpose.FINAL);

        assertEquals(Set.of(1, 2), placings.getCompetitions().stream().map(Competition::getMatch)
                .collect(Collectors.toSet()));
        assertEquals(List.of("GER 1", "SUI 2", "AUS 3", "CAN 4"), teamResultRepository.findByRanking(placings).stream()
                .sorted(Comparator.comparing(TeamResult::getRank))
                .map(result -> result.getTeam().getNoc() + " " + result.getRank())
                .toList());
        // The Gold Final's SUI: SEIFERT and TAMSEL on parallel bars, HARTMANN and PASCU on vault, all counting
        TeamResult switzerland = teamResult(placings, "SUI");
        assertEquals(53.6, switzerland.getTotalScore());
        assertEquals(List.of("339 VT", "340 VT", "462 PB", "463 PB"), links(switzerland));
        assertTrue(teamResultScoreRepository.findByTeamResultIn(List.of(switzerland)).stream()
                .allMatch(link -> link.getScore().getCompetition().getMatch() == 1
                        && link.getRole() == TeamContributionRole.COUNTING));
    }

    @Test
    void testImport_FinalPlacesWrittenOverPrintedRanks_BasisAdjusted() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(RankBasis.ADJUSTED, teamRanking(RankingPurpose.FINAL).getRankBasis());
        assertEquals(RankBasis.PRINTED, teamRanking(RankingPurpose.QUALIFYING).getRankBasis());
    }

    @Test
    void testImport_RowsOfOneRankingWithTwoBases_Fails(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        Path file = dir.resolve("2026-DTB-POKAL-MIXED-CUP-MIX-SR-RANKING-FINAL-TEAM.csv");
        Files.writeString(file, Files.readString(file).replace(",ADJUSTED,CAN,", ",CALCULATED,CAN,"));

        ImportException e = assertThrows(ImportException.class,
                () -> eventImporter.importManifest(dir.resolve(MIX), false));
        assertTrue(e.getMessage().contains("Rank Basis CALCULATED differs from ADJUSTED"), e.getMessage());
    }

    @Test
    void testImport_QualifiedTeams_LinkedToTheirMatch() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(List.of("AUS Bronze Final", "CAN Bronze Final", "GER Gold Final", "SUI Gold Final"),
                teamResultRepository.findByRanking(teamRanking(RankingPurpose.QUALIFYING)).stream()
                        .map(result -> result.getTeam().getNoc() + " " + result.getNextCompetition().getName())
                        .sorted()
                        .toList());
    }

    @Test
    void testFindResults_RankingOfMatches_NotAPageOfItsOwn() {
        eventImporter.importManifest(fixture(), false);

        assertTrue(rankingResultsService.findResults(teamRanking(RankingPurpose.FINAL).getId()).isEmpty());
    }

    @Test
    void testImport_QualificationRanksItsOwnCompetitionI_BothScoresOfEachPairCounting() {
        eventImporter.importManifest(fixture(), false);
        Ranking qualification = teamRanking(RankingPurpose.QUALIFYING);

        assertEquals(Set.of(Discipline.MIX), qualification.getCompetitions().stream().map(Competition::getDiscipline)
                .collect(Collectors.toSet()));
        TeamResult germany = teamResult(qualification, "GER");
        assertEquals(156.7, germany.getTotalScore());
        // Two on each of the men's floor, pommel horse and high bar and the women's vault, bars and floor
        assertEquals(List.of("324 UB", "325 FX", "325 UB", "325 VT", "326 FX", "326 VT", "424 FX", "424 HB",
                "426 PH", "427 FX", "427 HB", "427 PH"), links(germany));
        assertTrue(teamResultScoreRepository.findByTeamResultIn(List.of(germany)).stream()
                .allMatch(link -> link.getRole() == TeamContributionRole.COUNTING));
    }

    @Test
    void testResults_Qualification_ApparatusTotalsAddBothScoresOfEachPair() {
        eventImporter.importManifest(fixture(), false);
        Competition qualification = competitionRepository.findAll().stream()
                .filter(competition -> competition.getType() == CompetitionType.C1).findFirst().orElseThrow();

        CompetitionResultsResponse.TeamRow germany = competitionResultsService.findResults(qualification.getId())
                .orElseThrow().teams().stream().filter(row -> row.team().equals("GER")).findFirst().orElseThrow();
        // Women's vault: 14.150 + 13.300, not the better of the two
        assertEquals(List.of("MAG FX 24.15", "MAG PH 27.4", "MAG HB 26.75", "WAG VT 27.45", "WAG UB 26.55",
                "WAG FX 24.4"), germany.apparatusTotals().stream()
                .map(total -> total.discipline() + " " + total.apparatus() + " " + total.total())
                .toList());
    }

    @Test
    void testImport_EveryGymnastOnTheirTeam_NoApparatusPlacings() {
        eventImporter.importManifest(fixture(), false);

        List<DivisionEntrant> entrants = entrantRepository.findAll();
        assertEquals(24, entrants.size());
        assertTrue(entrants.stream().allMatch(entrant -> entrant.getTeam() != null
                && entrant.getTeam().getNoc().equals(entrant.getNoc())));
        assertTrue(rankingRepository.findAll().stream().allMatch(ranking -> ranking.getType() == RankingType.TEAM));
    }

    @Test
    void testImport_MixedScoresRanked_Fails(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        Path file = dir.resolve("2026-DTB-POKAL-MIXED-CUP-MIX-SR-SCORES-C4-MAG-PB.csv");
        Files.writeString(file, Files.readString(file).replace(",PB,,400,", ",PB,1,400,"));

        ImportException e = assertThrows(ImportException.class,
                () -> eventImporter.importManifest(dir.resolve(MIX), false));
        assertTrue(e.getMessage().contains("leave 'Rank' blank"), e.getMessage());
    }

    @Test
    void testImport_JudgeOfOneMatch_SitsOnlyThere_OtherwiseOnEvery(@TempDir Path dir) throws IOException {
        copyFixtures(dir);
        String judges = "2026-DTB-POKAL-MIXED-CUP-MIX-SR-JUDGES.csv";
        String prefix = "DTB Pokal Stuttgart Mixed Cup 2026,MIX,SR,2026-03-21,C4,,";
        Files.writeString(dir.resolve(judges), String.join("\n",
                "Event Name,Discipline,Age Category,Event Start Date,Competition,Round,Match,Panel,Apparatus,"
                        + "Function,Name,Surname,Given Name,NOC Code",
                prefix + "1,MAG,PB,D1,ONE Judge,ONE,Judge,GER",
                prefix + ",MAG,PB,D2,EVERY Judge,EVERY,Judge,SUI", ""));
        Path manifest = dir.resolve(MIX);
        Files.writeString(manifest, Files.readString(manifest)
                .replace("\"judges\" : []", "\"judges\" : [\"" + judges + "\"]"));

        eventImporter.importManifest(manifest, false);

        assertEquals(List.of(1), matchesOf("ONE"));
        assertEquals(List.of(1, 2), matchesOf("EVERY"));
    }

    private List<Integer> matchesOf(String surname) {
        return seatRepository.findAll().stream()
                .filter(seat -> seat.getJudge().getSurname().equalsIgnoreCase(surname))
                .map(CompetitionJudge::getCompetition)
                .map(Competition::getMatch)
                .sorted()
                .toList();
    }

    private Ranking teamRanking(RankingPurpose purpose) {
        return rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getType() == RankingType.TEAM && ranking.getPurpose() == purpose)
                .findFirst()
                .orElseThrow();
    }

    private TeamResult teamResult(Ranking ranking, String noc) {
        return teamResultRepository.findByRanking(ranking).stream()
                .filter(result -> result.getTeam().getNoc().equals(noc))
                .findFirst()
                .orElseThrow();
    }

    /** The team result's linked scores, as "bib apparatus", in order. */
    private List<String> links(TeamResult result) {
        return teamResultScoreRepository.findByTeamResultIn(List.of(result)).stream()
                .map(TeamResultScore::getScore)
                .map(score -> score.getEntrant().getBibNumber() + " " + score.getApparatus())
                .sorted()
                .toList();
    }

    private Path fixture() {
        try {
            return Path.of(getClass().getResource("/import/dtb/" + MIX).toURI());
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
