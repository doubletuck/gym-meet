package doubletuck.meet.dto;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

/**
 * A ranking listed as a page of its own: one with no competition of its own in its division (a mixed
 * team's qualification, which ranks the men's and women's Competition I), or a split competition's
 * combined standings, which rank all its parts (the US Championships' two-day all-around). A split
 * competition's combined rankings share one page, listed by its all-around ranking (else its team
 * ranking, else its first apparatus ranking).
 *
 * @param slug      unique within the event, discipline and age category with its competitions: a mixed
 *                  team's {@code qualification} or {@code final}; combined standings are named as a
 *                  competition is, from their rankings ({@code all-around-and-apparatus-final}), and their
 *                  parts add {@code -part-1}, {@code -part-2}
 * @param name      "Qualification" or "Final"; combined standings' as a competition's, "All-Around and
 *                  Apparatus Final"
 * @param type      the listed ranking's type
 * @param purpose   the listed ranking's purpose
 * @param startDate the first day of the competitions it ranks
 * @param endDate   their last day, when that is after the first
 */
public record RankingSummaryResponse(
        Long id,
        String slug,
        String name,
        Discipline discipline,
        AgeCategory ageCategory,
        RankingType type,
        RankingPurpose purpose,
        LocalDate startDate,
        @Nullable LocalDate endDate) {
}
