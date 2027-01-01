package doubletuck.meet.dto;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.dto.CompetitionResultsResponse.AthleteRef;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;

/** An event and its competitions, grouped by discipline and age category. */
public record EventDetailResponse(
        String slug,
        String title,
        String shortName,
        LocalDate startDate,
        LocalDate endDate,
        String city,
        String countryCode,
        @Nullable String venue,
        EventLevel level,
        @Nullable String apparatusSuppliers,
        List<DivisionCompetitions> divisions) {

    /**
     * One discipline and age category's competitions, in the order they're held.
     *
     * @param title         the division's title as published
     * @param figEventNumber FIG's event number for the division, when FIG-sanctioned
     * @param rules         a plain-language summary of how the division was run, ending with its source; null
     *                      where none is recorded
     * @param rankings      its rankings listed as pages of their own: a mixed team's qualification, held before
     *                      its competitions, and a split competition's combined standings
     * @param participation who competed across the division's competitions; for a mixed team's, also those whose
     *                      men's or women's Competition I scores counted in its qualification
     * @param outcomes      what each of its competitions decided, one per competition
     * @param rankingOutcomes what each of its ranking pages decided, one per ranking page
     */
    public record DivisionCompetitions(Discipline discipline, AgeCategory ageCategory, String title,
            @Nullable String figEventNumber, @Nullable String rules, List<RankingSummaryResponse> rankings,
            List<CompetitionSummaryResponse> competitions, Participation participation,
            List<CompetitionOutcome> outcomes, List<RankingOutcome> rankingOutcomes) {
    }

    /**
     * Who competed: athletes and nations count those with a completed routine.
     *
     * @param teams    the teams ranked
     * @param routines completed routines, each vault attempt counted
     */
    public record Participation(int athletes, int nations, int teams, int routines) {
    }

    /**
     * @param participation who competed in it
     * @param standings     the medallists of each title it decided, then, where it qualified to later
     *                      competitions, who led its team and all-around rankings (and its apparatus
     *                      ranking, at an apparatus-format meet)
     */
    public record CompetitionOutcome(Long competitionId, Participation participation, List<Standing> standings) {
    }

    /**
     * @param participation who competed in a split competition's parts; null for a mixed team's qualification,
     *                      whose gymnasts competed in the men's and women's Competition I
     * @param standings     as on {@link CompetitionOutcome}, from all of a split competition's combined rankings
     */
    public record RankingOutcome(Long rankingId, @Nullable Participation participation, List<Standing> standings) {
    }

    /**
     * The top of one ranking: the medallists of a final ranking, the leaders of a qualifying one. Tied
     * placings are all listed.
     *
     * @param apparatus set on an apparatus ranking
     */
    public record Standing(RankingType type, @Nullable Apparatus apparatus, RankingPurpose purpose,
            List<Placing> placings) {
    }

    /**
     * A team's or an athlete's placing.
     *
     * @param medal   null in a qualifying ranking; not always the rank's, since a limit per country can give
     *                the bronze to the athlete ranked fourth
     * @param athlete null for a team
     * @param team    the team's name; null for an athlete
     * @param noc     the athlete's NOC, or the NOC the team represents (null when it represents none)
     */
    public record Placing(int rank, @Nullable Medal medal, @Nullable AthleteRef athlete, @Nullable String team,
            @Nullable String noc, @Nullable Double score) {
    }

    public static EventDetailResponse from(Event event, List<DivisionCompetitions> divisions) {
        return new EventDetailResponse(event.getSlug(), event.getTitle(), event.getShortName(),
                event.getStartDate(), event.getEndDate(), event.getCity(), event.getCountryCode(), event.getVenue(),
                event.getLevel(), event.getApparatusSuppliers(), divisions);
    }
}
