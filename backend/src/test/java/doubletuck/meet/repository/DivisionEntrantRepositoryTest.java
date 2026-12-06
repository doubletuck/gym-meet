package doubletuck.meet.repository;

import doubletuck.meet.domain.Athlete;
import doubletuck.meet.domain.Club;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.EntryStatus;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.Team;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@Import(RankingTestData.class)
class DivisionEntrantRepositoryTest {

    @Autowired
    private DivisionEntrantRepository entrantRepository;

    @Autowired
    private AthleteRepository athleteRepository;

    @Autowired
    private ClubRepository clubRepository;

    @Autowired
    private RankingTestData data;

    private Event testEvent;
    private EventDivision wag;
    private Athlete testAthlete;
    private DivisionEntrant testEntrant;

    @BeforeEach
    void setUp() {
        testEvent = data.event("2026-european-championships");
        wag = data.division(testEvent, Discipline.WAG);
        testAthlete = savedAthlete("Biles", "Simone");
        testEntrant = entrantRepository.save(entrant(wag, testAthlete, "USA"));
    }

    @Test
    void testSave_PersistsAllFields() {
        DivisionEntrant found = entrantRepository.findById(testEntrant.getId()).orElseThrow();

        assertEquals(wag.getId(), found.getDivision().getId());
        assertEquals(testEvent.getId(), found.getEvent().getId());
        assertEquals(testAthlete.getId(), found.getAthlete().getId());
        assertEquals("101", found.getBibNumber());
        assertEquals("USA", found.getNoc());
        assertEquals(EntryStatus.COMPETITOR, found.getEntryStatus());
        assertNull(found.getClub());
        assertNull(found.getTeam());
    }

    @Test
    void testSave_PersistsClubAndTeam() {
        Club club = clubRepository.save(new Club("WOGA", "USA"));
        Team team = data.team(testEvent, Discipline.WAG, "USA");
        testEntrant.setClub(club);
        testEntrant.setTeam(team);
        entrantRepository.saveAndFlush(testEntrant);

        DivisionEntrant found = entrantRepository.findById(testEntrant.getId()).orElseThrow();

        assertEquals("WOGA", found.getClub().getName());
        assertEquals(team.getId(), found.getTeam().getId());
    }

    @Test
    void testFindByDivisionAndAthlete_Found() {
        assertEquals(testEntrant.getId(),
                entrantRepository.findByDivisionAndAthlete(wag, testAthlete).orElseThrow().getId());
    }

    @Test
    void testFindByDivisionAndAthlete_WrongAthlete_NotFound() {
        assertTrue(entrantRepository.findByDivisionAndAthlete(wag, savedAthlete("Lee", "Sunisa")).isEmpty());
    }

    @Test
    void testFindByDivisionAndAthlete_OtherDivision_NotFound() {
        EventDivision mixed = data.division(testEvent, Discipline.MIX);

        assertTrue(entrantRepository.findByDivisionAndAthlete(mixed, testAthlete).isEmpty());
    }

    @Test
    void testFindByDivision_OnlyThatDivisionsEntrants() {
        entrantRepository.save(entrant(wag, savedAthlete("Lee", "Sunisa"), "USA"));
        EventDivision mixed = data.division(testEvent, Discipline.MIX);
        entrantRepository.save(entrant(mixed, testAthlete, "USA"));

        assertEquals(2, entrantRepository.findByDivision(wag).size());
        assertEquals(1, entrantRepository.findByDivision(mixed).size());
        assertEquals(3, entrantRepository.findByDivisionIn(List.of(wag, mixed)).size());
    }

    @Test
    void testFindByAthlete_OneEntrantPerDivision() {
        entrantRepository.save(entrant(data.division(testEvent, Discipline.MIX), testAthlete, "USA"));
        entrantRepository.save(entrant(data.division(data.event("2026-world-championships"), Discipline.WAG),
                testAthlete, "USA"));

        assertEquals(3, entrantRepository.findByAthlete(testAthlete).size());
        assertEquals(3, entrantRepository.findWithEventByAthleteIn(List.of(testAthlete)).size());
    }

    @Test
    void testFindNocAthletes_OncePerNocAndAthlete() {
        entrantRepository.save(entrant(data.division(testEvent, Discipline.MIX), testAthlete, "USA"));
        entrantRepository.save(entrant(data.division(data.event("2026-world-championships"), Discipline.WAG),
                testAthlete, "AIN1"));

        List<NocAthlete> found = entrantRepository.findNocAthletes();

        assertEquals(2, found.size());
        assertTrue(found.contains(new NocAthlete("USA", Discipline.WAG, testAthlete.getId())));
        assertTrue(found.contains(new NocAthlete("AIN1", Discipline.WAG, testAthlete.getId())));
    }

    @Test
    void testSave_NeutralAthleteNoc() {
        DivisionEntrant neutral = entrantRepository.saveAndFlush(entrant(wag, savedAthlete("Kartsev", "Aleksandr"),
                "AIN2"));

        assertEquals("AIN2", entrantRepository.findById(neutral.getId()).orElseThrow().getNoc());
    }

    @Test
    void testCreate_FailsBecauseNocTooLong() {
        DivisionEntrant tooLong = entrant(wag, savedAthlete("Kartsev", "Aleksandr"), "NEUTR");

        assertThrows(ConstraintViolationException.class, () -> entrantRepository.saveAndFlush(tooLong));
    }

    @Test
    void testCreate_FailsBecauseDuplicateDivisionAndAthlete() {
        assertThrows(DataIntegrityViolationException.class,
                () -> entrantRepository.saveAndFlush(entrant(wag, testAthlete, "USA")));
    }

    private static DivisionEntrant entrant(EventDivision division, Athlete athlete, String noc) {
        DivisionEntrant entrant = new DivisionEntrant();
        entrant.setDivision(division);
        entrant.setAthlete(athlete);
        entrant.setBibNumber("101");
        entrant.setNoc(noc);
        return entrant;
    }

    private Athlete savedAthlete(String surname, String givenName) {
        Athlete athlete = new Athlete();
        athlete.setDiscipline(Discipline.WAG);
        athlete.setSurname(surname);
        athlete.setGivenName(givenName);
        athlete.setBirthYear((short) 2000);
        return athleteRepository.save(athlete);
    }
}
