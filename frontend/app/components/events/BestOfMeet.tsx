import { Link } from "react-router";

import type { ApparatusHighlights, DivisionHighlights, Peak, Spread } from "~/api/types";
import { ApparatusCode, Division } from "~/components/Abbreviation";
import { athleteName, formatScore, formatValue } from "~/lib/format";
import { Nation } from "./Nation";

/** Each division's highest score, D and E on every apparatus, and how D and E spread across the field. */
export function BestOfMeet({ divisions }: { divisions: DivisionHighlights[] }) {
  const shown = divisions.filter((division) => division.apparatus.length > 0);
  if (shown.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby="best" className="mt-10">
      <h2 id="best" className="text-lg font-semibold">
        Best of the meet
      </h2>
      <p className="mt-1 text-sm text-gray-600 dark:text-gray-400">
        On each apparatus: the highest score, D and E in any competition.
      </p>
      <div className="mt-4 grid gap-6 lg:grid-cols-2">
        {shown.map((division) => (
          <div
            key={`${division.discipline}-${division.ageCategory}`}
            className="flex min-w-0 flex-col gap-5 rounded-lg border border-gray-200 p-4 dark:border-gray-800"
          >
            <h3 className="text-sm font-semibold text-gray-600 dark:text-gray-400">
              <Division discipline={division.discipline} ageCategory={division.ageCategory} />
            </h3>
            <PeaksTable apparatus={division.apparatus} />
            <SpreadChart apparatus={division.apparatus} />
          </div>
        ))}
      </div>
    </section>
  );
}

function PeaksTable({ apparatus }: { apparatus: ApparatusHighlights[] }) {
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-sm">
        <thead>
          <tr className="text-left text-xs text-gray-600 dark:text-gray-400">
            <th scope="col" className="py-1.5 pr-2 font-medium">
              <span className="sr-only">Apparatus</span>
            </th>
            <th scope="col" className="py-1.5 pr-3 font-medium">
              Top score
            </th>
            <th scope="col" className="py-1.5 pr-3 font-medium">
              Top D
            </th>
            <th scope="col" className="py-1.5 font-medium">
              Top E
            </th>
          </tr>
        </thead>
        <tbody>
          {apparatus.map((row) => (
            <tr key={row.apparatus} className="border-t border-gray-100 align-top dark:border-gray-800">
              <th scope="row" className="py-2 pr-2 text-left font-semibold text-gray-600 dark:text-gray-400">
                <ApparatusCode apparatus={row.apparatus} />
              </th>
              <td className="py-2 pr-3">
                <PeakCell peak={row.score} format={formatScore} />
              </td>
              <td className="py-2 pr-3">
                <PeakCell peak={row.difficulty} format={formatValue} />
              </td>
              <td className="py-2">
                <PeakCell peak={row.execution} format={formatScore} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

/** The value, and who reached it: the first by surname, then how many more, named in a tooltip. */
function PeakCell({ peak, format }: { peak: Peak | null; format: (value: number) => string }) {
  if (!peak) {
    return <span className="text-gray-500">–</span>;
  }
  const [first, ...more] = peak.athletes;
  return (
    <>
      <span className="font-semibold tabular-nums">{format(peak.value)}</span>
      {first && (
        <span className="block text-xs text-gray-600 dark:text-gray-400">
          <Link to={`/athletes/${first.athlete.id}`} className="hover:underline">
            {athleteName(first.athlete)}
          </Link>{" "}
          <Nation noc={first.noc} />
          {more.length > 0 && (
            <>
              {" "}
              <abbr
                title={more.map((other) => `${athleteName(other.athlete)} (${other.noc})`).join(", ")}
                className="no-underline"
              >
                +{more.length} more
              </abbr>
            </>
          )}
        </span>
      )}
    </>
  );
}

type Panel = { label: string; spreads: { apparatus: ApparatusHighlights["apparatus"]; spread: Spread }[] };

/** Box plots of each apparatus' D and E scores in qualification; dots instead for a small field. */
function SpreadChart({ apparatus }: { apparatus: ApparatusHighlights[] }) {
  const panels: Panel[] = [
    { label: "D score", spreads: spreadsOf(apparatus, (row) => row.difficultySpread) },
    { label: "E score", spreads: spreadsOf(apparatus, (row) => row.executionSpread) },
  ].filter((panel) => panel.spreads.length > 0);
  if (panels.length === 0) {
    return null;
  }
  return (
    <div className="flex flex-col gap-2 border-t border-gray-200 pt-4 dark:border-gray-800">
      <h4 className="text-sm font-semibold">Spread of D and E scores in qualification</h4>
      <ul className="flex flex-wrap gap-x-4 gap-y-1 text-xs text-gray-600 dark:text-gray-400">
        <LegendItem symbol={<span className="h-px w-4 bg-gray-400" />}>Line: lowest to highest range</LegendItem>
        <LegendItem
          symbol={
            <span className="h-2.5 w-3 rounded-sm border border-blue-600 bg-blue-200 dark:border-blue-400 dark:bg-blue-900" />
          }
        >
          Box: the middle half of routines
        </LegendItem>
        <LegendItem symbol={<span className="h-3 w-0.5 bg-blue-900 dark:bg-blue-100" />}>
          Mark and number: the median
        </LegendItem>
        <LegendItem symbol={<span className="size-1.5 rounded-full bg-blue-600/60 dark:bg-blue-300/70" />}>
          Dot: each routine, in a field of fewer than 20
        </LegendItem>
      </ul>
      <div className="grid gap-5 sm:grid-cols-2">
        {panels.map((panel) => (
          <SpreadPanel key={panel.label} panel={panel} />
        ))}
      </div>
    </div>
  );
}

/** A legend entry, its symbol drawn as the chart draws that mark. */
function LegendItem({ symbol, children }: { symbol: React.ReactNode; children: React.ReactNode }) {
  return (
    <li className="flex items-center gap-1.5">
      <span aria-hidden="true" className="flex w-4 shrink-0 items-center justify-center">
        {symbol}
      </span>
      {children}
    </li>
  );
}

function spreadsOf(apparatus: ApparatusHighlights[], spreadOf: (row: ApparatusHighlights) => Spread | null) {
  return apparatus.flatMap((row) => {
    const spread = spreadOf(row);
    return spread ? [{ apparatus: row.apparatus, spread }] : [];
  });
}

/** The panel's scale: whole points either side of every value, a tick on each (every other past eight). */
export function scaleOf(spreads: Spread[]): { low: number; high: number; ticks: number[] } {
  const low = Math.floor(Math.min(...spreads.map((spread) => spread.min)));
  let high = Math.ceil(Math.max(...spreads.map((spread) => spread.max)));
  if (high === low) {
    high = low + 1;
  }
  const step = high - low > 8 ? 2 : 1;
  const ticks: number[] = [];
  for (let tick = low; tick <= high; tick += step) {
    ticks.push(tick);
  }
  return { low, high, ticks };
}

function SpreadPanel({ panel }: { panel: Panel }) {
  const { low, high, ticks } = scaleOf(panel.spreads.map(({ spread }) => spread));
  const at = (value: number) => `${((value - low) / (high - low)) * 100}%`;
  const width = (from: number, to: number) => `${((to - from) / (high - low)) * 100}%`;
  return (
    <div className="min-w-0">
      <span className="text-xs font-semibold text-gray-700 dark:text-gray-300">{panel.label}</span>
      <div className="mt-1 flex flex-col gap-1">
        {panel.spreads.map(({ apparatus, spread }) => (
          <div key={apparatus} className="grid grid-cols-[2rem_1fr_2.75rem] items-center gap-2">
            <span className="text-xs font-semibold text-gray-600 dark:text-gray-400">
              <ApparatusCode apparatus={apparatus} />
            </span>
            <div
              role="img"
              aria-label={`${panel.label}: lowest ${formatScore(spread.min)}, middle half ${formatScore(spread.q1)} to ${formatScore(spread.q3)}, median ${formatScore(spread.median)}, highest ${formatScore(spread.max)}, from ${spread.count} routines`}
              className="relative h-5 rounded bg-gray-50 dark:bg-gray-900"
            >
              {spread.values ? (
                spread.values.map((value, index) => (
                  <span
                    key={index}
                    className="absolute top-1/2 -ml-[3px] size-1.5 -translate-y-1/2 rounded-full bg-blue-600/60 dark:bg-blue-300/70"
                    style={{ left: at(value) }}
                  />
                ))
              ) : (
                <>
                  <span
                    className="absolute top-1/2 h-px bg-gray-400"
                    style={{ left: at(spread.min), width: width(spread.min, spread.max) }}
                  />
                  <span
                    className="absolute top-1 bottom-1 rounded-sm border border-blue-600 bg-blue-200 dark:border-blue-400 dark:bg-blue-900"
                    style={{ left: at(spread.q1), width: width(spread.q1, spread.q3) }}
                  />
                </>
              )}
              <span
                className="absolute top-0.5 bottom-0.5 -ml-px w-0.5 bg-blue-900 dark:bg-blue-100"
                style={{ left: at(spread.median) }}
              />
            </div>
            <span className="text-right text-xs font-semibold tabular-nums">{formatScore(spread.median)}</span>
          </div>
        ))}
        <div className="grid grid-cols-[2rem_1fr_2.75rem] gap-2" aria-hidden="true">
          <span />
          <div className="relative h-4 text-[0.6875rem] text-gray-500 tabular-nums">
            {ticks.map((tick) => (
              <span key={tick} className="absolute -translate-x-1/2" style={{ left: at(tick) }}>
                {tick}
              </span>
            ))}
          </div>
          <span />
        </div>
      </div>
    </div>
  );
}
