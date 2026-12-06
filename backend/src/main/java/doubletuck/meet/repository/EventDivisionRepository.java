package doubletuck.meet.repository;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EventDivisionRepository extends JpaRepository<EventDivision, Long> {

    Optional<EventDivision> findByEventAndDisciplineAndAgeCategory(Event event, Discipline discipline,
            AgeCategory ageCategory);

    List<EventDivision> findByEvent(Event event);

    List<EventDivision> findByFigEventNumber(String figEventNumber);
}
