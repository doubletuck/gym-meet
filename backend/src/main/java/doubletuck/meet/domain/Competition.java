package doubletuck.meet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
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

import java.time.LocalDate;

/**
 * Routines performed in front of judges: one of FIG's Competitions I-IV ({@link CompetitionType})
 * in one division, possibly one round, part or match of it (data-model.md §6). How the routines
 * were ranked is a {@link Ranking}'s business, not the competition's.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "competition", uniqueConstraints = {
        // V1 declares this NULLS NOT DISTINCT, which JPA can't express, so that null apparatus, round,
        // part and match values count as equal and a duplicate is rejected
        @UniqueConstraint(name = "uk_competition", columnNames = { "division_id", "type_code", "apparatus_code",
                "round", "part", "match" })
})
public class Competition extends BaseEntity {

    @NotNull(message = "Division is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "division_id", nullable = false, foreignKey = @ForeignKey(name = "fk_competition_division"))
    @ToString.Exclude
    private EventDivision division;

    @NotNull(message = "Type is required")
    @Column(name = "type_code", nullable = false, length = 2)
    @Enumerated(EnumType.STRING)
    private CompetitionType type;

    /** The apparatus of an apparatus final, or of an apparatus-format meet's qualification. */
    @Column(name = "apparatus_code", length = 5)
    @Enumerated(EnumType.STRING)
    private Apparatus apparatus;

    /**
     * An elimination round, with scores reset each round (the 2026 Youth Olympic Games' mixed team
     * final, rounds 1-3). Null when the competition isn't held in rounds.
     */
    @Column(name = "round")
    private Integer round;

    /**
     * A share of a competition decided on the combined total (the US Championships' two-day
     * all-around: parts 1 and 2). Null when the competition isn't split.
     */
    @Column(name = "part")
    private Integer part;

    /** One of several contests held side by side in the same stage. Null when there is only one. */
    @Column(name = "match")
    private Integer match;

    // The published name, when the book prints one ("Gold Final")
    @Size(max = 100, message = "Name must have 100 or fewer characters")
    @Column(name = "name", length = 100)
    private String name;

    @NotNull(message = "Start date is required")
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @NotNull(message = "End date is required")
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    public Event getEvent() {
        return division.getEvent();
    }

    public Discipline getDiscipline() {
        return division.getDiscipline();
    }

    public AgeCategory getAgeCategory() {
        return division.getAgeCategory();
    }
}
