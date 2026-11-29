package doubletuck.meet.dto;

/**
 * A country athletes have entered for, with how many in each discipline. Neutral athletes'
 * codes (AIN, AIN1, AIN2) count as the one country AIN.
 */
public record AthleteCountryResponse(String noc, int mag, int wag) {
}
