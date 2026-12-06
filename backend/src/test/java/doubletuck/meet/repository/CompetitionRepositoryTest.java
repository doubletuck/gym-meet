package doubletuck.meet.repository;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@Import(RankingTestData.class)
class CompetitionRepositoryTest {

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private RankingTestData data;

    private Event testEvent;
    private EventDivision wag;
    private Competition testCompetition;

    @BeforeEach
    void setUp() {
        testEvent = data.event("2026-european-championships");
        wag = data.division(testEvent, Discipline.WAG);
        testCompetition = competitionRepository.save(competition(wag, CompetitionType.C1, null, null, null, null));
    }

    @Test
    void testSave_PersistsAllFields() {
        Competition final1 = competition(wag, CompetitionType.C4, null, 1, null, 2);
        final1.setName("Bronze Final");
        final1.setEndDate(LocalDate.of(2026, 4, 22));
        final1 = competitionRepository.saveAndFlush(final1);

        Competition found = competitionRepository.findById(final1.getId()).orElseThrow();

        assertEquals(wag.getId(), found.getDivision().getId());
        assertEquals(testEvent.getId(), found.getEvent().getId());
        assertEquals(Discipline.WAG, found.getDiscipline());
        assertEquals(AgeCategory.SR, found.getAgeCategory());
        assertEquals(CompetitionType.C4, found.getType());
        assertEquals(1, found.getRound());
        assertNull(found.getPart());
        assertEquals(2, found.getMatch());
        assertEquals("Bronze Final", found.getName());
        assertEquals(LocalDate.of(2026, 4, 21), found.getStartDate());
        assertEquals(LocalDate.of(2026, 4, 22), found.getEndDate());
    }

    @Test
    void testFindByKey_Found() {
        Optional<Competition> found = competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C1, null, null, null, null);

        assertTrue(found.isPresent());
        assertEquals(testCompetition.getId(), found.get().getId());
    }

    @Test
    void testFindByKey_WrongType_NotFound() {
        assertTrue(competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C2, null, null, null, null).isEmpty());
    }

    @Test
    void testFindByKey_OtherDivision_NotFound() {
        EventDivision mag = data.division(testEvent, Discipline.MAG);

        assertTrue(competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                mag, CompetitionType.C1, null, null, null, null).isEmpty());
    }

    @Test
    void testFindByKey_WrongPartOrMatch_NotFound() {
        assertTrue(competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C1, null, null, 1, null).isEmpty());
        assertTrue(competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C1, null, null, null, 1).isEmpty());
    }

    @Test
    void testFindByKey_DistinguishesParts() {
        Competition day1 = competitionRepository.save(competition(wag, CompetitionType.C2, null, null, 1, null));
        Competition day2 = competitionRepository.save(competition(wag, CompetitionType.C2, null, null, 2, null));

        assertEquals(day1.getId(), competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C2, null, null, 1, null).orElseThrow().getId());
        assertEquals(day2.getId(), competitionRepository.findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(
                wag, CompetitionType.C2, null, null, 2, null).orElseThrow().getId());
    }

    @Test
    void testFindByEvent_ReturnsEveryDivisionsCompetitions() {
        competitionRepository.save(competition(wag, CompetitionType.C4, null, null, null, null));
        competitionRepository.save(competition(data.division(testEvent, Discipline.MAG), CompetitionType.C1, null,
                null, null, null));

        assertEquals(3, competitionRepository.findByEvent(testEvent).size());
        assertEquals(3, competitionRepository.findByEventId(testEvent.getId()).size());
        assertEquals(2, competitionRepository.findByDivision(wag).size());
    }

    @Test
    void testFindByEvent_DoesNotReturnOtherEventsCompetitions() {
        Event otherEvent = data.event("2026-mediterranean-games");
        competitionRepository.save(competition(data.division(otherEvent, Discipline.WAG), CompetitionType.C1, null,
                null, null, null));

        List<Competition> found = competitionRepository.findByEvent(testEvent);

        assertEquals(1, found.size());
        assertEquals(testCompetition.getId(), found.getFirst().getId());
    }

    @Test
    void testFindDivisionsWithCompetitions_OnlyDivisionsThatHaveSome() {
        data.division(testEvent, Discipline.MAG);

        List<EventDivision> found = competitionRepository.findDivisionsWithCompetitions();

        assertEquals(List.of(wag.getId()), found.stream().map(EventDivision::getId).toList());
    }

    /**
     * uk_competition is UNIQUE NULLS NOT DISTINCT, so a null apparatus, round, part or match counts as
     * equal to another null and these duplicates are rejected by the database itself.
     */
    @Test
    void testCreate_DuplicateQualification_CaughtByDatabaseConstraint() {
        assertThrows(DataIntegrityViolationException.class, () -> competitionRepository.saveAndFlush(
                competition(wag, CompetitionType.C1, null, null, null, null)));
    }

    @Test
    void testCreate_DuplicateApparatusFinal_CaughtByDatabaseConstraint() {
        competitionRepository.saveAndFlush(competition(wag, CompetitionType.C3, Apparatus.FX, null, null, null));

        assertThrows(DataIntegrityViolationException.class, () -> competitionRepository.saveAndFlush(
                competition(wag, CompetitionType.C3, Apparatus.FX, null, null, null)));
    }

    @Test
    void testCreate_DuplicatePart_CaughtByDatabaseConstraint() {
        competitionRepository.saveAndFlush(competition(wag, CompetitionType.C2, null, null, 1, null));

        assertThrows(DataIntegrityViolationException.class, () -> competitionRepository.saveAndFlush(
                competition(wag, CompetitionType.C2, null, null, 1, null)));
    }

    @Test
    void testCreate_DuplicateMatch_CaughtByDatabaseConstraint() {
        competitionRepository.saveAndFlush(competition(wag, CompetitionType.C4, null, 1, null, 1));

        assertThrows(DataIntegrityViolationException.class, () -> competitionRepository.saveAndFlush(
                competition(wag, CompetitionType.C4, null, 1, null, 1)));
    }

    @Test
    void testCreate_RoundsAndMatchesCoexist() {
        for (Integer[] roundMatch : new Integer[][] { { 1, 1 }, { 1, 2 }, { 2, null }, { 3, null } }) {
            assertDoesNotThrow(() -> competitionRepository.saveAndFlush(
                    competition(wag, CompetitionType.C4, null, roundMatch[0], null, roundMatch[1])));
        }
    }

    @Test
    void testCreate_SameCompetitionInAnotherDivision() {
        assertDoesNotThrow(() -> competitionRepository.saveAndFlush(competition(
                data.division(testEvent, Discipline.MAG), CompetitionType.C1, null, null, null, null)));
    }

    private static Competition competition(EventDivision division, CompetitionType type, Apparatus apparatus,
            Integer round, Integer part, Integer match) {
        Competition competition = new Competition();
        competition.setDivision(division);
        competition.setType(type);
        competition.setApparatus(apparatus);
        competition.setRound(round);
        competition.setPart(part);
        competition.setMatch(match);
        competition.setStartDate(LocalDate.of(2026, 4, 21));
        competition.setEndDate(LocalDate.of(2026, 4, 21));
        return competition;
    }
}
