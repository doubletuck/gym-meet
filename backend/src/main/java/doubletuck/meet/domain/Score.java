package doubletuck.meet.domain;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@ToString
@Entity
@Table(name = "score", uniqueConstraints = {
        @UniqueConstraint(name = "uk_score", columnNames = { "entrant_id", "competition_id", "apparatus_code" })
}, indexes = {
        @Index(name = "ix_score_competition", columnList = "competition_id")
})
public class Score extends BaseEntity {

    // The athlete's entrant in the competition's division
    @NotNull(message = "Entrant is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "entrant_id", nullable = false, foreignKey = @ForeignKey(name = "fk_score_entrant"))
    private DivisionEntrant entrant;

    @NotNull(message = "Competition is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "competition_id", nullable = false, foreignKey = @ForeignKey(name = "fk_score_competition"))
    private Competition competition;

    @NotNull(message = "Apparatus is required")
    @Column(name = "apparatus_code", nullable = false, length = 5)
    @Enumerated(EnumType.STRING)
    private Apparatus apparatus;

    @Valid
    @NotNull(message = "Routine is required")
    @Embedded
    @AttributeOverride(name = "difficultyInquiry", column = @Column(name = "difficulty_inquiry", nullable = false))
    @AttributeOverride(name = "status", column = @Column(name = "status_code", nullable = false, length = 20))
    private Routine routine;

    @Valid
    @Embedded
    @AttributeOverride(name = "difficulty", column = @Column(name = "second_difficulty"))
    @AttributeOverride(name = "difficultyInquiry", column = @Column(name = "second_difficulty_inquiry"))
    @AttributeOverride(name = "execution", column = @Column(name = "second_execution"))
    @AttributeOverride(name = "bonus", column = @Column(name = "second_bonus"))
    @AttributeOverride(name = "bonusDetail", column = @Column(name = "second_bonus_detail", columnDefinition = "json"))
    @AttributeOverride(name = "penalty", column = @Column(name = "second_penalty"))
    @AttributeOverride(name = "sjPenalty", column = @Column(name = "second_sj_penalty"))
    @AttributeOverride(name = "score", column = @Column(name = "second_score"))
    @AttributeOverride(name = "status", column = @Column(name = "second_status_code", length = 20))
    private Routine secondRoutine;

    @Column(name = "combined_bonus")
    private Double combinedBonus;

    @Column(name = "combined_sj_penalty")
    private Double combinedSjPenalty;

    // Printed by some books; the same on all of a gymnast's scores in one competition
    @Column(name = "subdivision")
    private Integer subdivision;

    // The share of a competition held in rotations that the routine was in, when the book prints it
    @Column(name = "rotation")
    private Integer rotation;

    // The gymnast's place in the order on this apparatus, when the book prints it
    @Column(name = "start_order")
    private Integer startOrder;

    @Column(name = "total_score")
    private Double totalScore;

}
