import type { AthleteCountry } from "~/api/types";
import { countryName } from "~/lib/countries";

/** Shorter names match too much of every name to be useful. */
export const MIN_QUERY = 2;

/** The most a search by name alone finds; a country's athletes are all listed. */
export const SEARCH_LIMIT = 50;

export type AthleteDiscipline = "MAG" | "WAG";

export type AthleteFilters = {
  q: string;
  /** A country they have entered for, at any meet */
  noc: string | null;
  discipline: AthleteDiscipline | null;
};

/** The filters in an address: `?q=nemour&noc=alg&d=wag`. Unknown values are ignored. */
export function parseAthleteFilters(params: URLSearchParams): AthleteFilters {
  const noc = params.get("noc")?.trim().toUpperCase();
  const discipline = params.get("d")?.toUpperCase();
  return {
    q: (params.get("q") ?? "").trim(),
    noc: noc || null,
    discipline: discipline === "MAG" || discipline === "WAG" ? discipline : null,
  };
}

/** The address's parameters for the filters, leaving out those not set. */
export function writeAthleteFilters(filters: AthleteFilters): URLSearchParams {
  const params = new URLSearchParams();
  if (filters.q.trim()) params.set("q", filters.q.trim());
  if (filters.noc) params.set("noc", filters.noc.toLowerCase());
  if (filters.discipline) params.set("d", filters.discipline.toLowerCase());
  return params;
}

/** A name long enough to search by, or a country: without either the page offers countries to browse. */
export function canSearch(filters: AthleteFilters): boolean {
  return filters.q.length >= MIN_QUERY || filters.noc != null;
}

/** How many athletes a country has in the discipline, or in both when none is picked. */
export function athleteCount(country: AthleteCountry, discipline: AthleteDiscipline | null): number {
  return discipline === "MAG" ? country.mag : discipline === "WAG" ? country.wag : country.mag + country.wag;
}

/** The countries with athletes in the discipline, by name. */
export function countriesToBrowse(countries: AthleteCountry[], discipline: AthleteDiscipline | null): AthleteCountry[] {
  return countries
    .filter((country) => athleteCount(country, discipline) > 0)
    .sort((a, b) => countryName(a.noc).localeCompare(countryName(b.noc)));
}
