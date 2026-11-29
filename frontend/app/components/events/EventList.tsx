import { Link } from "react-router";

import type { EventSummary } from "~/api/types";
import { Division } from "~/components/Abbreviation";
import { countryName } from "~/lib/countries";
import { byMonth, type EventFilters, type FilterKey, hiddenBy, isFiltered, matches } from "~/lib/eventFilters";
import { formatDateRange } from "~/lib/format";
import { divisionPath, LEVEL_LABELS } from "~/lib/labels";

function EventCard({ event }: { event: EventSummary }) {
  return (
    <li className="relative rounded-lg border border-gray-200 p-4 hover:border-gray-400 dark:border-gray-800 dark:hover:border-gray-600">
      <p className="text-xs font-medium uppercase tracking-wide text-gray-500">{LEVEL_LABELS[event.level]}</p>
      <h3 className="mt-1 font-semibold">
        {/* The whole card opens the event; its division chips, layered over it, open that division's results */}
        <Link to={`/events/${event.slug}`} className="after:absolute after:inset-0 hover:underline">
          {event.title}
        </Link>
      </h3>
      <p className="mt-1 text-sm text-gray-600 dark:text-gray-400">
        {formatDateRange(event.startDate, event.endDate)} · {event.city}, {countryName(event.countryCode)}
      </p>
      <ul aria-label="Results" className="relative z-10 mt-2 flex flex-wrap gap-2">
        {event.divisions.map((division) => (
          <li key={`${division.discipline}-${division.ageCategory}`}>
            <Link
              to={`/events/${event.slug}/${divisionPath(division.discipline, division.ageCategory)}`}
              className="block rounded-full border border-gray-200 bg-gray-100 px-2.5 py-0.5 text-xs hover:border-blue-700 hover:text-blue-700 dark:border-gray-700 dark:bg-gray-800 dark:hover:border-blue-400 dark:hover:text-blue-400"
            >
              <Division discipline={division.discipline} ageCategory={division.ageCategory} />
              <span aria-hidden="true"> ›</span>
              <span className="sr-only"> results, {event.title}</span>
            </Link>
          </li>
        ))}
      </ul>
    </li>
  );
}

function filterName(filter: FilterKey, filters: EventFilters): string {
  switch (filter) {
    case "tiers":
      return "the level filter";
    case "discipline":
      return `the ${filters.discipline} filter`;
    case "age":
      return `the ${filters.age === "SR" ? "Senior" : "Junior"} filter`;
    case "q":
      return `the search “${filters.q.trim()}”`;
  }
}

const meets = (count: number) => `${count} ${count === 1 ? "meet" : "meets"}`;

/**
 * A year's events under the filters, grouped by the month they start in. When the filters hide every
 * event, it says which filters hide how many, and offers to clear them.
 */
export function EventList({
  events,
  year,
  filters,
  onClear,
}: {
  events: EventSummary[];
  year: number;
  filters: EventFilters;
  onClear: () => void;
}) {
  const shown = events.filter((event) => matches(event, filters));
  const filtered = isFiltered(filters);

  if (shown.length === 0) {
    return (
      <div className="mt-6 text-gray-600 dark:text-gray-400">
        <p>{filtered ? `No meets in ${year} match these filters.` : `No meets in ${year}.`}</p>
        {filtered && (
          <>
            <ul className="mt-2 text-sm">
              {hiddenBy(events, filters).map(({ filter, count }) => (
                <li key={filter}>
                  Without {filterName(filter, filters)}, {meets(count)} would show.
                </li>
              ))}
            </ul>
            <button
              type="button"
              onClick={onClear}
              className="mt-3 text-sm text-blue-700 hover:underline dark:text-blue-400"
            >
              Clear filters
            </button>
          </>
        )}
      </div>
    );
  }

  return (
    <>
      <p className="mt-4 flex items-baseline justify-between text-sm text-gray-500" aria-live="polite">
        {filtered ? `${shown.length} of ${meets(events.length)}` : meets(events.length)}
        {filtered && (
          <button type="button" onClick={onClear} className="text-blue-700 hover:underline dark:text-blue-400">
            Clear filters
          </button>
        )}
      </p>
      {byMonth(shown).map(({ month, events: inMonth }, i) => (
        <section key={`${month}-${i}`} aria-label={month} className="mt-4">
          <h2 className="text-sm font-semibold uppercase tracking-wide text-gray-500">{month}</h2>
          <ul className="mt-2 space-y-3">
            {inMonth.map((event) => (
              <EventCard key={event.slug} event={event} />
            ))}
          </ul>
        </section>
      ))}
    </>
  );
}
