import { Fragment } from "react";
import { Link } from "react-router";

import type { AthleteSummary } from "~/api/types";
import { DisciplineCode } from "~/components/Abbreviation";
import { Country } from "~/components/results/parts";
import { athleteName } from "~/lib/format";

/**
 * Athletes found, each with their country and any other they have entered for, discipline,
 * birth year and latest meet.
 */
export function AthleteList({ athletes }: { athletes: AthleteSummary[] }) {
  return (
    <ul className="mt-4 divide-y divide-gray-200 rounded-lg border border-gray-200 dark:divide-gray-800 dark:border-gray-800">
      {athletes.map((athlete) => (
        <li key={athlete.id}>
          <Link to={`/athletes/${athlete.id}`} className="block px-4 py-3 hover:bg-gray-50 dark:hover:bg-gray-900">
            <span className="font-medium">{athleteName(athlete)}</span>
            <Details athlete={athlete} />
          </Link>
        </li>
      ))}
    </ul>
  );
}

function Details({ athlete }: { athlete: AthleteSummary }) {
  const parts = [
    athlete.noc && (
      <>
        <Country noc={athlete.noc} />
        {athlete.otherNocs.map((noc) => (
          <Fragment key={noc}>
            , also <Country noc={noc} />
          </Fragment>
        ))}
      </>
    ),
    <DisciplineCode discipline={athlete.discipline} />,
    athlete.birthYear != null && `b. ${athlete.birthYear}`,
    athlete.latestEvent?.shortName,
  ].filter(Boolean);
  return (
    <span className="block text-xs text-gray-500">
      {parts.map((part, i) => (
        <Fragment key={i}>
          {i > 0 && " · "}
          {part}
        </Fragment>
      ))}
    </span>
  );
}
