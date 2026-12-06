package doubletuck.meet.repository;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.TitleFormat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@Import(RankingTestData.class)
class EventDivisionRepositoryTest {

    @Autowired
    private EventDivisionRepository divisionRepository;

    @Autowired
    private RankingTestData data;

    private Event event;

    @BeforeEach
    void setUp() {
        event = data.event("2026-european-championships");
    }

    @Test
    void testSave_PersistsAllFields() {
        EventDivision division = division(Discipline.MAG, "37th Senior European Championships", "12345",
                TitleFormat.FINAL, TitleFormat.FINAL, TitleFormat.FINAL);
        division.setRules("Teams of five, four up, three count.");
        division = divisionRepository.saveAndFlush(division);

        EventDivision found = divisionRepository.findById(division.getId()).orElseThrow();

        assertEquals(event.getId(), found.getEvent().getId());
        assertEquals(Discipline.MAG, found.getDiscipline());
        assertEquals(AgeCategory.SR, found.getAgeCategory());
        assertEquals("37th Senior European Championships", found.getTitle());
        assertEquals("12345", found.getFigEventNumber());
        assertEquals(LocalDate.of(2026, 4, 20), found.getStartDate());
        assertEquals(LocalDate.of(2026, 4, 26), found.getEndDate());
        assertEquals("Teams of five, four up, three count.", found.getRules());
    }

    @Test
    void testFindByEventAndDisciplineAndAgeCategory_Found() {
        divisionRepository.saveAndFlush(division(Discipline.MAG, "Title", null, TitleFormat.C1, TitleFormat.C1,
                TitleFormat.FINAL));

        EventDivision found = divisionRepository.findByEventAndDisciplineAndAgeCategory(event, Discipline.MAG,
                AgeCategory.SR).orElseThrow();

        assertEquals(TitleFormat.C1, found.formatOf(RankingType.TEAM));
        assertEquals(TitleFormat.C1, found.formatOf(RankingType.AA));
        assertEquals(TitleFormat.FINAL, found.formatOf(RankingType.APPARATUS));
        assertFalse(found.isApparatusOnly());
        assertTrue(divisionRepository.findByEventAndDisciplineAndAgeCategory(event, Discipline.WAG,
                AgeCategory.SR).isEmpty());
    }

    @Test
    void testFindByFigEventNumber_SharedByDivisions() {
        divisionRepository.saveAndFlush(division(Discipline.MAG, "54th World Championships", "100",
                TitleFormat.FINAL, TitleFormat.FINAL, TitleFormat.FINAL));
        divisionRepository.saveAndFlush(division(Discipline.WAG, "54th World Championships", "100",
                TitleFormat.FINAL, TitleFormat.FINAL, TitleFormat.FINAL));

        List<EventDivision> found = divisionRepository.findByFigEventNumber("100");

        assertEquals(2, found.size());
        assertEquals(2, divisionRepository.findByEvent(event).size());
    }

    @Test
    void testIsApparatusOnly_NoTeamOrAllAroundTitle() {
        assertTrue(division(Discipline.WAG, "Title", null, TitleFormat.NONE, TitleFormat.NONE, TitleFormat.FINAL)
                .isApparatusOnly());
    }

    @Test
    void testCreate_FailsBecauseDuplicateDivision() {
        divisionRepository.saveAndFlush(division(Discipline.MAG, "Title", null, TitleFormat.C1, TitleFormat.C1,
                TitleFormat.FINAL));

        assertThrows(DataIntegrityViolationException.class, () -> divisionRepository.saveAndFlush(
                division(Discipline.MAG, "Title", null, TitleFormat.FINAL, TitleFormat.FINAL, TitleFormat.FINAL)));
    }

    private EventDivision division(Discipline discipline, String title, String figEventNumber, TitleFormat team,
            TitleFormat allAround, TitleFormat apparatus) {
        EventDivision division = new EventDivision();
        division.setEvent(event);
        division.setDiscipline(discipline);
        division.setAgeCategory(AgeCategory.SR);
        division.setTitle(title);
        division.setFigEventNumber(figEventNumber);
        division.setStartDate(event.getStartDate());
        division.setEndDate(event.getEndDate());
        division.setTeamFormat(team);
        division.setAllAroundFormat(allAround);
        division.setApparatusFormat(apparatus);
        return division;
    }
}
