package doubletuck.meet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * One official's seat on one competition's panel. A function isn't unique within a competition by
 * apparatus alone: a Superior Jury has several {@code MEMBER}s with no apparatus, so the judge is
 * part of the key.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "competition_judge", uniqueConstraints = {
        // V1 declares this NULLS NOT DISTINCT, which JPA can't express, so that null discipline and
        // apparatus values count as equal and a duplicate is rejected
        @UniqueConstraint(name = "uk_competition_judge", columnNames = { "competition_id", "discipline_code",
                "apparatus_code", "function_code", "judge_id" })
}, indexes = {
        @Index(name = "ix_competition_judge_judge", columnList = "judge_id")
})
public class CompetitionJudge extends BaseEntity {

    @NotNull(message = "Competition is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "competition_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_competition_judge_competition"))
    @ToString.Exclude
    private Competition competition;

    @NotNull(message = "Judge is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "judge_id", nullable = false, foreignKey = @ForeignKey(name = "fk_competition_judge_judge"))
    private Judge judge;

    // The panel's discipline in a mixed competition, which has a men's and a women's panel on floor;
    // null elsewhere, where the division says it
    @Column(name = "discipline_code", length = 3)
    @Enumerated(EnumType.STRING)
    private Discipline discipline;

    // Null for a competition-wide role, such as the Superior Jury's
    @Column(name = "apparatus_code", length = 5)
    @Enumerated(EnumType.STRING)
    private Apparatus apparatus;

    @NotNull(message = "Function is required")
    @Column(name = "function_code", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private JudgeFunction function;

    // The federation or body the book credits the official to at this meet (EG, ENG); null when none
    @Size(max = 10, message = "NOC must have 10 or fewer characters")
    @Column(name = "noc", length = 10)
    private String noc;
}
