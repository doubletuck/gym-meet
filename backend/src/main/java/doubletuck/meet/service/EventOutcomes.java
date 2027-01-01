package doubletuck.meet.service;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.dto.EventDetailResponse.CompetitionOutcome;
import doubletuck.meet.dto.EventDetailResponse.Participation;
import doubletuck.meet.dto.EventDetailResponse.Placing;
import doubletuck.meet.dto.EventDetailResponse.RankingOutcome;
import doubletuck.meet.dto.EventDetailResponse.Standing;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** What an event's competitions decided, and who competed in them, as its page summarises them. */
public final class EventOutcomes {

    private static final List<RankingType> TYPE_ORDER = List.of(RankingType.TEAM, RankingType.AA,
            RankingType.APPARATUS);

    private final List<Competition> competitions;
    private final List<Ranking> rankings;
    private final Map<Long, List<Score>> scoresByCompetition;
    private final Map<Long, List<Placing>> placingsByRanking;
    private final Map<Long, List<TeamResult>> teamResultsByRanking;

    /**
     * @param competitions     the event's competitions
     * @param rankings         the event's rankings
     * @param scores           the event's scores
     * @param teamResults      the results of the event's team rankings
     * @param allAroundResults the results of its final and qualifying all-around rankings
     * @param apparatusResults the results of its final and qualifying apparatus rankings
     */
    public EventOutcomes(Collection<Competition> competitions, Collection<Ranking> rankings,
            Collection<Score> scores, Collection<TeamResult> teamResults,
            Collection<AllAroundResult> allAroundResults, Collection<ApparatusResult> apparatusResults) {
        this.competitions = List.copyOf(competitions);
        this.rankings = List.copyOf(rankings);
        this.scoresByCompetition = scores.stream()
                .collect(Collectors.groupingBy(score -> score.getCompetition().getId()));
        this.teamResultsByRanking = teamResults.stream()
                .collect(Collectors.groupingBy(result -> result.getRanking().getId()));
        this.placingsByRanking = Stream.of(
                        teamResults.stream().map(result -> placed(result.getRanking(), result.getRank(),
                                result.getRankStatus(), () -> teamPlacing(result))),
                        allAroundResults.stream().map(result -> placed(result.getRanking(), result.getRank(),
                                result.getRankStatus(), () -> athletePlacing(result.getRank(), result.getMedal(),
                                        result.getEntrant(), result.getTotalScore()))),
                        apparatusResults.stream().map(result -> placed(result.getRanking(), result.getRank(),
                                result.getRankStatus(), () -> athletePlacing(result.getRank(), result.getMedal(),
                                        result.getEntrant(), result.getTotalScore()))))
                .flatMap(stream -> stream)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(Placed::rankingId,
                        Collectors.mapping(Placed::placing, Collectors.toList())));
    }

    private record Placed(Long rankingId, Placing placing) {
    }

    // Hors concours results can carry the rank they'd have had; they win nothing
    private static @Nullable Placed placed(Ranking ranking, @Nullable Integer rank, @Nullable RankStatus status,
            Supplier<Placing> placing) {
        return rank == null || status == RankStatus.HORS_CONCOURS ? null : new Placed(ranking.getId(), placing.get());
    }

    private static Placing teamPlacing(TeamResult result) {
        return new Placing(result.getRank(), result.getMedal(), null, result.getTeam().getName(), result.getTeam().getNoc(),
                result.getTotalScore());
    }

    private static Placing athletePlacing(Integer rank, @Nullable Medal medal, DivisionEntrant entrant,
            @Nullable Double total) {
        return new Placing(rank, medal, CompetitionResultsService.athlete(entrant), null, entrant.getNoc(), total);
    }

    public CompetitionOutcome of(Competition competition) {
        List<Ranking> own = CompetitionNaming.own(rankings, competition);
        List<Score> scores = scoresByCompetition.getOrDefault(competition.getId(), List.of());
        // A match is placed by the ranking of its round's matches: only its own teams' places
        Set<String> teams = scores.stream().map(score -> score.getEntrant().getNoc()).collect(Collectors.toSet());
        Predicate<Placing> inMatch = placing -> competition.getMatch() == null || teams.contains(placing.noc());
        return new CompetitionOutcome(competition.getId(),
                participation(scores, competition.getMatch() == null ? teamsOf(own) : teams.size()),
                standings(competition.getDiscipline(), competition.getApparatus(), own, inMatch));
    }

    /**
     * What a ranking page decided: for a split competition's combined standings, those of all its combined
     * rankings, and who competed in its parts; for a mixed team's qualification, its leader, and no
     * participation of its own (its gymnasts competed in the men's and women's Competition I).
     */
    public RankingOutcome of(Ranking page) {
        if (!SplitRound.isCombined(page)) {
            return new RankingOutcome(page.getId(), null, standings(page.getDiscipline(), null, List.of(page),
                    placing -> true));
        }
        List<Ranking> together = SplitRound.together(page, rankings);
        List<Score> scores = page.getCompetitions().stream()
                .flatMap(part -> scoresByCompetition.getOrDefault(part.getId(), List.of()).stream())
                .toList();
        return new RankingOutcome(page.getId(), participation(scores, teamsOf(together)),
                standings(page.getDiscipline(), null, together, placing -> true));
    }

    /**
     * Who competed across the competitions of one division (and the teams in its rankings).
     *
     * @param counted the scores of other divisions' competitions that counted toward its teams (a mixed team's
     *                qualification): their gymnasts and nations took part in this division, but their routines
     *                are the other divisions'
     */
    public Participation division(Collection<Competition> division, Collection<Ranking> divisionRankings,
            Collection<Score> counted) {
        List<Score> scores = division.stream()
                .flatMap(competition -> scoresByCompetition.getOrDefault(competition.getId(), List.of()).stream())
                .toList();
        Set<Long> teams = divisionRankings.stream()
                .filter(ranking -> ranking.getType() == RankingType.TEAM)
                .flatMap(ranking -> teamResultsByRanking.getOrDefault(ranking.getId(), List.of()).stream())
                .map(result -> result.getTeam().getId())
                .collect(Collectors.toSet());
        Participation own = participation(scores, teams.size());
        if (counted.isEmpty()) {
            return own;
        }
        Participation together = participation(Stream.concat(scores.stream(), counted.stream()).toList(),
                teams.size());
        return new Participation(together.athletes(), together.nations(), own.teams(), own.routines());
    }

    private int teamsOf(List<Ranking> own) {
        return CompetitionNaming.preferred(own, RankingType.TEAM)
                .map(ranking -> teamResultsByRanking.getOrDefault(ranking.getId(), List.of()).size())
                .orElse(0);
    }

    private static Participation participation(Collection<Score> scores, int teams) {
        Set<Long> athletes = new HashSet<>();
        Set<String> nations = new HashSet<>();
        int routines = 0;
        for (Score score : scores) {
            int completed = (completed(score.getRoutine()) ? 1 : 0) + (completed(score.getSecondRoutine()) ? 1 : 0);
            if (completed > 0) {
                // Not the entrant: a gymnast in two divisions of a meet is two
                athletes.add(score.getEntrant().getAthlete().getId());
                nations.add(score.getEntrant().getNoc());
                routines += completed;
            }
        }
        return new Participation(athletes.size(), nations.size(), teams, routines);
    }

    private static boolean completed(@Nullable Routine routine) {
        return routine != null && routine.getStatus() == ScoreStatus.COMPLETED;
    }

    /** @param apparatus the competition's, at an apparatus-format meet's qualification; otherwise null */
    private List<Standing> standings(Discipline discipline, @Nullable Apparatus apparatus, List<Ranking> own,
            Predicate<Placing> shown) {
        List<Standing> standings = new ArrayList<>();
        own.stream()
                .filter(ranking -> ranking.getPurpose() == RankingPurpose.FINAL)
                .sorted(byTypeAndApparatus(discipline))
                .map(ranking -> podium(ranking, shown))
                .forEach(standings::add);
        if (own.stream().anyMatch(ranking -> ranking.getPurpose() == RankingPurpose.QUALIFYING)) {
            List<Ranking> qualifying = own.stream()
                    .filter(ranking -> ranking.getPurpose() == RankingPurpose.QUALIFYING)
                    .toList();
            Stream.of(RankingType.TEAM, RankingType.AA)
                    .map(type -> CompetitionNaming.preferred(qualifying, type))
                    .flatMap(Optional::stream)
                    .map(ranking -> leaders(ranking, shown))
                    .forEach(standings::add);
            // A championship qualifies to every apparatus final at once; only an apparatus-format
            // meet's qualification, one competition per apparatus, has a single apparatus leader
            if (apparatus != null) {
                CompetitionNaming.preferred(qualifying, RankingType.APPARATUS)
                        .map(ranking -> leaders(ranking, shown))
                        .ifPresent(standings::add);
            }
        }
        return standings.stream().filter(standing -> !standing.placings().isEmpty()).toList();
    }

    private static Comparator<Ranking> byTypeAndApparatus(Discipline discipline) {
        List<Apparatus> order = CompetitionNaming.apparatusOrder(discipline);
        return Comparator.comparingInt((Ranking ranking) -> TYPE_ORDER.indexOf(ranking.getType()))
                .thenComparingInt(ranking -> ranking.getApparatus() == null ? -1
                        : order.indexOf(ranking.getApparatus()));
    }

    /** A final ranking's medallists among those shown, in the order of their medals. */
    private Standing podium(Ranking ranking, Predicate<Placing> shown) {
        return standing(ranking, placingsByRanking.getOrDefault(ranking.getId(), List.of()).stream()
                .filter(shown).filter(placing -> placing.medal() != null));
    }

    /** The leaders of a qualifying ranking among those shown; a match's leader is its best team. */
    private Standing leaders(Ranking ranking, Predicate<Placing> shown) {
        List<Placing> all = placingsByRanking.getOrDefault(ranking.getId(), List.of());
        List<Placing> candidates = all.stream().filter(shown).toList();
        int first = candidates.size() < all.size()
                ? candidates.stream().mapToInt(Placing::rank).min().orElse(1) : 1;
        return standing(ranking, candidates.stream().filter(placing -> placing.rank() <= first));
    }

    // Medals never go against the ranks, so the order of the ranks is the medals' too
    private static Standing standing(Ranking ranking, Stream<Placing> placings) {
        return new Standing(ranking.getType(), ranking.getApparatus(), ranking.getPurpose(), placings
                .sorted(Comparator.comparingInt(Placing::rank)
                        .thenComparing(Placing::score, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(EventOutcomes::nameOf))
                .toList());
    }

    private static String nameOf(Placing placing) {
        return placing.athlete() != null ? placing.athlete().surname() + " " + placing.athlete().givenName()
                : Objects.requireNonNullElse(placing.team(), "");
    }
}
