package doubletuck.meet.service;

import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.dto.CompetitionSummaryResponse;
import doubletuck.meet.dto.CompetitionSummaryResponse.RankingPurposes;
import doubletuck.meet.service.CompetitionNaming.Names;
import doubletuck.meet.service.CompetitionNaming.Stage;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;

/** The competitions of one event as the API lists them, named from the event's rankings. */
public final class CompetitionSummaries {

    private final Map<Competition, RankingPurposes> purposes;
    private final Map<Competition, Names> names;
    private final Map<Competition, Stage> stages;

    /**
     * @param competitions the event's competitions
     * @param rankings     the event's rankings
     */
    public CompetitionSummaries(Collection<Competition> competitions, Collection<Ranking> rankings) {
        this.purposes = CompetitionNaming.purposes(competitions, rankings);
        this.names = CompetitionNaming.names(competitions, rankings, purposes);
        this.stages = CompetitionNaming.stages(competitions);
    }

    /** The name of the stage the competition is, where the source names it. */
    public @Nullable String stageName(Competition competition) {
        return stages.get(competition).name();
    }

    public CompetitionSummaryResponse of(Competition competition) {
        LocalDate endDate = competition.getEndDate().isAfter(competition.getStartDate()) ? competition.getEndDate()
                : null;
        Names name = names.get(competition);
        Stage stage = stages.get(competition);
        return new CompetitionSummaryResponse(competition.getId(), name.slug(), name.name(), name.shortName(),
                competition.getDiscipline(), competition.getAgeCategory(), competition.getType(),
                competition.getApparatus(), competition.getRound(), competition.getPart(),
                competition.getMatch(), stage.name(), stage.matchName(), purposes.get(competition), competition.getStartDate(), endDate);
    }
}
