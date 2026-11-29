import type { AgeCategory, CompetitionSummary, Discipline, EventDetail } from "~/api/types";

/**
 * One division's session on a day: a competition, or a day's apparatus competitions together
 * (its apparatus finals, or an apparatus-format meet's qualifications), listed by apparatus.
 */
export type ScheduleItem = {
  discipline: Discipline;
  ageCategory: AgeCategory;
  label: string;
  competitions: CompetitionSummary[];
  byApparatus: boolean;
};

export type ScheduleDay = { day: string; items: ScheduleItem[] };

// A meet this short is as clear from its competitions' dates; a schedule only repeats them
const MIN_DAYS = 4;

/** The event day by day, rest days included; null for a meet of three days or fewer. */
export function scheduleOf(event: EventDetail): ScheduleDay[] | null {
  const days = daysBetween(event.startDate, event.endDate);
  if (days.length < MIN_DAYS) {
    return null;
  }
  return days.map((day) => ({
    day,
    items: event.divisions.flatMap((division) => itemsOn(day, division.competitions)),
  }));
}

function itemsOn(day: string, competitions: CompetitionSummary[]): ScheduleItem[] {
  const items: ScheduleItem[] = [];
  for (const competition of competitions) {
    if (competition.date !== day || isWholeOfParts(competition, competitions)) {
      continue;
    }
    if (competition.apparatus != null) {
      const label = competition.type === "C1" ? "Qualification" : "Finals";
      const group = items.find((item) => item.byApparatus && item.label === label);
      if (group) {
        group.competitions.push(competition);
        continue;
      }
      items.push({ ...divisionOf(competition), label, competitions: [competition], byApparatus: true });
    } else {
      items.push({
        ...divisionOf(competition),
        label: competition.name,
        competitions: [competition],
        byApparatus: false,
      });
    }
  }
  return items;
}

function divisionOf(competition: CompetitionSummary) {
  return { discipline: competition.discipline, ageCategory: competition.ageCategory };
}

// A split competition's combined row: its parts are what's held on each day
function isWholeOfParts(competition: CompetitionSummary, competitions: CompetitionSummary[]): boolean {
  return (
    competition.part == null &&
    competitions.some(
      (other) =>
        other.part != null &&
        other.type === competition.type &&
        other.apparatus === competition.apparatus &&
        other.round === competition.round,
    )
  );
}

/** Every calendar day from start to end, inclusive: "2026-10-17", "2026-10-18", … */
export function daysBetween(start: string, end: string): string[] {
  const days: string[] = [];
  const last = Date.parse(`${end}T00:00:00Z`);
  for (let time = Date.parse(`${start}T00:00:00Z`); time <= last; time += 86_400_000) {
    days.push(new Date(time).toISOString().slice(0, 10));
  }
  return days;
}
