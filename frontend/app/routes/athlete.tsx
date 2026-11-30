import { useSuspenseQuery } from "@tanstack/react-query";
import { data } from "react-router";

import type { Route } from "./+types/athlete";
import { athleteQuery, queryClient } from "~/api/client";
import { DisciplineCode } from "~/components/Abbreviation";
import { CareerResults, PersonalBests } from "~/components/athletes/career";
import { Country } from "~/components/results/parts";
import { athleteName, formatDate } from "~/lib/format";

function athleteId(params: Route.ClientLoaderArgs["params"]): number {
  const id = Number(params.athleteId);
  if (!Number.isInteger(id)) {
    throw data(null, { status: 404 });
  }
  return id;
}

export async function clientLoader({ params }: Route.ClientLoaderArgs) {
  const athlete = await queryClient.ensureQueryData(athleteQuery(athleteId(params)));
  return { id: athlete.id, name: athleteName(athlete) };
}

export function meta({ loaderData }: Route.MetaArgs): Route.MetaDescriptors {
  return [{ title: `${loaderData.name}: Gym Meet` }];
}

export default function Athlete({ loaderData }: Route.ComponentProps) {
  const { data: athlete } = useSuspenseQuery(athleteQuery(loaderData.id));
  const latest = athlete.entries[0];

  return (
    <>
      <h1 className="font-display text-title">{athleteName(athlete)}</h1>
      <p className="mt-1 text-body-sm text-ink-muted">
        {latest && (
          <>
            <Country noc={latest.noc} /> ·{" "}
          </>
        )}
        <DisciplineCode discipline={athlete.discipline} />
        {athlete.birthDate != null ? (
          <> · Born {formatDate(athlete.birthDate)}</>
        ) : (
          athlete.birthYear != null && <> · Born {athlete.birthYear}</>
        )}
      </p>
      {athlete.otherNames.length > 0 && (
        <p className="mt-1 text-body-sm text-ink-subtle">Also printed as {athlete.otherNames.join(", ")}</p>
      )}

      {(athlete.personalBests.length > 0 || athlete.allAroundBest) && (
        <section className="mt-6">
          <h2 className="font-display text-heading">Personal Bests</h2>
          <div className="mt-2">
            <PersonalBests athlete={athlete} />
          </div>
        </section>
      )}

      <section className="mt-6">
        <h2 className="font-display text-heading">Results</h2>
        <div className="mt-2">
          <CareerResults athlete={athlete} />
        </div>
      </section>
    </>
  );
}
