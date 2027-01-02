package doubletuck.meet.dto;

import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.dto.CompetitionResultsResponse.AllAroundRow;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusScores;
import doubletuck.meet.dto.CompetitionResultsResponse.ApparatusStandings;
import doubletuck.meet.dto.CompetitionResultsResponse.EventRef;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamRow;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A ranking page's results as published: a mixed team's qualification, or a split competition's
 * combined standings.
 *
 * @param teams              team standings, as on a competition's results
 * @param teamRankBasis      how the ranks of {@code teams} were set; null where it has none
 * @param apparatus          a mixed team's qualification: the scores counting toward the teams, each
 *                           discipline's apparatus in Olympic order (the men's, then the women's), from the
 *                           competitions the ranking ranks; otherwise empty
 * @param allAround          combined standings: the combined all-around, each row with the athlete's result in
 *                           each part; otherwise empty
 * @param allAroundRankBasis how the ranks of {@code allAround} were set; null where it has none
 * @param apparatusStandings combined standings: the combined standings on each apparatus; otherwise empty
 */
public record RankingResultsResponse(
        EventRef event,
        RankingSummaryResponse ranking,
        List<TeamRow> teams,
        @Nullable RankBasis teamRankBasis,
        List<ApparatusScores> apparatus,
        List<AllAroundRow> allAround,
        @Nullable RankBasis allAroundRankBasis,
        List<ApparatusStandings> apparatusStandings) {
}
