import { describe, expect, it } from "vitest";

import { eventSummary } from "~/test/fixtures";
import {
  byMonth,
  type EventFilters,
  hiddenBy,
  isFiltered,
  matches,
  NO_FILTERS,
  parseFilters,
  tierCounts,
  writeFilters,
} from "./eventFilters";

const worlds = eventSummary({ slug: "worlds", title: "World Championships", shortName: "Worlds 2026" });
const euros = eventSummary({
  slug: "euros-jr",
  title: "European Championships",
  shortName: "Euros 2026",
  startDate: "2026-08-03",
  endDate: "2026-08-09",
  city: "Leipzig",
  countryCode: "GER",
  level: "CONTINENTAL_CHAMPIONSHIPS",
  divisions: [{ discipline: "WAG", ageCategory: "JR" }],
});
const baku = eventSummary({
  slug: "baku",
  title: "Apparatus World Cup",
  shortName: "Baku WC 2026",
  startDate: "2026-03-12",
  endDate: "2026-03-15",
  city: "Baku",
  countryCode: "AZE",
  level: "WORLD_CUP",
  divisions: [
    { discipline: "MAG", ageCategory: "SR" },
    { discipline: "WAG", ageCategory: "SR" },
  ],
});
const brazil = eventSummary({
  slug: "brazil",
  title: "Brazilian Championships",
  startDate: "2026-03-01",
  endDate: "2026-03-03",
  city: "São Paulo",
  countryCode: "BRA",
  level: "NATIONAL_CHAMPIONSHIPS",
  divisions: [{ discipline: "MAG", ageCategory: "JR17" }],
});
const events = [worlds, euros, baku, brazil];

const filter = (fields: Partial<EventFilters>) => ({ ...NO_FILTERS, ...fields });
const shown = (filters: EventFilters) => events.filter((event) => matches(event, filters)).map((event) => event.slug);

describe("parseFilters and writeFilters", () => {
  it("read the filters from the address and write them back, keeping its other parameters", () => {
    const params = new URLSearchParams("year=2025&tier=national,global&d=wag&age=jr&q=euros");
    const filters = parseFilters(params);

    // Tiers come back in the chips' order
    expect(filters).toEqual({ tiers: ["global", "national"], discipline: "WAG", age: "JR", q: "euros" });
    expect(writeFilters(params, filters).toString()).toBe("year=2025&tier=global%2Cnational&d=wag&age=jr&q=euros");
  });

  it("ignore values they don't know, and leave out filters not set", () => {
    expect(parseFilters(new URLSearchParams("tier=cups,global&d=xyz&age=old"))).toEqual(filter({ tiers: ["global"] }));
    expect(writeFilters(new URLSearchParams("year=2025&d=wag&q=x"), NO_FILTERS).toString()).toBe("year=2025");
  });
});

describe("matches", () => {
  it("shows every event with no filters", () => {
    expect(shown(NO_FILTERS)).toEqual(["worlds", "euros-jr", "baku", "brazil"]);
    expect(isFiltered(NO_FILTERS)).toBe(false);
  });

  it("filters by any of the tiers picked", () => {
    expect(shown(filter({ tiers: ["global", "world-cup"] }))).toEqual(["worlds", "baku"]);
  });

  it("takes every junior category as junior, and needs discipline and age to hold of one division", () => {
    expect(shown(filter({ age: "JR" }))).toEqual(["euros-jr", "brazil"]);
    expect(shown(filter({ discipline: "WAG", age: "JR" }))).toEqual(["euros-jr"]);
    expect(shown(filter({ discipline: "MAG", age: "JR" }))).toEqual(["brazil"]);
  });

  it("finds the events with a mixed team division", () => {
    const swissCup = eventSummary({
      slug: "swiss-cup",
      title: "Swiss Cup",
      divisions: [{ discipline: "MIX", ageCategory: "SR" }],
    });
    const mixed = parseFilters(new URLSearchParams("d=mix"));

    expect(mixed).toEqual(filter({ discipline: "MIX" }));
    expect(writeFilters(new URLSearchParams(), mixed).toString()).toBe("d=mix");
    expect([...events, swissCup].filter((event) => matches(event, mixed))).toEqual([swissCup]);
  });

  it("searches title, short name, city and host country, every word, ignoring case and accents", () => {
    expect(shown(filter({ q: "euros" }))).toEqual(["euros-jr"]);
    expect(shown(filter({ q: "Germany" }))).toEqual(["euros-jr"]);
    expect(shown(filter({ q: "sao paulo" }))).toEqual(["brazil"]);
    expect(shown(filter({ q: "world baku" }))).toEqual(["baku"]);
  });
});

describe("tierCounts", () => {
  it("counts each tier under the other filters", () => {
    expect(tierCounts(events, filter({ tiers: ["global"], discipline: "WAG" }))).toEqual({
      global: 1,
      continental: 1,
      "world-cup": 1,
      international: 0,
      national: 0,
    });
  });
});

describe("hiddenBy", () => {
  it("names each filter hiding events, with how many would show without it", () => {
    expect(hiddenBy(events, filter({ tiers: ["global"], age: "JR", q: "baku" }))).toEqual([]);
    expect(hiddenBy(events, filter({ tiers: ["national"], discipline: "WAG" }))).toEqual([
      { filter: "tiers", count: 3 },
      { filter: "discipline", count: 1 },
    ]);
  });
});

describe("byMonth", () => {
  it("groups events by the month they start in, keeping their order", () => {
    expect(byMonth(events).map(({ month, events }) => [month, events.map((event) => event.slug)])).toEqual([
      ["October", ["worlds"]],
      ["August", ["euros-jr"]],
      ["March", ["baku", "brazil"]],
    ]);
  });
});
