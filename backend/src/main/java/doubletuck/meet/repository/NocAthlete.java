package doubletuck.meet.repository;

import doubletuck.meet.domain.Discipline;

/** A country an athlete entered a meet for. */
public record NocAthlete(String noc, Discipline discipline, Long athleteId) {
}
