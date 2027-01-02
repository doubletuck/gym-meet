package doubletuck.meet.service;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.TeamContributionRole;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.domain.TeamScoreRole;
import doubletuck.meet.dto.CompetitionResultsResponse;
import doubletuck.meet.dto.CompetitionResultsResponse.AllAroundRow;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusScores;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusStandingRow;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusTotal;
import doubletuck.meet.dto.CompetitionResultsResponse.AthleteRef;
import doubletuck.meet.dto.CompetitionResultsResponse.NextCompetition;
import doubletuck.meet.dto.CompetitionResultsResponse.PartResult;
import doubletuck.meet.dto.CompetitionResultsResponse.PartScore;
import doubletuck.meet.dto.CompetitionResultsResponse.ScoreRow;
import doubletuck.meet.dto.CompetitionResultsResponse.MemberScore;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamMember;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamRow;
import doubletuck.meet.dto.CompetitionSummaryResponse;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.CompetitionNaming.ApparatusColumn;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Rebuilds a competition's results page from what was imported, ranked as published: its scores,
 * and the team, all-around and combined apparatus rankings of its routines.
 */
@Service
@Transactional(readOnly = true)
public class CompetitionResultsService {

    private final CompetitionRepository competitionRepository;
    private final RankingRepository rankingRepository;
    private final ScoreRepository scoreRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final TeamResultRepository teamResultRepository;
    private final TeamResultScoreRepository teamResultScoreRepository;
    private final ApparatusResultRepository apparatusResultRepository;
    private final DivisionEntrantRepository entrantRepository;

    public CompetitionResultsService(CompetitionRepository competitionRepository, RankingRepository rankingRepository,
            ScoreRepository scoreRepository, AllAroundResultRepository allAroundResultRepository,
            TeamResultRepository teamResultRepository, TeamResultScoreRepository teamResultScoreRepository,
            ApparatusResultRepository apparatusResultRepository, DivisionEntrantRepository entrantRepository) {
        this.competitionRepository = competitionRepository;
        this.rankingRepository = rankingRepository;
        this.scoreRepository = scoreRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.teamResultRepository = teamResultRepository;
        this.teamResultScoreRepository = teamResultScoreRepository;
        this.apparatusResultRepository = apparatusResultRepository;
        this.entrantRepository = entrantRepository;
    }

    public Optional<CompetitionResultsResponse> findResults(Long competitionId) {
        return competitionRepository.findById(competitionId).map(this::results);
    }

    private CompetitionResultsResponse results(Competition competition) {
        List<Apparatus> order = CompetitionNaming.apparatusOrder(competition.getDiscipline());
        List<ApparatusColumn> columns = CompetitionNaming.columns(competition.getDiscipline());
        List<Score> scores = scoreRepository.findResultsByCompetition(competition);
        List<Ranking> rankings = CompetitionNaming.own(rankingRepository.findByCompetition(competition), competition);
        List<Competition> division = competitionRepository.findByDivision(competition.getDivision());
        CompetitionSummaries summaries = new CompetitionSummaries(division,
                rankingRepository.findByDivision(competition.getDivision()));
        TeamRows teamRows = new TeamRows(columns, summaries, mixedRoster(competition.getDivision(), entrantRepository));
        List<Ranking> apparatusRankings = rankings.stream()
                .filter(ranking -> ranking.getType() == RankingType.APPARATUS).toList();
        List<ApparatusResult> apparatusResults = apparatusRankings.isEmpty() ? List.of()
                : apparatusResultRepository.findResultsByRankingIn(apparatusRankings);
        ApparatusRanks ranks = new ApparatusRanks(competition.getType(), apparatusResults);

        Optional<Ranking> teamRanking = CompetitionNaming.preferred(rankings, RankingType.TEAM);
        List<TeamResult> teamResults = teamRanking.map(teamResultRepository::findByRanking).orElse(List.of());
        // A ranking of a round's matches: this match's teams, and only their scores here
        boolean match = teamRanking.map(SplitRound::ranksMatches).orElse(false);
        // How each score figured for its team: in the preferred team ranking where it's part of a
        // team there, otherwise in the competition's other team rankings (the qualifying standings
        // of teams not in the final)
        List<Ranking> teamRankings = rankings.stream()
                .filter(ranking -> ranking.getType() == RankingType.TEAM)
                .sorted(Comparator.comparingInt(CompetitionNaming::preference).reversed())
                .toList();
        Map<TeamResult, List<TeamResultScore>> contributions = new HashMap<>();
        Map<Long, TeamResultScore> linkByScore = new HashMap<>();
        for (Ranking ranking : teamRankings) {
            List<TeamResult> results = teamResultRepository.findByRanking(ranking);
            if (results.isEmpty()) {
                continue;
            }
            for (TeamResultScore link : teamResultScoreRepository.findByTeamResultIn(results)) {
                if (SplitRound.ranksMatches(ranking) && !link.getScore().getCompetition().equals(competition)) {
                    continue;
                }
                linkByScore.put(link.getScore().getId(), link);
                if (teamRanking.isPresent() && ranking.getId().equals(teamRanking.get().getId())) {
                    contributions.computeIfAbsent(link.getTeamResult(), result -> new ArrayList<>()).add(link);
                }
            }
        }

        List<ApparatusScores> apparatus = columns.stream()
                .map(column -> new ApparatusScores(column.discipline(), column.apparatus(), scores.stream()
                        .filter(score -> isIn(score, column))
                        .map(score -> scoreRow(score, ranks,
                                teamRole(linkByScore.get(score.getId()), teamRanking.isPresent()),
                                linkByScore.get(score.getId())))
                        .sorted(byRank(ScoreRow::rank, ScoreRow::total, ScoreRow::athlete))
                        .toList(), ranks.rankBasis(column.apparatus()),
                        ranks.qualificationRankBasis(column.apparatus())))
                .filter(list -> !list.scores().isEmpty())
                .toList();

        Optional<Ranking> allAroundRanking = CompetitionNaming.preferred(rankings, RankingType.AA);
        List<AllAroundRow> allAround = allAroundRanking
                .map(allAroundResultRepository::findResultsByRanking).orElse(List.of()).stream()
                .sorted(byRank(AllAroundResult::getRank, AllAroundResult::getTotalScore,
                        result -> athlete(result.getEntrant())))
                .map(result -> allAroundRow(result, scores, List.of(), order))
                .toList();

        List<TeamRow> teams = new ArrayList<>(teamResults.stream()
                .filter(result -> !match || contributions.containsKey(result))
                .sorted(Comparator.comparing(TeamResult::getRank, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(result -> teamRows.row(result, contributions.getOrDefault(result, List.of()), null, null))
                .toList());
        if (competition.getRound() != null && teamRanking.map(Ranking::getPurpose).orElse(null) == RankingPurpose.FINAL) {
            teams.addAll(eliminated(competition, division, teams, teamRows));
        }

        return new CompetitionResultsResponse(
                new CompetitionResultsResponse.EventRef(competition.getEvent().getSlug(),
                        competition.getEvent().getTitle()),
                summaries.of(competition), apparatus, allAround, teams,
                teamRanking.map(Ranking::getRankBasis).orElse(null),
                allAroundRanking.map(Ranking::getRankBasis).orElse(null));
    }

    /**
     * What the score did for its team in the competition's team ranking: counting or dropped
     * when linked to a team result, an individual's score when the competition ranks teams but
     * the score isn't part of one, and counting where no teams are ranked.
     */
    private static TeamScoreRole teamRole(@Nullable TeamResultScore link, boolean teamsRanked) {
        if (link != null) {
            return link.getRole() == TeamContributionRole.COUNTING ? TeamScoreRole.COUNTING : TeamScoreRole.DROPPED;
        }
        return teamsRanked ? TeamScoreRole.INDIVIDUAL : TeamScoreRole.COUNTING;
    }

    /** @param link how the score figured in its team's result; null where it isn't part of one */
    static ScoreRow scoreRow(Score score, ApparatusRanks ranks, TeamScoreRole teamRole,
            @Nullable TeamResultScore link) {
        DivisionEntrant entrant = score.getEntrant();
        return new ScoreRow(ranks.rank(score), ranks.rankStatus(score), ranks.medal(score), entrant.getBibNumber(),
                athlete(entrant), entrant.getNoc(), club(entrant), routine(score.getRoutine()), routine(score.getSecondRoutine()), score.getCombinedBonus(),
                score.getTotalScore(), ranks.qualificationRank(score), ranks.qualification(score), teamRole,
                link != null && countedTwice(link) ? link.getCountedScore() : null);
    }

    /** Whether the team counted the score's result twice, as each Swiss Cup team chooses to for one of its scores. */
    static boolean countedTwice(TeamResultScore link) {
        Double result = link.getScore().getTotalScore();
        return link.getCountedScore() != null && result != null && result != 0
                && Math.abs(link.getCountedScore() - 2 * result) < 0.0005;
    }

    static CompetitionResultsResponse.Routine routine(Routine routine) {
        if (routine == null) {
            return null;
        }
        return new CompetitionResultsResponse.Routine(routine.getStatus(), routine.getDifficulty(),
                Boolean.TRUE.equals(routine.getDifficultyInquiry()), routine.getExecution(), routine.getBonus(),
                routine.getBonusDetail(), routine.getPenalty(), routine.getSjPenalty(), routine.getScore());
    }

    /** A part of a split competition, with its scores and all-around results. */
    record Part(int number, List<Score> scores, List<AllAroundResult> allAround) {
    }

    /**
     * @param scores the scores of the competition the result ranks; none for combined standings, whose
     *               apparatus scores are the sum of the parts', where the athlete competed in every part
     * @param parts  for combined standings, the split competition's parts; otherwise none
     */
    static AllAroundRow allAroundRow(AllAroundResult result, List<Score> scores, List<Part> parts,
            List<Apparatus> order) {
        DivisionEntrant entrant = result.getEntrant();
        Map<Apparatus, Double> apparatusScores = apparatusScores(entrant, scores, order);
        List<PartResult> partResults = new ArrayList<>();
        for (Part part : parts) {
            Double total = part.allAround().stream()
                    .filter(other -> other.getEntrant().equals(entrant))
                    .map(AllAroundResult::getTotalScore)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
            Map<Apparatus, Double> partScores = apparatusScores(entrant, part.scores(), order);
            if (total != null || !partScores.isEmpty()) {
                partResults.add(new PartResult(part.number(), total, partScores));
            }
        }
        if (!parts.isEmpty() && partResults.size() == parts.size()) {
            // A combined row has no scores of its own. Its apparatus standings can't stand in: vault's
            // is the two-vault title, not the all-around's one vault a day
            for (Apparatus app : order) {
                List<Double> each = partResults.stream().map(part -> part.apparatusScores().get(app))
                        .filter(Objects::nonNull).toList();
                if (!each.isEmpty()) {
                    apparatusScores.put(app, sum(each));
                }
            }
        }
        return new AllAroundRow(result.getRank(), result.getRankStatus(), result.getMedal(), entrant.getBibNumber(),
                athlete(entrant), entrant.getNoc(), club(entrant), result.getTotalScore(), result.getSjPenalty(),
                result.getQualificationResult(), apparatusScores, partResults);
    }

    private static Map<Apparatus, Double> apparatusScores(DivisionEntrant entrant, List<Score> scores,
            List<Apparatus> order) {
        Map<Apparatus, Double> apparatusScores = new LinkedHashMap<>();
        order.forEach(app -> routineScore(entrant, app, scores)
                .ifPresent(score -> apparatusScores.put(app, score)));
        return apparatusScores;
    }

    private static Optional<Double> routineScore(DivisionEntrant entrant, Apparatus apparatus, List<Score> scores) {
        return scores.stream()
                .filter(score -> score.getEntrant().equals(entrant) && score.getApparatus() == apparatus)
                .map(score -> score.getRoutine().getScore())
                .filter(Objects::nonNull)
                .findFirst();
    }

    /** Each part's score is the result the apparatus is decided on: for two vaults, their combination. */
    static ApparatusStandingRow standingRow(ApparatusResult result, Apparatus apparatus, List<Part> parts) {
        DivisionEntrant entrant = result.getEntrant();
        List<PartScore> partScores = parts.stream()
                .flatMap(part -> part.scores().stream()
                        .filter(score -> score.getEntrant().equals(entrant)
                                && score.getApparatus() == apparatus && score.getTotalScore() != null)
                        .findFirst().stream()
                        .map(score -> new PartScore(part.number(), score.getTotalScore())))
                .toList();
        return new ApparatusStandingRow(result.getRank(), result.getRankStatus(), result.getMedal(),
                entrant.getBibNumber(), athlete(entrant), entrant.getNoc(), club(entrant), result.getTotalScore(), partScores);
    }

    /**
     * The teams a final round's earlier rounds eliminated, at the places those rounds printed: the
     * round before's, then the one before that (mixed-teams.md §5.3). Nothing is computed. A round
     * whose matches are each ranked apart (the 2026 Swiss Cup's knockout) gives its losers no place: they
     * are listed unranked, the highest total first.
     */
    private List<TeamRow> eliminated(Competition competition, List<Competition> division, List<TeamRow> shown,
            TeamRows teamRows) {
        Set<String> teams = shown.stream().map(TeamRow::team).collect(Collectors.toCollection(HashSet::new));
        List<TeamRow> rows = new ArrayList<>();
        for (int round = competition.getRound() - 1; round >= 1; round--) {
            int number = round;
            Set<Competition> inRound = division.stream()
                    .filter(earlier -> earlier.getType() == competition.getType()
                            && Objects.equals(earlier.getApparatus(), competition.getApparatus())
                            && earlier.getPart() == null && Objects.equals(earlier.getRound(), number))
                    .collect(Collectors.toSet());
            Optional<Ranking> ranking = CompetitionNaming.preferred(inRound.stream()
                    .flatMap(earlier -> rankingRepository.findByCompetition(earlier).stream())
                    .filter(candidate -> candidate.getCompetitions().equals(inRound)
                            && candidate.getDiscipline() == competition.getDiscipline())
                    .toList(), RankingType.TEAM);
            String stage = inRound.stream().map(teamRows.summaries()::stageName).filter(Objects::nonNull)
                    .findFirst().orElse(null);
            boolean placed = ranking.isPresent();
            List<TeamResult> results = placed ? teamResultRepository.findByRanking(ranking.get())
                    : matchResults(inRound);
            Map<TeamResult, List<TeamResultScore>> links = teamResultScoreRepository.findByTeamResultIn(results).stream()
                    .collect(Collectors.groupingBy(TeamResultScore::getTeamResult));
            Comparator<TeamResult> order = placed
                    ? Comparator.comparing(TeamResult::getRank, Comparator.nullsLast(Comparator.naturalOrder()))
                    : Comparator.comparing(TeamResult::getTotalScore, Comparator.nullsLast(Comparator.reverseOrder()));
            results.stream()
                    .sorted(order)
                    .filter(result -> teams.add(result.getTeam().getName()))
                    .map(result -> teamRows.row(result, links.getOrDefault(result, List.of()), number, stage))
                    .forEach(row -> rows.add(placed ? row : unplaced(row)));
        }
        return rows;
    }

    /** The team results of a round's matches, each match's from its own ranking. */
    private List<TeamResult> matchResults(Set<Competition> matches) {
        return matches.stream()
                .filter(match -> match.getMatch() != null)
                .flatMap(match -> CompetitionNaming.preferred(
                        CompetitionNaming.own(rankingRepository.findByCompetition(match), match), RankingType.TEAM).stream())
                .flatMap(ranking -> teamResultRepository.findByRanking(ranking).stream())
                .toList();
    }

    /** The row without its rank, which was its place in one match and not in the round. */
    private static TeamRow unplaced(TeamRow row) {
        return new TeamRow(null, RankStatus.UNPLACED, null, row.noc(), row.team(), row.total(), row.sjPenalty(),
                row.qualification(), row.nextCompetition(), row.apparatusTotals(), row.round(), row.stage(),
                row.members());
    }

    /** Whether the score is on the column's apparatus, by a gymnast of its discipline. */
    static boolean isIn(Score score, ApparatusColumn column) {
        return score.getApparatus() == column.apparatus()
                && score.getEntrant().getAthlete().getDiscipline() == column.discipline();
    }

    /**
     * A mixed division's members by their team's id: those designated for it, whether or not they competed.
     * None for a men's or women's division, whose team rows list only the gymnasts with a score.
     */
    static Map<Long, List<DivisionEntrant>> mixedRoster(EventDivision division, DivisionEntrantRepository entrants) {
        return division.getDiscipline() != Discipline.MIX ? Map.of() : entrants.findByDivision(division).stream()
                .filter(entrant -> entrant.getTeam() != null)
                .collect(Collectors.groupingBy(entrant -> entrant.getTeam().getId()));
    }

    /**
     * Builds the team rows of one division's page.
     *
     * @param roster from {@link #mixedRoster}
     */
    record TeamRows(List<ApparatusColumn> columns, CompetitionSummaries summaries,
            Map<Long, List<DivisionEntrant>> roster) {

        /**
         * @param round on a final round's page, the earlier round that eliminated the team; null otherwise
         * @param stage that round's stored name, where it has one
         */
        TeamRow row(TeamResult result, List<TeamResultScore> contributions, @Nullable Integer round,
                @Nullable String stage) {
            // A mixed team's qualification over the men's and women's Competition I counts one score an
            // apparatus: two gymnasts tied for it both count, and the total is that score
            boolean bestOnly = result.getRanking().getDiscipline() == Discipline.MIX
                    && RankingSummaries.ranksOtherDivisions(result.getRanking());
            List<ApparatusTotal> apparatusTotals = new ArrayList<>();
            for (ApparatusColumn column : columns) {
                List<TeamResultScore> counting = contributions.stream()
                        .filter(link -> link.getRole() == TeamContributionRole.COUNTING
                                && isIn(link.getScore(), column))
                        .toList();
                List<Double> counted = counting.stream().map(CompetitionResultsService::counted)
                        .filter(Objects::nonNull).toList();
                if (!counted.isEmpty()) {
                    apparatusTotals.add(new ApparatusTotal(column.discipline(), column.apparatus(),
                            bestOnly ? Collections.max(counted) : sum(counted),
                            counting.stream().map(CompetitionResultsService::doubled).filter(Objects::nonNull)
                                    .findFirst().orElse(null)));
                }
            }
            return new TeamRow(result.getRank(), result.getRankStatus(), result.getMedal(),
                    result.getTeam().getNoc(), result.getTeam().getName(), result.getTotalScore(),
                    result.getSjPenalty(), result.getQualificationResult(), next(result.getNextCompetition()),
                    apparatusTotals, round, stage, members(result, contributions));
        }

        private @Nullable NextCompetition next(@Nullable Competition competition) {
            if (competition == null) {
                return null;
            }
            CompetitionSummaryResponse summary = summaries.of(competition);
            return new NextCompetition(summary.id(), summary.slug(), summary.name());
        }

        /**
         * The gymnasts with a score in the result, each with theirs in the columns' order, then the mixed team's
         * other members; both in bib order.
         */
        private List<TeamMember> members(TeamResult result, List<TeamResultScore> contributions) {
            Map<DivisionEntrant, List<TeamResultScore>> byGymnast = contributions.stream()
                    .collect(Collectors.groupingBy(link -> link.getScore().getEntrant(), LinkedHashMap::new,
                            Collectors.toList()));
            // By athlete: a qualification's scores belong to their men's or women's entry, not the mixed one
            Set<Long> competed = byGymnast.keySet().stream().map(entrant -> entrant.getAthlete().getId())
                    .collect(Collectors.toSet());
            Stream<TeamMember> contributors = byGymnast.entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(BY_BIB))
                    .map(entry -> new TeamMember(athlete(entry.getKey()), entry.getKey().getNoc(), columns.stream()
                            .flatMap(column -> entry.getValue().stream()
                                    .filter(link -> isIn(link.getScore(), column))
                                    .map(link -> memberScore(link, column)))
                            .toList()));
            Stream<TeamMember> others = roster.getOrDefault(result.getTeam().getId(), List.of()).stream()
                    .filter(entrant -> !competed.contains(entrant.getAthlete().getId()))
                    .sorted(BY_BIB)
                    .map(entrant -> new TeamMember(athlete(entrant), entrant.getNoc(), List.of()));
            return Stream.concat(contributors, others).toList();
        }

        private static MemberScore memberScore(TeamResultScore link, ApparatusColumn column) {
            return new MemberScore(column.discipline(), column.apparatus(), link.getScore().getRoutine().getScore(),
                    link.getRole() == TeamContributionRole.COUNTING ? TeamScoreRole.COUNTING : TeamScoreRole.DROPPED,
                    link.getCountedScore(), doubled(link), link.getScore().getRotation());
        }
    }

    /** What a counting score added to its team's total: its counted score where one is stored, else its routine score. */
    private static @Nullable Double counted(TeamResultScore link) {
        return link.getCountedScore() != null ? link.getCountedScore() : link.getScore().getRoutine().getScore();
    }

    /** The result the team counted twice; null where it counted once. */
    private static @Nullable Double doubled(TeamResultScore link) {
        return countedTwice(link) ? link.getScore().getTotalScore() : null;
    }

    // Bibs are numbers written as text: "99" comes before "100"
    private static final Comparator<String> BIB_ORDER = Comparator.comparingInt(String::length)
            .thenComparing(Comparator.naturalOrder());

    private static final Comparator<DivisionEntrant> BY_BIB = Comparator
            .comparing(DivisionEntrant::getBibNumber, Comparator.nullsLast(BIB_ORDER))
            .thenComparing(entrant -> entrant.getAthlete().getSurname());

    // Summed in decimal: binary doubles would print 41.232000000000006
    private static double sum(List<Double> scores) {
        BigDecimal sum = scores.stream().map(BigDecimal::valueOf).reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    private static String club(DivisionEntrant entrant) {
        return entrant.getClub() == null ? null : entrant.getClub().getName();
    }

    static AthleteRef athlete(DivisionEntrant entrant) {
        return new AthleteRef(entrant.getAthlete().getId(), entrant.getAthlete().getSurname(),
                entrant.getAthlete().getGivenName());
    }

    /** As published: by rank, unranked rows (e.g. did not start) last, ordered by total then name. */
    static <T> Comparator<T> byRank(Function<T, Integer> rank, Function<T, Double> total,
            Function<T, AthleteRef> athlete) {
        return Comparator.comparing(rank, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(total, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(row -> athlete.apply(row).surname());
    }
}
