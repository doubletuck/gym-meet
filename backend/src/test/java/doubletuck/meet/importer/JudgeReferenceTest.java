package doubletuck.meet.importer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class JudgeReferenceTest {

    private static final String FIG_HEADER =
            "FIG Judge ID,Discipline,Category,Surname,Given Name,NOC Code,Birth Date,Gender,First Seen,Last Seen\n";
    private static final String JUDGES_HEADER = "NOC Code,Surname,Given Name,FIG Judge ID,Source,Note\n";

    @TempDir
    Path dir;

    private JudgeReference reference(String fig, String judges) throws IOException {
        Files.createDirectories(dir.resolve("judges"));
        Files.writeString(dir.resolve("judges/FIG-JUDGES.csv"), FIG_HEADER + fig);
        Files.writeString(dir.resolve("judges/JUDGES.csv"), JUDGES_HEADER + judges);
        Path meet = Files.createDirectories(dir.resolve("2026/meet"));
        return JudgeReference.find(meet);
    }

    private static String id(JudgeReference.Resolution resolution) {
        return resolution.figJudge() == null ? null : resolution.figJudge().id();
    }

    @Test
    void testExactNameOfTheNocsCountry() throws IOException {
        JudgeReference reference = reference("""
                39672,MAG,4,RODRIGUEZ,Francisco,MEX,,Male,2026-12-06,2026-12-06
                48544,MAG,3,RODRIGUEZ,Francisco,COL,,Male,2026-12-06,2026-12-06
                87756,MAG,2,DAVISON,Stephen,GBR,,Male,2026-12-06,2026-12-06
                3410,WAG,2,ZINAL,Radie,SYR,,Female,2026-12-06,2026-12-06
                """, "");

        assertEquals("48544", id(reference.resolve("Rodríguez", "FRANCISCO", "COL")));
        assertNull(id(reference.resolve("RODRIGUEZ", "Francisco", "CHI")));
        // Home nations are FIG's GBR, and European Gymnastics' officials any federation's
        assertEquals("87756", id(reference.resolve("DAVISON", "Stephen", "ENG")));
        assertEquals("87756", id(reference.resolve("DAVISON", "Stephen", "EG")));
        // With no NOC printed, the one judge of the name
        assertEquals("3410", id(reference.resolve("ZINAL", "Radie", null)));
        JudgeReference.Resolution namesakes = reference.resolve("RODRIGUEZ", "Francisco", null);
        assertNull(namesakes.figJudge());
        assertTrue(namesakes.problem().contains("FIG lists 2 judges of this name"), namesakes.problem());
    }

    @Test
    void testJudgesCsvComesFirst() throws IOException {
        JudgeReference reference = reference("""
                3941,MAG,3,RODRIGUEZ SILVA,Francisco,CHI,1981-09-30,Male,2026-12-06,2026-12-06
                4683,MAG,2,HAMMOND,Nathanial,USA,,Male,2026-12-06,2026-12-06
                """, """
                CHI,RODRIGUEZ,Francisco,3941,FIG judges database,
                USA,HAMMOND,Nathanial,,FIG judges database,not this one
                PER,AGUILAR,Rebeca,99,FIG judges database,
                """);

        assertEquals("3941", id(reference.resolve("RODRIGUEZ", "Francisco", "CHI")));
        JudgeReference.Resolution none = reference.resolve("HAMMOND", "Nathanial", "USA");
        assertNull(none.figJudge());
        assertNull(none.problem());
        assertEquals("JUDGES.csv gives FIG judge 99, which FIG-JUDGES.csv lacks",
                reference.resolve("AGUILAR", "Rebeca", "PER").problem());
    }

    @Test
    void testCategoriesAsFigListsThemNow() throws IOException {
        JudgeReference reference = reference("""
                3665,MAG,2,VERNETTI FERREIRA,Ana,URU,,Female,2026-11-01,2026-12-06
                3665,WAG,3,VERNETTI FERREIRA,Ana,URU,,Female,2026-11-01,2026-12-06
                1,MAG,2,ABAD,Daniel,ECU,,Male,2026-11-01,2026-11-01
                """, "");

        JudgeReference.FigJudge both = reference.resolve("VERNETTI FERREIRA", "Ana", "URU").figJudge();
        assertEquals(2, both.magCategory());
        assertEquals(3, both.wagCategory());
        // No longer listed: still the FIG judge, with no category
        JudgeReference.FigJudge lapsed = reference.resolve("ABAD", "Daniel", "ECU").figJudge();
        assertEquals("1", lapsed.id());
        assertNull(lapsed.magCategory());
    }

    @Test
    void testNoJudgesFolder_NoOneIsAFigJudge() {
        assertNull(JudgeReference.find(dir).resolve("RODRIGUEZ", "Francisco", "COL").figJudge());
    }
}
