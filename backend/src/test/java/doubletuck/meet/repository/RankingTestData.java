package doubletuck.meet.repository;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Athlete;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.Team;
import doubletuck.meet.domain.TestDivisions;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/** Builds and saves the rows the ranking and result repository tests share. */
@Component
class RankingTestData {

    private final EventRepository eventRepository;
    private final EventDivisionRepository divisionRepository;
    private final CompetitionRepository competitionRepository;
    private final RankingRepository rankingRepository;
    private final TeamRepository teamRepository;
    private final AthleteRepository athleteRepository;
    private final DivisionEntrantRepository entrantRepository;
    private final ScoreRepository scoreRepository;

    RankingTestData(EventRepository eventRepository, EventDivisionRepository divisionRepository,
            CompetitionRepository competitionRepository,
            RankingRepository rankingRepository, TeamRepository teamRepository, AthleteRepository athleteRepository,
            DivisionEntrantRepository entrantRepository, ScoreRepository scoreRepository) {
        this.eventRepository = eventRepository;
        this.divisionRepository = divisionRepository;
        this.competitionRepository = competitionRepository;
        this.rankingRepository = rankingRepository;
        this.teamRepository = teamRepository;
        this.athleteRepository = athleteRepository;
        this.entrantRepository = entrantRepository;
        this.scoreRepository = scoreRepository;
    }

    Event event(String slug) {
        Event event = new Event();
        event.setTitle(slug);
        event.setShortName("Test");
        event.setSlug(slug);
        event.setStartDate(LocalDate.of(2026, 4, 20));
        event.setEndDate(LocalDate.of(2026, 4, 26));
        event.setCity("Stuttgart");
        event.setCountryCode("GER");
        event.setLevel(EventLevel.CONTINENTAL_CHAMPIONSHIPS);
        return eventRepository.save(event);
    }

    /** The event's senior division of this discipline, created the first time it's asked for. */
    EventDivision division(Event event, Discipline discipline) {
        return divisionRepository.findByEventAndDisciplineAndAgeCategory(event, discipline, AgeCategory.SR)
                .orElseGet(() -> divisionRepository.save(TestDivisions.of(event, discipline, AgeCategory.SR)));
    }

    Competition competition(Event event, CompetitionType type, Discipline discipline) {
        Competition competition = new Competition();
        competition.setDivision(division(event, discipline));
        competition.setStartDate(LocalDate.of(2026, 4, 21));
        competition.setEndDate(LocalDate.of(2026, 4, 21));
        competition.setType(type);
        return competitionRepository.save(competition);
    }

    Ranking ranking(RankingType type, Apparatus apparatus, RankingPurpose purpose, Competition... competitions) {
        Ranking ranking = new Ranking();
        ranking.setDivision(competitions[0].getDivision());
        ranking.setType(type);
        ranking.setApparatus(apparatus);
        ranking.setPurpose(purpose);
        ranking.getCompetitions().addAll(List.of(competitions));
        return rankingRepository.save(ranking);
    }

    Team team(Event event, Discipline discipline, String noc) {
        Team team = new Team();
        team.setDivision(division(event, discipline));
        team.setName(noc);
        team.setNoc(noc);
        return teamRepository.save(team);
    }

    DivisionEntrant entrant(Event event, Discipline discipline, String surname, String noc) {
        Athlete athlete = new Athlete();
        athlete.setDiscipline(discipline);
        athlete.setSurname(surname);
        athlete.setGivenName("Test");
        athlete = athleteRepository.save(athlete);
        DivisionEntrant entrant = new DivisionEntrant();
        entrant.setDivision(division(event, discipline));
        entrant.setAthlete(athlete);
        entrant.setNoc(noc);
        return entrantRepository.save(entrant);
    }

    Score score(DivisionEntrant entrant, Competition competition, Apparatus apparatus, double total) {
        Routine routine = new Routine(ScoreStatus.COMPLETED);
        routine.setScore(total);
        Score score = new Score();
        score.setEntrant(entrant);
        score.setCompetition(competition);
        score.setApparatus(apparatus);
        score.setRoutine(routine);
        score.setTotalScore(total);
        return scoreRepository.save(score);
    }
}
