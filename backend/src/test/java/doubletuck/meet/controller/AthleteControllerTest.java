package doubletuck.meet.controller;

import doubletuck.meet.domain.Athlete;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.importer.EventImporter;
import doubletuck.meet.repository.AthleteRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AthleteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventImporter eventImporter;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private DivisionEntrantRepository entrantRepository;

    @Test
    void testSearch_MatchesEveryWordInAnyOrderIgnoringCase() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG);

        for (String query : new String[] { "nemour", "Kaylia NEMOUR", "nem kay" }) {
            mockMvc.perform(get("/api/athletes").param("q", query))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "max-age=300, public"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].surname").value("Nemour"))
                    .andExpect(jsonPath("$[0].givenName").value("Kaylia"))
                    .andExpect(jsonPath("$[0].discipline").value("WAG"))
                    .andExpect(jsonPath("$[0].noc").value("ALG"));
        }
    }

    @Test
    void testSearch_NoMatchOrBlank_Empty() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG);

        mockMvc.perform(get("/api/athletes").param("q", "nemour zzz")).andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("q", " ")).andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("q", "%")).andExpect(jsonPath("$", empty()));
        // A discipline alone is too broad: a name or a country is needed
        mockMvc.perform(get("/api/athletes")).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("discipline", "WAG")).andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("discipline", "XYZ")).andExpect(status().isBadRequest());
    }

    @Test
    void testSearch_CountryWithoutName_EveryAthleteWhoEnteredForIt() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG, ApiTestFixtures.WORLDS_MAG);

        mockMvc.perform(get("/api/athletes").param("noc", "alg"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[*].noc", everyItem(is("ALG"))))
                .andExpect(jsonPath("$[?(@.surname == 'Nemour')].birthYear", contains(2006)))
                .andExpect(jsonPath("$[?(@.surname == 'Nemour')].otherNocs[*]", empty()))
                .andExpect(jsonPath("$[?(@.surname == 'Nemour')].latestEvent.shortName", hasItem(notNullValue())))
                .andExpect(jsonPath("$[?(@.surname == 'Nemour')].latestEvent.slug",
                        contains("2026-world-championships")));
        mockMvc.perform(get("/api/athletes").param("noc", "ALG").param("discipline", "WAG"))
                .andExpect(jsonPath("$", hasSize(5)));
        mockMvc.perform(get("/api/athletes").param("noc", "ALG").param("discipline", "MAG"))
                .andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("noc", "GBR"))
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[*].discipline", everyItem(is("MAG"))));
        mockMvc.perform(get("/api/athletes").param("noc", "ALG").param("q", "nemour"))
                .andExpect(jsonPath("$[*].surname", contains("Nemour")));
        mockMvc.perform(get("/api/athletes").param("noc", "GBR").param("q", "nemour"))
                .andExpect(jsonPath("$", empty()));
        mockMvc.perform(get("/api/athletes").param("q", "nemour").param("discipline", "MAG"))
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void testSearch_AthleteWhoChangedCountry_FoundUnderEach() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.ASIAN_WAG, ApiTestFixtures.WORLDS_WAG);
        enteredAsianChampionshipsFor("Qiu", "AIN1");

        // Found under either country, and the neutral codes are one country; shown with the latest
        for (String noc : new String[] { "CHN", "AIN" }) {
            mockMvc.perform(get("/api/athletes").param("noc", noc).param("q", "qiu"))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].noc").value("CHN"))
                    .andExpect(jsonPath("$[0].otherNocs", contains("AIN1")));
        }
        mockMvc.perform(get("/api/athletes").param("noc", "AIN"))
                .andExpect(jsonPath("$[*].surname", contains("Qiu")));
    }

    @Test
    void testCountries_AthletesPerDisciplineWhoEnteredForEach() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG, ApiTestFixtures.WORLDS_MAG,
                ApiTestFixtures.ASIAN_WAG);
        enteredAsianChampionshipsFor("Qiu", "AIN1");

        mockMvc.perform(get("/api/athletes/countries"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$[0].noc").value("AIN"))
                .andExpect(jsonPath("$[0].mag").value(0))
                .andExpect(jsonPath("$[0].wag").value(1))
                .andExpect(jsonPath("$[?(@.noc == 'ALG')].wag", contains(5)))
                .andExpect(jsonPath("$[?(@.noc == 'ALG')].mag", contains(0)))
                .andExpect(jsonPath("$[?(@.noc == 'GBR')].mag", contains(6)))
                // Qiu entered for both: counted under each
                .andExpect(jsonPath("$[?(@.noc == 'CHN')].wag", contains(greaterThan(5))));
    }

    @Test
    void testFindAthlete_PersonalBestsAndEachCompetitionOfTheMeet() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG);

        mockMvc.perform(get("/api/athletes/{id}", athleteId("Nemour")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.surname").value("Nemour"))
                .andExpect(jsonPath("$.birthYear").value(2006))
                .andExpect(jsonPath("$.birthDate").value("2006-12-30"))
                // Bars: 15.333 in the final beats 14.933 in qualification
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'UB')].score").value(15.333))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'UB')].routine.difficulty").value(7.0))
                .andExpect(jsonPath("$.personalBests[1].vault").value(nullValue()))
                // Floor: 13.266 in the all-around final beats 12.900 in qualification, which had a penalty
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'FX')].score").value(13.266))
                .andExpect(jsonPath("$.personalBests[3].routine.penalty").value(nullValue()))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'UB')].competition.slug")
                        .value("uneven-bars-final"))
                .andExpect(jsonPath("$.allAroundBest.total").value(55.999))
                .andExpect(jsonPath("$.allAroundBest.competition.slug").value("qualification"))
                .andExpect(jsonPath("$.entries", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].event.slug").value("2026-world-championships"))
                .andExpect(jsonPath("$.entries[0].noc").value("ALG"))
                .andExpect(jsonPath("$.entries[0].club").value(nullValue()))
                .andExpect(jsonPath("$.entries[0].competitions[*].competition.slug",
                        contains("qualification", "all-around-final", "uneven-bars-final", "beam-final")))
                .andExpect(jsonPath("$.entries[0].competitions[1].allAround.total").value(54.998))
                .andExpect(jsonPath("$.entries[0].competitions[1].allAround.rank").value(4))
                .andExpect(jsonPath("$.entries[0].competitions[1].scores[*].apparatus", contains("VT", "UB", "BB", "FX")))
                .andExpect(jsonPath("$.entries[0].competitions[2].scores[0].routine.score").value(15.333));
    }

    @Test
    void testFindAthlete_VaultBest_SaysWhichVault() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_MAG);

        // 14.900 on his first vault in qualification, the all-around final and the vault final: the earliest counts
        mockMvc.perform(get("/api/athletes/{id}", athleteId("Jarman")))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'VT')].score").value(14.9))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'VT')].vault").value(1))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'VT')].routine.execution").value(9.3))
                .andExpect(jsonPath("$.personalBests[?(@.apparatus == 'VT')].competition.slug").value("qualification"));
    }

    @Test
    void testFindAthlete_ApparatusUnrankedOverTheLimitPerCountry_HasRankStatus() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WEST_ASIA_MAG);

        mockMvc.perform(get("/api/athletes/{id}", athleteId("Al-Sqour")))
                .andExpect(jsonPath("$.entries[0].competitions[0].scores[?(@.apparatus == 'FX')].rank")
                        .value(contains(nullValue())))
                .andExpect(jsonPath("$.entries[0].competitions[0].scores[?(@.apparatus == 'FX')].rankStatus")
                        .value("NOC_LIMIT"));
        mockMvc.perform(get("/api/athletes/{id}", athleteId("Al-Hariri")))
                .andExpect(jsonPath("$.entries[0].competitions[0].scores[?(@.apparatus == 'FX')].rank").value(3))
                .andExpect(jsonPath("$.entries[0].competitions[0].scores[?(@.apparatus == 'FX')].rankStatus")
                        .value("RANKED"));
    }

    @Test
    void testFindAthlete_TeamResultInEachCompetitionThatRanksTeams() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_MAG);

        mockMvc.perform(get("/api/athletes/{id}", athleteId("Jarman")))
                .andExpect(jsonPath("$.entries[0].competitions[0].competition.slug").value("qualification"))
                .andExpect(jsonPath("$.entries[0].competitions[1].competition.slug").value("team-final"))
                .andExpect(jsonPath("$.entries[0].competitions[2].competition.slug").value("all-around-final"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.noc").value("GBR"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.rank").value(2))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.total").value(251.46))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.qualification").value("Q"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.purpose").value("QUALIFYING"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.rankStatus").value("RANKED"))
                .andExpect(jsonPath("$.entries[0].competitions[1].team.purpose").value("FINAL"))
                .andExpect(jsonPath("$.entries[0].competitions[1].team.rank").value(4))
                .andExpect(jsonPath("$.entries[0].competitions[1].team.total").value(247.395))
                .andExpect(jsonPath("$.entries[0].competitions[1].team.qualification").value(nullValue()))
                .andExpect(jsonPath("$.entries[0].competitions[2].team").value(nullValue()));
    }

    @Test
    void testFindAthlete_FinalsRankingTheQualificationsRoutines_ShownWithTheQualification() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.ASIAN_WAG);

        // The team and all-around finals ranked the qualification's routines: one entry, with the final placings
        mockMvc.perform(get("/api/athletes/{id}", athleteId("Yeap")))
                .andExpect(jsonPath("$.entries[0].competitions[*].competition.slug", contains("qualification")))
                .andExpect(jsonPath("$.entries[0].competitions[0].scores", hasSize(4)))
                .andExpect(jsonPath("$.entries[0].competitions[0].competition.name")
                        .value("Team and All-Around Final · Apparatus Qualification"))
                .andExpect(jsonPath("$.entries[0].competitions[0].allAround.rank").value(9))
                // Competition I decided the all-around: its placings are medal placings
                .andExpect(jsonPath("$.entries[0].competitions[0].allAround.purpose").value("FINAL"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.noc").value("MAS"))
                .andExpect(jsonPath("$.entries[0].competitions[0].team.rank").value(5))
                .andExpect(jsonPath("$.allAroundBest.competition.slug").value("qualification"));
    }

    @Test
    void testFindAthlete_SplitCompetition_BestAllAroundIsOneDayNotTheCombinedTotal() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        mockMvc.perform(get("/api/athletes/{id}", athleteId("Moldauer")))
                .andExpect(jsonPath("$.entries[0].club").value("U of Oklahoma"))
                .andExpect(jsonPath("$.entries[0].competitions[*].competition.slug",
                        contains("all-around-and-apparatus-final-part-1", "all-around-and-apparatus-final-part-2")))
                // Each day's own all-around, not the combined total
                .andExpect(jsonPath("$.entries[0].competitions[0].allAround.total").value(81.773))
                .andExpect(jsonPath("$.entries[0].competitions[0].allAround.purpose").value("INFORMATIONAL"))
                // The combined standings: a ranking page of their own
                .andExpect(jsonPath("$.entries[0].rankings", hasSize(1)))
                .andExpect(jsonPath("$.entries[0].rankings[0].ranking.slug").value("all-around-and-apparatus-final"))
                .andExpect(jsonPath("$.entries[0].rankings[0].allAround.total").value(163.896))
                .andExpect(jsonPath("$.entries[0].rankings[0].allAround.purpose").value("FINAL"))
                .andExpect(jsonPath("$.entries[0].rankings[0].apparatusStandings[?(@.apparatus == 'FX')].total")
                        .value(26.7))
                .andExpect(jsonPath("$.allAroundBest.total").value(82.123))
                .andExpect(jsonPath("$.allAroundBest.competition.slug")
                        .value("all-around-and-apparatus-final-part-2"));
    }

    @Test
    void testFindAthlete_PartialAllAround_NotABest() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.US_MAG);

        // A pommel horse specialist: US results print his one-apparatus "all-around" total
        mockMvc.perform(get("/api/athletes/{id}", athleteId("Hoopes")))
                .andExpect(jsonPath("$.allAroundBest").value(nullValue()))
                .andExpect(jsonPath("$.personalBests[*].apparatus", contains("PH")))
                .andExpect(jsonPath("$.personalBests[0].score").value(15.641));
    }

    @Test
    void testFindAthlete_Unknown_NotFound() throws Exception {
        mockMvc.perform(get("/api/athletes/{id}", -1)).andExpect(status().isNotFound());
    }

    // As though the athlete had entered the Asian Championships for another country
    private void enteredAsianChampionshipsFor(String surname, String noc) {
        DivisionEntrant asian = entrantRepository.findAll().stream()
                .filter(p -> p.getAthlete().getSurname().equals(surname))
                .filter(p -> p.getEvent().getSlug().contains("asian"))
                .findFirst()
                .orElseThrow();
        asian.setNoc(noc);
        entrantRepository.saveAndFlush(asian);
    }

    private Long athleteId(String surname) {
        return athleteRepository.findAll().stream()
                .filter(athlete -> athlete.getSurname().equals(surname))
                .map(Athlete::getId)
                .findFirst()
                .orElseThrow();
    }
}
