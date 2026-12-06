package doubletuck.meet.repository;

import doubletuck.meet.domain.Athlete;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.EventDivision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface DivisionEntrantRepository extends JpaRepository<DivisionEntrant, Long> {

    Optional<DivisionEntrant> findByDivisionAndAthlete(EventDivision division, Athlete athlete);

    List<DivisionEntrant> findByDivision(EventDivision division);

    List<DivisionEntrant> findByDivisionIn(Collection<EventDivision> divisions);

    List<DivisionEntrant> findByAthlete(Athlete athlete);

    @Query("select e from DivisionEntrant e join fetch e.division d join fetch d.event left join fetch e.club "
            + "where e.athlete in :athletes")
    List<DivisionEntrant> findWithEventByAthleteIn(Collection<Athlete> athletes);

    @Query("select distinct new doubletuck.meet.repository.NocAthlete(e.noc, a.discipline, a.id) "
            + "from DivisionEntrant e join e.athlete a")
    List<NocAthlete> findNocAthletes();
}
