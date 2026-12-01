import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { useSearchParams } from "react-router";

import type { Route } from "./+types/athletes";
import { athleteCountriesQuery, athleteSearchQuery } from "~/api/client";
import { AthleteFilterBar } from "~/components/athletes/AthleteFilterBar";
import { AthleteList } from "~/components/athletes/AthleteList";
import { CountryFacets } from "~/components/athletes/CountryFacets";
import { CountryGrid } from "~/components/athletes/CountryGrid";
import {
  type AthleteFilters,
  canSearch,
  MIN_QUERY,
  parseAthleteFilters,
  resultCountries,
  SEARCH_LIMIT,
  writeAthleteFilters,
} from "~/lib/athleteFilters";
import { countryName } from "~/lib/countries";

export function meta(): Route.MetaDescriptors {
  return [{ title: "Athletes: Gym Meet" }];
}

export default function Athletes() {
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = parseAthleteFilters(searchParams);
  const [text, setText] = useState(filters.q);

  // The address follows the box once typing pauses, so a search can be shared or bookmarked
  useEffect(() => {
    const timer = setTimeout(
      () =>
        setSearchParams((params) => writeAthleteFilters({ ...parseAthleteFilters(params), q: text.trim() }), {
          replace: true,
        }),
      250,
    );
    return () => clearTimeout(timer);
  }, [text, setSearchParams]);

  const countries = useQuery(athleteCountriesQuery());
  const searching = canSearch(filters);
  const search = useQuery({
    // A name too short to search by doesn't narrow a country's athletes either
    ...athleteSearchQuery({ ...filters, q: filters.q.length >= MIN_QUERY ? filters.q : "" }),
    enabled: searching,
    placeholderData: keepPreviousData,
  });

  const facets = resultCountries(search.data ?? []);

  const change = (next: AthleteFilters) => setSearchParams(writeAthleteFilters({ ...next, q: text.trim() }));

  return (
    <>
      <h1 className="font-display text-title">Athletes</h1>
      <AthleteFilterBar
        text={text}
        onTextChange={setText}
        filters={filters}
        onChange={change}
        hint={searching ? undefined : `Type at least ${MIN_QUERY} letters of a name, or pick a country below.`}
      />
      {!searching ? (
        countries.isError ? (
          <p className="mt-4 text-body-sm text-ink-subtle">The countries couldn't be loaded. Try again in a moment.</p>
        ) : (
          countries.data && <CountryGrid countries={countries.data} filters={filters} />
        )
      ) : search.isError ? (
        <p className="mt-4 text-body-sm text-ink-subtle">The search couldn't be run. Try again in a moment.</p>
      ) : search.data === undefined ? (
        <p className="mt-4 text-body-sm text-ink-subtle">Searching…</p>
      ) : search.data.length === 0 ? (
        <p className="mt-4 text-body-sm text-ink-subtle">{noMatch(filters)}</p>
      ) : (
        <>
          {filters.noc == null && facets.length > 1 && (
            <CountryFacets countries={facets} onPick={(noc) => change({ ...filters, noc })} />
          )}
          <AthleteList athletes={search.data} />
          {filters.noc == null && search.data.length >= SEARCH_LIMIT && (
            <p className="mt-3 text-body-sm text-ink-subtle">
              Showing the first {SEARCH_LIMIT}. Type more of the name, or narrow to a country.
            </p>
          )}
        </>
      )}
    </>
  );
}

function noMatch({ q, noc, discipline }: AthleteFilters): string {
  const who = discipline ? `${discipline} athletes` : "athletes";
  const named = q.length >= MIN_QUERY ? ` match “${q}”` : "";
  const from = noc ? ` from ${countryName(noc)}` : "";
  return named ? `No ${who}${from}${named}.` : `No ${who}${from} have results yet.`;
}
