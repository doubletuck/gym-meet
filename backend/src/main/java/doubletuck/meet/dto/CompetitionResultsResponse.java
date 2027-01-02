package doubletuck.meet.dto;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.BonusDetail;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.TeamScoreRole;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * A competition's results as published. Which parts are filled depends on the
 * competition: an apparatus final has one {@code apparatus} list; a Competition I
 * at a championship has every apparatus plus {@code allAround} and {@code teams}.
 * A split competition's combined standings are a ranking page ({@link RankingResultsResponse}).
 *
 * @param apparatus  each apparatus's scores in Olympic order, ranked as published
 * @param allAround  all-around standings
 * @param teams      team standings
 * @param teamRankBasis how the ranks of {@code teams} were set; null where it has none
 * @param allAroundRankBasis how the ranks of {@code allAround} were set; null where it has none
 */
public record CompetitionResultsResponse(
        EventRef event,
        CompetitionSummaryResponse competition,
        List<ApparatusScores> apparatus,
        List<AllAroundRow> allAround,
        List<TeamRow> teams,
        @Nullable RankBasis teamRankBasis,
        @Nullable RankBasis allAroundRankBasis) {

    public record EventRef(String slug, String title) {
    }

    public record AthleteRef(Long id, String surname, String givenName) {
    }

    /**
     * @param discipline             the gymnasts' discipline: a mixed competition has a men's and a women's floor
     * @param rankBasis              how each score's {@code rank} was set; null where the scores have no ranking
     * @param qualificationRankBasis how each score's {@code qualificationRank} was set, which on vault can differ
     *                               from {@code rankBasis}; null where no ranking decides an apparatus final
     */
    public record ApparatusScores(Discipline discipline, Apparatus apparatus, List<ScoreRow> scores,
            @Nullable RankBasis rankBasis, @Nullable RankBasis qualificationRankBasis) {
    }

    /**
     * @param total   the scores counting toward the team on the discipline's apparatus
     * @param doubled the result of the score among them that the team counted twice; null where there is none
     */
    public record ApparatusTotal(Discipline discipline, Apparatus apparatus, double total,
            @Nullable Double doubled) {
    }

    /**
     * One athlete's result on one apparatus.
     *
     * @param rank               placement on the apparatus as published; for vault in
     *                           qualification, on the first vault
     * @param rankStatus         why the rank is there or missing (NOC_LIMIT: over the limit per
     *                           country); null where the source doesn't say
     * @param medal              the medal won, only where the rank is in a final ranking; not always
     *                           the rank's, since a limit per country can give it to the next athlete
     * @param club               the club the athlete entered for, where the entry list names one
     *                           (national meets)
     * @param secondRoutine      vault's second attempt, or null when only one was expected
     * @param total              the result the apparatus is decided on: for two vaults,
     *                           their published combination
     * @param qualificationRank  placement in the ranking that decides the apparatus final
     * @param teamRole           what the score does for its team: counting toward the
     *                           team's total, dropped from it, or an individual's
     * @param doubledScore       what the team's total counted, twice {@code total}, for a score that counted
     *                           twice; null otherwise
     */
    public record ScoreRow(
            @Nullable Integer rank,
            @Nullable RankStatus rankStatus,
            @Nullable Medal medal,
            @Nullable String bib,
            AthleteRef athlete,
            String noc,
            @Nullable String club,
            Routine routine,
            @Nullable Routine secondRoutine,
            @Nullable Double combinedBonus,
            @Nullable Double total,
            @Nullable Integer qualificationRank,
            @Nullable QualificationResult qualification,
            TeamScoreRole teamRole,
            @Nullable Double doubledScore) {
    }

    /** @param difficultyInquiry the D score was under inquiry, printed with a leading "!" */
    public record Routine(
            ScoreStatus status,
            @Nullable Double difficulty,
            boolean difficultyInquiry,
            @Nullable Double execution,
            @Nullable Double bonus,
            @Nullable List<BonusDetail> bonusDetail,
            @Nullable Double penalty,
            @Nullable Double sjPenalty,
            @Nullable Double score) {
    }

    /**
     * @param club            as on {@link ScoreRow}
     * @param sjPenalty       a penalty on the result as a whole (negative), already deducted from the total
     * @param rankStatus      why the result has a rank, or why it has none
     * @param medal           as on {@link ScoreRow}
     * @param apparatusScores each apparatus's score in this competition, for those the athlete scored on; in
     *                        combined standings, the sum of the parts' scores, where the athlete competed in
     *                        every part
     * @param parts           in combined standings, the athlete's result in each part; otherwise empty
     */
    public record AllAroundRow(
            @Nullable Integer rank,
            RankStatus rankStatus,
            @Nullable Medal medal,
            @Nullable String bib,
            AthleteRef athlete,
            String noc,
            @Nullable String club,
            @Nullable Double total,
            @Nullable Double sjPenalty,
            @Nullable QualificationResult qualification,
            Map<Apparatus, Double> apparatusScores,
            List<PartResult> parts) {
    }

    public record PartResult(int part, @Nullable Double total, Map<Apparatus, Double> apparatusScores) {
    }

    /**
     * @param team            the team's name: its NOC for a country's team, the organiser's for one of a
     *                        NOC's several teams ({@code CAN 1}, {@code CAN 2} at the 2026 International Gymnix)
     * @param sjPenalty       a penalty on the team as a whole (negative), already deducted from the total
     * @param rankStatus      as on {@link AllAroundRow}
     * @param medal           the medal the team won, only in a final ranking
     * @param apparatusTotals each apparatus's total in Olympic order (a mixed team's: the men's, then the
     *                        women's): the sum of what its counting scores added to the team's total; for a
     *                        mixed team's qualification over the men's and women's Competition I, which counts
     *                        one score an apparatus, the best of them
     * @param nextCompetition the competition the team went on to; null where it went no further or the source
     *                        doesn't say
     * @param round           on a final round's page, the earlier elimination round that eliminated the team;
     *                        null otherwise. Its rank is the place that round printed, or null where the
     *                        round's matches were each ranked apart
     * @param stage           the stored name of the stage {@code round} is ("Knockout Round"); null where it
     *                        has none
     * @param members         the gymnasts with a score in the team's result, in bib order, each with the
     *                        scores that made up the apparatus totals and those left out of them; then a mixed
     *                        team's other members, who have none
     */
    public record TeamRow(
            @Nullable Integer rank,
            RankStatus rankStatus,
            @Nullable Medal medal,
            String noc,
            String team,
            @Nullable Double total,
            @Nullable Double sjPenalty,
            @Nullable QualificationResult qualification,
            @Nullable NextCompetition nextCompetition,
            List<ApparatusTotal> apparatusTotals,
            @Nullable Integer round,
            @Nullable String stage,
            List<TeamMember> members) {
    }

    /** A competition a team went on to, by its name and its address within the division. */
    public record NextCompetition(Long id, String slug, String name) {
    }

    /**
     * @param noc    the country the gymnast competed for
     * @param scores none for a member of a mixed team who didn't compete in the result's competition
     */
    public record TeamMember(AthleteRef athlete, String noc, List<MemberScore> scores) {
    }

    /**
     * @param score        the routine's score: for vault, the first vault
     * @param role         {@code COUNTING} or {@code DROPPED}
     * @param countedScore what the score added to the team's total where that isn't {@code score}: a score
     *                     counted twice, a two-vault result (the 2026 Swiss Cup); null otherwise
     * @param doubled      the score's result (for two vaults, their average) where {@code countedScore} is twice
     *                     it; null otherwise
     * @param rotation     the rotation it was done in, where the competition had several and the source says
     */
    public record MemberScore(Discipline discipline, Apparatus apparatus, @Nullable Double score,
            TeamScoreRole role, @Nullable Double countedScore, @Nullable Double doubled,
            @Nullable Integer rotation) {
    }

    /** @param rankBasis how the ranks of {@code rows} were set */
    public record ApparatusStandings(Apparatus apparatus, List<ApparatusStandingRow> rows,
            @Nullable RankBasis rankBasis) {
    }

    /**
     * @param rankStatus as on {@link ScoreRow}
     * @param medal      as on {@link ScoreRow}
     * @param parts      the athlete's result on the apparatus in each part of the split competition: for two
     *                   vaults, their combination
     */
    public record ApparatusStandingRow(@Nullable Integer rank, @Nullable RankStatus rankStatus, @Nullable Medal medal, @Nullable String bib,
            AthleteRef athlete, String noc, @Nullable String club, @Nullable Double total, List<PartScore> parts) {
    }

    public record PartScore(int part, @Nullable Double score) {
    }
}
