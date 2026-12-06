package doubletuck.meet.service;

import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.dto.RankingSummaryResponse;
import doubletuck.meet.service.CompetitionNaming.Names;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Rankings listed as pages of their own: those ranking no competition of their own division (a mixed
 * team's qualification), and a split competition's combined standings, one page for all its combined
 * rankings.
 */
public final class RankingSummaries {

    private RankingSummaries() {
    }

    /** Whether the ranking ranks only other divisions' competitions (a mixed team's qualification). */
    public static boolean ranksOtherDivisions(Ranking ranking) {
        return ranking.getCompetitions().stream()
                .noneMatch(competition -> competition.getDiscipline() == ranking.getDiscipline());
    }

    /**
     * Whether the ranking is listed as a page of its own.
     *
     * @param rankings its division's rankings (or its event's), among which a combined ranking's
     *                 companions are found
     */
    public static boolean isOwnPage(Ranking ranking, Collection<Ranking> rankings) {
        return ranksOtherDivisions(ranking) || SplitRound.isCombined(ranking) && SplitRound.isLead(ranking, rankings);
    }

    /** The event's rankings that are pages of their own, by date. */
    public static List<Ranking> ownPages(Collection<Ranking> rankings) {
        return rankings.stream().filter(ranking -> isOwnPage(ranking, rankings))
                .sorted(Comparator.comparing(RankingSummaries::firstDay).thenComparing(Ranking::getId))
                .toList();
    }

    /** @param rankings as for {@link #isOwnPage} */
    public static RankingSummaryResponse of(Ranking ranking, Collection<Ranking> rankings) {
        String slug;
        String name;
        if (SplitRound.isCombined(ranking)) {
            Names names = CompetitionNaming.combinedNames(ranking, rankings);
            slug = names.slug();
            name = names.name();
        } else {
            boolean qualifying = ranking.getPurpose() == RankingPurpose.QUALIFYING;
            slug = qualifying ? "qualification" : "final";
            name = qualifying ? "Qualification" : "Final";
        }
        LocalDate first = firstDay(ranking);
        LocalDate last = ranking.getCompetitions().stream().map(Competition::getEndDate)
                .max(Comparator.naturalOrder()).orElse(first);
        return new RankingSummaryResponse(ranking.getId(), slug, name, ranking.getDiscipline(),
                ranking.getAgeCategory(), ranking.getType(), ranking.getPurpose(), first,
                last.isAfter(first) ? last : null);
    }

    private static LocalDate firstDay(Ranking ranking) {
        return ranking.getCompetitions().stream().map(Competition::getStartDate).min(Comparator.naturalOrder())
                .orElseThrow();
    }
}
