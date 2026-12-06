package doubletuck.meet.repository;

import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.Team;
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
class TeamRepositoryTest {

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private RankingTestData data;

    private Event event;

    @BeforeEach
    void setUp() {
        event = data.event("2026-youth-olympic-games");
    }

    @Test
    void testFindByDivisionAndName_Found() {
        Team team = data.team(event, Discipline.MIX, "CHN");

        Team found = teamRepository.findByDivisionAndName(data.division(event, Discipline.MIX), "CHN")
                .orElseThrow();

        assertEquals(team.getId(), found.getId());
        assertEquals("CHN", found.getNoc());
        assertEquals(Discipline.MIX, found.getDiscipline());
        assertEquals(List.of(team.getId()), teamRepository.findByDivision(data.division(event, Discipline.MIX))
                .stream().map(Team::getId).toList());
    }

    @Test
    void testSave_SameNameInAnotherDiscipline_Succeeds() {
        Team men = data.team(event, Discipline.MAG, "CHN");
        Team mixed = data.team(event, Discipline.MIX, "CHN");

        assertNotEquals(men.getId(), mixed.getId());
    }

    @Test
    void testSave_TeamWithoutNoc_Succeeds() {
        Team team = new Team();
        team.setDivision(data.division(event, Discipline.MIX));
        team.setName("Team Simone Biles");

        assertNull(teamRepository.saveAndFlush(team).getNoc());
    }

    @Test
    void testCreate_FailsBecauseDuplicateName() {
        data.team(event, Discipline.MAG, "JPN");
        Team duplicate = new Team();
        duplicate.setDivision(data.division(event, Discipline.MAG));
        duplicate.setName("JPN");

        assertThrows(DataIntegrityViolationException.class, () -> teamRepository.saveAndFlush(duplicate));
    }
}
