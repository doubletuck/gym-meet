package doubletuck.meet.service;

import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.dto.CompetitionSummaryResponse;
import doubletuck.meet.dto.EventDetailResponse;
import doubletuck.meet.dto.EventHighlightsResponse;
import doubletuck.meet.dto.EventSummaryResponse;
import doubletuck.meet.dto.RankingSummaryResponse;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.TeamContributionRole;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.EventDivisionRepository;
import doubletuck.meet.repository.EventRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Reads events for the public site. */
@Service
@Transactional(readOnly = true)
public class EventQueryService {

    private final EventRepository eventRepository;
    private final CompetitionRepository competitionRepository;
    private final EventDivisionRepository divisionRepository;
    private final RankingRepository rankingRepository;
    private final ScoreRepository scoreRepository;
    private final TeamResultRepository teamResultRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final ApparatusResultRepository apparatusResultRepository;
    private final TeamResultScoreRepository teamResultScoreRepository;

    public EventQueryService(EventRepository eventRepository, CompetitionRepository competitionRepository,
            EventDivisionRepository divisionRepository,
            RankingRepository rankingRepository, ScoreRepository scoreRepository,
            TeamResultRepository teamResultRepository, AllAroundResultRepository allAroundResultRepository,
            ApparatusResultRepository apparatusResultRepository,
            TeamResultScoreRepository teamResultScoreRepository) {
        this.eventRepository = eventRepository;
        this.competitionRepository = competitionRepository;
        this.divisionRepository = divisionRepository;
        this.rankingRepository = rankingRepository;
        this.scoreRepository = scoreRepository;
        this.teamResultRepository = teamResultRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.apparatusResultRepository = apparatusResultRepository;
        this.teamResultScoreRepository = teamResultScoreRepository;
    }

    /**
     * Events newest first, each with the divisions it has results for.
     *
     * @param year       an event starting or ending in this year, or null for any
     * @param level      or null for any
     * @param discipline an event with results in this discipline, or null for any
     */
    public List<EventSummaryResponse> findEvents(Integer year, EventLevel level, Discipline discipline) {
        Map<Long, List<EventSummaryResponse.Division>> divisions = competitionRepository
                .findDivisionsWithCompetitions().stream()
                .sorted(Comparator.comparing(EventDivision::getDiscipline).thenComparing(EventDivision::getAgeCategory))
                .collect(Collectors.groupingBy(division -> division.getEvent().getId(),
                        Collectors.mapping(d -> new EventSummaryResponse.Division(d.getDiscipline(), d.getAgeCategory()),
                                Collectors.toList())));

        return eventRepository.findAll(Sort.by(Sort.Direction.DESC, "startDate")).stream()
                .filter(event -> year == null || event.getStartDate().getYear() == year
                        || event.getEndDate().getYear() == year)
                .filter(event -> level == null || event.getLevel() == level)
                .map(event -> EventSummaryResponse.from(event, divisions.getOrDefault(event.getId(), List.of())))
                .filter(event -> discipline == null
                        || event.divisions().stream().anyMatch(d -> d.discipline() == discipline))
                .toList();
    }

    /** The years an event starts or ends in, newest first: the years {@link #findEvents} has events for. */
    public List<Integer> findYears() {
        return eventRepository.findAll().stream()
                .flatMap(event -> Stream.of(event.getStartDate().getYear(), event.getEndDate().getYear()))
                .distinct()
                .sorted(Comparator.reverseOrder())
                .toList();
    }

    public Optional<EventDetailResponse> findEvent(String slug) {
        return eventRepository.findBySlug(slug).map(this::detail);
    }

    public Optional<EventHighlightsResponse> findHighlights(String slug) {
        return eventRepository.findBySlug(slug).map(this::highlights);
    }

    private EventHighlightsResponse highlights(Event event) {
        List<Ranking> finals = rankingRepository.findWithCompetitionsByEvent(event).stream()
                .filter(ranking -> ranking.getPurpose() == RankingPurpose.FINAL)
                .toList();
        List<Ranking> teams = ofType(finals, RankingType.TEAM);
        List<Ranking> allAround = ofType(finals, RankingType.AA);
        List<Ranking> apparatus = ofType(finals, RankingType.APPARATUS);
        return EventHighlights.of(scoreRepository.findResultsByEvent(event),
                teams.isEmpty() ? List.of() : teamResultRepository.findByRankingIn(teams),
                allAround.isEmpty() ? List.of() : allAroundResultRepository.findResultsByRankingIn(allAround),
                apparatus.isEmpty() ? List.of() : apparatusResultRepository.findResultsByRankingIn(apparatus));
    }

    private static List<Ranking> ofType(List<Ranking> rankings, RankingType type) {
        return rankings.stream().filter(ranking -> ranking.getType() == type).toList();
    }

    private record DivisionKey(Discipline discipline, AgeCategory ageCategory) {

        boolean holds(Competition competition) {
            return competition.getDiscipline() == discipline && competition.getAgeCategory() == ageCategory;
        }

        boolean holds(Ranking ranking) {
            return ranking.getDiscipline() == discipline && ranking.getAgeCategory() == ageCategory;
        }
    }

    private EventDetailResponse detail(Event event) {
        List<Competition> all = competitionRepository.findByEvent(event);
        Map<DivisionKey, EventDivision> eventDivisions = divisionRepository.findByEvent(event).stream()
                .collect(Collectors.toMap(d -> new DivisionKey(d.getDiscipline(), d.getAgeCategory()), d -> d));
        List<Ranking> rankings = rankingRepository.findWithCompetitionsByEvent(event);
        CompetitionSummaries summaries = new CompetitionSummaries(all, rankings);
        EventOutcomes outcomes = outcomes(event, all, rankings);
        Map<DivisionKey, List<CompetitionSummaryResponse>> competitions = all.stream()
                .sorted(CompetitionNaming.order())
                .collect(Collectors.groupingBy(competition -> new DivisionKey(competition.getDiscipline(),
                                competition.getAgeCategory()), LinkedHashMap::new,
                        Collectors.mapping(summaries::of, Collectors.toList())));
        Map<DivisionKey, List<RankingSummaryResponse>> ownPages = RankingSummaries.ownPages(rankings).stream()
                .collect(Collectors.groupingBy(ranking -> new DivisionKey(ranking.getDiscipline(),
                                ranking.getAgeCategory()), LinkedHashMap::new,
                        Collectors.mapping(ranking -> RankingSummaries.of(ranking, rankings), Collectors.toList())));
        Map<DivisionKey, List<Ranking>> pageRankings = RankingSummaries.ownPages(rankings).stream()
                .collect(Collectors.groupingBy(ranking -> new DivisionKey(ranking.getDiscipline(),
                        ranking.getAgeCategory())));
        List<EventDetailResponse.DivisionCompetitions> divisions = Stream.concat(competitions.keySet().stream(),
                        ownPages.keySet().stream())
                .distinct()
                .sorted(Comparator.comparing(DivisionKey::discipline).thenComparing(DivisionKey::ageCategory))
                .map(key -> {
                    List<Competition> division = all.stream().filter(key::holds).sorted(CompetitionNaming.order())
                            .toList();
                    List<Ranking> divisionRankings = rankings.stream().filter(key::holds).toList();
                    EventDivision eventDivision = eventDivisions.get(key);
                    return new EventDetailResponse.DivisionCompetitions(key.discipline(), key.ageCategory(),
                            eventDivision.getTitle(), eventDivision.getFigEventNumber(),
                            eventDivision.getRules(),
                            ownPages.getOrDefault(key, List.of()), competitions.getOrDefault(key, List.of()),
                            outcomes.division(division, divisionRankings, countedElsewhere(divisionRankings)),
                            division.stream().map(outcomes::of).toList(),
                            pageRankings.getOrDefault(key, List.of()).stream().map(outcomes::of).toList());
                })
                .toList();
        return EventDetailResponse.from(event, divisions);
    }

    /** The counting scores of the teams these rankings rank on other divisions' competitions. */
    private List<Score> countedElsewhere(List<Ranking> divisionRankings) {
        List<Ranking> elsewhere = ofType(divisionRankings, RankingType.TEAM).stream()
                .filter(RankingSummaries::ranksOtherDivisions).toList();
        return elsewhere.isEmpty() ? List.of()
                : teamResultScoreRepository.findByTeamResultIn(teamResultRepository.findByRankingIn(elsewhere)).stream()
                        .filter(link -> link.getRole() == TeamContributionRole.COUNTING)
                        .map(TeamResultScore::getScore)
                        .toList();
    }

    /** Only final and qualifying rankings' results are summarised: who won, and who led qualification. */
    private EventOutcomes outcomes(Event event, List<Competition> competitions, List<Ranking> rankings) {
        List<Ranking> deciding = rankings.stream()
                .filter(ranking -> ranking.getPurpose() != RankingPurpose.INFORMATIONAL)
                .toList();
        List<Ranking> allAround = ofType(deciding, RankingType.AA);
        List<Ranking> apparatus = ofType(deciding, RankingType.APPARATUS);
        List<Ranking> teams = ofType(rankings, RankingType.TEAM);
        return new EventOutcomes(competitions, rankings, scoreRepository.findResultsByEvent(event),
                teams.isEmpty() ? List.of() : teamResultRepository.findByRankingIn(teams),
                allAround.isEmpty() ? List.of() : allAroundResultRepository.findResultsByRankingIn(allAround),
                apparatus.isEmpty() ? List.of() : apparatusResultRepository.findResultsByRankingIn(apparatus));
    }
}
