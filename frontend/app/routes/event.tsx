import { useQuery, useSuspenseQuery } from "@tanstack/react-query";

import type { Route } from "./+types/event";
import { eventHighlightsQuery, eventQuery, queryClient } from "~/api/client";
import { BestOfMeet } from "~/components/events/BestOfMeet";
import { DivisionCard } from "~/components/events/DivisionCard";
import { MedalSummary } from "~/components/events/MedalSummary";
import { Schedule } from "~/components/events/Schedule";
import { countryName } from "~/lib/countries";
import { formatDateRange } from "~/lib/format";
import { LEVEL_LABELS } from "~/lib/labels";

export async function clientLoader({ params }: Route.ClientLoaderArgs) {
  return queryClient.ensureQueryData(eventQuery(params.eventSlug));
}

export function meta({ loaderData }: Route.MetaArgs): Route.MetaDescriptors {
  return [{ title: `${loaderData.title}: Gym Meet` }];
}

export default function Event({ params }: Route.ComponentProps) {
  const { data: event } = useSuspenseQuery(eventQuery(params.eventSlug));
  // Reads every routine of the event, so it follows the page rather than holding it up
  const { data: highlights } = useQuery(eventHighlightsQuery(params.eventSlug));

  return (
    <>
      <p className="text-eyebrow text-ink-subtle uppercase">{LEVEL_LABELS[event.level]}</p>
      <h1 className="mt-1 font-display text-title">{event.title}</h1>
      <p className="mt-1 text-body-sm text-ink-muted">
        {formatDateRange(event.startDate, event.endDate)} · {event.venue ? `${event.venue} · ` : ""}
        {event.city}, {countryName(event.countryCode)}
      </p>

      <Schedule event={event} />

      <div className="mt-8 grid gap-6 lg:grid-cols-2">
        {event.divisions.map((division) => (
          <DivisionCard
            key={`${division.discipline}-${division.ageCategory}`}
            eventSlug={event.slug}
            eventTitle={event.title}
            division={division}
          />
        ))}
      </div>

      {highlights && (
        <>
          <BestOfMeet divisions={highlights.divisions} />
          <MedalSummary divisions={highlights.divisions} />
        </>
      )}
    </>
  );
}
