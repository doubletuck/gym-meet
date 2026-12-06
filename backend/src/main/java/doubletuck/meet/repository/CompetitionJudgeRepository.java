package doubletuck.meet.repository;

import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionJudge;
import doubletuck.meet.domain.Judge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CompetitionJudgeRepository extends JpaRepository<CompetitionJudge, Long> {

    List<CompetitionJudge> findByCompetition(Competition competition);

    List<CompetitionJudge> findByCompetitionId(Long competitionId);

    List<CompetitionJudge> findByJudge(Judge judge);

    void deleteByCompetition(Competition competition);
}
