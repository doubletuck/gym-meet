import { queryOptions, QueryClient } from "@tanstack/react-query";
import createClient from "openapi-fetch";
import { data } from "react-router";
import type { paths } from "./schema";
import type { AthleteFilters } from "~/lib/athleteFilters";

const api = createClient<paths>({ baseUrl: "" });

// Responses change only when results are imported; the API caches them for 5 minutes too
export const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 5 * 60 * 1000 } },
});

/**
 * The response's data, or a thrown route error the page's error boundary
 * shows: "not found" for a 404, a general error otherwise.
 */
function orThrow<T>(result: { data?: T; error?: unknown; response: Response }): T {
  if (result.data === undefined) {
    throw data(null, { status: result.response.status, statusText: result.response.statusText });
  }
  return result.data;
}

/** The years that have events, newest first. */
export const eventYearsQuery = () =>
  queryOptions({
    queryKey: ["events", "years"],
    queryFn: async () => orThrow(await api.GET("/api/events/years")),
  });

/** The events starting or ending in a year, newest first. */
export const eventsQuery = (year: number) =>
  queryOptions({
    queryKey: ["events", "year", year],
    queryFn: async () => orThrow(await api.GET("/api/events", { params: { query: { year } } })),
  });

export const eventQuery = (slug: string) =>
  queryOptions({
    queryKey: ["events", slug],
    queryFn: async () => orThrow(await api.GET("/api/events/{slug}", { params: { path: { slug } } })),
  });

export const eventHighlightsQuery = (slug: string) =>
  queryOptions({
    queryKey: ["events", slug, "highlights"],
    queryFn: async () => orThrow(await api.GET("/api/events/{slug}/highlights", { params: { path: { slug } } })),
  });

/** Athletes by name, country and discipline; a name or a country is needed. */
export const athleteSearchQuery = ({ q, noc, discipline }: AthleteFilters) =>
  queryOptions({
    queryKey: ["athletes", "search", q, noc, discipline],
    queryFn: async () =>
      orThrow(
        await api.GET("/api/athletes", {
          params: { query: { q: q || undefined, noc: noc ?? undefined, discipline: discipline ?? undefined } },
        }),
      ),
  });

/** The countries athletes have entered for, with how many in each discipline. */
export const athleteCountriesQuery = () =>
  queryOptions({
    queryKey: ["athletes", "countries"],
    queryFn: async () => orThrow(await api.GET("/api/athletes/countries")),
  });

export const athleteQuery = (id: number) =>
  queryOptions({
    queryKey: ["athletes", id],
    queryFn: async () => orThrow(await api.GET("/api/athletes/{id}", { params: { path: { id } } })),
  });

export const rankingResultsQuery = (id: number) =>
  queryOptions({
    queryKey: ["rankings", id, "results"],
    queryFn: async () => orThrow(await api.GET("/api/rankings/{id}/results", { params: { path: { id } } })),
  });

export const competitionResultsQuery = (id: number) =>
  queryOptions({
    queryKey: ["competitions", id, "results"],
    queryFn: async () => orThrow(await api.GET("/api/competitions/{id}/results", { params: { path: { id } } })),
  });
