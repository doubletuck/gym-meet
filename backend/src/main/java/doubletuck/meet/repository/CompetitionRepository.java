package doubletuck.meet.repository;

import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Event;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompetitionRepository extends JpaRepository<Competition, Long> {

    /** A null apparatus, round, part or match matches only a competition where it is also null. */
    Optional<Competition> findByDivisionAndTypeAndApparatusAndRoundAndPartAndMatch(EventDivision division,
            CompetitionType type, Apparatus apparatus, Integer round, Integer part, Integer match);

    @Query("select c from Competition c where c.division.event = :event")
    List<Competition> findByEvent(Event event);

    @Query("select c from Competition c where c.division.event.id = :eventId")
    List<Competition> findByEventId(Long eventId);

    /** The divisions that have competitions. */
    @Query("select distinct c.division from Competition c")
    List<EventDivision> findDivisionsWithCompetitions();

    List<Competition> findByDivision(EventDivision division);
}
