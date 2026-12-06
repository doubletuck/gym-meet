package doubletuck.meet.repository;

import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.Team;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByDivisionAndName(EventDivision division, String name);

    List<Team> findByDivision(EventDivision division);
}
