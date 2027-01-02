package doubletuck.meet.controller;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.importer.EventImporter;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.RankingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CompetitionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventImporter eventImporter;

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private ScoreRepository scoreRepository;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private ApparatusResultRepository apparatusResultRepository;

    @Test
    void testFindResults_ApparatusFinalRankedAsPublished() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG);
        Long beamFinal = id(Discipline.WAG, CompetitionType.C3, Apparatus.BB, null);

        mockMvc.perform(get("/api/competitions/{id}/results", beamFinal))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$.event.slug").value("2026-world-championships"))
                .andExpect(jsonPath("$.competition.slug").value("beam-final"))
                .andExpect(jsonPath("$.apparatus", hasSize(1)))
                .andExpect(jsonPath("$.apparatus[0].scores[0].rank").value(1))
                .andExpect(jsonPath("$.apparatus[0].scores[0].athlete.surname").value("Nemour"))
                .andExpect(jsonPath("$.apparatus[0].scores[0].routine.difficulty").value(6.3))
                .andExpect(jsonPath("$.apparatus[0].scores[0].routine.execution").value(8.266))
                .andExpect(jsonPath("$.apparatus[0].scores[0].total").value(14.566))
                .andExpect(jsonPath("$.apparatus[0].scores[1].athlete.surname").value("Zhang"))
                .andExpect(jsonPath("$.apparatus[0].scores[1].total").value(14.566))
                .andExpect(jsonPath("$.allAround", empty()))
                .andExpect(jsonPath("$.teams", empty()));
    }

    @Test
    void testFindResults_TwoTeamsOfOneNoc_EachNamedWithItsOwnMembers() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.GYMNIX_WAG);
        Long qualification = id(Discipline.WAG, CompetitionType.C1, null, null);

        mockMvc.perform(get("/api/competitions/{id}/results", qualification))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teams", hasSize(5)))
                .andExpect(jsonPath("$.teams[*].noc", contains("CAN", "JPN", "CAN", "GER", "MEX")))
                .andExpect(jsonPath("$.teams[*].team", contains("CAN 1", "JPN", "CAN 2", "GER", "MEX")))
                .andExpect(jsonPath("$.teams[0].members[*].athlete.surname",
                        containsInAnyOrder("Redick", "Black", "Fontaine", "Guerrier-Calixte")))
                .andExpect(jsonPath("$.teams[2].members", hasSize(4)))
                .andExpect(jsonPath("$.teams[2].members[*].athlete.surname", hasItem("Tsaprailis")));
    }

    @Test
    void testFindResults_QualificationHasEveryApparatusAllAroundAndTeams() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG);
        Long qualification = id(Discipline.WAG, CompetitionType.C1, null, null);

        mockMvc.perform(get("/api/competitions/{id}/results", qualification))
                .andExpect(jsonPath("$.competition.name").value("Qualification"))
                .andExpect(jsonPath("$.competition.type").value("C1"))
                .andExpect(jsonPath("$.competition.purposes.team").value("QUALIFYING"))
                .andExpect(jsonPath("$.competition.purposes.allAround").value("QUALIFYING"))
                .andExpect(jsonPath("$.competition.purposes.apparatus").value("QUALIFYING"))
                .andExpect(jsonPath("$.apparatus[*].apparatus", contains("VT", "UB", "BB", "FX")))
                .andExpect(jsonPath("$.teams[0].noc").value("CHN"))
                .andExpect(jsonPath("$.teams[0].team").value("CHN"))
                .andExpect(jsonPath("$.teams[0].rankStatus").value("RANKED"))
                // FIG entry lists name no clubs
                .andExpect(jsonPath("$.allAround[0].club").value(nullValue()))
                .andExpect(jsonPath("$.teams[0].rank").value(1))
                .andExpect(jsonPath("$.teams[0].total").value(164.996))
                .andExpect(jsonPath("$.teams[0].qualification").value("Q"))
                .andExpect(jsonPath("$.teams[0].apparatusTotals[?(@.apparatus == 'BB')].total").value(43.966))
                // Each member's scores, in bib order: the three best on beam count, the fourth is dropped
                .andExpect(jsonPath("$.teams[0].members[*].athlete.surname",
                        contains("Du", "Ke", "Qiu", "Zhang", "Zhang")))
                .andExpect(jsonPath("$.teams[0].members[3].athlete.givenName").value("Yihan"))
                .andExpect(jsonPath("$.teams[0].members[3].noc").value("CHN"))
                .andExpect(jsonPath("$.teams[0].members[3].scores[?(@.apparatus == 'BB')].score").value(13.266))
                .andExpect(jsonPath("$.teams[0].members[3].scores[?(@.apparatus == 'BB')].role").value("DROPPED"))
                .andExpect(jsonPath("$.teams[0].members[4].scores[?(@.apparatus == 'BB')].score").value(15.1))
                .andExpect(jsonPath("$.teams[0].members[4].scores[?(@.apparatus == 'BB')].role").value("COUNTING"))
                .andExpect(jsonPath("$.allAround[?(@.athlete.surname == 'Nemour')].total").value(55.999))
                .andExpect(jsonPath("$.allAround[?(@.athlete.surname == 'Nemour')].apparatusScores.UB")
                        .value(14.933))
                .andExpect(jsonPath("$.apparatus[2].scores[?(@.athlete.givenName == 'Yihan')].teamRole")
                        .value("DROPPED"))
                .andExpect(jsonPath("$.apparatus[2].scores[?(@.athlete.surname == 'Ke')].qualification")
                        .value("NR"));
    }

    @Test
    void testFindResults_TwoVaultEntryAndDidNotStart() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_MAG);
        Long qualification = id(Discipline.MAG, CompetitionType.C1, null, null);

        // MAG apparatus order: FX, PH, SR, VT, PB, HB
        mockMvc.perform(get("/api/competitions/{id}/results", qualification))
                .andExpect(jsonPath("$.apparatus[3].apparatus").value("VT"))
                .andExpect(jsonPath("$.apparatus[3].scores[0].athlete.surname").value("Jarman"))
                .andExpect(jsonPath("$.apparatus[3].scores[0].routine.score").value(14.9))
                .andExpect(jsonPath("$.apparatus[3].scores[0].secondRoutine.score").value(14.366))
                .andExpect(jsonPath("$.apparatus[3].scores[0].total").value(14.633))
                .andExpect(jsonPath("$.apparatus[3].scores[0].qualificationRank").value(1))
                .andExpect(jsonPath("$.apparatus[1].apparatus").value("PH"))
                .andExpect(jsonPath("$.apparatus[1].scores[-1].athlete.surname").value("Tulloch"))
                .andExpect(jsonPath("$.apparatus[1].scores[-1].rank").value(nullValue()))
                .andExpect(jsonPath("$.apparatus[1].scores[-1].routine.status").value("DNS"));
    }

    @Test
    void testFindResults_SplitCompetition_NoCombinedCompetition() {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        // Only the parts: the combined standings are rankings of both
        assertThat(competitionRepository.findAll()).allMatch(competition -> competition.getPart() != null);
    }

    @Test
    void testFindEvent_SplitCompetition_CombinedStandingsListedAsARankingPageWithTheirChampions() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        mockMvc.perform(get("/api/events/2026-us-championships"))
                .andExpect(jsonPath("$.divisions[0].competitions[*].slug", contains(
                        "all-around-and-apparatus-final-part-1", "all-around-and-apparatus-final-part-2")))
                .andExpect(jsonPath("$.divisions[0].rankings[*].slug", contains("all-around-and-apparatus-final")))
                .andExpect(jsonPath("$.divisions[0].rankings[0].id").value(combinedAllAround()))
                .andExpect(jsonPath("$.divisions[0].rankingOutcomes[0].rankingId").value(combinedAllAround()))
                .andExpect(jsonPath("$.divisions[0].rankingOutcomes[0].participation.athletes").isNumber())
                // The fixture's all-around is cut down to athletes outside the top three; the apparatus medallists
                // are in it
                .andExpect(jsonPath("$.divisions[0].rankingOutcomes[0].standings[0].purpose").value("FINAL"))
                .andExpect(jsonPath("$.divisions[0].rankingOutcomes[0].standings[?(@.type == 'APPARATUS')]",
                        not(empty())));
    }

    @Test
    void testFindRankingResults_SplitCompetitionCombinedStandings() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        mockMvc.perform(get("/api/rankings/{id}/results", combinedAllAround()))
                .andExpect(status().isOk())
                // Competition I decided every title: it's named a final
                .andExpect(jsonPath("$.ranking.slug").value("all-around-and-apparatus-final"))
                .andExpect(jsonPath("$.ranking.name").value("All-Around and Apparatus Final"))
                .andExpect(jsonPath("$.ranking.type").value("AA"))
                .andExpect(jsonPath("$.ranking.purpose").value("FINAL"))
                .andExpect(jsonPath("$.apparatus", empty()))
                .andExpect(jsonPath("$.teams", empty()))
                .andExpect(jsonPath("$.allAround[0].athlete.surname").value("Moldauer"))
                .andExpect(jsonPath("$.allAround[0].total").value(163.896))
                .andExpect(jsonPath("$.apparatusStandings[?(@.apparatus == 'PH')].rows[?(@.athlete.surname == "
                        + "'Hoopes')].total").value(30.816));
    }

    @Test
    void testFindRankingResults_SplitCompetitionCombinedStandings_HaveEachPart() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        mockMvc.perform(get("/api/rankings/{id}/results", combinedAllAround()))
                .andExpect(jsonPath("$.ranking.startDate").value("2026-08-06"))
                .andExpect(jsonPath("$.ranking.endDate").value("2026-08-08"))
                // Each part's scores summed, as the combined floor standings publish it
                .andExpect(jsonPath("$.allAround[0].apparatusScores.FX").value(26.7))
                // Vault's standings are the two-vault title, so its sum is the only combined all-around vault
                .andExpect(jsonPath("$.allAround[0].apparatusScores.VT").value(26.35))
                .andExpect(jsonPath("$.allAround[0].club").value("U of Oklahoma"))
                .andExpect(jsonPath("$.allAround[0].parts[*].part", contains(1, 2)))
                .andExpect(jsonPath("$.allAround[0].parts[0].total").value(81.773))
                .andExpect(jsonPath("$.allAround[0].parts[0].apparatusScores.FX").value(13.7))
                .andExpect(jsonPath("$.allAround[0].parts[1].total").value(82.123))
                .andExpect(jsonPath("$.allAround[0].parts[1].apparatusScores.FX").value(13.0))
                .andExpect(jsonPath("$.apparatusStandings[?(@.apparatus == 'PH')].rows[?(@.athlete.surname == "
                        + "'Hoopes')].parts[*].score", contains(15.641, 15.175)));
    }

    @Test
    void testFindRankingResults_SplitCompetitionCombinedStandings_ApparatusSkippedInAPart_ShowsTheOtherPartAlone()
            throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);
        Long partTwo = id(Discipline.MAG, CompetitionType.C1, null, 2);
        // As if Moldauer hadn't vaulted on day 2
        scoreRepository.delete(scoreRepository.findByCompetitionId(partTwo).stream()
                .filter(score -> score.getApparatus() == Apparatus.VT
                        && score.getEntrant().getAthlete().getSurname().equals("Moldauer"))
                .findFirst().orElseThrow());

        mockMvc.perform(get("/api/rankings/{id}/results", combinedAllAround()))
                .andExpect(jsonPath("$.allAround[0].apparatusScores.VT").value(13.75))
                .andExpect(jsonPath("$.allAround[0].parts[0].apparatusScores.VT").value(13.75))
                .andExpect(jsonPath("$.allAround[0].parts[1].apparatusScores.VT").doesNotExist());
    }

    @Test
    void testFindRankingResults_SplitCompetitionsCombinedApparatusRanking_NotAPageOfItsOwn() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);
        Long combinedFloor = rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getCompetitions().size() > 1 && ranking.getApparatus() == Apparatus.FX)
                .findFirst().orElseThrow().getId();

        mockMvc.perform(get("/api/rankings/{id}/results", combinedFloor)).andExpect(status().isNotFound());
    }

    @Test
    void testFindResults_SplitCompetitionPart_HasNoParts() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);
        Long partOne = id(Discipline.MAG, CompetitionType.C1, null, 1);

        mockMvc.perform(get("/api/competitions/{id}/results", partOne))
                .andExpect(jsonPath("$.competition.endDate").value(nullValue()))
                // Named after the combined standings; its own rankings decide nothing
                .andExpect(jsonPath("$.competition.slug").value("all-around-and-apparatus-final-part-1"))
                .andExpect(jsonPath("$.competition.name").value("All-Around and Apparatus Final, Part 1"))
                .andExpect(jsonPath("$.competition.purposes.allAround").value("INFORMATIONAL"))
                .andExpect(jsonPath("$.allAround[?(@.athlete.surname == 'Moldauer')].apparatusScores.FX")
                        .value(13.7))
                .andExpect(jsonPath("$.allAround[0].parts", empty()))
                .andExpect(jsonPath("$.apparatus[0].scores[?(@.athlete.surname == 'Moldauer')].club")
                        .value("U of Oklahoma"));
    }

    @Test
    void testFindResults_FinalRankingsOfTheQualificationsRoutines_ShownWithTheQualification() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.ASIAN_WAG);
        Long qualification = id(Discipline.WAG, CompetitionType.C1, null, null);
        // The team and all-around finals had no routines of their own, so they're rankings, not competitions
        assertThat(competitionRepository.findAll()).noneMatch(competition -> competition.getType() == CompetitionType.C2
                || competition.getType() == CompetitionType.C4);

        mockMvc.perform(get("/api/competitions/{id}/results", qualification))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.competition.slug").value("qualification"))
                .andExpect(jsonPath("$.competition.name")
                        .value("Team and All-Around Final · Apparatus Qualification"))
                .andExpect(jsonPath("$.competition.purposes.team").value("FINAL"))
                .andExpect(jsonPath("$.competition.purposes.allAround").value("FINAL"))
                .andExpect(jsonPath("$.apparatus", not(empty())))
                .andExpect(jsonPath("$.allAround", hasSize(7)))
                .andExpect(jsonPath("$.allAround[?(@.athlete.surname == 'Yeap')].rank").value(9))
                // Two MAS gymnasts ranked ahead of her: unranked under the two-per-country limit
                .andExpect(jsonPath("$.allAround[?(@.athlete.surname == 'Seow')].rankStatus").value("NOC_LIMIT"))
                .andExpect(jsonPath("$.allAround[0].athlete.surname").value("Ke"))
                .andExpect(jsonPath("$.allAround[0].apparatusScores.BB").value(14.933))
                .andExpect(jsonPath("$.allAround[0].qualification").value(nullValue()))
                .andExpect(jsonPath("$.teams[0].noc").value("CHN"))
                .andExpect(jsonPath("$.teams[0].total").value(168.498))
                .andExpect(jsonPath("$.teams[0].apparatusTotals[?(@.apparatus == 'BB')].total").value(44.899));
    }

    @Test
    void testFindResults_AwardsLimitedPerCountry_ThirdCompatriotHasTheRankAndNoMedal() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WEST_ASIA_MAG);
        Long competition = id(Discipline.MAG, CompetitionType.C1, null, null);

        mockMvc.perform(get("/api/competitions/{id}/results", competition))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'FX')].scores[?(@.athlete.surname == 'Al-Sqour')].rank")
                        .value(3))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'FX')].scores[?(@.athlete.surname == 'Al-Sqour')].medal")
                        .value(contains(nullValue())))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'FX')].scores[?(@.athlete.surname == 'Al-Hariri')].rank")
                        .value(4))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'FX')].scores[?(@.athlete.surname == 'Al-Hariri')].medal")
                        .value("BRONZE"))
                .andExpect(jsonPath("$.allAround[*].rank", contains(1, 2, 3, 4, 5, 6, 7)))
                .andExpect(jsonPath("$.allAround[*].medal",
                        contains("GOLD", "SILVER", null, "BRONZE", null, null, null)));
    }

    @Test
    void testFindResults_RankBases_AreEachRankingsOwn() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_MAG);
        setRankBasis(RankingType.AA, null, RankingPurpose.QUALIFYING, RankBasis.ADJUSTED);
        setRankBasis(RankingType.APPARATUS, Apparatus.FX, RankingPurpose.QUALIFYING, RankBasis.CALCULATED);
        setRankBasis(RankingType.APPARATUS, Apparatus.VT, RankingPurpose.QUALIFYING, RankBasis.ADJUSTED);

        mockMvc.perform(get("/api/competitions/{id}/results", id(Discipline.MAG, CompetitionType.C1, null, null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamRankBasis").value("PRINTED"))
                .andExpect(jsonPath("$.allAroundRankBasis").value("ADJUSTED"))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'FX')].rankBasis").value("CALCULATED"))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'PH')].rankBasis").value("PRINTED"))
                // Vault's first-vault list, then the two-vault list that decides its final
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'VT')].rankBasis").value("PRINTED"))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'VT')].qualificationRankBasis").value("ADJUSTED"));
    }

    @Test
    void testFindResults_VaultWithNoFirstVaultRanking_HasOnlyTheQualificationsBasis() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_MAG);
        Ranking firstVault = ranking(RankingType.APPARATUS, Apparatus.VT, RankingPurpose.INFORMATIONAL);
        apparatusResultRepository.deleteAll(apparatusResultRepository.findResultsByRankingIn(List.of(firstVault)));

        mockMvc.perform(get("/api/competitions/{id}/results", id(Discipline.MAG, CompetitionType.C1, null, null)))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'VT')].rankBasis", contains(nullValue())))
                .andExpect(jsonPath("$.apparatus[?(@.apparatus == 'VT')].qualificationRankBasis").value("PRINTED"));
    }

    @Test
    void testFindRankingResults_SplitCompetitionCombinedStandings_RankBases() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);
        Long combined = combinedAllAround();
        rankingRepository.findById(combined).orElseThrow().setRankBasis(RankBasis.ADJUSTED);
        rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getApparatus() == Apparatus.PH && ranking.getCompetitions().size() > 1)
                .forEach(ranking -> ranking.setRankBasis(RankBasis.CALCULATED));
        rankingRepository.flush();

        mockMvc.perform(get("/api/rankings/{id}/results", combined))
                .andExpect(jsonPath("$.teamRankBasis").value(nullValue()))
                .andExpect(jsonPath("$.allAroundRankBasis").value("ADJUSTED"))
                .andExpect(jsonPath("$.apparatusStandings[?(@.apparatus == 'PH')].rankBasis").value("CALCULATED"))
                .andExpect(jsonPath("$.apparatusStandings[?(@.apparatus == 'FX')].rankBasis").value("PRINTED"));
    }

    @Test
    void testFindResults_Unknown_NotFound() throws Exception {
        mockMvc.perform(get("/api/competitions/{id}/results", -1)).andExpect(status().isNotFound());
    }

    // The page of a split competition's combined standings: its combined all-around ranking
    private Long combinedAllAround() {
        return rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getCompetitions().size() > 1 && ranking.getType() == RankingType.AA)
                .findFirst().orElseThrow().getId();
    }

    private Long id(Discipline discipline, CompetitionType type, Apparatus apparatus, Integer part) {
        return ApiTestFixtures.competitionId(competitionRepository, discipline, type, apparatus, part);
    }

    private Ranking ranking(RankingType type, Apparatus apparatus, RankingPurpose purpose) {
        return rankingRepository.findAll().stream()
                .filter(ranking -> ranking.getType() == type && ranking.getApparatus() == apparatus
                        && ranking.getPurpose() == purpose
                        && ranking.getCompetitions().stream().allMatch(c -> c.getType() == CompetitionType.C1))
                .findFirst().orElseThrow(() -> new AssertionError("no " + purpose + " " + type + " ranking"));
    }

    private void setRankBasis(RankingType type, Apparatus apparatus, RankingPurpose purpose, RankBasis basis) {
        ranking(type, apparatus, purpose).setRankBasis(basis);
        rankingRepository.flush();
    }
}
