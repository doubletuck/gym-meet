import { describe, expect, it } from "vitest";

import type { AthleteSummary } from "~/api/types";
import {
  canSearch,
  resultCountries,
  countriesToBrowse,
  parseAthleteFilters,
  writeAthleteFilters,
} from "./athleteFilters";

describe("athlete filters", () => {
  it("reads the filters from the address, ignoring unknown values", () => {
    expect(parseAthleteFilters(new URLSearchParams("q=+nemour+&noc=alg&d=wag"))).toEqual({
      q: "nemour",
      noc: "ALG",
      discipline: "WAG",
    });
    expect(parseAthleteFilters(new URLSearchParams("noc=&d=mix"))).toEqual({ q: "", noc: null, discipline: null });
  });

  it("writes only the filters that are set", () => {
    expect(writeAthleteFilters({ q: "nemour", noc: "ALG", discipline: "WAG" }).toString()).toBe(
      "q=nemour&noc=alg&d=wag",
    );
    expect(writeAthleteFilters({ q: " ", noc: null, discipline: null }).toString()).toBe("");
  });

  it("searches with a name of two letters or more, or a country alone", () => {
    expect(canSearch({ q: "n", noc: null, discipline: "WAG" })).toBe(false);
    expect(canSearch({ q: "ne", noc: null, discipline: null })).toBe(true);
    expect(canSearch({ q: "", noc: "ALG", discipline: null })).toBe(true);
  });

  it("offers the countries with athletes in the discipline, by name", () => {
    const countries = [
      { noc: "GBR", mag: 6, wag: 0 },
      { noc: "ALG", mag: 0, wag: 5 },
      { noc: "AUS", mag: 2, wag: 3 },
    ];
    // Algeria, Australia, Great Britain: by name, not code
    expect(countriesToBrowse(countries, null).map((c) => c.noc)).toEqual(["ALG", "AUS", "GBR"]);
    expect(countriesToBrowse(countries, "MAG").map((c) => c.noc)).toEqual(["AUS", "GBR"]);
    expect(countriesToBrowse(countries, "WAG").map((c) => c.noc)).toEqual(["ALG", "AUS"]);
  });

  it("counts the countries of the athletes found, any of their countries counting, the most first", () => {
    const athlete = (id: number, noc: string | null, otherNocs: string[] = []): AthleteSummary => ({
      id,
      surname: "Lee",
      givenName: `Given${id}`,
      discipline: "WAG",
      birthYear: null,
      noc,
      otherNocs,
      latestEvent: null,
    });

    expect(
      resultCountries([
        athlete(1, "USA"),
        athlete(2, "KOR"),
        athlete(3, "USA", ["CHN"]),
        athlete(4, "AIN1", ["RUS", "AIN"]),
        athlete(5, null),
      ]),
    ).toEqual([
      { noc: "USA", count: 2 },
      // One each, by name; neutral athletes' codes count once as AIN
      { noc: "CHN", count: 1 },
      { noc: "AIN", count: 1 },
      { noc: "KOR", count: 1 },
      { noc: "RUS", count: 1 },
    ]);
  });
});
