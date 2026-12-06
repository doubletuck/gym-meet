package doubletuck.meet.repository;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionJudge;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.Judge;
import doubletuck.meet.domain.JudgeFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
@Import(RankingTestData.class)
class CompetitionJudgeRepositoryTest {

    @Autowired
    private CompetitionJudgeRepository seatRepository;

    @Autowired
    private JudgeRepository judgeRepository;

    @Autowired
    private RankingTestData data;

    private Event event;
    private Competition qualification;
    private Judge anca;
    private CompetitionJudge testSeat;

    @BeforeEach
    void setUp() {
        event = data.event("2026-european-championships");
        qualification = data.competition(event, CompetitionType.C1, Discipline.WAG);
        anca = judge("MIHAILESCU GRIGORAS", "Anca");
        testSeat = seatRepository.save(seat(qualification, anca, null, Apparatus.VT, JudgeFunction.D1, "ROU"));
    }

    @Test
    void testSave_PersistsAllFields() {
        CompetitionJudge found = seatRepository.findById(testSeat.getId()).orElseThrow();

        assertEquals(qualification.getId(), found.getCompetition().getId());
        assertEquals(anca.getId(), found.getJudge().getId());
        assertNull(found.getDiscipline());
        assertEquals(Apparatus.VT, found.getApparatus());
        assertEquals(JudgeFunction.D1, found.getFunction());
        assertEquals("ROU", found.getNoc());
    }

    @Test
    void testSave_NocNotThreeLettersOrNone_Succeeds() {
        CompetitionJudge president = seatRepository.saveAndFlush(seat(qualification, judge("KAVANAGH", "Mairead"),
                null, null, JudgeFunction.PRESIDENT, "EG"));
        CompetitionJudge supervisor = seatRepository.saveAndFlush(seat(qualification, judge("HAN", "Yoon Soo"), null,
                Apparatus.FX, JudgeFunction.SV, null));

        assertEquals("EG", seatRepository.findById(president.getId()).orElseThrow().getNoc());
        assertNull(seatRepository.findById(supervisor.getId()).orElseThrow().getNoc());
    }

    @Test
    void testFindByCompetition_SeveralMembersShareFunctionAndNullApparatus() {
        seatRepository.save(seat(qualification, judge("COCUZZA", "Maria"), null, null, JudgeFunction.MEMBER, "EG"));
        seatRepository.save(seat(qualification, judge("RINGLER", "Fabienne"), null, null, JudgeFunction.MEMBER, "EG"));

        assertEquals(3, seatRepository.findByCompetition(qualification).size());
        assertEquals(3, seatRepository.findByCompetitionId(qualification.getId()).size());
    }

    @Test
    void testFindByJudge_SeatsAcrossCompetitions() {
        Competition vaultFinal = data.competition(event, CompetitionType.C3, Discipline.WAG);
        seatRepository.save(seat(vaultFinal, anca, null, Apparatus.VT, JudgeFunction.D2, "EG"));

        assertEquals(2, seatRepository.findByJudge(anca).size());
    }

    @Test
    void testDeleteByCompetition_LeavesTheJudge() {
        seatRepository.deleteByCompetition(qualification);
        seatRepository.flush();

        assertTrue(seatRepository.findByCompetition(qualification).isEmpty());
        assertTrue(judgeRepository.findById(anca.getId()).isPresent());
    }

    @Test
    void testCreate_SameJudgeOnMenAndWomenFloorPanels_Succeeds() {
        Competition mixed = data.competition(event, CompetitionType.C4, Discipline.MIX);
        seatRepository.saveAndFlush(seat(mixed, anca, Discipline.MAG, Apparatus.FX, JudgeFunction.E1, null));

        assertDoesNotThrow(() -> seatRepository.saveAndFlush(
                seat(mixed, anca, Discipline.WAG, Apparatus.FX, JudgeFunction.E1, null)));
    }

    /**
     * uk_competition_judge is UNIQUE NULLS NOT DISTINCT, so a null discipline and apparatus count as
     * equal to another null and the duplicate is rejected.
     */
    @Test
    void testCreate_FailsBecauseDuplicateCompetitionWideSeat() {
        Judge sacchi = judge("SACCHI", "Donatella");
        seatRepository.saveAndFlush(seat(qualification, sacchi, null, null, JudgeFunction.PRESIDENT, null));

        assertThrows(DataIntegrityViolationException.class, () -> seatRepository.saveAndFlush(
                seat(qualification, sacchi, null, null, JudgeFunction.PRESIDENT, null)));
    }

    @Test
    void testCreate_FailsBecauseDuplicateApparatusSeat() {
        assertThrows(DataIntegrityViolationException.class, () -> seatRepository.saveAndFlush(
                seat(qualification, anca, null, Apparatus.VT, JudgeFunction.D1, "ROU")));
    }

    private Judge judge(String surname, String givenName) {
        Judge judge = new Judge();
        judge.setSurname(surname);
        judge.setGivenName(givenName);
        return judgeRepository.save(judge);
    }

    private static CompetitionJudge seat(Competition competition, Judge judge, Discipline discipline,
            Apparatus apparatus, JudgeFunction function, String noc) {
        CompetitionJudge seat = new CompetitionJudge();
        seat.setCompetition(competition);
        seat.setJudge(judge);
        seat.setDiscipline(discipline);
        seat.setApparatus(apparatus);
        seat.setFunction(function);
        seat.setNoc(noc);
        return seat;
    }
}
