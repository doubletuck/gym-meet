import { useState } from "react";

import { UNPRESSED } from "~/components/Choice";
import { Country } from "~/components/results/parts";

/** How many countries show before "more". */
const SHOWN = 6;

/** The countries of a name search's results, each narrowing the search to it, the most athletes first. */
export function CountryFacets({
  countries,
  onPick,
}: {
  countries: { noc: string; count: number }[];
  onPick: (noc: string) => void;
}) {
  const [expanded, setExpanded] = useState(false);
  const shown = expanded ? countries : countries.slice(0, SHOWN);
  const hidden = countries.length - shown.length;

  return (
    <div role="group" aria-label="Narrow to a country" className="mt-3 flex flex-wrap items-center gap-1.5">
      <span className="mr-1 text-sm text-gray-500">Narrow to:</span>
      {shown.map(({ noc, count }) => (
        <button
          key={noc}
          type="button"
          onClick={() => onPick(noc)}
          className={`rounded-full border px-3 py-1 text-sm ${UNPRESSED}`}
        >
          <Country noc={noc} /> <span className="text-gray-500 dark:text-gray-400">{count}</span>
        </button>
      ))}
      {hidden > 0 && (
        <button
          type="button"
          onClick={() => setExpanded(true)}
          className="px-2 py-1 text-sm text-blue-700 hover:underline dark:text-blue-300"
        >
          +{hidden} more
        </button>
      )}
    </div>
  );
}
