package doubletuck.meet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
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
 * Gymnasts ranked together in a division, usually one NOC's team. Its members are the entrants
 * whose team it is ({@link DivisionEntrant#getTeam()}).
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "team", uniqueConstraints = {
        @UniqueConstraint(name = "uk_team", columnNames = { "division_id", "name" })
})
public class Team extends BaseEntity {

    @NotNull(message = "Division is required")
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "division_id", nullable = false, foreignKey = @ForeignKey(name = "fk_team_division"))
    @ToString.Exclude
    private EventDivision division;

    @NotBlank(message = "Name is required")
    @Size(max = 100, message = "Name must have 100 or fewer characters")
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // The NOC it represents, where it represents one
    @Size(min = 3, max = 4, message = "NOC must be a 3- or 4-character code")
    @Column(name = "noc", length = 4)
    private String noc;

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
