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


/**
 * One athlete entered in one division: an athlete in two divisions (a Youth Olympic Games gymnast in
 * MAG JR and the mixed team) is two entrants.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "division_entrant", uniqueConstraints = {
        @UniqueConstraint(name = "uk_division_entrant", columnNames = { "division_id", "athlete_id" })
}, indexes = {
        @Index(name = "ix_division_entrant_athlete", columnList = "athlete_id"),
        @Index(name = "ix_division_entrant_club", columnList = "club_id"),
        @Index(name = "ix_division_entrant_team", columnList = "team_id")
})
public class DivisionEntrant extends BaseEntity {

    @NotNull(message = "Division is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "division_id", nullable = false, foreignKey = @ForeignKey(name = "fk_division_entrant_division"))
    @ToString.Exclude
    private EventDivision division;

    @NotNull(message = "Athlete is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "athlete_id", nullable = false, foreignKey = @ForeignKey(name = "fk_division_entrant_athlete"))
    private Athlete athlete;

    @Size(max = 10, message = "Bib number must have 10 or fewer characters")
    @Column(name = "bib_number", length = 10)
    private String bibNumber;

    @NotBlank(message = "NOC is required")
    // 4 characters for FIG's numbered neutral-athlete codes (AIN1, AIN2)
    @Size(min = 3, max = 4, message = "NOC must be a 3- or 4-character code")
    @Column(name = "noc", nullable = false, length = 4)
    private String noc;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "club_id", foreignKey = @ForeignKey(name = "fk_division_entrant_club"))
    private Club club;

    @NotNull(message = "Entry status is required")
    @Column(name = "entry_status_code", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private EntryStatus entryStatus = EntryStatus.COMPETITOR;

    // The team the athlete was a member of in this division; null for an individual
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "team_id", foreignKey = @ForeignKey(name = "fk_division_entrant_team"))
    private Team team;

    public Event getEvent() {
        return division.getEvent();
    }
}
