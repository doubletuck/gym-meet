package doubletuck.meet.service;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingType;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A competition held in parts (the US Championships' two-day all-around, decided on the combined
 * total) has a competition per part, each with its scores and that day's standings. The combined
 * standings are rankings of all its parts together, shown on a page of their own.
 */
public final class SplitRound {

    private static final List<RankingType> LEAD_ORDER = List.of(RankingType.AA, RankingType.TEAM,
            RankingType.APPARATUS);

    private SplitRound() {
    }

    /**
     * Whether the ranking ranks a split competition's parts together: more than one competition of its division,
     * not a round's matches.
     */
    public static boolean isCombined(Ranking ranking) {
        return ranking.getCompetitions().size() > 1 && !ranksMatches(ranking) && ranking.getCompetitions().stream()
                .allMatch(competition -> sameDivision(competition.getDivision(), ranking.getDivision()));
    }

    /**
     * Whether the ranking is one of the competition's own: of its division, ranking it alone, or ranking the
     * matches of its round together (the DTB's Gold and Bronze Finals; each match shows its own teams' places).
     */
    public static boolean isOwn(Ranking ranking, Competition competition) {
        return (ranking.getCompetitions().size() == 1 || ranksMatches(ranking))
                && ranking.getCompetitions().contains(competition)
                && sameDivision(ranking.getDivision(), competition.getDivision());
    }

    /** Whether the ranking ranks a round's matches together: more than one competition, each a match. */
    public static boolean ranksMatches(Ranking ranking) {
        return ranking.getCompetitions().size() > 1
                && ranking.getCompetitions().stream().allMatch(competition -> competition.getMatch() != null);
    }

    /** Whether two competitions are the same round of one title, whichever their match. */
    static boolean sameRound(Competition a, Competition b) {
        return sameDivision(a.getDivision(), b.getDivision()) && a.getType() == b.getType()
                && a.getApparatus() == b.getApparatus() && Objects.equals(a.getRound(), b.getRound())
                && Objects.equals(a.getPart(), b.getPart());
    }

    private static boolean sameDivision(EventDivision a, EventDivision b) {
        return a == b || a != null && b != null && a.getId() != null && a.getId().equals(b.getId());
    }

    /** The combined rankings among {@code rankings} that rank the same parts as {@code combined}, itself included. */
    public static List<Ranking> together(Ranking combined, Collection<Ranking> rankings) {
        return rankings.stream()
                .filter(other -> isCombined(other) && other.getCompetitions().equals(combined.getCompetitions()))
                .toList();
    }

    /** The combined rankings among {@code rankings} that rank this part. */
    public static List<Ranking> combinedOf(Competition part, Collection<Ranking> rankings) {
        return rankings.stream()
                .filter(ranking -> isCombined(ranking) && ranking.getCompetitions().contains(part))
                .toList();
    }

    /**
     * The ranking that stands for its combined standings, listed as their page: of those ranking the same
     * parts, the all-around, else the team, else the first apparatus in Olympic order.
     */
    public static boolean isLead(Ranking combined, Collection<Ranking> rankings) {
        return lead(together(combined, rankings)).map(lead -> lead.getId().equals(combined.getId())).orElse(false);
    }

    private static Optional<Ranking> lead(List<Ranking> together) {
        return together.stream().min(Comparator.comparingInt((Ranking ranking) -> LEAD_ORDER.indexOf(ranking.getType()))
                .thenComparingInt(ranking -> apparatusIndex(ranking))
                .thenComparing(Ranking::getId));
    }

    private static int apparatusIndex(Ranking ranking) {
        Apparatus apparatus = ranking.getApparatus();
        return apparatus == null ? -1 : CompetitionNaming.apparatusOrder(ranking.getDiscipline()).indexOf(apparatus);
    }

    /** The parts a combined ranking ranks, in order. */
    public static List<Competition> parts(Ranking combined) {
        return combined.getCompetitions().stream()
                .sorted(Comparator.comparing(Competition::getPart, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
    }

    /**
     * The split competition as a whole, for naming its combined page: its first part's type, apparatus and
     * round, with no part. Not stored.
     */
    static Competition whole(Ranking combined) {
        Competition first = parts(combined).getFirst();
        Competition whole = new Competition();
        whole.setDivision(first.getDivision());
        whole.setType(first.getType());
        whole.setApparatus(first.getApparatus());
        whole.setRound(first.getRound());
        return whole;
    }
}
