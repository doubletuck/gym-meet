package doubletuck.meet.importer;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.CompetitionJudge;
import doubletuck.meet.domain.Judge;
import doubletuck.meet.domain.JudgeFunction;
import doubletuck.meet.domain.PersonName;
import doubletuck.meet.repository.CompetitionJudgeRepository;
import doubletuck.meet.repository.JudgeRepository;
import doubletuck.meet.service.CompetitionNaming;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Imports {@code JUDGES.csv}: each row is an official's seat on the competition(s) its round and
 * apparatus identify. The official is a FIG judge where the judge reference files
 * ({@link JudgeReference}) say so, found by FIG id and kept as FIG lists them; anyone else is found by
 * name and the NOC printed. Either is created when not found.
 */
@Component
class JudgeImporter {

    private final JudgeRepository judgeRepository;
    private final CompetitionJudgeRepository competitionJudgeRepository;

    JudgeImporter(JudgeRepository judgeRepository, CompetitionJudgeRepository competitionJudgeRepository) {
        this.judgeRepository = judgeRepository;
        this.competitionJudgeRepository = competitionJudgeRepository;
    }

    void importFile(ImportContext context, String fileName) {
        Set<String> competitionsWithoutScores = new LinkedHashSet<>();
        JudgeReference reference = JudgeReference.find(context.getDirectory());
        Set<String> warned = new HashSet<>();
        for (CsvRow row : CsvRow.read(context.file(fileName))) {
            CompetitionType type = row.requiredCode("Competition", CompetitionType::find);
            Apparatus apparatus = row.code("Apparatus", Apparatus::find);
            Integer round = row.integer("Round");
            Integer match = row.integer("Match");
            Discipline panel = panel(context, row, apparatus);
            List<Competition> competitions = context.competitionsForJudge(type, apparatus, round, match);
            if (competitions.isEmpty()) {
                competitionsWithoutScores.add(type + (apparatus != null ? " " + apparatus : "")
                        + (round != null ? " round " + round : "") + (match != null ? " match " + match : ""));
                continue;
            }

            JudgeFunction function = row.requiredCode("Function", JudgeFunction::find);
            Judge judge = judge(context, reference, row, warned);
            for (Competition competition : competitions) {
                CompetitionJudge seat = new CompetitionJudge();
                seat.setCompetition(competition);
                seat.setJudge(judge);
                seat.setDiscipline(panel);
                seat.setApparatus(apparatus);
                seat.setFunction(function);
                seat.setNoc(row.text("NOC Code"));
                competitionJudgeRepository.save(seat);
                context.getReport().count("judge seats");
            }
        }
        competitionsWithoutScores.forEach(competition -> context.getReport().warn(fileName + ": judges for "
                + competition + " were skipped because no scores were imported for that competition"));
    }

    private Judge judge(ImportContext context, JudgeReference reference, CsvRow row, Set<String> warned) {
        String surname = row.requiredText("Surname");
        String givenName = row.requiredText("Given Name");
        String noc = row.text("NOC Code");
        JudgeReference.Resolution resolution = reference.resolve(surname, givenName, noc);
        if (resolution.problem() != null && warned.add(surname + " " + givenName + " " + noc)) {
            context.getReport().warn(row.location() + ": " + surname + " " + givenName
                    + (noc == null ? "" : " (" + noc + ")") + ": " + resolution.problem());
        }
        if (resolution.figJudge() != null) {
            return figJudge(context, resolution.figJudge());
        }
        return judgeRepository.findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc(PersonName.normalize(surname),
                PersonName.normalize(givenName), noc).orElseGet(() -> {
                    Judge judge = new Judge();
                    judge.setSurname(surname);
                    judge.setGivenName(givenName);
                    judge.setNoc(noc);
                    context.getReport().count("judges created");
                    return judgeRepository.save(judge);
                });
    }

    /** The FIG judge's {@code Judge}, created or brought up to date with what FIG lists now. */
    private Judge figJudge(ImportContext context, JudgeReference.FigJudge fig) {
        Judge judge = judgeRepository.findByFigJudgeId(fig.id()).orElse(null);
        if (judge == null) {
            judge = new Judge();
            judge.setFigJudgeId(fig.id());
            context.getReport().count("judges created");
        }
        judge.setSurname(fig.surname());
        judge.setGivenName(fig.givenName());
        judge.setNoc(fig.noc());
        judge.setBirthDate(fig.birthDate());
        judge.setMagCategory(fig.magCategory());
        judge.setWagCategory(fig.wagCategory());
        return judgeRepository.save(judge);
    }

    /**
     * The discipline of the judge's panel ({@code Panel}): required in a mixed competition, whose men's
     * and women's panels both judge floor, and the apparatus must be one of that discipline's; not
     * given elsewhere.
     */
    private static Discipline panel(ImportContext context, CsvRow row, Apparatus apparatus) {
        if (!context.isMixed()) {
            if (row.text("Panel") != null) {
                throw row.error("'Panel' is given only in a mixed team's judges file");
            }
            return null;
        }
        Discipline panel = row.requiredCode("Panel", Discipline::find);
        if (panel == Discipline.MIX) {
            throw row.error("'Panel' is MAG or WAG");
        }
        if (apparatus != null && !CompetitionNaming.apparatusOrder(panel).contains(apparatus)) {
            throw row.error(apparatus + " isn't a " + panel + " apparatus");
        }
        return panel;
    }
}
