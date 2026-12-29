import type { CompetitionSummary, DivisionCompetitions, EventDetail, EventSummary, RankingSummary } from "~/api/types";

/** Builders for API responses in tests, with only the fields a test is about given. */

let id = 0;

export function competition(
  fields: Partial<CompetitionSummary> & Pick<CompetitionSummary, "slug" | "name">,
): CompetitionSummary {
  return {
    id: ++id,
    shortName: fields.name,
    discipline: "WAG",
    ageCategory: "SR",
    type: "C1",
    apparatus: null,
    round: null,
    part: null,
    match: null,
    stage: null,
    matchName: null,
    purposes: { team: null, allAround: null, apparatus: null },
    startDate: "2026-10-18",
    endDate: null,
    ...fields,
  };
}

export function ranking(fields: Partial<RankingSummary> & Pick<RankingSummary, "slug" | "name">): RankingSummary {
  return {
    id: ++id,
    discipline: "WAG",
    ageCategory: "SR",
    type: "AA",
    purpose: "FINAL",
    startDate: "2026-10-18",
    endDate: null,
    ...fields,
  };
}

export function division(
  competitions: CompetitionSummary[],
  rankings: RankingSummary[] = [],
  fields: Partial<DivisionCompetitions> = {},
): DivisionCompetitions {
  return {
    discipline: "WAG",
    ageCategory: "SR",
    title: "2026 World Championships",
    figEventNumber: null,
    rules: null,
    rankings,
    competitions,
    participation: { athletes: 0, nations: 0, teams: 0, routines: 0 },
    outcomes: [],
    rankingOutcomes: [],
    ...fields,
  };
}

export function event(divisions: DivisionCompetitions[], fields: Partial<EventDetail> = {}): EventDetail {
  return {
    slug: "2026-world-championships",
    title: "2026 World Championships",
    shortName: "Worlds 2026",
    startDate: "2026-10-17",
    endDate: "2026-10-25",
    city: "Rotterdam",
    countryCode: "NED",
    venue: null,
    level: "WORLD_CHAMPIONSHIPS",
    apparatusSuppliers: null,
    divisions,
    ...fields,
  };
}

export function eventSummary(fields: Partial<EventSummary> & Pick<EventSummary, "slug" | "title">): EventSummary {
  return {
    shortName: fields.title,
    startDate: "2026-10-17",
    endDate: "2026-10-25",
    city: "Rotterdam",
    countryCode: "NED",
    level: "WORLD_CHAMPIONSHIPS",
    divisions: [
      { discipline: "MAG", ageCategory: "SR" },
      { discipline: "WAG", ageCategory: "SR" },
    ],
    ...fields,
  };
}
