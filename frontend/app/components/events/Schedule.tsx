import { Link } from "react-router";

import type { EventDetail } from "~/api/types";
import { ApparatusCode, DisciplineCode } from "~/components/Abbreviation";
import { formatCompetitionDate } from "~/lib/format";
import { AGE_CATEGORY_LABELS, competitionPath } from "~/lib/labels";
import { scheduleOf } from "~/lib/schedule";

/** The event day by day, each session linking to its results; nothing for a meet of three days or fewer. */
export function Schedule({ event }: { event: EventDetail }) {
  const days = scheduleOf(event);
  if (!days) {
    return null;
  }
  // The age category is named only where the event has more than one
  const ageCategories = new Set(event.divisions.map((division) => division.ageCategory));
  return (
    <section aria-labelledby="schedule" className="mt-8">
      <h2 id="schedule" className="font-display text-lg font-bold">
        Schedule
      </h2>
      <div className="mt-3 overflow-x-auto pb-1">
        <ol className="grid auto-cols-[minmax(6.25rem,1fr)] grid-flow-col gap-2">
          {days.map(({ day, items }) => (
            <li
              key={day}
              className={`flex flex-col gap-1.5 rounded-lg border border-line px-3 py-2.5 text-sm ${
                items.length === 0 ? "bg-surface-sunken" : ""
              }`}
            >
              <span className="text-xs font-semibold text-ink-muted">
                {formatCompetitionDate(day)}
              </span>
              {items.length === 0 && <span className="text-ink-subtle">Rest day</span>}
              {items.map((item) => (
                <span key={`${item.discipline}-${item.ageCategory}-${item.label}`} className="leading-snug">
                  <span className="font-semibold">
                    <DisciplineCode discipline={item.discipline} />
                    {ageCategories.size > 1 && ` ${AGE_CATEGORY_LABELS[item.ageCategory]}`}
                  </span>{" "}
                  {item.byApparatus ? (
                    <>
                      {item.label}{" "}
                      {item.competitions.map((competition, index) => (
                        <span key={competition.slug}>
                          {index > 0 && " "}
                          <Link to={competitionPath(event.slug, competition)} className="hover:underline">
                            <ApparatusCode apparatus={competition.apparatus!} />
                          </Link>
                        </span>
                      ))}
                    </>
                  ) : (
                    <Link to={competitionPath(event.slug, item.competitions[0])} className="hover:underline">
                      {item.label}
                    </Link>
                  )}
                </span>
              ))}
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}
