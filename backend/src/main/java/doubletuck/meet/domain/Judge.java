package doubletuck.meet.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDate;

/**
 * An official, filled from the results books and completed from FIG's judges database. Their seats
 * on panels are {@link CompetitionJudge}s.
 */
@Getter
@Setter
@NoArgsConstructor
@ToString
@Entity
@Table(name = "judge", uniqueConstraints = {
        @UniqueConstraint(name = "uk_judge", columnNames = { "surname", "given_name" }),
        @UniqueConstraint(name = "uk_judge_fig_judge_id", columnNames = { "fig_judge_id" })
})
public class Judge extends BaseEntity {

    // FIG's judge id (idfig)
    @Size(max = 20, message = "FIG judge id must have 20 or fewer characters")
    @Column(name = "fig_judge_id", length = 20)
    private String figJudgeId;

    @NotBlank(message = "Surname is required")
    @Size(max = 60, message = "Surname must have 60 or fewer characters")
    @Column(name = "surname", nullable = false, length = 60)
    private String surname;

    @NotBlank(message = "Given name is required")
    @Size(max = 60, message = "Given name must have 60 or fewer characters")
    @Column(name = "given_name", nullable = false, length = 60)
    private String givenName;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    // The discipline of the judge's FIG record (MAG or WAG); a panel's discipline is the seat's
    @Column(name = "discipline_code", length = 3)
    @Enumerated(EnumType.STRING)
    private Discipline discipline;

    // FIG category 1-4 as FIG lists it now; FIG gives no validity period
    @Min(value = 1, message = "Category must be 1 to 4")
    @Max(value = 4, message = "Category must be 1 to 4")
    @Column(name = "category")
    private Integer category;

    // FIG's country for the judge
    @Size(max = 10, message = "NOC must have 10 or fewer characters")
    @Column(name = "noc", length = 10)
    private String noc;

    // Names are stored in one form whatever capitalisation the source printed; see PersonName
    public void setSurname(String surname) {
        this.surname = PersonName.normalize(surname);
    }

    public void setGivenName(String givenName) {
        this.givenName = PersonName.normalize(givenName);
    }
}
