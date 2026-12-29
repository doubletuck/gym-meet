package doubletuck.meet.dto;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.RankingPurpose;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

/**
 * A competition as listed: on an event's page, in an athlete's career and on its own results page.
 *
 * @param slug      unique within the event, discipline and age category, e.g. {@code beam-final}
 * @param shortName as briefly as a tile under an apparatus can put it, e.g. "Qualification", "AA Final"
 * @param round     an elimination round within the competition, with scores reset each round
 * @param match     one of a round's contests held side by side, each with its own teams
 * @param stage     the stage's stored name; for a match, the words its round's matches' names share ("Knockout
 *                  Round" for "Knockout Round 2 vs 5"); null where none is stored
 * @param matchName the rest of a match's stored name ("2 vs 5"); null where it has none
 * @param purposes  what the competition's team, all-around and apparatus rankings are for
 * @param name      its stored name where it has one, otherwise named from its rankings, e.g. "Team and
 *                  All-Around Final · Apparatus Qualification"
 * @param startDate the day it started
 * @param endDate   the day it ended, when that is after the day it started
 */
public record CompetitionSummaryResponse(
        Long id,
        String slug,
        String name,
        String shortName,
        Discipline discipline,
        AgeCategory ageCategory,
        CompetitionType type,
        @Nullable Apparatus apparatus,
        @Nullable Integer round,
        @Nullable Integer part,
        @Nullable Integer match,
        @Nullable String stage,
        @Nullable String matchName,
        RankingPurposes purposes,
        LocalDate startDate,
        @Nullable LocalDate endDate) {

    /**
     * What a competition's rankings of each type are for: where its routines are ranked more than once
     * for a title, the purpose deciding the most (final, then qualifying, then informational); null where
     * it has no ranking of that type.
     */
    public record RankingPurposes(@Nullable RankingPurpose team, @Nullable RankingPurpose allAround,
            @Nullable RankingPurpose apparatus) {
    }
}
