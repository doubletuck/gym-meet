package doubletuck.meet.dto;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.EntryStatus;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.dto.CompetitionResultsResponse.Routine;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.List;

/**
 * An athlete's career: their best results, then every meet they entered.
 *
 * @param birthDate          their full date of birth, where known; many athletes have only a birth year
 * @param otherNames         other spellings sources have printed, as "Given Surname"
 * @param personalBests      their best routine score on each apparatus, in Olympic order
 * @param allAroundBest      their best all-around total from a complete all-around in one competition; null
 *                           when they have none
 * @param entries            each meet they entered, newest first
 */
public record AthleteResponse(
        Long id,
        String surname,
        String givenName,
        Discipline discipline,
        @Nullable Short birthYear,
        @Nullable LocalDate birthDate,
        List<String> otherNames,
        List<PersonalBest> personalBests,
        @Nullable AllAroundBest allAroundBest,
        List<Entry> entries) {

    /** Named apart from CompetitionResultsResponse.EventRef: the API's schemas are named by simple class name. */
    public record EntryEvent(String slug, String title, String shortName, LocalDate startDate, LocalDate endDate) {
    }

    /**
     * @param routine     the routine's breakdown, as on the competition's results
     * @param vault       which of the competition's two vaults it was; null on other apparatus, or where
     *                    only one vault was expected
     * @param competition where it was scored, for a link to its results page
     */
    public record PersonalBest(Apparatus apparatus, double score, Routine routine, @Nullable Integer vault,
            EntryEvent event, CompetitionSummaryResponse competition) {
    }

    public record AllAroundBest(double total, EntryEvent event, CompetitionSummaryResponse competition) {
    }

    /**
     * @param club        the club they entered for, where the entry list names one
     * @param entryStatus a competitor, a reserve, withdrawn, or hors concours; reserves, withdrawn and hors
     *                    concours athletes usually have no competitions
     * @param competitions the competitions they have results in, in the order they're held: across their
     *                     divisions of the meet (a YOG gymnast's men's or women's, and the mixed team's)
     * @param rankings     the split competitions' combined standings they placed in
     * @param mixedTeam    the mixed team they were a member of, whether or not they competed, with
     *                     its results; null when none
     */
    public record Entry(EntryEvent event, String noc, @Nullable String club, EntryStatus entryStatus,
            List<EntryCompetition> competitions, List<EntryRanking> rankings, @Nullable EntryMixedTeam mixedTeam) {
    }

    /**
     * A split competition's combined standings, a ranking page of their own.
     *
     * @param allAround          their combined all-around result, if the standings have one
     * @param apparatusStandings their place and combined total on each apparatus
     */
    public record EntryRanking(RankingSummaryResponse ranking, @Nullable AllAroundResult allAround,
            List<ApparatusStanding> apparatusStandings) {
    }

    /** @param results its qualification, then each final round, as on their results pages */
    public record EntryMixedTeam(String noc, List<MixedTeamResult> results) {
    }

    /**
     * A mixed team's place in one of its rankings.
     *
     * @param slug    the results page's address within the mixed division, with its {@code name}
     * @param medal   the medal the team won, which its members all share; null unless in a final ranking
     */
    public record MixedTeamResult(String slug, String name, Discipline discipline, AgeCategory ageCategory,
            @Nullable Integer rank, RankStatus rankStatus, @Nullable Medal medal, @Nullable Double total,
            @Nullable QualificationResult qualification, RankingPurpose purpose) {
    }

    /**
     * @param allAround          their all-around result in the competition, if it has one
     * @param team               the result of the team they competed for, where the competition ranks teams
     * @param scores             their scores in the competition, in Olympic order
     */
    public record EntryCompetition(CompetitionSummaryResponse competition, @Nullable AllAroundResult allAround,
            @Nullable EntryTeam team, List<ApparatusScore> scores) {
    }

    /**
     * As in {@link CompetitionResultsResponse.TeamRow}, without the apparatus totals.
     *
     * @param medal   the medal won, only in a final ranking; not always the rank's, since a limit per country
     *                can give it to the next athlete
     * @param purpose what the ranking it's from is for
     */
    public record EntryTeam(String noc, @Nullable Integer rank, RankStatus rankStatus, @Nullable Medal medal, @Nullable Double total,
            @Nullable QualificationResult qualification, RankingPurpose purpose) {
    }

    /** @param medal as on {@link EntryTeam} */
    public record AllAroundResult(@Nullable Integer rank, RankStatus rankStatus, @Nullable Medal medal, @Nullable Double total,
            @Nullable QualificationResult qualification, RankingPurpose purpose) {
    }

    /** As in {@link CompetitionResultsResponse.ScoreRow}, without the athlete and the team role. */
    public record ApparatusScore(
            Apparatus apparatus,
            @Nullable Integer rank,
            @Nullable RankStatus rankStatus,
            @Nullable Medal medal,
            Routine routine,
            @Nullable Routine secondRoutine,
            @Nullable Double combinedBonus,
            @Nullable Double total,
            @Nullable Integer qualificationRank,
            @Nullable QualificationResult qualification,
            @Nullable Double doubledScore) {
    }

    public record ApparatusStanding(Apparatus apparatus, @Nullable Integer rank, @Nullable RankStatus rankStatus,
            @Nullable Medal medal,
            @Nullable Double total) {
    }
}
