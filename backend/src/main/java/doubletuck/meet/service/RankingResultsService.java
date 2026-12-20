package doubletuck.meet.service;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.TeamContributionRole;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.domain.TeamScoreRole;
import doubletuck.meet.dto.CompetitionResultsResponse.AllAroundRow;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusScores;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusStandings;
import doubletuck.meet.dto.CompetitionResultsResponse.EventRef;
import doubletuck.meet.dto.CompetitionResultsResponse.ScoreRow;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamRow;
import doubletuck.meet.dto.RankingResultsResponse;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.CompetitionNaming.ApparatusColumn;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Rebuilds the page of a ranking listed on its own: a mixed team's qualification (its team standings
 * and the scores that counted toward them), or a split competition's combined standings (its combined
 * all-around, with each part's result, and its combined apparatus standings), ranked as published.
 */
@Service
@Transactional(readOnly = true)
public class RankingResultsService {

    private final RankingRepository rankingRepository;
    private final TeamResultRepository teamResultRepository;
    private final TeamResultScoreRepository teamResultScoreRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final ApparatusResultRepository apparatusResultRepository;
    private final ScoreRepository scoreRepository;

    public RankingResultsService(RankingRepository rankingRepository, TeamResultRepository teamResultRepository,
            TeamResultScoreRepository teamResultScoreRepository, AllAroundResultRepository allAroundResultRepository,
            ApparatusResultRepository apparatusResultRepository, ScoreRepository scoreRepository) {
        this.rankingRepository = rankingRepository;
        this.teamResultRepository = teamResultRepository;
        this.teamResultScoreRepository = teamResultScoreRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.apparatusResultRepository = apparatusResultRepository;
        this.scoreRepository = scoreRepository;
    }

    /** Empty when there's no such ranking, or it isn't a page of its own. */
    public Optional<RankingResultsResponse> findResults(Long rankingId) {
        return rankingRepository.findById(rankingId).flatMap(ranking -> {
            List<Ranking> division = rankingRepository.findByDivision(ranking.getDivision());
            return RankingSummaries.isOwnPage(ranking, division)
                    ? Optional.of(SplitRound.isCombined(ranking) ? combined(ranking, division) : otherDivisions(ranking,
                            division))
                    : Optional.empty();
        });
    }

    private RankingResultsResponse otherDivisions(Ranking ranking, List<Ranking> division) {
        List<ApparatusColumn> columns = CompetitionNaming.columns(ranking.getDiscipline());
        Map<TeamResult, List<TeamResultScore>> links = links(List.of(ranking));
        // No apparatus placings of its own: a counting score's placing is its competition's
        ApparatusRanks noRanks = new ApparatusRanks(CompetitionType.C1, List.of());
        List<Score> counting = links.values().stream().flatMap(List::stream)
                .filter(link -> link.getRole() == TeamContributionRole.COUNTING)
                .map(TeamResultScore::getScore)
                .distinct()
                .toList();
        List<ApparatusScores> apparatus = columns.stream()
                .map(column -> new ApparatusScores(column.discipline(), column.apparatus(), counting.stream()
                        .filter(score -> CompetitionResultsService.isIn(score, column))
                        .map(score -> CompetitionResultsService.scoreRow(score, noRanks, TeamScoreRole.COUNTING))
                        .sorted(Comparator.comparing(ScoreRow::total, Comparator.nullsLast(Comparator.reverseOrder()))
                                .thenComparing(row -> row.athlete().surname()))
                        .toList()))
                .filter(list -> !list.scores().isEmpty())
                .toList();
        return new RankingResultsResponse(eventRef(ranking), RankingSummaries.of(ranking, division),
                teams(ranking, links, columns), apparatus, List.of(), List.of());
    }

    private RankingResultsResponse combined(Ranking lead, List<Ranking> division) {
        List<Ranking> together = SplitRound.together(lead, division);
        List<ApparatusColumn> columns = CompetitionNaming.columns(lead.getDiscipline());
        List<Apparatus> order = CompetitionNaming.apparatusOrder(lead.getDiscipline());
        // A ranking of a round's matches (the DTB's final, the Swiss Cup's knockout) has no parts
        List<CompetitionResultsService.Part> parts = SplitRound.parts(lead).stream()
                .filter(part -> part.getPart() != null)
                .map(part -> new CompetitionResultsService.Part(part.getPart(),
                        scoreRepository.findResultsByCompetition(part), partAllAround(part, division)))
                .toList();

        List<TeamRow> teams = CompetitionNaming.preferred(together, RankingType.TEAM)
                .map(team -> teams(team, links(List.of(team)), columns))
                .orElse(List.of());
        List<AllAroundRow> allAround = CompetitionNaming.preferred(together, RankingType.AA)
                .map(allAroundResultRepository::findResultsByRanking).orElse(List.of()).stream()
                .sorted(CompetitionResultsService.byRank(AllAroundResult::getRank, AllAroundResult::getTotalScore,
                        result -> CompetitionResultsService.athlete(result.getEntrant())))
                .map(result -> CompetitionResultsService.allAroundRow(result, List.of(), parts, order))
                .toList();
        List<Ranking> apparatusRankings = together.stream()
                .filter(ranking -> ranking.getType() == RankingType.APPARATUS).toList();
        List<ApparatusResult> apparatusResults = apparatusRankings.isEmpty() ? List.of()
                : apparatusResultRepository.findResultsByRankingIn(apparatusRankings);
        List<ApparatusStandings> apparatusStandings = order.stream()
                .map(app -> new ApparatusStandings(app, apparatusResults.stream()
                        .filter(result -> result.getRanking().getApparatus() == app)
                        .sorted(CompetitionResultsService.byRank(ApparatusResult::getRank,
                                ApparatusResult::getTotalScore,
                                result -> CompetitionResultsService.athlete(result.getEntrant())))
                        .map(result -> CompetitionResultsService.standingRow(result, app, parts))
                        .toList()))
                .filter(list -> !list.rows().isEmpty())
                .toList();
        return new RankingResultsResponse(eventRef(lead), RankingSummaries.of(lead, division), teams, List.of(),
                allAround, apparatusStandings);
    }

    // A part's own all-around standings: that day's
    private List<AllAroundResult> partAllAround(Competition part, List<Ranking> division) {
        return CompetitionNaming.preferred(CompetitionNaming.own(division, part), RankingType.AA)
                .map(allAroundResultRepository::findResultsByRanking).orElse(List.of());
    }

    private Map<TeamResult, List<TeamResultScore>> links(List<Ranking> rankings) {
        List<TeamResult> results = teamResultRepository.findByRankingIn(rankings);
        return results.isEmpty() ? Map.of() : teamResultScoreRepository.findByTeamResultIn(results).stream()
                .collect(Collectors.groupingBy(TeamResultScore::getTeamResult));
    }

    private List<TeamRow> teams(Ranking ranking, Map<TeamResult, List<TeamResultScore>> links,
            List<ApparatusColumn> columns) {
        return teamResultRepository.findByRanking(ranking).stream()
                .sorted(Comparator.comparing(TeamResult::getRank, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(result -> CompetitionResultsService.teamRow(result, links.getOrDefault(result, List.of()),
                        columns, null))
                .toList();
    }

    private static EventRef eventRef(Ranking ranking) {
        return new EventRef(ranking.getEvent().getSlug(), ranking.getEvent().getTitle());
    }
}
