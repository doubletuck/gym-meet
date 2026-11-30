import { useState } from "react";

import type { DivisionHighlights } from "~/api/types";
import { SEGMENT, SEGMENT_OFF, SEGMENT_ON, SEGMENTS } from "~/components/Choice";
import { Country } from "~/components/results/parts";
import { AGE_CATEGORY_LABELS } from "~/lib/labels";
import { medalTable } from "~/lib/medals";

const SHOWN = 8;

/**
 * The medals each nation won, for the whole event or one division. Left out where one nation
 * won them all (a national championship).
 */
export function MedalSummary({ divisions }: { divisions: DivisionHighlights[] }) {
  const withMedals = divisions.filter((division) => division.medals.length > 0);
  const [view, setView] = useState("all");
  const [showAll, setShowAll] = useState(false);
  if (medalTable(withMedals).length < 2) {
    return null;
  }
  // The age category is named only where the event has more than one
  const ageCategories = new Set(withMedals.map((division) => division.ageCategory));
  const views = [
    { key: "all", label: "All", divisions: withMedals },
    ...withMedals.map((division) => ({
      key: `${division.discipline}-${division.ageCategory}`,
      label:
        ageCategories.size > 1
          ? `${division.discipline} ${AGE_CATEGORY_LABELS[division.ageCategory]}`
          : division.discipline,
      divisions: [division],
    })),
  ];
  const current = views.find((option) => option.key === view) ?? views[0];
  const rows = medalTable(current.divisions);
  const shown = showAll ? rows : rows.slice(0, SHOWN);
  return (
    <section aria-labelledby="medals" className="mt-10">
      <h2 id="medals" className="font-display text-heading">
        Medal summary
      </h2>
      <div className="mt-4 max-w-xl rounded-lg border border-line bg-surface-raised p-4 shadow-card">
        {views.length > 2 && (
          <div role="group" aria-label="Division" className={`mb-3 ${SEGMENTS}`}>
            {views.map((option) => (
              <button
                key={option.key}
                type="button"
                aria-pressed={option.key === current.key}
                onClick={() => {
                  setView(option.key);
                  setShowAll(false);
                }}
                className={`min-h-9 ${SEGMENT} ${option.key === current.key ? SEGMENT_ON : SEGMENT_OFF}`}
              >
                {option.label}
              </button>
            ))}
          </div>
        )}
        <table className="w-full tabular-nums">
          <thead>
            <tr className="text-right text-eyebrow text-ink-subtle uppercase">
              <th scope="col" className="w-10 py-1.5 text-left font-medium">
                #
              </th>
              <th scope="col" className="py-1.5 text-left font-medium">
                Nation
              </th>
              <th scope="col" className="w-10 py-1.5 font-medium">
                <MedalHeading name="Gold" colors="bg-gold-fill text-gold-text" />
              </th>
              <th scope="col" className="w-10 py-1.5 font-medium">
                <MedalHeading name="Silver" colors="bg-silver-fill text-silver-text" />
              </th>
              <th scope="col" className="w-10 py-1.5 font-medium">
                <MedalHeading name="Bronze" colors="bg-bronze-fill text-bronze-text" />
              </th>
              <th scope="col" className="w-14 py-1.5 font-medium">
                Total
              </th>
            </tr>
          </thead>
          <tbody>
            {shown.map((row) => (
              <tr key={row.noc} className="border-t border-line text-right">
                <td className="py-2 text-left text-ink-subtle">
                  {row.tied ? "=" : ""}
                  {row.rank}
                </td>
                <td className="py-2 text-left">
                  <Country noc={row.noc} />
                </td>
                <td className="py-2">{row.gold}</td>
                <td className="py-2">{row.silver}</td>
                <td className="py-2">{row.bronze}</td>
                <td className="py-2 font-semibold">{row.total}</td>
              </tr>
            ))}
          </tbody>
        </table>
        {rows.length > SHOWN && (
          <button
            type="button"
            onClick={() => setShowAll(!showAll)}
            className="mt-2 min-h-9 text-body-sm text-berry hover:text-berry-strong hover:underline"
          >
            {showAll ? `Show the top ${SHOWN}` : `Show all ${rows.length} nations`}
          </button>
        )}
      </div>
    </section>
  );
}

function MedalHeading({ name, colors }: { name: string; colors: string }) {
  return (
    <abbr
      title={name}
      className={`inline-flex size-[26px] items-center justify-center rounded-full text-body-sm font-bold no-underline ${colors}`}
    >
      <span aria-hidden="true">{name[0]}</span>
      <span className="sr-only">{name}</span>
    </abbr>
  );
}
