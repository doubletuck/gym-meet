package doubletuck.meet.controller;

import doubletuck.meet.importer.EventImporter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventImporter eventImporter;

    @BeforeEach
    void setUp() {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WORLDS_WAG, ApiTestFixtures.WORLDS_MAG);
    }

    @Test
    void testFindEvents_ListsEventsWithTheirDivisions() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].slug").value("2026-world-championships"))
                .andExpect(jsonPath("$[0].level").value("WORLD_CHAMPIONSHIPS"))
                .andExpect(jsonPath("$[0].divisions[*].discipline", contains("MAG", "WAG")));
    }

    @Test
    void testFindEvents_ShortName() throws Exception {
        mockMvc.perform(get("/api/events"))
                .andExpect(jsonPath("$[0].shortName").value("Worlds 2026"));
    }

    @Test
    void testFindYears_YearsWithEventsNewestFirst() throws Exception {
        mockMvc.perform(get("/api/events/years"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$", contains(2026)));
    }

    @Test
    void testFindEvents_Filters() throws Exception {
        mockMvc.perform(get("/api/events").param("year", "2026")).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/api/events").param("year", "2025")).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/events").param("level", "WORLD_CUP")).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/events").param("discipline", "WAG")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void testFindEvent_CompetitionsGroupedByDivisionInTheOrderHeld() throws Exception {
        mockMvc.perform(get("/api/events/2026-world-championships"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("54th Artistic Gymnastics World Championships"))
                .andExpect(jsonPath("$.shortName").value("Worlds 2026"))
                .andExpect(jsonPath("$.apparatusSuppliers").value("Spieth"))
                .andExpect(jsonPath("$.divisions[1].discipline").value("WAG"))
                .andExpect(jsonPath("$.divisions[1].title").value("54th Artistic Gymnastics World Championships"))
                .andExpect(jsonPath("$.divisions[1].figEventNumber").value("17247"))
                .andExpect(jsonPath("$.divisions[1].competitions[*].slug",
                        contains("qualification", "team-final", "all-around-final", "uneven-bars-final",
                                "beam-final")))
                .andExpect(jsonPath("$.divisions[1].competitions[*].name",
                        contains("Qualification", "Team Final", "All-Around Final", "Uneven Bars Final",
                                "Balance Beam Final")))
                .andExpect(jsonPath("$.divisions[1].competitions[0].startDate").value("2026-10-18"));
    }

    @Test
    void testFindEvent_DivisionParticipation() throws Exception {
        // The fixture is cut down to 10 WAG gymnasts from ALG and CHN; its teams are CHN and ALG
        mockMvc.perform(get("/api/events/2026-world-championships"))
                .andExpect(jsonPath("$.divisions[1].participation.athletes").value(10))
                .andExpect(jsonPath("$.divisions[1].participation.nations").value(2))
                .andExpect(jsonPath("$.divisions[1].participation.teams").value(2))
                .andExpect(jsonPath("$.divisions[1].participation.routines").value(60))
                .andExpect(jsonPath("$.divisions[1].outcomes", hasSize(5)))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].participation.routines").value(32))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].participation.teams").value(2))
                .andExpect(jsonPath("$.divisions[1].outcomes[1].participation.teams").value(1));
    }

    @Test
    void testFindEvent_QualificationLeaders() throws Exception {
        mockMvc.perform(get("/api/events/2026-world-championships"))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[*].type", contains("TEAM", "AA")))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[*].purpose",
                        contains("QUALIFYING", "QUALIFYING")))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[0].placings[0].team").value("CHN"))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[0].placings[0].score").value(164.996))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[1].placings", hasSize(1)))
                .andExpect(jsonPath("$.divisions[1].outcomes[0].standings[1].placings[0].athlete.surname")
                        .value("Nemour"))
                // No MAG gymnast in the fixture led a qualifying ranking
                .andExpect(jsonPath("$.divisions[0].outcomes[0].standings", empty()));
    }

    @Test
    void testFindEvent_FinalPodiums() throws Exception {
        mockMvc.perform(get("/api/events/2026-world-championships"))
                .andExpect(jsonPath("$.divisions[1].outcomes[1].standings[0].type").value("TEAM"))
                .andExpect(jsonPath("$.divisions[1].outcomes[1].standings[0].purpose").value("FINAL"))
                .andExpect(jsonPath("$.divisions[1].outcomes[1].standings[0].placings[0].noc").value("CHN"))
                .andExpect(jsonPath("$.divisions[1].outcomes[1].standings[0].placings[0].athlete").value(nullValue()))
                // The all-around final's top three, of whom the fixture keeps only the bronze medallist
                .andExpect(jsonPath("$.divisions[1].outcomes[2].standings[0].placings[*].rank", contains(3)))
                // Beam: gold and silver tied on 14.566, 7th place left out
                .andExpect(jsonPath("$.divisions[1].outcomes[4].standings[0].apparatus").value("BB"))
                .andExpect(jsonPath("$.divisions[1].outcomes[4].standings[0].placings[*].rank", contains(1, 2)))
                .andExpect(jsonPath("$.divisions[1].outcomes[4].standings[0].placings[*].score",
                        contains(14.566, 14.566)));
    }

    @Test
    void testFindEvent_AwardsLimitedPerCountry_PodiumAndMedalTableFollowTheMedals() throws Exception {
        ApiTestFixtures.load(eventImporter, ApiTestFixtures.WEST_ASIA_MAG);
        String event = "/api/events/2026-west-asia-championships-mag-jr";

        // LBN 1st to 3rd, JOR 4th: the bronze is Jordan's
        mockMvc.perform(get(event))
                .andExpect(jsonPath("$.divisions[0].outcomes[0].standings[0].type").value("AA"))
                .andExpect(jsonPath("$.divisions[0].outcomes[0].standings[0].placings[*].rank", contains(1, 2, 4)))
                .andExpect(jsonPath("$.divisions[0].outcomes[0].standings[0].placings[*].medal",
                        contains("GOLD", "SILVER", "BRONZE")))
                .andExpect(jsonPath("$.divisions[0].outcomes[0].standings[0].placings[*].noc",
                        contains("LBN", "LBN", "JOR")));
        mockMvc.perform(get(event + "/highlights"))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'LBN')].gold").value(4))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'LBN')].silver").value(4))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'LBN')].bronze").value(3))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'JOR')].gold").value(3))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'JOR')].silver").value(3))
                .andExpect(jsonPath("$.divisions[0].medals[?(@.noc == 'JOR')].bronze").value(2));
    }

    @Test
    void testFindHighlights_MedalTable() throws Exception {
        mockMvc.perform(get("/api/events/2026-world-championships/highlights"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$.divisions[*].discipline", contains("MAG", "WAG")))
                // Team gold, AA bronze and beam silver for CHN; bars and beam gold for ALG
                .andExpect(jsonPath("$.divisions[1].medals[*].noc", contains("ALG", "CHN")))
                .andExpect(jsonPath("$.divisions[1].medals[0].gold").value(2))
                .andExpect(jsonPath("$.divisions[1].medals[1].gold").value(1))
                .andExpect(jsonPath("$.divisions[1].medals[1].silver").value(1))
                .andExpect(jsonPath("$.divisions[1].medals[1].bronze").value(1))
                .andExpect(jsonPath("$.divisions[0].medals[0].noc").value("GBR"))
                .andExpect(jsonPath("$.divisions[0].medals[0].silver").value(2));
    }

    @Test
    void testFindHighlights_BestRoutinesPerApparatus() throws Exception {
        mockMvc.perform(get("/api/events/2026-world-championships/highlights"))
                .andExpect(jsonPath("$.divisions[1].apparatus[*].apparatus", contains("VT", "UB", "BB", "FX")))
                .andExpect(jsonPath("$.divisions[1].apparatus[1].score.value").value(15.333))
                .andExpect(jsonPath("$.divisions[1].apparatus[1].difficulty.value").value(7.1))
                .andExpect(jsonPath("$.divisions[1].apparatus[1].difficulty.athletes[0].noc").value("ALG"))
                // Two gymnasts share the top floor score, listed by surname
                .andExpect(jsonPath("$.divisions[1].apparatus[3].score.value").value(13.266))
                .andExpect(jsonPath("$.divisions[1].apparatus[3].score.athletes[*].athlete.surname",
                        contains("Ke", "Nemour")));
    }

    @Test
    void testFindHighlights_SpreadOfQualificationRoutines() throws Exception {
        // Beam D scores in qualification: 4.4, 4.8, 4.9, 5.3, 6.2, 6.3, 6.5, 6.8
        mockMvc.perform(get("/api/events/2026-world-championships/highlights"))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.count").value(8))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.min").value(4.4))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.q1").value(4.875))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.median").value(5.75))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.q3").value(6.35))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.max").value(6.8))
                .andExpect(jsonPath("$.divisions[1].apparatus[2].difficultySpread.values", hasSize(8)));
    }

    @Test
    void testFindHighlights_Unknown_NotFound() throws Exception {
        mockMvc.perform(get("/api/events/no-such-event/highlights")).andExpect(status().isNotFound());
    }

    @Test
    void testFindEvent_Unknown_NotFound() throws Exception {
        mockMvc.perform(get("/api/events/no-such-event")).andExpect(status().isNotFound());
    }

    @Test
    void testCreate_WithoutLogin_Unauthorized() throws Exception {
        mockMvc.perform(post("/api/events").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
