package doubletuck.meet.dto;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.dto.CompetitionResultsResponse.AthleteRef;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** An event's medal table and best routines, by discipline and age category. */
public record EventHighlightsResponse(List<DivisionHighlights> divisions) {

    /**
     * @param medals    the medals each NOC won, most golds first (then silvers, then bronzes)
     * @param apparatus the best routines on each apparatus, in Olympic order. A mixed competition's routines
     *                  count toward their gymnasts' own discipline, so a mixed division has none
     */
    public record DivisionHighlights(Discipline discipline, AgeCategory ageCategory, List<MedalCount> medals,
            List<ApparatusHighlights> apparatus) {
    }

    /** @param noc the NOC, or for a team representing none, the team's name */
    public record MedalCount(String noc, int gold, int silver, int bronze) {
    }

    /**
     * The best of the apparatus' completed routines, in any competition, each vault attempt on its own; and
     * the spread of its routines in Competition I, where the whole field competes once (each gymnast's first
     * vault).
     *
     * @param score     the highest routine score
     * @param difficulty the highest D score
     * @param execution the highest E score
     */
    public record ApparatusHighlights(Apparatus apparatus, @Nullable Peak score, @Nullable Peak difficulty,
            @Nullable Peak execution, @Nullable Spread difficultySpread, @Nullable Spread executionSpread) {
    }

    /** @param athletes everyone reaching the value, by surname */
    public record Peak(double value, List<PeakAthlete> athletes) {
    }

    public record PeakAthlete(AthleteRef athlete, String noc) {
    }

    /**
     * A five-number summary, quartiles interpolated between the routines either side.
     *
     * @param values every value in order, given only for a field too small for quartiles to describe
     *               (fewer than 20 routines)
     */
    public record Spread(int count, double min, double q1, double median, double q3, double max,
            @Nullable List<Double> values) {
    }
}
