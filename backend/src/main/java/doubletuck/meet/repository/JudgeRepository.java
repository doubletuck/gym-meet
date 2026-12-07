package doubletuck.meet.repository;

import doubletuck.meet.domain.Judge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JudgeRepository extends JpaRepository<Judge, Long> {

    /**
     * An official who isn't a FIG judge, by name and NOC (a null NOC finds one printed with none). Names
     * are compared as stored, after {@link doubletuck.meet.domain.PersonName#normalize}.
     */
    Optional<Judge> findByFigJudgeIdIsNullAndSurnameAndGivenNameAndNoc(String surname, String givenName, String noc);

    Optional<Judge> findByFigJudgeId(String figJudgeId);
}
