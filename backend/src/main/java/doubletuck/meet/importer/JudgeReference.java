package doubletuck.meet.importer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The judge reference files, {@code FIG-JUDGES.csv} (FIG's judges as {@code fig_judges.py} keeps
 * them) and the hand-curated {@code JUDGES.csv}, which tell who a book's official is: a FIG judge,
 * or no FIG judge at all.
 *
 * <p>They are found in the {@code judges} folder of the manifest's nearest ancestor that has one
 * ({@code data/judges} for {@code data/2026/<meet>/}). With none, no official is a FIG judge.
 *
 * <p>An official printed with a name and NOC is the FIG judge {@code JUDGES.csv} gives for them, or,
 * with no row there, the one FIG judge of exactly that name (case, accents and punctuation aside)
 * whose country is the NOC's. Looser matches are {@code fig_judges.py check}'s to suggest, for
 * {@code JUDGES.csv}.
 */
final class JudgeReference {

    static final String FOLDER = "judges";
    static final String FIG_JUDGES = "FIG-JUDGES.csv";
    static final String JUDGES = "JUDGES.csv";

    // Printed NOCs FIG lists under another federation's (home nations and Crown dependencies), as
    // fig_athletes.py's FEDERATIONS; a neutral athlete's or a continental union's official
    // (European Gymnastics, EG) may be any federation's
    private static final Map<String, Set<String>> FEDERATIONS = Map.of(
            "ENG", Set.of("GBR"), "SCO", Set.of("GBR"), "WAL", Set.of("GBR"), "NIR", Set.of("GBR", "IRL"),
            "IOM", Set.of("GBR"), "JEY", Set.of("GBR"), "GUE", Set.of("GBR"));
    private static final Set<String> ANY_FEDERATION = Set.of("AIN", "AIN1", "AIN2", "WG1", "WG2", "EG");

    /** A FIG judge as FIG lists them now; a category is null where FIG no longer lists that brevet. */
    record FigJudge(String id, String surname, String givenName, String noc, LocalDate birthDate,
            Integer magCategory, Integer wagCategory) {
    }

    /** Who an official is: a FIG judge, or none, with why when the files disagree with themselves. */
    record Resolution(FigJudge figJudge, String problem) {
    }

    static final JudgeReference NONE = new JudgeReference(List.of(), List.of());

    private final Map<String, FigJudge> byId = new LinkedHashMap<>();
    private final Map<String, List<FigJudge>> byName = new HashMap<>();
    // JUDGES.csv: printed NOC and name to the FIG judge id, blank for no FIG judge
    private final Map<String, String> hand = new HashMap<>();

    JudgeReference(List<CsvRow> figRows, List<CsvRow> judgesRows) {
        Map<String, List<CsvRow>> rowsById = new LinkedHashMap<>();
        Map<String, String> lastSync = new HashMap<>();
        for (CsvRow row : figRows) {
            rowsById.computeIfAbsent(row.requiredText("FIG Judge ID"), k -> new ArrayList<>()).add(row);
            lastSync.merge(row.requiredText("Discipline"), row.requiredText("Last Seen"),
                    (a, b) -> a.compareTo(b) >= 0 ? a : b);
        }
        rowsById.forEach((id, rows) -> {
            // The names and country of the latest listing; a brevet's category only while FIG still lists it
            CsvRow latest = rows.stream().max((a, b) -> a.requiredText("Last Seen").compareTo(b.requiredText("Last Seen")))
                    .orElseThrow();
            Integer mag = null;
            Integer wag = null;
            for (CsvRow row : rows) {
                String discipline = row.requiredText("Discipline");
                if (!row.requiredText("Last Seen").equals(lastSync.get(discipline))) {
                    continue;
                }
                switch (discipline) {
                    case "MAG" -> mag = row.integer("Category");
                    case "WAG" -> wag = row.integer("Category");
                    default -> throw row.error("Discipline is MAG or WAG");
                }
            }
            FigJudge judge = new FigJudge(id, latest.requiredText("Surname"), latest.requiredText("Given Name"),
                    latest.text("NOC Code"), latest.date("Birth Date"), mag, wag);
            byId.put(id, judge);
            byName.computeIfAbsent(nameKey(judge.surname(), judge.givenName()), k -> new ArrayList<>()).add(judge);
        });
        for (CsvRow row : judgesRows) {
            String id = row.text("FIG Judge ID");
            hand.put(handKey(row.text("NOC Code"), row.requiredText("Surname"), row.requiredText("Given Name")),
                    id == null ? "" : id);
        }
    }

    /** The reference files of the nearest {@code judges} folder above {@code directory}, or {@link #NONE}. */
    static JudgeReference find(Path directory) {
        for (Path dir = directory.toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path folder = dir.resolve(FOLDER);
            Path fig = folder.resolve(FIG_JUDGES);
            Path judges = folder.resolve(JUDGES);
            if (Files.isRegularFile(fig) || Files.isRegularFile(judges)) {
                return new JudgeReference(Files.isRegularFile(fig) ? CsvRow.read(fig) : List.of(),
                        Files.isRegularFile(judges) ? CsvRow.read(judges) : List.of());
            }
        }
        return NONE;
    }

    Resolution resolve(String surname, String givenName, String noc) {
        String handId = hand.get(handKey(noc, surname, givenName));
        if (handId != null) {
            if (handId.isEmpty()) {
                return new Resolution(null, null);
            }
            FigJudge judge = byId.get(handId);
            return judge != null ? new Resolution(judge, null)
                    : new Resolution(null, JUDGES + " gives FIG judge " + handId + ", which " + FIG_JUDGES + " lacks");
        }
        List<FigJudge> named = byName.getOrDefault(nameKey(surname, givenName), List.of()).stream()
                .filter(judge -> sameCountry(noc, judge.noc()))
                .toList();
        if (named.size() > 1) {
            return new Resolution(null, "FIG lists " + named.size() + " judges of this name"
                    + (noc == null ? "" : " and NOC") + "; give the one in " + JUDGES);
        }
        return new Resolution(named.isEmpty() ? null : named.get(0), null);
    }

    static boolean sameCountry(String printed, String fig) {
        return printed == null || ANY_FEDERATION.contains(printed) || printed.equals(fig)
                || FEDERATIONS.getOrDefault(printed, Set.of()).contains(fig);
    }

    private static String handKey(String noc, String surname, String givenName) {
        return (noc == null ? "" : noc) + "|" + nameKey(surname, givenName);
    }

    /** A name compared without case, accents, punctuation or extra spaces, as fig_athletes.py's name_key. */
    static String nameKey(String surname, String givenName) {
        return key(surname) + "|" + key(givenName);
    }

    private static String key(String name) {
        String text = Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("\\p{M}", "");
        text = text.replaceAll("[^\\p{L}\\p{N}]", " ").toLowerCase(Locale.ROOT);
        return String.join(" ", text.trim().split("\\s+"));
    }
}
