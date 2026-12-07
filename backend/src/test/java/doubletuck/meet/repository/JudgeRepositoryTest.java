package doubletuck.meet.repository;

import doubletuck.meet.domain.Judge;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class JudgeRepositoryTest {

    @Autowired
    private JudgeRepository judgeRepository;

    private Judge testJudge;

    @BeforeEach
    void setUp() {
        testJudge = judgeRepository.save(judge("MIHAILESCU GRIGORAS", "Anca"));
    }

    @Test
    void testSave_PersistsAllFields() {
        testJudge.setFigJudgeId("1234");
        testJudge.setBirthDate(LocalDate.of(1970, 3, 4));
        testJudge.setMagCategory(2);
        testJudge.setWagCategory(1);
        testJudge.setNoc("ROU");
        judgeRepository.saveAndFlush(testJudge);

        Judge found = judgeRepository.findById(testJudge.getId()).orElseThrow();

        // Saved as printed in FIG capitals, stored in written form
        assertEquals("Mihailescu Grigoras", found.getSurname());
        assertEquals("Anca", found.getGivenName());
        assertEquals("1234", found.getFigJudgeId());
        assertEquals(LocalDate.of(1970, 3, 4), found.getBirthDate());
        assertEquals(2, found.getMagCategory());
        assertEquals(1, found.getWagCategory());
        assertEquals("ROU", found.getNoc());
    }

    @Test
    void testSave_OnlyNames_Succeeds() {
        Judge found = judgeRepository.findById(testJudge.getId()).orElseThrow();

        assertNull(found.getFigJudgeId());
        assertNull(found.getMagCategory());
        assertNull(found.getWagCategory());
        assertNull(found.getNoc());
    }

    @Test
    void testFindByNameAndNoc_AsStoredAmongJudgesWithNoFigId() {
        Judge romanian = judge("MIHAILESCU GRIGORAS", "Anca");
        romanian.setNoc("ROU");
        judgeRepository.saveAndFlush(romanian);

        assertEquals(testJudge.getId(), judgeRepository
                .findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc("Mihailescu Grigoras", "Anca", null).orElseThrow().getId());
        assertEquals(romanian.getId(), judgeRepository
                .findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc("Mihailescu Grigoras", "Anca", "ROU").orElseThrow().getId());
        assertTrue(judgeRepository
                .findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc("Mihailescu Grigoras", "Ana", "ROU").isEmpty());

        romanian.setFigJudgeId("1234");
        judgeRepository.saveAndFlush(romanian);
        assertTrue(judgeRepository
                .findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc("Mihailescu Grigoras", "Anca", "ROU").isEmpty());
    }

    @Test
    void testFindByFigJudgeId() {
        testJudge.setFigJudgeId("1234");
        judgeRepository.saveAndFlush(testJudge);

        assertEquals(testJudge.getId(), judgeRepository.findByFigJudgeId("1234").orElseThrow().getId());
    }

    @Test
    void testCreate_FailsBecauseDuplicateNameAndNocWithoutFigJudgeId() {
        assertThrows(DataIntegrityViolationException.class,
                () -> judgeRepository.saveAndFlush(judge("MIHAILESCU GRIGORAS", "Anca")));
    }

    @Test
    void testCreate_SameNameAsAnotherNocOrAFigJudge_Succeeds() {
        Judge otherNoc = judge("MIHAILESCU GRIGORAS", "Anca");
        otherNoc.setNoc("ROU");
        Judge figJudge = judge("MIHAILESCU GRIGORAS", "Anca");
        figJudge.setFigJudgeId("1234");

        assertDoesNotThrow(() -> judgeRepository.saveAndFlush(otherNoc));
        assertDoesNotThrow(() -> judgeRepository.saveAndFlush(figJudge));
    }

    @Test
    void testCreate_FailsBecauseDuplicateFigJudgeId() {
        testJudge.setFigJudgeId("1234");
        judgeRepository.saveAndFlush(testJudge);
        Judge other = judge("SACCHI", "Donatella");
        other.setFigJudgeId("1234");

        assertThrows(DataIntegrityViolationException.class, () -> judgeRepository.saveAndFlush(other));
    }

    @Test
    void testCreate_SeveralWithoutFigJudgeId_Succeeds() {
        assertDoesNotThrow(() -> judgeRepository.saveAndFlush(judge("SACCHI", "Donatella")));
    }

    @Test
    void testCreate_FailsBecauseCategoryOutOfRange() {
        Judge judge = judge("SACCHI", "Donatella");
        judge.setWagCategory(5);

        assertThrows(ConstraintViolationException.class, () -> judgeRepository.saveAndFlush(judge));
    }

    private static Judge judge(String surname, String givenName) {
        Judge judge = new Judge();
        judge.setSurname(surname);
        judge.setGivenName(givenName);
        return judge;
    }
}
