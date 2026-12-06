package doubletuck.meet.repository;

import doubletuck.meet.domain.Judge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface JudgeRepository extends JpaRepository<Judge, Long> {

    /** Names are compared as stored, after {@link doubletuck.meet.domain.PersonName#normalize}. */
    Optional<Judge> findBySurnameAndGivenName(String surname, String givenName);

    Optional<Judge> findByFigJudgeId(String figJudgeId);
}
