import type { Discipline, EventLevel, EventSummary } from "~/api/types";
import { countryName } from "~/lib/countries";

/** The event levels grouped as people look for them: the five chips of the events list's level filter. */
export type Tier = "global" | "continental" | "world-cup" | "international" | "national";

export const TIERS: { tier: Tier; label: string }[] = [
  { tier: "global", label: "Global" },
  { tier: "continental", label: "Continental" },
  { tier: "world-cup", label: "World Cup series" },
  { tier: "international", label: "International" },
  { tier: "national", label: "National" },
];

export const TIER_OF: Record<EventLevel, Tier> = {
  OLYMPIC_GAMES: "global",
  WORLD_CHAMPIONSHIPS: "global",
  YOUTH_OLYMPIC_GAMES: "global",
  CONTINENTAL_GAMES: "continental",
  CONTINENTAL_CHAMPIONSHIPS: "continental",
  WORLD_CUP: "world-cup",
  WORLD_CHALLENGE_CUP: "world-cup",
  REGIONAL_GAMES: "international",
  REGIONAL_COMPETITION: "international",
  INTERNATIONAL_TOURNAMENTS: "international",
  UNKNOWN: "international",
  NATIONAL_CHAMPIONSHIPS: "national",
  DOMESTIC_COMPETITION: "national",
};

/** The discipline filter's choices. "MIXED" is an event with a mixed team division. */
export const DISCIPLINES: { value: Discipline; label: string }[] = [
  { value: "MAG", label: "MAG" },
  { value: "WAG", label: "WAG" },
  { value: "MIX", label: "MIXED" },
];

/** Senior, or any junior category (JR, JR16, JR17). */
export type Age = "SR" | "JR";

export type EventFilters = {
  /** None picked shows every tier */
  tiers: Tier[];
  discipline: Discipline | null;
  age: Age | null;
  q: string;
};

export const NO_FILTERS: EventFilters = { tiers: [], discipline: null, age: null, q: "" };

const TIER_KEYS = new Set<string>(TIERS.map(({ tier }) => tier));

/** The filters in an address: `?tier=global,continental&d=wag&age=jr&q=euros`. Unknown values are ignored. */
export function parseFilters(params: URLSearchParams): EventFilters {
  const tiers = (params.get("tier") ?? "").split(",").filter((tier): tier is Tier => TIER_KEYS.has(tier));
  const discipline = params.get("d")?.toUpperCase();
  const age = params.get("age")?.toUpperCase();
  return {
    tiers: TIERS.map(({ tier }) => tier).filter((tier) => tiers.includes(tier)),
    discipline: DISCIPLINES.find(({ value }) => value === discipline)?.value ?? null,
    age: age === "SR" || age === "JR" ? age : null,
    q: (params.get("q") ?? "").trim(),
  };
}

/** The address's parameters for the filters, leaving out those not set; `params` keeps its other parameters. */
export function writeFilters(params: URLSearchParams, filters: EventFilters): URLSearchParams {
  const next = new URLSearchParams(params);
  const set = (key: string, value: string) => (value ? next.set(key, value) : next.delete(key));
  set("tier", filters.tiers.join(","));
  set("d", filters.discipline?.toLowerCase() ?? "");
  set("age", filters.age?.toLowerCase() ?? "");
  set("q", filters.q.trim());
  return next;
}

export function isFiltered(filters: EventFilters): boolean {
  return filters.tiers.length > 0 || filters.discipline != null || filters.age != null || filters.q.trim() !== "";
}

// Lower case without accents, so "sao paulo" finds "São Paulo"
function fold(text: string): string {
  return text
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase();
}

function matchesText(event: EventSummary, q: string): boolean {
  const words = fold(q).split(/\s+/).filter(Boolean);
  if (words.length === 0) {
    return true;
  }
  const text = fold(
    [event.title, event.shortName, event.city, event.countryCode, countryName(event.countryCode)].join(" "),
  );
  return words.every((word) => text.includes(word));
}

/** Whether the event shows under the filters: discipline and age must hold of the same division. */
export function matches(event: EventSummary, filters: EventFilters): boolean {
  return (
    (filters.tiers.length === 0 || filters.tiers.includes(TIER_OF[event.level])) &&
    ((filters.discipline == null && filters.age == null) ||
      event.divisions.some(
        (division) =>
          (filters.discipline == null || division.discipline === filters.discipline) &&
          (filters.age == null || (division.ageCategory === "SR") === (filters.age === "SR")),
      )) &&
    matchesText(event, filters.q)
  );
}

/** How many events each tier's chip would show: the other filters applied, the tier filter not. */
export function tierCounts(events: EventSummary[], filters: EventFilters): Record<Tier, number> {
  const counts = Object.fromEntries(TIERS.map(({ tier }) => [tier, 0])) as Record<Tier, number>;
  for (const event of events) {
    if (matches(event, { ...filters, tiers: [] })) {
      counts[TIER_OF[event.level]]++;
    }
  }
  return counts;
}

export type FilterKey = "tiers" | "discipline" | "age" | "q";

/**
 * For a filtered list that shows nothing: each filter that is set, with how many events would show
 * without it, so the page can say which filters hide events.
 */
export function hiddenBy(events: EventSummary[], filters: EventFilters): { filter: FilterKey; count: number }[] {
  const cleared: Record<FilterKey, EventFilters> = {
    tiers: { ...filters, tiers: [] },
    discipline: { ...filters, discipline: null },
    age: { ...filters, age: null },
    q: { ...filters, q: "" },
  };
  return (Object.keys(cleared) as FilterKey[])
    .filter((filter) =>
      filter === "q"
        ? filters.q.trim() !== ""
        : filter === "tiers"
          ? filters.tiers.length > 0
          : filters[filter] != null,
    )
    .map((filter) => ({ filter, count: events.filter((event) => matches(event, cleared[filter])).length }))
    .filter(({ count }) => count > 0);
}

const MONTH = new Intl.DateTimeFormat("en-GB", { month: "long", timeZone: "UTC" });

/** Events grouped by the month they start in ("October"), keeping their order. */
export function byMonth(events: EventSummary[]): { month: string; events: EventSummary[] }[] {
  const groups: { key: string; month: string; events: EventSummary[] }[] = [];
  for (const event of events) {
    const key = event.startDate.slice(0, 7);
    if (groups.at(-1)?.key !== key) {
      const [year, month] = key.split("-").map(Number);
      groups.push({ key, month: MONTH.format(new Date(Date.UTC(year, month - 1, 1))), events: [] });
    }
    groups.at(-1)!.events.push(event);
  }
  return groups.map(({ month, events }) => ({ month, events }));
}
