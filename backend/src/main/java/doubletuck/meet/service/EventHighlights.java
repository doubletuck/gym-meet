package doubletuck.meet.service;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Participant;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.dto.EventHighlightsResponse;
import doubletuck.meet.dto.EventHighlightsResponse.ApparatusHighlights;
import doubletuck.meet.dto.EventHighlightsResponse.DivisionHighlights;
import doubletuck.meet.dto.EventHighlightsResponse.MedalCount;
import doubletuck.meet.dto.EventHighlightsResponse.Peak;
import doubletuck.meet.dto.EventHighlightsResponse.PeakAthlete;
import doubletuck.meet.dto.EventHighlightsResponse.Spread;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** An event's medal table and best routines. */
public final class EventHighlights {

    /** Below this many routines a spread lists its values: quartiles of a handful say little. */
    static final int SMALL_FIELD = 20;

    private EventHighlights() {
    }

    private record DivisionKey(Discipline discipline, AgeCategory ageCategory) {
    }

    /** One routine: a score's first routine or its second vault. */
    private record Performed(Participant participant, Apparatus apparatus, Routine routine, boolean first,
            CompetitionType type, AgeCategory ageCategory) {
    }

    /**
     * @param scores           the event's scores
     * @param teamResults      the results of its final team rankings
     * @param allAroundResults the results of its final all-around rankings
     * @param apparatusResults the results of its final apparatus rankings
     */
    public static EventHighlightsResponse of(Collection<Score> scores, Collection<TeamResult> teamResults,
            Collection<AllAroundResult> allAroundResults, Collection<ApparatusResult> apparatusResults) {
        Map<DivisionKey, Map<String, int[]>> medals = new LinkedHashMap<>();
        teamResults.forEach(result -> medal(medals, result.getRanking(), result.getRank(), result.getRankStatus(),
                Objects.requireNonNullElse(result.getTeam().getNoc(), result.getTeam().getName())));
        allAroundResults.forEach(result -> medal(medals, result.getRanking(), result.getRank(),
                result.getRankStatus(), result.getParticipant().getNoc()));
        apparatusResults.forEach(result -> medal(medals, result.getRanking(), result.getRank(),
                result.getRankStatus(), result.getParticipant().getNoc()));

        // A mixed competition's routines count toward their gymnasts' own discipline
        Map<DivisionKey, List<Performed>> routines = scores.stream()
                .flatMap(score -> {
                    Participant participant = score.getParticipant();
                    CompetitionType type = score.getCompetition().getType();
                    AgeCategory ageCategory = score.getCompetition().getAgeCategory();
                    return Stream.of(
                            new Performed(participant, score.getApparatus(), score.getRoutine(), true, type,
                                    ageCategory),
                            score.getSecondRoutine() == null ? null
                                    : new Performed(participant, score.getApparatus(), score.getSecondRoutine(),
                                            false, type, ageCategory));
                })
                .filter(performed -> performed != null && performed.routine().getStatus() == ScoreStatus.COMPLETED)
                .collect(Collectors.groupingBy(performed -> new DivisionKey(
                                performed.participant().getAthlete().getDiscipline(), performed.ageCategory()),
                        Collectors.toList()));

        TreeSet<DivisionKey> keys = new TreeSet<>(Comparator.comparing(DivisionKey::discipline)
                .thenComparing(DivisionKey::ageCategory));
        keys.addAll(medals.keySet());
        keys.addAll(routines.keySet());
        return new EventHighlightsResponse(keys.stream()
                .map(key -> new DivisionHighlights(key.discipline(), key.ageCategory(),
                        medalTable(medals.getOrDefault(key, Map.of())),
                        apparatus(key.discipline(), routines.getOrDefault(key, List.of()))))
                .toList());
    }

    // A medal is a top-three place in a final ranking; hors concours results win nothing
    private static void medal(Map<DivisionKey, Map<String, int[]>> medals, Ranking ranking, @Nullable Integer rank,
            @Nullable RankStatus status, String noc) {
        if (rank == null || rank < 1 || rank > 3 || status == RankStatus.HORS_CONCOURS) {
            return;
        }
        medals.computeIfAbsent(new DivisionKey(ranking.getDiscipline(), ranking.getAgeCategory()),
                        key -> new LinkedHashMap<>())
                .computeIfAbsent(noc, key -> new int[3])[rank - 1]++;
    }

    private static List<MedalCount> medalTable(Map<String, int[]> counts) {
        return counts.entrySet().stream()
                .map(entry -> new MedalCount(entry.getKey(), entry.getValue()[0], entry.getValue()[1],
                        entry.getValue()[2]))
                .sorted(Comparator.comparingInt(MedalCount::gold).reversed()
                        .thenComparing(Comparator.comparingInt(MedalCount::silver).reversed())
                        .thenComparing(Comparator.comparingInt(MedalCount::bronze).reversed())
                        .thenComparing(MedalCount::noc))
                .toList();
    }

    private static List<ApparatusHighlights> apparatus(Discipline discipline, List<Performed> routines) {
        List<ApparatusHighlights> highlights = new ArrayList<>();
        for (Apparatus apparatus : CompetitionNaming.apparatusOrder(discipline)) {
            List<Performed> on = routines.stream().filter(performed -> performed.apparatus() == apparatus).toList();
            if (on.isEmpty()) {
                continue;
            }
            List<Performed> field = on.stream()
                    .filter(performed -> performed.first() && performed.type() == CompetitionType.C1)
                    .toList();
            highlights.add(new ApparatusHighlights(apparatus,
                    peak(on, Routine::getScore), peak(on, Routine::getDifficulty), peak(on, Routine::getExecution),
                    spread(field, Routine::getDifficulty), spread(field, Routine::getExecution)));
        }
        return highlights;
    }

    private static @Nullable Peak peak(List<Performed> routines, Function<Routine, @Nullable Double> value) {
        Double best = routines.stream().map(performed -> value.apply(performed.routine()))
                .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
        if (best == null) {
            return null;
        }
        Map<Long, PeakAthlete> athletes = new LinkedHashMap<>();
        routines.stream()
                .filter(performed -> best.equals(value.apply(performed.routine())))
                .map(Performed::participant)
                .sorted(Comparator.comparing((Participant participant) -> participant.getAthlete().getSurname())
                        .thenComparing(participant -> participant.getAthlete().getGivenName()))
                .forEach(participant -> athletes.putIfAbsent(participant.getAthlete().getId(),
                        new PeakAthlete(CompetitionResultsService.athlete(participant), participant.getNoc())));
        return new Peak(best, List.copyOf(athletes.values()));
    }

    static @Nullable Spread spread(List<Performed> routines, Function<Routine, @Nullable Double> value) {
        return spread(routines.stream().map(performed -> value.apply(performed.routine())).toList());
    }

    static @Nullable Spread spread(List<@Nullable Double> values) {
        List<Double> sorted = values.stream().filter(Objects::nonNull).sorted().toList();
        if (sorted.isEmpty()) {
            return null;
        }
        return new Spread(sorted.size(), sorted.getFirst(), quantile(sorted, 0.25), quantile(sorted, 0.5),
                quantile(sorted, 0.75), sorted.getLast(), sorted.size() < SMALL_FIELD ? sorted : null);
    }

    private static double quantile(List<Double> sorted, double p) {
        double position = p * (sorted.size() - 1);
        int below = (int) Math.floor(position);
        int above = Math.min(below + 1, sorted.size() - 1);
        double value = sorted.get(below) + (sorted.get(above) - sorted.get(below)) * (position - below);
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }
}
