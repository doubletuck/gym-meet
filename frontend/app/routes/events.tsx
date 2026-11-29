import { useSuspenseQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";
import { type ShouldRevalidateFunctionArgs, useSearchParams } from "react-router";

import type { Route } from "./+types/events";
import { eventsQuery, eventYearsQuery, queryClient } from "~/api/client";
import { EventFilterBar } from "~/components/events/EventFilterBar";
import { EventList } from "~/components/events/EventList";
import { type EventFilters, NO_FILTERS, parseFilters, tierCounts, writeFilters } from "~/lib/eventFilters";

export function meta(): Route.MetaDescriptors {
  return [
    { title: "Gym Meet: elite gymnastics results" },
    { name: "description", content: "Results and scores from elite artistic gymnastics competitions." },
  ];
}

/** The year asked for in the address when it has events, else the latest year that does. */
function pickYear(years: number[], asked: string | null): number | null {
  const year = Number(asked);
  return years.includes(year) ? year : (years[0] ?? null);
}

export async function clientLoader({ request }: Route.ClientLoaderArgs) {
  const years = await queryClient.ensureQueryData(eventYearsQuery());
  const year = pickYear(years, new URL(request.url).searchParams.get("year"));
  if (year != null) {
    await queryClient.ensureQueryData(eventsQuery(year));
  }
  return null;
}

// Only the year is loaded from the server; the other filters work on the year's list in the page
export function shouldRevalidate({ currentUrl, nextUrl, defaultShouldRevalidate }: ShouldRevalidateFunctionArgs) {
  return currentUrl.pathname === nextUrl.pathname &&
    currentUrl.searchParams.get("year") === nextUrl.searchParams.get("year")
    ? false
    : defaultShouldRevalidate;
}

export default function Events() {
  const { data: years } = useSuspenseQuery(eventYearsQuery());
  const [searchParams] = useSearchParams();
  const year = pickYear(years, searchParams.get("year"));

  return (
    <>
      <h1 className="text-2xl font-semibold">Competitions</h1>
      {year == null ? (
        <p className="mt-4 text-gray-600 dark:text-gray-400">No results have been published yet.</p>
      ) : (
        <YearEvents years={years} year={year} />
      )}
    </>
  );
}

function YearEvents({ years, year }: { years: number[]; year: number }) {
  const { data: events } = useSuspenseQuery(eventsQuery(year));
  const [searchParams, setSearchParams] = useSearchParams();
  const filters = parseFilters(searchParams);

  // The list follows the search box as it's typed; the address catches up once typing pauses
  const [text, setText] = useState(filters.q);
  // The address changed by itself (back, a shared link): the box follows it, keeping a space being typed
  useEffect(() => setText((typed) => (typed.trim() === filters.q ? typed : filters.q)), [filters.q]);
  useEffect(() => {
    if (text.trim() === filters.q) {
      return;
    }
    const timer = setTimeout(
      () => setSearchParams((params) => writeFilters(params, { ...parseFilters(params), q: text }), { replace: true }),
      250,
    );
    return () => clearTimeout(timer);
  }, [text, filters.q, setSearchParams]);

  const shown: EventFilters = { ...filters, q: text };
  const update = (next: EventFilters) => {
    setText(next.q);
    setSearchParams((params) => writeFilters(params, next));
  };
  const changeYear = (next: number) =>
    setSearchParams((params) => {
      const updated = new URLSearchParams(params);
      // The latest year is the default, so it's left out of the address
      if (next === years[0]) {
        updated.delete("year");
      } else {
        updated.set("year", String(next));
      }
      return updated;
    });

  return (
    <>
      <EventFilterBar
        years={years}
        year={year}
        onYearChange={changeYear}
        filters={shown}
        onChange={update}
        onTextChange={setText}
        tierCounts={tierCounts(events, shown)}
      />
      <EventList events={events} year={year} filters={shown} onClear={() => update(NO_FILTERS)} />
    </>
  );
}
