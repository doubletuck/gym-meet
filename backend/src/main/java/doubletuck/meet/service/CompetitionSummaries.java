package doubletuck.meet.service;

import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.dto.CompetitionSummaryResponse;
import doubletuck.meet.dto.CompetitionSummaryResponse.RankingPurposes;
import doubletuck.meet.service.CompetitionNaming.Names;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;

/** The competitions of one event as the API lists them, named from the event's rankings. */
public final class CompetitionSummaries {

    private final Map<Competition, RankingPurposes> purposes;
    private final Map<Competition, Names> names;

    /**
     * @param competitions the event's competitions
     * @param rankings     the event's rankings
     */
    public CompetitionSummaries(Collection<Competition> competitions, Collection<Ranking> rankings) {
        this.purposes = CompetitionNaming.purposes(competitions, rankings);
        this.names = CompetitionNaming.names(competitions, rankings, purposes);
    }

    public CompetitionSummaryResponse of(Competition competition) {
        LocalDate endDate = competition.getEndDate().isAfter(competition.getStartDate()) ? competition.getEndDate()
                : null;
        Names name = names.get(competition);
        return new CompetitionSummaryResponse(competition.getId(), name.slug(), name.name(), name.shortName(),
                competition.getDiscipline(), competition.getAgeCategory(), competition.getType(),
                competition.getApparatus(), competition.getRound(), competition.getPart(),
                purposes.get(competition), competition.getStartDate(), endDate);
    }
}
