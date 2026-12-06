package doubletuck.meet.repository;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ScoreRepository extends JpaRepository<Score, Long> {

    Optional<Score> findByEntrantAndCompetitionAndApparatus(DivisionEntrant entrant, Competition competition,
            Apparatus apparatus);

    List<Score> findByCompetition(Competition competition);

    List<Score> findByCompetitionId(Long competitionId);

    List<Score> findByEntrant(DivisionEntrant entrant);

    boolean existsByEntrant(DivisionEntrant entrant);

    void deleteByCompetition(Competition competition);

    // Fetches each result's athlete and club with it, rather than one query per athlete
    @Query("select r from Score r join fetch r.entrant p join fetch p.athlete left join fetch p.club "
            + "where r.competition = :competition")
    List<Score> findResultsByCompetition(Competition competition);

    @Query("select r from Score r join fetch r.entrant p join fetch p.athlete left join fetch p.club "
            + "join fetch r.competition c where c.division.event = :event")
    List<Score> findResultsByEvent(Event event);
}
