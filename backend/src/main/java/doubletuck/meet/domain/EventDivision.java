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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;

/**
 * One discipline and age category of an event: how it was published (its title and FIG event
 * number) and how it was run (where each title was decided). Its competitions, rankings, teams and
 * entrants belong to it.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "event_division", uniqueConstraints = {
        @UniqueConstraint(name = "uk_event_division", columnNames = { "event_id", "discipline_code",
                "age_category_code" })
}, indexes = {
        @Index(name = "ix_event_division_fig_event_number", columnList = "fig_event_number")
})
public class EventDivision extends BaseEntity {

    @NotNull(message = "Event is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "event_id", nullable = false, foreignKey = @ForeignKey(name = "fk_event_division_event"))
    @ToString.Exclude
    private Event event;

    @NotNull(message = "Discipline is required")
    @Column(name = "discipline_code", nullable = false, length = 3)
    @Enumerated(EnumType.STRING)
    private Discipline discipline;

    @NotNull(message = "Age category is required")
    @Column(name = "age_category_code", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private AgeCategory ageCategory;

    // As published, even when it is the event's title
    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title must have 200 or fewer characters")
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    // Not unique: one FIG event can cover several divisions
    @Size(max = 20, message = "FIG event number must have 20 or fewer characters")
    @Column(name = "fig_event_number", length = 20)
    private String figEventNumber;

    @NotNull(message = "Start date is required")
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @NotNull(message = "End date is required")
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @NotNull(message = "Team format is required")
    @Column(name = "team_format_code", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private TitleFormat teamFormat;

    @NotNull(message = "All-around format is required")
    @Column(name = "aa_format_code", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private TitleFormat allAroundFormat;

    @NotNull(message = "Apparatus format is required")
    @Column(name = "apparatus_format_code", nullable = false, length = 10)
    @Enumerated(EnumType.STRING)
    private TitleFormat apparatusFormat;

    // A plain-language summary of how the division was run, with a link to its source
    @Column(name = "rules", columnDefinition = "text")
    private String rules;

    /** The format of the titles a ranking of this type decides. */
    public TitleFormat formatOf(RankingType type) {
        return switch (type) {
            case TEAM -> teamFormat;
            case AA -> allAroundFormat;
            case APPARATUS -> apparatusFormat;
        };
    }

    /**
     * Whether Competition I is held per apparatus, as at an apparatus World Cup: so when no
     * team or all-around title is contested.
     */
    public boolean isApparatusOnly() {
        return teamFormat == TitleFormat.NONE && allAroundFormat == TitleFormat.NONE;
    }
}
