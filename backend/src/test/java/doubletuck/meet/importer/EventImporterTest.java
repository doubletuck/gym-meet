package doubletuck.meet.importer;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.BonusDetail;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.EntryStatus;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.ImportRun;
import doubletuck.meet.domain.CompetitionJudge;
import doubletuck.meet.domain.Judge;
import doubletuck.meet.domain.JudgeFunction;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamContributionRole;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.domain.TeamScoreRole;
import doubletuck.meet.domain.TitleFormat;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.EventDivisionRepository;
import doubletuck.meet.repository.EventRepository;
import doubletuck.meet.repository.ImportRunRepository;
import doubletuck.meet.repository.CompetitionJudgeRepository;
import doubletuck.meet.repository.JudgeRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.TeamRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.ApparatusRanks;
import doubletuck.meet.service.CompetitionService;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Imports fixtures cut down from the real results files (a few athletes each,
 * otherwise unchanged) and checks what was stored against the published results.
 */
@DataJpaTest
@ActiveProfiles("test")
@Import({ EventImporter.class, EntrantImporter.class, ScoreImporter.class, RankingImporter.class, FormatChecker.class,
        JudgeImporter.class, ResultReconciler.class, AthleteMatcher.class, CompetitionService.class, ImportLog.class })
class EventImporterTest {

    private static final String WORLDS_WAG = "worlds/2026-WORLD-CHAMPIONSHIPS-WAG-SR-IMPORT.json";
    private static final String WORLDS_MAG = "worlds/2026-WORLD-CHAMPIONSHIPS-MAG-SR-IMPORT.json";
    private static final String COTTBUS_WAG = "cottbus/2026-APPARATUS-WORLD-CUP-COTTBUS-WAG-SR-IMPORT.json";
    private static final String BAKU_WAG = "baku/2026-APPARATUS-WORLD-CUP-BAKU-WAG-SR-IMPORT.json";
    private static final String US_MAG = "us/2026-US-CHAMPIONSHIPS-MAG-SR-IMPORT.json";
    private static final String EUROPEANS_MAG = "europeans/2026-EUROPEAN-CHAMPIONSHIPS-MAG-SR-IMPORT.json";
    private static final String ASIAN_WAG = "asian/2026-ASIAN-CHAMPIONSHIPS-WAG-SR-IMPORT.json";
    private static final String OCEANIA_MAG = "oceania/2026-OCEANIA-CHAMPIONSHIPS-MAG-SR-IMPORT.json";
    private static final String OCEANIA_WAG = "oceania/2026-OCEANIA-CHAMPIONSHIPS-WAG-SR-IMPORT.json";
    private static final String GYMNIX_WAG = "gymnix/2026-INTERNATIONAL-GYMNIX-WAG-SR-IMPORT.json";
    private static final String WEST_ASIA_MAG = "westasia/2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-IMPORT.json";

    @Autowired
    private EventImporter eventImporter;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private EventDivisionRepository divisionRepository;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private TeamResultScoreRepository teamResultScoreRepository;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private DivisionEntrantRepository entrantRepository;

    @Autowired
    private ScoreRepository scoreRepository;

    @Autowired
    private TeamResultRepository teamResultRepository;

    @Autowired
    private AllAroundResultRepository allAroundResultRepository;

    @Autowired
    private ApparatusResultRepository apparatusResultRepository;

    @Autowired
    private JudgeRepository judgeRepository;

    @Autowired
    private CompetitionJudgeRepository seatRepository;

    @Autowired
    private ImportRunRepository importRunRepository;

    @Autowired
    private ImportLog importLog;

    @Test
    void testImport_BothDisciplinesShareOneEvent() {
        importFixture(WORLDS_WAG);
        importFixture(WORLDS_MAG);

        List<Event> events = eventRepository.findAll();
        assertEquals(1, events.size());
        Event worlds = events.get(0);
        assertEquals("54th Artistic Gymnastics World Championships", worlds.getTitle());
        List<EventDivision> divisions = divisionRepository.findByEvent(worlds);
        assertEquals(2, divisions.size());
        assertTrue(divisions.stream().allMatch(division -> "17247".equals(division.getFigEventNumber())
                && division.getTitle().equals(worlds.getTitle())));
        assertEquals(LocalDate.of(2026, 10, 17), worlds.getStartDate());
        assertEquals("NED", worlds.getCountryCode());
        assertEquals("Spieth", worlds.getApparatusSuppliers());
        assertEquals(EventLevel.WORLD_CHAMPIONSHIPS, worlds.getLevel());
        assertTrue(competitionRepository.findByEvent(worlds).stream().anyMatch(s -> s.getDiscipline() == Discipline.WAG));
        assertTrue(competitionRepository.findByEvent(worlds).stream().anyMatch(s -> s.getDiscipline() == Discipline.MAG));
    }

    @Test
    void testImport_SameSlugOverlappingDates_SharesOneEventSpanningBoth(@TempDir Path dir) throws IOException {
        Path seniors = writeMinimalMeet(dir.resolve("seniors"), "5.5", "101");
        Files.writeString(seniors, Files.readString(seniors)
                .replace("\"endDate\": \"2026-03-01\"", "\"endDate\": \"2026-03-02\""));
        giveSlug(seniors, "mini");
        eventImporter.importManifest(seniors, false);
        Path juniors = writeMinimalJuniors(dir.resolve("juniors"));
        giveSlug(juniors, "mini");

        ImportReport report = eventImporter.importManifest(juniors, false);

        List<Event> events = eventRepository.findAll();
        assertEquals(1, events.size());
        assertEquals(LocalDate.of(2026, 3, 1), events.get(0).getStartDate());
        assertEquals(LocalDate.of(2026, 3, 3), events.get(0).getEndDate());
        assertEquals(1, report.getCount("event dates widened"));
        assertEquals(2, divisionRepository.findByEvent(events.get(0)).size());
    }

    @Test
    void testImport_MergedMeet_EventTitledByEventTitle_DivisionsByTheirOwn(@TempDir Path dir) throws IOException {
        Path seniors = writeMinimalMeet(dir.resolve("seniors"), "5.5", "101");
        Files.writeString(seniors, Files.readString(seniors)
                .replace("\"endDate\": \"2026-03-01\"", "\"endDate\": \"2026-03-02\""));
        giveSlug(seniors, "mini");
        giveEventTitle(seniors, "Mini Championships", "37th Senior Mini Meet");
        Path juniors = writeMinimalJuniors(dir.resolve("juniors"));
        giveSlug(juniors, "mini");
        giveEventTitle(juniors, "Mini Championships", "36th Junior Mini Meet");

        eventImporter.importManifest(seniors, false);
        ImportReport report = eventImporter.importManifest(juniors, false);

        Event event = eventRepository.findBySlug("mini").orElseThrow();
        assertEquals("Mini Championships", event.getTitle());
        assertEquals(List.of("36th Junior Mini Meet", "37th Senior Mini Meet"), divisionRepository.findByEvent(event)
                .stream().map(EventDivision::getTitle).sorted().toList());
        assertTrue(report.getWarnings().isEmpty(), report.getWarnings().toString());
    }

    @Test
    void testImport_SameSlugAnotherTitle_SharesTheEventAndWarns(@TempDir Path dir) throws IOException {
        Path seniors = writeMinimalMeet(dir.resolve("seniors"), "5.5", "101");
        Files.writeString(seniors, Files.readString(seniors)
                .replace("\"endDate\": \"2026-03-01\"", "\"endDate\": \"2026-03-02\""));
        giveSlug(seniors, "mini");
        eventImporter.importManifest(seniors, false);
        Path juniors = writeMinimalJuniors(dir.resolve("juniors"));
        giveSlug(juniors, "mini");
        Files.writeString(juniors, Files.readString(juniors).replace("\"title\": \"Mini Meet\"",
                "\"title\": \"Junior Mini Meet\""));

        ImportReport report = eventImporter.importManifest(juniors, false);

        assertEquals(1, eventRepository.count());
        assertEquals("Mini Meet", eventRepository.findAll().get(0).getTitle());
        assertTrue(report.getWarnings().stream().anyMatch(warning -> warning.contains("different title")),
                report.getWarnings().toString());
    }

    @Test
    void testImport_RecordsTheRun(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        eventImporter.importManifest(manifest, false);
        eventImporter.importManifest(manifest, true);

        List<ImportRun> runs = importRunRepository.findAll();
        assertEquals(2, runs.size());
        ImportRun last = runs.get(1);
        assertEquals("MINI-MAG-SR-IMPORT.json", last.getManifest());
        assertEquals("mini", last.getEvent().getSlug());
        assertEquals(Discipline.MAG, last.getDiscipline());
        assertFalse(runs.get(0).isReplaced());
        assertTrue(last.isReplaced());
        assertEquals(0, last.getWarningCount());
        assertTrue(last.getReport().startsWith("MINI-MAG-SR-IMPORT.json"), last.getReport());
    }

    @Test
    void testImportStatus_UpToDateUntilAListedFileChanges(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        assertEquals(ImportLog.State.NOT_IMPORTED, importLog.status(manifest).state());

        eventImporter.importManifest(manifest, false);
        assertEquals(ImportLog.State.UP_TO_DATE, importLog.status(manifest).state());

        Path scores = dir.resolve("MINI-MAG-SR-SCORES-C1-FX.csv");
        Files.writeString(scores, Files.readString(scores).replace("8.500", "8.600"));
        assertEquals(ImportLog.State.CHANGED, importLog.status(manifest).state());
    }

    @Test
    void testImport_EventSlugComesFromTheManifestName() {
        importFixture(WORLDS_WAG);

        assertEquals("2026-world-championships", eventRepository.findAll().get(0).getSlug());
    }

    @Test
    void testImport_EventShortNameComesFromTheManifest() {
        importFixture(WORLDS_WAG);

        assertEquals("Worlds 2026", eventRepository.findAll().get(0).getShortName());
    }

    @Test
    void testImport_ImportedAgainWithAnotherShortName_UpdatesIt(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        eventImporter.importManifest(manifest, false);
        Files.writeString(manifest, Files.readString(manifest).replace("\"shortName\": \"Mini\"",
                "\"shortName\": \"Mini 2026\""));

        ImportReport report = eventImporter.importManifest(manifest, true);

        assertEquals("Mini 2026", eventRepository.findAll().get(0).getShortName());
        assertEquals(1, report.getCount("event short names updated"));
    }

    @Test
    void testImport_NoShortName_Fails(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        Files.writeString(manifest, Files.readString(manifest).replace("\"shortName\": \"Mini\", ", ""));

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("shortName is required"), e.getMessage());
    }

    @Test
    void testImport_JudgesAreTiedToFigJudgesByTheReferenceFiles(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("judges"));
        Files.writeString(dir.resolve("judges/FIG-JUDGES.csv"), """
                FIG Judge ID,Discipline,Category,Surname,Given Name,NOC Code,Birth Date,Gender,First Seen,Last Seen
                39672,MAG,4,RODRIGUEZ,Francisco,MEX,1970-01-01,Male,2026-12-06,2026-12-06
                48544,MAG,3,RODRIGUEZ,Francisco,COL,1975-02-02,Male,2026-12-06,2026-12-06
                3941,MAG,3,RODRIGUEZ SILVA,Francisco,CHI,1981-09-30,Male,2026-12-06,2026-12-06
                3941,WAG,2,RODRIGUEZ SILVA,Francisco,CHI,1981-09-30,Male,2026-12-06,2026-12-06
                1,MAG,2,ABAD,Daniel,ECU,,Male,2026-01-01,2026-01-01
                """);
        Files.writeString(dir.resolve("judges/JUDGES.csv"), """
                NOC Code,Surname,Given Name,FIG Judge ID,Source,Note
                CHI,RODRIGUEZ,Francisco,3941,FIG judges database,
                USA,TREVETHAN,Donnalyn,,FIG judges database,Not in FIG's judges list
                """);
        Path manifest = writeMinimalMeet(dir.resolve("2026/mini"), "5.5", "101");
        Files.writeString(manifest, Files.readString(manifest).replace("\"scores\":",
                "\"judges\": [ \"MINI-MAG-SR-JUDGES.csv\" ], \"scores\":"));
        Files.writeString(manifest.resolveSibling("MINI-MAG-SR-JUDGES.csv"), """
                Event Name,Discipline,Age Category,Event Start Date,Competition,Apparatus,Function,Name,Surname,Given Name,NOC Code
                Mini Meet,MAG,SR,2026-03-01,C1,FX,D1,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,COL
                Mini Meet,MAG,SR,2026-03-01,C1,FX,D2,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,CHI
                Mini Meet,MAG,SR,2026-03-01,C1,FX,E1,RODRIGUEZ SILVA Francisco,RODRIGUEZ SILVA,Francisco,CHI
                Mini Meet,MAG,SR,2026-03-01,C1,FX,E2,TREVETHAN Donnalyn,TREVETHAN,Donnalyn,USA
                Mini Meet,MAG,SR,2026-03-01,C1,FX,E3,TREVETHAN Donnalyn,TREVETHAN,Donnalyn,CAN
                Mini Meet,MAG,SR,2026-03-01,C1,FX,E4,ABAD Daniel,ABAD,Daniel,ECU
                """);

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(List.of(), report.getWarnings());
        Map<JudgeFunction, Judge> seats = seatRepository.findAll().stream()
                .collect(Collectors.toMap(CompetitionJudge::getFunction, CompetitionJudge::getJudge));
        // The NOC tells the namesakes apart, and JUDGES.csv ties the CHI one to FIG's compound surname
        assertEquals("48544", seats.get(JudgeFunction.D1).getFigJudgeId());
        Judge chilean = seats.get(JudgeFunction.D2);
        assertEquals("3941", chilean.getFigJudgeId());
        assertEquals(chilean.getId(), seats.get(JudgeFunction.E1).getId());
        assertEquals(List.of("Rodriguez Silva", "Francisco", "CHI"),
                List.of(chilean.getSurname(), chilean.getGivenName(), chilean.getNoc()));
        assertEquals(LocalDate.of(1981, 9, 30), chilean.getBirthDate());
        assertEquals(List.of(3, 2), List.of(chilean.getMagCategory(), chilean.getWagCategory()));
        // Not a FIG judge: told apart by the NOC printed
        Judge trevethan = seats.get(JudgeFunction.E2);
        assertNull(trevethan.getFigJudgeId());
        assertEquals("USA", trevethan.getNoc());
        assertNotEquals(trevethan.getId(), seats.get(JudgeFunction.E3).getId());
        // A FIG judge FIG no longer lists keeps the id but no category
        Judge abad = seats.get(JudgeFunction.E4);
        assertEquals("1", abad.getFigJudgeId());
        assertNull(abad.getMagCategory());
        assertEquals(5, judgeRepository.count());
    }

    @Test
    void testImport_SameDerivedSlugOtherDates_Fails(@TempDir Path dir) throws IOException {
        eventImporter.importManifest(writeMinimalMeet(dir.resolve("first"), "5.5", "101"), false);
        Path second = writeMinimalMeet(dir.resolve("second"), "5.5", "101");
        for (Path file : List.of(second, second.resolveSibling("MINI-MAG-SR-PARTICIPANTS.csv"),
                second.resolveSibling("MINI-MAG-SR-SCORES-C1-FX.csv"))) {
            Files.writeString(file, Files.readString(file).replace("2026-03-01", "2026-04-01"));
        }

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(second, false));
        assertTrue(e.getMessage().contains("the event with slug mini (Mini Meet, 2026-03-01 to 2026-03-01) doesn't "
                + "overlap the manifest's dates"), e.getMessage());
    }

    @Test
    void testImport_SameSlugOtherDates_SameEventTitle_SharesOneEventSpanningBoth(@TempDir Path dir)
            throws IOException {
        Path seniors = writeMinimalMeet(dir.resolve("seniors"), "5.5", "101");
        giveSlug(seniors, "mini");
        giveEventTitle(seniors, "Mini Championships", "36th Senior Mini Meet");
        eventImporter.importManifest(seniors, false);
        // Another division a week later: the juniors, on the 9th and 10th
        Path juniors = writeMinimalJuniors(dir.resolve("juniors"));
        for (Path file : List.of(juniors, juniors.resolveSibling("MINI-MAG-SR-PARTICIPANTS.csv"),
                juniors.resolveSibling("MINI-MAG-SR-SCORES-C1-FX.csv"))) {
            Files.writeString(file, Files.readString(file).replace("2026-03-02", "2026-03-09")
                    .replace("2026-03-03", "2026-03-10"));
        }
        giveSlug(juniors, "mini");
        giveEventTitle(juniors, "Mini Championships", "36th Junior Mini Meet");

        eventImporter.importManifest(juniors, false);

        Event event = eventRepository.findBySlug("mini").orElseThrow();
        assertEquals(1, eventRepository.count());
        assertEquals(LocalDate.of(2026, 3, 1), event.getStartDate());
        assertEquals(LocalDate.of(2026, 3, 10), event.getEndDate());
        assertEquals(2, divisionRepository.findByEvent(event).size());
    }

    @Test
    void testImport_SlugGivenInTheManifest_IsUsed(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        giveSlug(manifest, "mini-meet-mag-sr");

        eventImporter.importManifest(manifest, false);

        assertEquals("mini-meet-mag-sr", eventRepository.findAll().get(0).getSlug());
    }

    @Test
    void testImport_SlugGivenInTheManifest_NotLowercaseWords_IsRejected(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        giveSlug(manifest, "Mini Meet");

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("slug Mini Meet"), e.getMessage());
    }

    @Test
    void testImport_SlugGivenInTheManifest_TakenByAnEventOnOtherDates_IsRejected(@TempDir Path dir) throws IOException {
        Path first = writeMinimalMeet(dir.resolve("first"), "5.5", "101");
        giveSlug(first, "mini-meet");
        eventImporter.importManifest(first, false);
        Path second = writeMinimalMeet(dir.resolve("second"), "5.5", "101");
        for (Path file : List.of(second, second.resolveSibling("MINI-MAG-SR-PARTICIPANTS.csv"),
                second.resolveSibling("MINI-MAG-SR-SCORES-C1-FX.csv"))) {
            Files.writeString(file, Files.readString(file).replace("2026-03-01", "2026-04-01"));
        }
        giveSlug(second, "mini-meet");

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(second, false));
        assertTrue(e.getMessage().contains("give the manifest its own slug"), e.getMessage());
        assertEquals(1, eventRepository.count());
    }

    @Test
    void testImport_StoresEveryScoreRowWithoutWarnings() {
        ImportReport report = importFixture(WORLDS_WAG);

        assertEquals(rowCount(WORLDS_WAG, ImportManifest::scores), scoreRepository.count());
        assertEquals(rowCount(WORLDS_WAG, ImportManifest::participants), entrantRepository.count());
        assertEquals(List.of(), report.getWarnings());
    }

    @Test
    void testImport_CreatesOneSessionPerRoundAndPerApparatusFinal() {
        importFixture(WORLDS_WAG);

        List<Competition> sessions = competitionRepository.findAll();
        assertEquals(LocalDate.of(2026, 10, 18), competition(sessions, CompetitionType.C1, null).getStartDate());
        assertEquals(LocalDate.of(2026, 10, 21), competition(sessions, CompetitionType.C4, null).getStartDate());
        assertEquals(LocalDate.of(2026, 10, 23), competition(sessions, CompetitionType.C2, null).getStartDate());
        assertEquals(LocalDate.of(2026, 10, 25), competition(sessions, CompetitionType.C3, Apparatus.BB).getStartDate());
        assertTrue(sessions.stream().allMatch(s -> s.getPart() == null));
    }

    @Test
    void testImport_ScoreFieldsAsPublished() {
        importFixture(WORLDS_WAG);

        Score zhang = score("Zhang", "Qingying", CompetitionType.C1, Apparatus.BB);
        assertEquals(6.8, zhang.getRoutine().getDifficulty());
        assertEquals(8.3, zhang.getRoutine().getExecution());
        assertEquals(15.1, zhang.getRoutine().getScore());
        assertEquals(15.1, zhang.getTotalScore());
        assertEquals(ScoreStatus.COMPLETED, zhang.getRoutine().getStatus());
        assertFalse(zhang.getRoutine().getDifficultyInquiry());
        assertEquals(1, rank(zhang));
        assertEquals(1, qualificationRank(zhang));
        assertEquals(QualificationResult.Q, qualification(zhang));
        assertNull(zhang.getSecondRoutine());

        assertEquals(QualificationResult.NR, qualification(score("Ke", "Qinqin", CompetitionType.C1, Apparatus.BB)));
    }

    @Test
    void testImport_TwoVaultEntry() {
        importFixture(WORLDS_MAG);

        Score jarman = score("Jarman", "Jake", CompetitionType.C1, Apparatus.VT);
        assertEquals(5.6, jarman.getRoutine().getDifficulty());
        assertEquals(14.9, jarman.getRoutine().getScore());
        assertEquals(5.2, jarman.getSecondRoutine().getDifficulty());
        assertEquals(14.366, jarman.getSecondRoutine().getScore());
        assertEquals(ScoreStatus.COMPLETED, jarman.getSecondRoutine().getStatus());
        assertEquals(14.633, jarman.getTotalScore());
        assertEquals(1, rank(jarman));
        assertEquals(1, qualificationRank(jarman));
        assertEquals(QualificationResult.Q, qualification(jarman));
    }

    @Test
    void testImport_QualificationVault_RankedTwice() {
        importFixture(WORLDS_MAG);

        Competition qualification = competition(competitionRepository.findAll(), CompetitionType.C1, null);
        List<Ranking> vault = rankingRepository.findByCompetition(qualification).stream()
                .filter(ranking -> ranking.getApparatus() == Apparatus.VT).toList();
        // The single-vault list (every vaulter, on the first vault) decides nothing; the two-vault list the final
        assertEquals(List.of(RankingPurpose.QUALIFYING, RankingPurpose.INFORMATIONAL),
                vault.stream().map(Ranking::getPurpose).sorted().toList());
        Ranking twoVaults = vault.stream().filter(ranking -> ranking.getPurpose() == RankingPurpose.QUALIFYING)
                .findFirst().orElseThrow();
        ApparatusResult jarman = apparatusResultRepository.findByRanking(twoVaults).stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals("Jarman"))
                .findFirst().orElseThrow();
        assertEquals(14.633, jarman.getTotalScore());
        assertEquals(RankStatus.RANKED, jarman.getRankStatus());
        assertTrue(apparatusResultRepository.findByRanking(twoVaults).size()
                < scoreRepository.findByCompetition(qualification).stream()
                        .filter(score -> score.getApparatus() == Apparatus.VT).count());
    }

    @Test
    void testImport_ApparatusFinalPlacings_AreFinalRankings() {
        importFixture(WORLDS_WAG);

        Competition beamFinal = competition(competitionRepository.findAll(), CompetitionType.C3, Apparatus.BB);
        assertEquals(List.of(RankingPurpose.FINAL), rankingRepository.findByCompetition(beamFinal).stream()
                .map(Ranking::getPurpose).toList());
    }

    @Test
    void testImport_DidNotStart() {
        importFixture(WORLDS_MAG);

        Score tulloch = score("Tulloch", "Courtney", CompetitionType.C1, Apparatus.PH);
        assertEquals(ScoreStatus.DNS, tulloch.getRoutine().getStatus());
        assertNull(tulloch.getRoutine().getScore());
        assertNull(tulloch.getTotalScore());
        assertNull(rank(tulloch));
    }

    @Test
    void testImport_MarksScoresDroppedFromTeamTotal() {
        importFixture(WORLDS_WAG);

        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Zhang", "Qingying", CompetitionType.C1, Apparatus.BB)));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Qiu", "Qiyuan", CompetitionType.C1, Apparatus.BB)));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Ke", "Qinqin", CompetitionType.C1, Apparatus.BB)));
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Zhang", "Yihan", CompetitionType.C1, Apparatus.BB)));
    }

    @Test
    void testImport_IndividualEnteredAlongsideTeam_DoesNotCountTowardTeam() {
        ImportReport report = importFixture(EUROPEANS_MAG);

        // MURABITO competed as an individual: the best floor score, but not the team's. Worked out from the
        // totals, a score left out can't be told apart from a team member's dropped one
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Murabito", "Luca", CompetitionType.C1, Apparatus.FX)));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Langenegger", "Florian", CompetitionType.C1, Apparatus.FX)));
        assertEquals(List.of(), report.getWarnings());
    }

    @Test
    void testImport_TeamMembersWorkedOutFromTheTotals_RecordedOnTheirEntrants() {
        importFixture(EUROPEANS_MAG);

        DivisionEntrant langenegger = score("Langenegger", "Florian", CompetitionType.C1, Apparatus.FX).getEntrant();
        assertEquals("SUI", langenegger.getTeam().getNoc());
        assertEquals(langenegger.getDivision().getId(), langenegger.getTeam().getDivision().getId());
        // An individual's scores never count, so nothing says he was on the team
        assertNull(score("Murabito", "Luca", CompetitionType.C1, Apparatus.FX).getEntrant().getTeam());
    }

    @Test
    void testImport_TeamMembersStatedInTheScoresFile_RecordedOnTheirEntrants() {
        importFixture(OCEANIA_MAG);

        // On the team on some apparatus, the country's individual on others
        assertEquals("AUS", score("Malik", "Ritam", CompetitionType.C1, Apparatus.FX).getEntrant().getTeam().getNoc());
    }

    @Test
    void testImport_TeamRolesStatedInTheScoresFile_AreStoredAsGiven() {
        ImportReport report = importFixture(OCEANIA_MAG);

        assertEquals(List.of(), report.getWarnings());
        // A team member on some apparatus and the country's individual on others
        assertEquals(TeamScoreRole.INDIVIDUAL, teamRole(score("Malik", "Ritam", CompetitionType.C1, Apparatus.FX)));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Malik", "Ritam", CompetitionType.C1, Apparatus.VT)));
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Malik", "Ritam", CompetitionType.C1, Apparatus.PB)));
        // Out-scoring a team member doesn't make an individual's score count
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Hardy", "James", CompetitionType.C1, Apparatus.FX)));
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Greene", "Keegan", CompetitionType.C1, Apparatus.FX)));
        assertEquals(TeamScoreRole.INDIVIDUAL, teamRole(score("Greene", "Keegan", CompetitionType.C1, Apparatus.HB)));
    }

    @Test
    void testImport_StatedCountingScoresNotAddingUpToTheTotal_Warns(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(OCEANIA_MAG, dir);
        Path floor = dir.resolve("2026-OCEANIA-CHAMPIONSHIPS-MAG-SR-SCORES-C1-FX.csv");
        Files.writeString(floor, Files.readString(floor).replace(",13.000,INDIVIDUAL", ",13.000,COUNTING"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(1, report.getWarnings().size(), report.getWarnings().toString());
        assertTrue(report.getWarnings().get(0).contains("AUS team: its counting FX scores add up to 53.399, not "
                + "the published 40.399"), report.getWarnings().get(0));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Malik", "Ritam", CompetitionType.C1, Apparatus.FX)));
    }

    @Test
    void testImport_StatedTeamRoles_IndividualAndDidNotStart() {
        ImportReport report = importFixture(OCEANIA_WAG);

        assertEquals(List.of(), report.getWarnings());
        // The fifth vaulter scored below every team member, and was still no part of the team
        assertEquals(TeamScoreRole.INDIVIDUAL, teamRole(score("Stewart", "Lucy", CompetitionType.C1, Apparatus.VT)));
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Bayles", "Asher", CompetitionType.C1, Apparatus.UB)));
        assertEquals(TeamScoreRole.INDIVIDUAL, teamRole(score("Bayles", "Asher", CompetitionType.C1, Apparatus.BB)));
        assertEquals(ScoreStatus.DNS, score("Bayles", "Asher", CompetitionType.C1, Apparatus.BB).getRoutine().getStatus());
    }

    @Test
    void testImport_TwoTeamsOfOneNoc_KeptApartByTheirNames() {
        ImportReport report = importFixture(GYMNIX_WAG);

        // Canada entered two teams. The warnings left are the book's sums of unrounded scores, 0.001 apart
        assertTrue(report.getWarnings().stream().noneMatch(w -> w.contains("more than one team")
                || w.contains("CAN 1") || w.contains("CAN team")), report.getWarnings().toString());
        Map<String, Set<String>> members = entrantRepository.findAll().stream()
                .filter(entrant -> entrant.getTeam() != null && entrant.getTeam().getNoc().equals("CAN"))
                .collect(Collectors.groupingBy(entrant -> entrant.getTeam().getName(),
                        Collectors.mapping(entrant -> entrant.getAthlete().getSurname(), Collectors.toSet())));
        assertEquals(Set.of("CAN 1", "CAN 2"), members.keySet());
        assertEquals(Set.of("Redick", "Black", "Fontaine", "Guerrier-Calixte"), members.get("CAN 1"));
        assertEquals(4, members.get("CAN 2").size());
        assertTrue(members.get("CAN 2").containsAll(Set.of("Fausto", "Charron", "Tsaprailis")));

        Map<String, Double> totals = teamResultRepository.findAll().stream()
                .filter(result -> result.getTeam().getNoc().equals("CAN"))
                .collect(Collectors.toMap(result -> result.getTeam().getName(), TeamResult::getTotalScore));
        assertEquals(Map.of("CAN 1", 160.1, "CAN 2", 152.567), totals);
        // Each team's scores are its own members'
        teamResultScoreRepository.findAll().stream()
                .filter(link -> link.getTeamResult().getTeam().getNoc().equals("CAN"))
                .forEach(link -> assertEquals(link.getTeamResult().getTeam().getName(),
                        link.getScore().getEntrant().getTeam().getName()));
        assertEquals(TeamScoreRole.DROPPED,
                teamRole(score("Guerrier-Calixte", "Alyssa", CompetitionType.C1, Apparatus.BB)));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Tsaprailis", "Zoe", CompetitionType.C1, Apparatus.BB)));
    }

    @Test
    void testImport_AwardsLimitedPerCountry_RanksAsPrintedAndMedalsAsAwarded() {
        // The book ranks three Canadians 1-3 on floor; the directives limit awards to two per country, and the
        // bronze went to Baumgartl, 4th in the table
        importFixture(GYMNIX_WAG);

        ApparatusResult guerrierCalixte = floorFinal("Guerrier-Calixte");
        assertEquals(3, guerrierCalixte.getRank());
        assertEquals(RankStatus.RANKED, guerrierCalixte.getRankStatus());
        assertNull(guerrierCalixte.getMedal());
        assertEquals(4, floorFinal("Baumgartl").getRank());
        assertEquals(Medal.BRONZE, floorFinal("Baumgartl").getMedal());
        assertEquals(Medal.GOLD, floorFinal("Fontaine").getMedal());
        assertNull(floorFinal("Nishiyama").getMedal());
    }

    @Test
    void testImport_NoMedalColumn_FinalRanksGiveTheMedalsAndQualifyingRanksNone() {
        importFixture(GYMNIX_WAG);

        List<ApparatusResult> beam = apparatusResultRepository.findAll().stream()
                .filter(result -> result.getRanking().getApparatus() == Apparatus.BB)
                .toList();
        assertEquals(List.of(Medal.GOLD, Medal.SILVER, Medal.BRONZE), beam.stream()
                .filter(result -> result.getRanking().getPurpose() == RankingPurpose.FINAL)
                .sorted(Comparator.comparing(ApparatusResult::getRank))
                .map(ApparatusResult::getMedal).filter(Objects::nonNull).toList());
        assertTrue(beam.stream().filter(result -> result.getRanking().getPurpose() == RankingPurpose.QUALIFYING)
                .allMatch(result -> result.getMedal() == null));
        assertEquals(Set.of(Medal.values()), teamResultRepository.findAll().stream()
                .map(TeamResult::getMedal).filter(Objects::nonNull).collect(Collectors.toSet()));
    }

    private ApparatusResult floorFinal(String surname) {
        return apparatusResultRepository.findAll().stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals(surname)
                        && result.getRanking().getApparatus() == Apparatus.FX
                        && result.getRanking().getPurpose() == RankingPurpose.FINAL)
                .findFirst().orElseThrow(() -> new AssertionError("no floor final result for " + surname));
    }

    @Test
    void testImport_NocWithTwoTeamsAndAMemberNamingNone_Warns(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(GYMNIX_WAG, dir);
        replaceIn(dir.resolve("2026-INTERNATIONAL-GYMNIX-WAG-SR-SCORES-C1-BB.csv"), ",CAN 2,COUNTING", ",,COUNTING");

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertTrue(report.getWarnings().stream().anyMatch(w -> w.contains("CAN has more than one team, but the "
                + "scores file doesn't say which some of its gymnasts were on")), report.getWarnings().toString());
    }

    @Test
    void testImport_TeamFinalRankingRoutinesOfASessionWithoutTeams_WorksOutTheRoles(@TempDir Path dir)
            throws IOException {
        Path manifest = copyFixture(OCEANIA_WAG, dir);
        try (var files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.getFileName().toString().contains("-SCORES-")).toList()) {
                Files.writeString(file, Files.readString(file).replaceAll("(?m),[^,\\n]*$", ""));
            }
        }

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(List.of(), report.getWarnings());
        // The team final had no routines of its own: its ranking is of the all-around final's routines
        assertTrue(competitionRepository.findAll().stream().noneMatch(c -> c.getType() == CompetitionType.C4));
        Competition allAroundFinal = competition(competitionRepository.findAll(), CompetitionType.C1, null);
        assertTrue(rankingRepository.findByCompetition(allAroundFinal).stream().anyMatch(ranking ->
                ranking.getType() == RankingType.TEAM && ranking.getPurpose() == RankingPurpose.FINAL));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Whitehead", "Emily", CompetitionType.C1, Apparatus.VT)));
        // Worked out from the totals, the fifth vaulter can't be told from a dropped team member
        assertEquals(TeamScoreRole.DROPPED, teamRole(score("Stewart", "Lucy", CompetitionType.C1, Apparatus.VT)));
    }

    @Test
    void testImport_NamesStoredInWrittenForm() {
        importFixture(WORLDS_WAG);

        assertTrue(entrantRepository.findAll().stream().map(p -> p.getAthlete().getSurname())
                .anyMatch("Hamames-Moallic"::equals));
        assertTrue(judgeRepository.findAll().stream().noneMatch(judge -> judge.getSurname().matches(".*\\p{Lu}{2}.*")));
    }

    @Test
    void testImport_TeamAndAllAroundResults() {
        importFixture(WORLDS_WAG);
        List<Competition> sessions = competitionRepository.findAll();

        TeamResult china = teamResult(competition(sessions, CompetitionType.C1, null), "CHN")
                .orElseThrow();
        assertEquals(1, china.getRank());
        assertEquals(164.996, china.getTotalScore());
        assertEquals(QualificationResult.Q, china.getQualificationResult());

        AllAroundResult ke = allAroundResults(competition(sessions, CompetitionType.C2, null)).stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals("Ke"))
                .findFirst().orElseThrow();
        assertEquals(3, ke.getRank());
        assertEquals(55.032, ke.getTotalScore());
    }

    @Test
    void testImport_FinalsSuperiorJuryServesEveryApparatusFinal() {
        importFixture(WORLDS_WAG);

        List<Competition> finals = competitionRepository.findAll().stream().filter(s -> s.getType() == CompetitionType.C3).toList();
        assertFalse(finals.isEmpty());
        for (Competition apparatusFinal : finals) {
            List<CompetitionJudge> judges = seatRepository.findByCompetition(apparatusFinal);
            assertTrue(judges.stream().anyMatch(judge -> judge.getFunction() == JudgeFunction.VICE_PRESIDENT
                    && judge.getApparatus() == null), "no Vice-President on " + apparatusFinal.getApparatus());
        }
    }

    @Test
    void testImport_ApparatusFormatQualificationHasOneSessionPerApparatus() {
        importFixture(COTTBUS_WAG);

        List<Competition> qualifications = competitionRepository.findAll().stream()
                .filter(s -> s.getType() == CompetitionType.C1).toList();
        assertEquals(4, qualifications.size());
        assertTrue(qualifications.stream().allMatch(s -> s.getApparatus() != null));
        assertEquals(LocalDate.of(2026, 2, 19), competition(qualifications, CompetitionType.C1, Apparatus.UB).getStartDate());
        assertEquals(LocalDate.of(2026, 2, 20), competition(qualifications, CompetitionType.C1, Apparatus.BB).getStartDate());
    }

    @Test
    void testImport_CombinedVaultSjPenaltyAndTechnicalDelegate() {
        importFixture(BAKU_WAG);

        // (12.100 + 13.066) / 2 + 0.2 - 0.3: the penalty comes off the two-vault result, not either vault
        Score makovickova = score("Makovickova", "Patricie", CompetitionType.C1, Apparatus.VT);
        assertEquals(12.100, makovickova.getRoutine().getScore());
        assertEquals(13.066, makovickova.getSecondRoutine().getScore());
        assertEquals(0.2, makovickova.getCombinedBonus());
        assertEquals(-0.3, makovickova.getCombinedSjPenalty());
        assertEquals(12.483, makovickova.getTotalScore());
        assertNull(score("Kalmykova", "Anna", CompetitionType.C1, Apparatus.VT).getCombinedSjPenalty());

        for (Competition competition : competitionRepository.findAll()) {
            assertTrue(seatRepository.findByCompetition(competition).stream().anyMatch(judge ->
                    judge.getFunction() == JudgeFunction.TD && judge.getApparatus() == null
                            && judge.getNoc() == null), "no Technical Delegate on " + competition.getType());
        }
        // One official, with a seat on every competition
        assertEquals(1, seatRepository.findAll().stream().filter(seat -> seat.getFunction() == JudgeFunction.TD)
                .map(seat -> seat.getJudge().getId()).distinct().count());
        assertEquals(competitionRepository.count(), seatRepository.findAll().stream()
                .filter(seat -> seat.getFunction() == JudgeFunction.TD).count());
    }

    @Test
    void testImport_SplitRound_PartsRankedTogetherWithNoCombinedCompetition() {
        ImportReport report = importFixture(US_MAG);
        List<Competition> parts = competitionRepository.findAll();

        assertEquals(List.of(1, 2), parts.stream().map(Competition::getPart).sorted().toList());
        Ranking combined = rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getType() == RankingType.AA && ranking.getPurpose() == RankingPurpose.FINAL)
                .findFirst().orElseThrow();
        assertEquals(Set.copyOf(parts), combined.getCompetitions());

        AllAroundResult moldauer = allAroundResultRepository.findResultsByRanking(combined).stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals("Moldauer"))
                .findFirst().orElseThrow();
        assertEquals(5, moldauer.getRank());
        assertEquals(163.896, moldauer.getTotalScore());

        ApparatusResult hoopes = apparatusResultRepository.findAll().stream()
                .filter(result -> result.getRanking().getCompetitions().size() == 2
                        && result.getRanking().getApparatus() == Apparatus.PH
                        && result.getEntrant().getAthlete().getSurname().equals("Hoopes"))
                .findFirst().orElseThrow();
        assertEquals(30.816, hoopes.getTotalScore());
        // The combined totals are checked against the parts' scores
        assertEquals(List.of(), report.getWarnings());
    }

    @Test
    void testImport_SplitRound_CombinedTotalNotTheSumOfTheParts_Warns(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(US_MAG, dir);
        Path allAround = dir.resolve("2026-US-CHAMPIONSHIPS-MAG-SR-RANKING-FINAL-AA.csv");
        Files.writeString(allAround, Files.readString(allAround).replace("163.896", "163.996"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertTrue(report.getWarnings().stream().anyMatch(warning -> warning.contains("all-around total 163.996 "
                + "differs from the sum of its scores, 163.896")), report.getWarnings().toString());
    }

    @Test
    void testImport_NationalEntryWithClubAndNoBirthYear() {
        importFixture(US_MAG);

        DivisionEntrant hoopes = entrantRepository.findAll().stream()
                .filter(p -> p.getAthlete().getSurname().equals("Hoopes")).findFirst().orElseThrow();
        assertEquals("Air Force", hoopes.getClub().getName());
        assertEquals("USA", hoopes.getClub().getCountry());
        assertNull(hoopes.getAthlete().getBirthYear());
        assertNull(hoopes.getAthlete().getLicenseNumber());
    }

    @Test
    void testImport_EntryStatus_ReadWhenPresentElseCompetitor(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        addEntryStatus(dir, "RESERVE");

        eventImporter.importManifest(manifest, false);

        assertEquals(EntryStatus.RESERVE, entrant("999").getEntryStatus());
        assertEquals(EntryStatus.COMPETITOR, entrant("401").getEntryStatus());
    }

    @Test
    void testImport_EntryStatus_HorsConcours(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        addEntryStatus(dir, "HORS_CONCOURS");

        eventImporter.importManifest(manifest, false);

        assertEquals(EntryStatus.HORS_CONCOURS, entrant("999").getEntryStatus());
    }

    @Test
    void testImport_EntryStatusColumnAbsent_EveryoneIsACompetitor() {
        importFixture(WORLDS_WAG);

        assertTrue(entrantRepository.findAll().stream()
                .allMatch(p -> p.getEntryStatus() == EntryStatus.COMPETITOR));
    }

    @Test
    void testImport_UnknownEntryStatus_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        addEntryStatus(dir, "SPARE");

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("unrecognised Entry Status 'SPARE'"), e.getMessage());
    }

    @Test
    void testImport_ItemizedBonusBecomesBonusDetail() {
        importFixture(US_MAG);

        Score burkhart = scoreRepository.findAll().stream()
                .filter(s -> s.getEntrant().getAthlete().getSurname().equals("Burkhart")
                        && s.getApparatus() == Apparatus.VT && s.getCompetition().getPart() == 1)
                .findFirst().orElseThrow();
        assertEquals(0.217, burkhart.getRoutine().getBonus());
        List<BonusDetail> details = burkhart.getRoutine().getBonusDetail();
        assertEquals("Difficulty bonus", details.get(0).getDescription());
        assertEquals(0.217, details.get(0).getBonus());
        assertEquals("Execution bonus", details.get(1).getDescription());
    }

    @Test
    void testImport_AlreadyImportedWithoutReplace_Fails() {
        importFixture(WORLDS_WAG);

        ImportException e = assertThrows(ImportException.class, () -> importFixture(WORLDS_WAG));
        assertTrue(e.getMessage().contains("already imported"), e.getMessage());
    }

    @Test
    void testImport_ReplaceReimportsWithoutDuplicates() {
        importFixture(WORLDS_WAG);
        long scores = scoreRepository.count();
        long participants = entrantRepository.count();
        long competitions = competitionRepository.count();
        long rankings = rankingRepository.count();
        long teams = teamRepository.count();
        long links = teamResultScoreRepository.count();

        eventImporter.importManifest(fixture(WORLDS_WAG), true);

        assertEquals(scores, scoreRepository.count());
        assertEquals(participants, entrantRepository.count());
        assertEquals(competitions, competitionRepository.count());
        assertEquals(rankings, rankingRepository.count());
        assertEquals(teams, teamRepository.count());
        assertEquals(links, teamResultScoreRepository.count());
    }

    @Test
    void testImport_ReplaceKeepsTheOtherDisciplineSharingTheEvent() {
        importFixture(WORLDS_MAG);
        long magScores = scoreRepository.count();
        importFixture(WORLDS_WAG);

        eventImporter.importManifest(fixture(WORLDS_WAG), true);

        assertEquals(magScores, scoreRepository.findAll().stream()
                .filter(s -> s.getCompetition().getDiscipline() == Discipline.MAG).count());
    }

    @Test
    void testImport_TeamTotalThatDoesNotAddUp_WarnsAndLeavesScoresCounting(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        Path teamSummary = dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-TEAM.csv");
        Files.writeString(teamSummary, Files.readString(teamSummary).replace(",43.966,", ",43.000,"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        // The changed apparatus total also no longer adds up to the team total
        assertEquals(2, report.getWarnings().size(), report.getWarnings().toString());
        assertTrue(report.getWarnings().get(0).contains("CHN team: no group of its athletes adds up"),
                report.getWarnings().get(0));
        assertTrue(report.getWarnings().get(0).contains("BB 43.0"), report.getWarnings().get(0));
        assertTrue(report.getWarnings().get(1).contains("CHN team total 164.996 differs"), report.getWarnings().get(1));
        assertEquals(TeamScoreRole.COUNTING, teamRole(score("Zhang", "Yihan", CompetitionType.C1, Apparatus.BB)));
    }

    @Test
    void testImport_TeamPenalty_StoredAndCountedInTheTotal(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        Path teamSummary = dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-TEAM.csv");
        Files.writeString(teamSummary, Files.readString(teamSummary).replace(",,164.996,", ",-1.000,163.996,"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(List.of(), report.getWarnings());
        TeamResult china = teamResult(competition(competitionRepository.findAll(), CompetitionType.C1, null), "CHN").orElseThrow();
        assertEquals(-1.0, china.getSjPenalty());
        assertEquals(163.996, china.getTotalScore());
    }

    @Test
    void testImport_TeamTotalNotItsApparatusTotalsAndPenalty_Warns(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        Path teamSummary = dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-TEAM.csv");
        Files.writeString(teamSummary, Files.readString(teamSummary).replace(",,164.996,", ",,163.996,"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(1, report.getWarnings().size());
        assertTrue(report.getWarnings().get(0).contains("CHN team total 163.996 differs from its apparatus totals "
                + "and penalty, 164.996"), report.getWarnings().get(0));
    }

    @Test
    void testImport_AllAroundPenalty_CountedInTheTotal(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        Path summary = dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv");
        Files.writeString(summary, Files.readString(summary).replace(",14.033,,55.032", ",14.033,-0.300,54.732"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(List.of(), report.getWarnings());
        AllAroundResult ke = allAroundResults(competition(competitionRepository.findAll(), CompetitionType.C2, null)).stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals("Ke"))
                .findFirst().orElseThrow();
        assertEquals(-0.3, ke.getSjPenalty());
    }

    @Test
    void testImport_DifficultyInquiryAndNocPrintedOnlyOnFirstRow(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "!5.5", "101");

        eventImporter.importManifest(manifest, false);

        Score score = scoreRepository.findAll().get(0);
        assertTrue(score.getRoutine().getDifficultyInquiry());
        assertEquals(5.5, score.getRoutine().getDifficulty());
        assertTrue(entrantRepository.findAll().stream().allMatch(p -> p.getNoc().equals("NED")));
    }

    @Test
    void testImport_TitlesDecidedInCompetitionI_AreItsFinalRankings() {
        // As at the 2026 Asian Championships and South American Games: team and all-around titles decided in
        // Competition I, published as finals; only the apparatus have finals of their own
        ImportReport report = importFixture(ASIAN_WAG);

        assertEquals(List.of(), report.getWarnings());
        List<Competition> competitions = competitionRepository.findAll();
        assertEquals(List.of(CompetitionType.C1, CompetitionType.C3),
                competitions.stream().map(Competition::getType).distinct().sorted().toList());
        Competition c1 = competition(competitions, CompetitionType.C1, null);
        List<Ranking> rankings = rankingRepository.findByCompetition(c1);
        assertTrue(rankings.stream().anyMatch(r -> r.getType() == RankingType.AA
                && r.getPurpose() == RankingPurpose.FINAL));
        assertTrue(rankings.stream().anyMatch(r -> r.getType() == RankingType.TEAM
                && r.getPurpose() == RankingPurpose.FINAL));
        assertTrue(rankings.stream().noneMatch(r -> r.getType() != RankingType.APPARATUS
                && r.getPurpose() == RankingPurpose.QUALIFYING));
        assertEquals(9, allAround("Yeap", RankingPurpose.FINAL).getRank());
        assertEquals(RankStatus.RANKED, allAround("Yeap", RankingPurpose.FINAL).getRankStatus());
        // Third of her country, left out of the final's places
        assertNull(allAround("Seow", RankingPurpose.FINAL).getRank());
        assertEquals(RankStatus.NOC_LIMIT, allAround("Seow", RankingPurpose.FINAL).getRankStatus());
        TeamResult china = teamResultRepository.findByCompetitionAndNoc(c1, "CHN").stream()
                .filter(result -> result.getRanking().getPurpose() == RankingPurpose.FINAL).findFirst().orElseThrow();
        assertEquals(1, china.getRank());
        assertEquals(168.498, china.getTotalScore());
    }

    @Test
    void testImport_MedalsOfCompetitionI_AreTheFilesWhereItHasTheColumn() {
        // As at the 2026 West Asia Championships: Competition I decides the titles, the book ranks everyone,
        // and the medals go to two per country
        ImportReport report = importFixture(WEST_ASIA_MAG);

        assertEquals(List.of(), report.getWarnings());
        ApparatusResult alSqour = apparatusResult("Al-Sqour", Apparatus.FX);
        assertEquals(3, alSqour.getRank());
        assertNull(alSqour.getMedal());
        ApparatusResult alHariri = apparatusResult("Al-Hariri", Apparatus.FX);
        assertEquals(4, alHariri.getRank());
        assertEquals(Medal.BRONZE, alHariri.getMedal());
        assertEquals(3, allAround("Al-Hariri", RankingPurpose.FINAL).getRank());
        assertNull(allAround("Al-Hariri", RankingPurpose.FINAL).getMedal());
        assertEquals(4, allAround("Al-Sqour", RankingPurpose.FINAL).getRank());
        assertEquals(Medal.BRONZE, allAround("Al-Sqour", RankingPurpose.FINAL).getMedal());
    }

    @Test
    void testImport_RankStatusOnAScore_LeavesItUnrankedForThatReason(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        Path floor = dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv");
        Files.writeString(floor, Files.readString(floor).replace(",Rank,Medal,", ",Rank,Rank Status,Medal,")
                .replaceAll(",FX,(\\d),", ",FX,$1,,").replace(",FX,5,,,105,", ",FX,,NOC_LIMIT,,105,"));

        eventImporter.importManifest(manifest, false);

        assertNull(apparatusResult("Salameh", Apparatus.FX).getRank());
        assertEquals(RankStatus.NOC_LIMIT, apparatusResult("Salameh", Apparatus.FX).getRankStatus());
        assertEquals(RankStatus.RANKED, apparatusResult("Al-Hariri", Apparatus.FX).getRankStatus());
    }

    @Test
    void testImport_MedalWithoutARank_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        Path floor = dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv");
        Files.writeString(floor, Files.readString(floor).replace(",FX,4,BRONZE,", ",FX,,BRONZE,"));

        assertImportFails(manifest, "Medal BRONZE is given without a rank");
    }

    @Test
    void testImport_MedalOnAScoreThatDecidesNoTitle_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(GYMNIX_WAG, dir);
        Path bars = dir.resolve("2026-INTERNATIONAL-GYMNIX-WAG-SR-SCORES-C1-UB.csv");
        addColumn(bars, "Medal", "");
        Files.writeString(bars, Files.readString(bars).replaceFirst("COUNTING,\n", "COUNTING,GOLD\n"));

        assertImportFails(manifest, "'Medal' is filled, but this competition doesn't decide the apparatus title");
    }

    @Test
    void testImport_MedalOnAQualifyingRanking_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        addColumn(dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-AA.csv"), "Medal", "GOLD");

        assertImportFails(manifest, "only a final ranking gives medals");
    }

    @Test
    void testImport_RankBasisOnScores_IsTheApparatusRankings(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        addColumn(dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv"), "Rank Basis", "ADJUSTED");

        eventImporter.importManifest(manifest, false);

        assertEquals(RankBasis.ADJUSTED, apparatusRanking(Apparatus.FX, RankingPurpose.FINAL).getRankBasis());
        assertTrue(rankingRepository.findAll().stream().filter(ranking -> ranking.getApparatus() != Apparatus.FX)
                .allMatch(ranking -> ranking.getRankBasis() == RankBasis.PRINTED));
    }

    @Test
    void testImport_QualificationVaultRankBases_AreKeptApart(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_MAG, dir);
        Path vault = dir.resolve("2026-WORLD-CHAMPIONSHIPS-MAG-SR-SCORES-C1-VT.csv");
        addColumn(vault, "Qualification Rank Basis", "ADJUSTED");

        eventImporter.importManifest(manifest, false);

        assertEquals(RankBasis.ADJUSTED, apparatusRanking(Apparatus.VT, RankingPurpose.QUALIFYING).getRankBasis());
        assertEquals(RankBasis.PRINTED, apparatusRanking(Apparatus.VT, RankingPurpose.INFORMATIONAL).getRankBasis());

        replaceIn(vault, "Qualification Rank Basis", "Rank Basis");
        eventImporter.importManifest(manifest, true);

        assertEquals(RankBasis.PRINTED, apparatusRanking(Apparatus.VT, RankingPurpose.QUALIFYING).getRankBasis());
        assertEquals(RankBasis.ADJUSTED, apparatusRanking(Apparatus.VT, RankingPurpose.INFORMATIONAL).getRankBasis());
    }

    @Test
    void testImport_RankBasisDiffersWithinAnApparatusRanking_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        Path floor = dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv");
        addColumn(floor, "Rank Basis", "ADJUSTED");
        Files.writeString(floor, Files.readString(floor).replaceFirst(",ADJUSTED\n", ",\n"));

        assertImportFails(manifest, "SCORES-C1-FX.csv line 3: Rank Basis ADJUSTED differs from PRINTED");
    }

    @Test
    void testImport_QualificationRankBasisWhereThereIsOneRanking_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        addColumn(dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv"), "Qualification Rank Basis",
                "ADJUSTED");

        assertImportFails(manifest, "SCORES-C1-FX.csv line 2: 'Qualification Rank Basis' is filled");
    }

    @Test
    void testImport_RankStatusOnARankedScore_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WEST_ASIA_MAG, dir);
        Path floor = dir.resolve("2026-WEST-ASIA-CHAMPIONSHIPS-MAG-JR-SCORES-C1-FX.csv");
        Files.writeString(floor, Files.readString(floor).replace(",Rank,Medal,", ",Rank,Rank Status,Medal,")
                .replaceAll(",FX,(\\d),", ",FX,$1,,").replace(",FX,3,,,104,", ",FX,3,NOC_LIMIT,,104,"));

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("Rank Status NOC_LIMIT is given with rank 3"), e.getMessage());
    }

    @Test
    void testImport_FinalsRankingTheQualificationsRoutines_TotalsCheckedAgainstThem(@TempDir Path dir)
            throws IOException {
        Path manifest = copyFixture(ASIAN_WAG, dir);
        Path summary = dir.resolve("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv");
        Files.writeString(summary, Files.readString(summary).replace(",56.299\n", ",56.300\n"));

        ImportReport report = eventImporter.importManifest(manifest, false);

        assertEquals(1, report.getWarnings().size(), report.getWarnings().toString());
        assertTrue(report.getWarnings().get(0).contains("bib 502 C1 all-around total 56.3 differs from the sum of "
                + "its scores, 56.299"), report.getWarnings().get(0));
    }

    @Test
    void testImport_FinalsRankingARoundWithNoScores_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(ASIAN_WAG, dir);
        Path summary = dir.resolve("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv");
        Files.writeString(summary, Files.readString(summary).replace(",C1,,FINAL,", ",C4,,FINAL,"));

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("no scores were imported for the C4 competition this row ranks"),
                e.getMessage());
    }

    @Test
    void testImport_FinalsRankingTheQualificationsRoutines_ReplaceReimports() {
        importFixture(ASIAN_WAG);
        long competitions = competitionRepository.count();

        eventImporter.importManifest(fixture(ASIAN_WAG), true);
        competitionRepository.flush();

        assertEquals(competitions, competitionRepository.count());
    }

    @Test
    void testImport_ScoreForUnknownBib_Fails(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "999");

        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains("MINI-MAG-SR-SCORES-C1-FX.csv line 2: bib 999"), e.getMessage());
    }

    /** Adds an Entry Status column, blank for every entry, and an entry with the given status and no results. */
    private static void addEntryStatus(Path dir, String status) throws IOException {
        Path participants = dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-PARTICIPANTS.csv");
        List<String> lines = Files.readAllLines(participants);
        List<String> withStatus = new ArrayList<>();
        withStatus.add(lines.get(0) + ",Entry Status");
        lines.stream().skip(1).map(line -> line + ",").forEach(withStatus::add);
        withStatus.add("54th Artistic Gymnastics World Championships,WAG,SR,2026-10-17,999,ALG,999,,"
                + "SPARE Ana,SPARE,Ana,2008,," + status);
        Files.write(participants, withStatus);
    }

    private DivisionEntrant entrant(String bib) {
        return entrantRepository.findAll().stream().filter(p -> bib.equals(p.getBibNumber())).findFirst()
                .orElseThrow();
    }

    @Test
    void testImport_StoresTheEventFormat_ReplacedOnImportingAgain() {
        importFixture(ASIAN_WAG);
        eventImporter.importManifest(fixture(ASIAN_WAG), true);

        List<EventDivision> formats = divisionRepository.findAll();
        assertEquals(1, formats.size());
        assertEquals(List.of(TitleFormat.C1, TitleFormat.C1, TitleFormat.FINAL), List.of(
                formats.get(0).getTeamFormat(), formats.get(0).getAllAroundFormat(),
                formats.get(0).getApparatusFormat()));
    }

    @Test
    void testImport_FormatMissing_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        replaceIn(manifest, ",\n        \"apparatusFormat\" : \"FINAL\"", "");

        assertImportFails(manifest, "event apparatusFormat 'null' is missing or not recognised");
    }

    @Test
    void testImport_FinalRankingOfAnotherCompetitionThanTheFormatSays_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        replaceIn(manifest, "\"teamFormat\" : \"FINAL\"", "\"teamFormat\" : \"C1\"");

        assertImportFails(manifest, "the TEAM FINAL ranking ranks [C4], but with the team format C1 it ranks C1");
    }

    @Test
    void testImport_TitleDecidedInCompetitionIRankedAsQualifying_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(ASIAN_WAG, dir);
        Path ranking = dir.resolve("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv");
        Files.move(ranking, ranking.resolveSibling("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-AA.csv"));
        replaceIn(ranking.resolveSibling("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-AA.csv"), ",FINAL,",
                ",QUALIFYING,");
        replaceIn(manifest, "RANKING-FINAL-AA", "RANKING-QUAL-AA");

        assertImportFails(manifest, "the AA QUALIFYING ranking qualifies for a C2, but the all-around format is C1");
    }

    @Test
    void testImport_HeldTitleWithoutAFinalRanking_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        replaceIn(manifest, "\"2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv\",", "");

        assertImportFails(manifest, "the all-around format is FINAL, but there is no AA FINAL ranking of a C2 "
                + "competition");
    }

    @Test
    void testImport_FinalHeldForATitleNotDecidedInOne_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        replaceIn(manifest, "\"aaFormat\" : \"FINAL\"", "\"aaFormat\" : \"NONE\"");
        replaceIn(manifest, "\"2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv\",", "");
        replaceIn(manifest, "\"2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-AA.csv\",", "");

        assertImportFails(manifest, "there is a C2 competition, but the all-around format is NONE");
    }

    @Test
    void testImport_BlankRankWithoutRankStatus_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(OCEANIA_MAG, dir);
        replaceIn(dir.resolve("2026-OCEANIA-CHAMPIONSHIPS-MAG-SR-RANKING-FINAL-AA.csv"), ",INCOMPLETE,", ",,");

        assertImportFails(manifest, "'Rank Status' is required where 'Rank' is blank");
    }

    @Test
    void testImport_RankStatusWithARank_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(ASIAN_WAG, dir);
        replaceIn(dir.resolve("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-AA.csv"), ",FINAL,1,,",
                ",FINAL,1,UNPLACED,");

        assertImportFails(manifest, "Rank Status UNPLACED is given with rank 1");
    }

    @Test
    void testImport_PurposeNotTheFiles_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(WORLDS_WAG, dir);
        replaceIn(dir.resolve("2026-WORLD-CHAMPIONSHIPS-WAG-SR-RANKING-QUAL-TEAM.csv"), ",QUALIFYING,", ",FINAL,");

        assertImportFails(manifest, "Purpose FINAL should be QUALIFYING in a RANKING-QUAL-TEAM.csv");
    }

    @Test
    void testImport_VaultWithoutASingleVaultList_HasOnlyItsTwoVaultRank(@TempDir Path dir) throws IOException {
        // As at the 2026 Junior Pan Americans: no single-vault list, so no vault placing of its own
        Path manifest = copyFixture(WORLDS_MAG, dir);
        Path vault = dir.resolve("2026-WORLD-CHAMPIONSHIPS-MAG-SR-SCORES-C1-VT.csv");
        Files.writeString(vault, Files.readString(vault).replaceAll("(?m)^([^,]*,[^,]*,[^,]*,[^,]*,C1,,VT,)\\d+,",
                "$1,"));

        eventImporter.importManifest(manifest, false);

        Score jarman = score("Jarman", "Jake", CompetitionType.C1, Apparatus.VT);
        assertNull(rank(jarman));
        assertEquals(1, qualificationRank(jarman));
        assertEquals(QualificationResult.Q, qualification(jarman));
    }

    @Test
    void testImport_ApparatusTitlesDecidedInCompetitionI_ItsPlacingsAreFinal(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");

        eventImporter.importManifest(manifest, false);

        List<Ranking> rankings = rankingRepository.findAll();
        assertEquals(1, rankings.size());
        assertEquals(RankingType.APPARATUS, rankings.get(0).getType());
        assertEquals(RankingPurpose.FINAL, rankings.get(0).getPurpose());
        assertEquals(1, rank(scoreRepository.findAll().get(0)));
    }

    @Test
    void testImport_QualificationMarkersWhereNoApparatusFinalFollows_Fails(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        Path scores = dir.resolve("MINI-MAG-SR-SCORES-C1-FX.csv");
        replaceIn(scores, ",Total\n", ",Total,Qualification\n");
        replaceIn(scores, ",14.000\n", ",14.000,Q\n");

        assertImportFails(manifest, "MINI-MAG-SR-SCORES-C1-FX.csv line 2: 'Qualification' or 'Qualification Rank' "
                + "is filled, but this competition qualifies no one to an apparatus final (apparatus format C1)");
    }

    @Test
    void testImport_OldRoundCode_Fails(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        replaceIn(dir.resolve("MINI-MAG-SR-SCORES-C1-FX.csv"), ",C1,,FX,", ",QUAL,,FX,");

        assertImportFails(manifest, "unrecognised Competition 'QUAL'");
    }

    @Test
    void testImport_OldRoundColumn_Fails(@TempDir Path dir) throws IOException {
        Path manifest = writeMinimalMeet(dir, "5.5", "101");
        replaceIn(dir.resolve("MINI-MAG-SR-SCORES-C1-FX.csv"), ",Competition,", ",Round,");

        assertImportFails(manifest, "'Competition' is required");
    }

    @Test
    void testImport_OldSummaryFileName_Fails(@TempDir Path dir) throws IOException {
        Path manifest = copyFixture(ASIAN_WAG, dir);
        Path ranking = dir.resolve("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-RANKING-FINAL-TEAM.csv");
        Files.move(ranking, ranking.resolveSibling("2026-ASIAN-CHAMPIONSHIPS-WAG-SR-SUMMARY-FINAL-TEAM.csv"));
        replaceIn(manifest, "RANKING-FINAL-TEAM", "SUMMARY-FINAL-TEAM");

        assertImportFails(manifest, "a ranking file's name has RANKING-QUAL- or RANKING-FINAL-");
    }

    private void assertImportFails(Path manifest, String message) {
        ImportException e = assertThrows(ImportException.class, () -> eventImporter.importManifest(manifest, false));
        assertTrue(e.getMessage().contains(message), e.getMessage());
    }

    private static void replaceIn(Path file, String from, String to) throws IOException {
        String text = Files.readString(file);
        assertTrue(text.contains(from), file.getFileName() + " has no " + from);
        Files.writeString(file, text.replace(from, to));
    }

    /** Adds a last column holding the same value on every row. */
    private static void addColumn(Path file, String column, String value) throws IOException {
        List<String> lines = Files.readAllLines(file);
        Files.writeString(file, lines.getFirst() + "," + column + "\n" + lines.stream().skip(1)
                .map(line -> line + "," + value + "\n").collect(Collectors.joining()));
    }

    /** Competition I's only ranking of an apparatus with this purpose. */
    private Ranking apparatusRanking(Apparatus apparatus, RankingPurpose purpose) {
        List<Ranking> rankings = rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getType() == RankingType.APPARATUS && ranking.getApparatus() == apparatus
                        && ranking.getPurpose() == purpose && ranking.getCompetitions().stream()
                                .allMatch(competition -> competition.getType() == CompetitionType.C1)).toList();
        assertEquals(1, rankings.size());
        return rankings.getFirst();
    }

    private ImportReport importFixture(String manifest) {
        return eventImporter.importManifest(fixture(manifest), false);
    }

    private Path fixture(String manifest) {
        try {
            return Path.of(getClass().getResource("/import/" + manifest).toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private Path copyFixture(String manifest, Path dir) throws IOException {
        Path source = fixture(manifest);
        try (var files = Files.list(source.getParent())) {
            for (Path file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        return dir.resolve(source.getFileName());
    }

    private long rowCount(String manifest, Function<ImportManifest, List<String>> files) {
        Path path = fixture(manifest);
        return files.apply(ImportManifest.read(path)).stream()
                .mapToLong(file -> CsvRow.read(path.getParent().resolve(file)).size()).sum();
    }

    private AllAroundResult allAround(String surname, RankingPurpose purpose) {
        return allAroundResultRepository.findAll().stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals(surname)
                        && result.getRanking().getPurpose() == purpose)
                .findFirst().orElseThrow(() -> new AssertionError("no " + purpose + " result for " + surname));
    }

    private ApparatusResult apparatusResult(String surname, Apparatus apparatus) {
        return apparatusResultRepository.findAll().stream()
                .filter(result -> result.getEntrant().getAthlete().getSurname().equals(surname)
                        && result.getRanking().getApparatus() == apparatus)
                .findFirst().orElseThrow(() -> new AssertionError("no " + apparatus + " result for " + surname));
    }

    private Score score(String surname, String givenName, CompetitionType type, Apparatus apparatus) {
        return scoreRepository.findAll().stream()
                .filter(s -> s.getEntrant().getAthlete().getSurname().equals(surname)
                        && s.getEntrant().getAthlete().getGivenName().equals(givenName)
                        && s.getCompetition().getType() == type && s.getApparatus() == apparatus)
                .findFirst().orElseThrow(() -> new AssertionError("no score for " + surname + " " + givenName));
    }

    /** The score's placings in its competition's apparatus rankings. */
    private ApparatusRanks ranks(Score score) {
        return new ApparatusRanks(score.getCompetition().getType(), apparatusResultRepository.findAll().stream()
                .filter(result -> ranks(result.getRanking(), score.getCompetition()))
                .toList());
    }

    private Integer rank(Score score) {
        return ranks(score).rank(score);
    }

    private Integer qualificationRank(Score score) {
        return ranks(score).qualificationRank(score);
    }

    private QualificationResult qualification(Score score) {
        return ranks(score).qualification(score);
    }

    /** How the score figured in its team's result: counting, dropped, or no part of a team (individual). */
    private TeamScoreRole teamRole(Score score) {
        List<TeamResultScore> links = teamResultScoreRepository.findByScoreIn(List.of(score));
        if (links.isEmpty()) {
            return TeamScoreRole.INDIVIDUAL;
        }
        return links.get(0).getRole() == TeamContributionRole.COUNTING ? TeamScoreRole.COUNTING
                : TeamScoreRole.DROPPED;
    }

    private Optional<TeamResult> teamResult(Competition competition, String noc) {
        return teamResultRepository.findByCompetitionAndNoc(competition, noc).stream().findFirst();
    }

    private List<AllAroundResult> allAroundResults(Competition competition) {
        return allAroundResultRepository.findAll().stream()
                .filter(result -> ranks(result.getRanking(), competition)).toList();
    }

    private Optional<ApparatusResult> apparatusResults(Competition competition, Apparatus apparatus) {
        return apparatusResultRepository.findAll().stream()
                .filter(result -> ranks(result.getRanking(), competition)
                        && result.getRanking().getApparatus() == apparatus)
                .findFirst();
    }

    private static boolean ranks(Ranking ranking, Competition competition) {
        return ranking.getCompetitions().stream().anyMatch(c -> c.getId().equals(competition.getId()));
    }

    private static Competition competition(List<Competition> competitions, CompetitionType type, Apparatus apparatus) {
        return competitions.stream()
                .filter(c -> c.getType() == type && c.getApparatus() == apparatus)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no " + type + " " + apparatus + " competition"));
    }

    private static void giveSlug(Path manifest, String slug) throws IOException {
        Files.writeString(manifest, Files.readString(manifest)
                .replace("\"title\": \"Mini Meet\"", "\"slug\": \"%s\", \"title\": \"Mini Meet\"".formatted(slug)));
    }

    private static void giveEventTitle(Path manifest, String eventTitle, String title) throws IOException {
        Files.writeString(manifest, Files.readString(manifest).replace("\"title\": \"Mini Meet\"",
                "\"eventTitle\": \"%s\", \"title\": \"%s\"".formatted(eventTitle, title)));
    }

    // The minimal meet's juniors, from the 2nd to the 3rd
    private static Path writeMinimalJuniors(Path dir) throws IOException {
        Path juniors = writeMinimalMeet(dir, "5.5", "101");
        for (Path file : List.of(juniors, juniors.resolveSibling("MINI-MAG-SR-PARTICIPANTS.csv"),
                juniors.resolveSibling("MINI-MAG-SR-SCORES-C1-FX.csv"))) {
            Files.writeString(file, Files.readString(file).replace("2026-03-01", "2026-03-02")
                    .replace("\"ageCategory\": \"SR\"", "\"ageCategory\": \"JR\"").replace(",SR,", ",JR,")
                    .replace("\"endDate\": \"2026-03-02\"", "\"endDate\": \"2026-03-03\"")
                    .replace("DE VRIES", "JANSEN").replace("BAKKER", "VISSER"));
        }
        return juniors;
    }

    // Two NED athletes, the NOC printed only on the first, and one floor score
    private static Path writeMinimalMeet(Path dir, String difficulty, String scoredBib) throws IOException {
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("MINI-MAG-SR-IMPORT.json"), """
                {
                    "event": { "title": "Mini Meet", "shortName": "Mini", "disciplines": "MAG", "ageCategory": "SR",
                               "level": "INTERNATIONAL_TOURNAMENTS", "startDate": "2026-03-01",
                               "endDate": "2026-03-01", "city": "Utrecht", "country": "NED",
                               "teamFormat": "NONE", "aaFormat": "NONE", "apparatusFormat": "C1" },
                    "participants": [ "MINI-MAG-SR-PARTICIPANTS.csv" ],
                    "scores": [ "MINI-MAG-SR-SCORES-C1-FX.csv" ]
                }
                """);
        Files.writeString(dir.resolve("MINI-MAG-SR-PARTICIPANTS.csv"), """
                Event Name,Discipline,Age Category,Event Start Date,Order,NOC Code,Bib Number,FIG License,Name,Surname,Given Name,Birth Year
                Mini Meet,MAG,SR,2026-03-01,1,NED,101,,DE VRIES Jan,DE VRIES,Jan,2001
                Mini Meet,MAG,SR,2026-03-01,2,,102,,BAKKER Piet,BAKKER,Piet,2003
                """);
        Files.writeString(dir.resolve("MINI-MAG-SR-SCORES-C1-FX.csv"), """
                Event Name,Discipline,Age Category,Competition Start Date,Competition,Part,Apparatus,Rank,Bib,Name,NOC Code,Status,D,E,B,Penalty,SJ Penalty,Total
                Mini Meet,MAG,SR,2026-03-01,C1,,FX,1,%s,DE VRIES Jan,NED,COMPLETED,%s,8.500,,,,14.000
                """.formatted(scoredBib, difficulty));
        return dir.resolve("MINI-MAG-SR-IMPORT.json");
    }
}
