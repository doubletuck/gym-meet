import { useSuspenseQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { data, Link, useSearchParams } from "react-router";

import type { Route } from "./+types/competition";
import { competitionResultsQuery, eventQuery, queryClient, rankingResultsQuery } from "~/api/client";
import type { Apparatus, CompetitionResults } from "~/api/types";
import {
  AllAroundTable,
  ScoreTable,
  StandingsTable,
  TeamTable,
  VaultTable,
  firstVaults,
  standingsApparatus,
  teamApparatus,
  vaultFinalQualifying,
} from "~/components/results/tables";
import { formatCompetitionDate } from "~/lib/format";
import { columnKey, isMixed, ranksFirstVault, VAULT_FINAL_QUALIFYING, type ApparatusColumn } from "~/lib/labels";
import { Abbreviation, ApparatusCode, Division } from "~/components/Abbreviation";
import { ApparatusChipLabel, apparatusChipClass, CHIP, PRESSED, UNPRESSED } from "~/components/Choice";
import { CompetitionNav, DivisionNav } from "~/components/results/CompetitionNav";
import { SourceNote } from "~/components/results/parts";

/**
 * Finds the competition the address names, or a ranking with no competition of its own (a mixed
 * team's qualification), then loads its results.
 */
export async function clientLoader({ params }: Route.ClientLoaderArgs) {
  const event = await queryClient.ensureQueryData(eventQuery(params.eventSlug));
  const division = event.divisions.find(
    (candidate) =>
      candidate.discipline.toLowerCase() === params.discipline &&
      candidate.ageCategory.toLowerCase() === params.ageCategory,
  );
  const competition = division?.competitions.find((candidate) => candidate.slug === params.competitionSlug);
  if (competition) {
    await queryClient.ensureQueryData(competitionResultsQuery(competition.id));
    return { kind: "competition" as const, id: competition.id, eventTitle: event.title, title: competition.name };
  }
  const ranking = division?.rankings.find((candidate) => candidate.slug === params.competitionSlug);
  if (ranking) {
    await queryClient.ensureQueryData(rankingResultsQuery(ranking.id));
    return { kind: "ranking" as const, id: ranking.id, eventTitle: event.title, title: ranking.name };
  }
  throw data(null, { status: 404 });
}

export function meta({ loaderData }: Route.MetaArgs): Route.MetaDescriptors {
  return [{ title: `${loaderData.title}, ${loaderData.eventTitle}: Gym Meet` }];
}

/** A view of the results; an apparatus's view shows as that apparatus's chip. */
type View = { key: string; label: ReactNode; apparatus?: Apparatus };

/** An apparatus's view: its code, with the discipline where both are shown (a mixed team's "M FX"). */
function apparatusView(column: ApparatusColumn, mixed: boolean): View {
  return {
    key: columnKey(column, mixed),
    label: <ApparatusCode apparatus={column.apparatus} discipline={mixed ? column.discipline : undefined} />,
    apparatus: column.apparatus,
  };
}

/**
 * The views a competition's results offer, in the order a results book prints
 * them. A championship qualification's vault is two views: the first vault,
 * which counts for team and all-around, and the two-vault ranking for the
 * vault final.
 */
function viewsOf(results: CompetitionResults, rankedOnFirstVault: boolean, mixed: boolean): View[] {
  return [
    ...(results.teams.length ? [{ key: "teams", label: "Team" }] : []),
    ...(results.allAround.length
      ? [{ key: "all-around", label: <Abbreviation short="AA" label="All-Around" spoken /> }]
      : []),
    ...results.apparatus.flatMap(({ discipline, apparatus, scores }) => [
      apparatusView({ discipline, apparatus }, mixed),
      ...(apparatus === "VT" && rankedOnFirstVault && scores.some((row) => row.secondRoutine)
        ? [
            {
              key: VAULT_FINAL_QUALIFYING,
              apparatus: "VT" as const,
              label: (
                <>
                  <ApparatusCode apparatus="VT" /> Final Qual
                </>
              ),
            },
          ]
        : []),
    ]),
  ];
}

export default function Results({ loaderData, params }: Route.ComponentProps) {
  return loaderData.kind === "competition" ? (
    <Competition id={loaderData.id} title={loaderData.title} eventSlug={params.eventSlug} />
  ) : (
    <Ranking id={loaderData.id} title={loaderData.title} eventSlug={params.eventSlug} />
  );
}

/** The view the address names (`?view=`), and the athlete whose rows to highlight (`?athlete=`). */
function useViews(views: View[]) {
  const [searchParams] = useSearchParams();
  const current = views.find((view) => view.key === searchParams.get("view")) ?? views[0];
  // A link from an athlete's page highlights their rows, kept as the views change
  const athleteParam = Number(searchParams.get("athlete"));
  const athleteId = Number.isInteger(athleteParam) && athleteParam > 0 ? athleteParam : undefined;
  return { current, athleteId };
}

function ViewNav({ views, current, athleteId }: { views: View[]; current?: View; athleteId?: number }) {
  const viewPath = (key: string) =>
    `?${new URLSearchParams({ view: key, ...(athleteId != null && { athlete: String(athleteId) }) })}`;
  if (views.length < 2) {
    return null;
  }
  return (
    <nav aria-label="Results" className="mt-4">
      <ul className="flex flex-wrap gap-2">
        {views.map((view) => {
          const selected = view.key === current?.key;
          return (
            <li key={view.key}>
              <Link
                to={viewPath(view.key)}
                replace
                preventScrollReset
                aria-current={selected ? "page" : undefined}
                className={
                  view.apparatus
                    ? apparatusChipClass(view.apparatus, selected)
                    : `${CHIP} ${selected ? PRESSED : UNPRESSED}`
                }
              >
                {view.apparatus ? (
                  <ApparatusChipLabel apparatus={view.apparatus}>{view.label}</ApparatusChipLabel>
                ) : (
                  view.label
                )}
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}

/**
 * The event, which division and competition these results are, and the way to the event's other
 * results: its divisions, the division's competitions, and a tab's apparatus, rounds, matches or parts.
 */
function Header({
  eventSlug,
  slug,
  title,
  discipline,
  ageCategory,
  date,
  endDate,
  view,
  athleteId,
}: {
  eventSlug: string;
  slug: string;
  title: string;
  discipline: CompetitionResults["competition"]["discipline"];
  ageCategory: CompetitionResults["competition"]["ageCategory"];
  date: string;
  endDate: string | null;
  view: string | null;
  athleteId?: number;
}) {
  const { data: event } = useSuspenseQuery(eventQuery(eventSlug));
  const where = { event, discipline, ageCategory, slug, view };
  return (
    <>
      <nav aria-label="Breadcrumb" className="text-body-sm">
        <Link to="/" className="text-berry underline hover:text-berry-strong">
          Competitions
        </Link>
        <span className="text-ink-subtle"> / </span>
        <Link to={`/events/${eventSlug}`} className="text-berry underline hover:text-berry-strong">
          {event.title}
        </Link>
      </nav>
      <div className="mt-2 flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <h1 className="font-display text-title">{event.title}</h1>
          <p className="mt-1 text-body-sm text-ink-muted">
            <Division discipline={discipline} ageCategory={ageCategory} /> · {title} ·{" "}
            {formatCompetitionDate(date, endDate)}
          </p>
        </div>
        <DivisionNav {...where} />
      </div>
      <CompetitionNav {...where} athleteId={athleteId} />
    </>
  );
}

/**
 * A ranking listed as a page of its own. A mixed team's qualification: its teams and the scores
 * that counted toward them, from the men's and women's Competition I. A split competition's
 * combined standings: its team and all-around, each row with its parts, and its apparatus standings.
 */
function Ranking({ id, title, eventSlug }: { id: number; title: string; eventSlug: string }) {
  const { data: results } = useSuspenseQuery(rankingResultsQuery(id));
  const { ranking } = results;
  const columns = standingsApparatus(ranking.discipline, results);
  const mixed = isMixed(columns);
  const qualification = ranking.purpose === "QUALIFYING";
  const views: View[] = [
    ...(results.teams.length ? [{ key: "teams", label: "Team" }] : []),
    ...(results.allAround.length
      ? [{ key: "all-around", label: <Abbreviation short="AA" label="All-Around" spoken /> }]
      : []),
    ...results.apparatus.map((column) => apparatusView(column, mixed)),
    ...results.apparatusStandings.map(({ apparatus }) =>
      apparatusView({ discipline: ranking.discipline, apparatus }, false),
    ),
  ];
  const { current, athleteId } = useViews(views);
  return (
    <>
      <Header
        eventSlug={eventSlug}
        slug={ranking.slug}
        title={title}
        discipline={ranking.discipline}
        ageCategory={ranking.ageCategory}
        date={ranking.startDate}
        endDate={ranking.endDate}
        view={current?.key ?? null}
        athleteId={athleteId}
      />
      <ViewNav views={views} current={current} athleteId={athleteId} />
      <div className="mt-4">
        {!current && <p className="text-ink-muted">No results have been published for these standings.</p>}
        {current?.key === "teams" && (
          <TeamTable rows={results.teams} apparatus={columns} qualification={qualification} />
        )}
        {current?.key === "all-around" && (
          <AllAroundTable
            rows={results.allAround}
            apparatus={columns.map((column) => column.apparatus)}
            qualification={qualification}
            athleteId={athleteId}
          />
        )}
        {results.apparatus
          .filter((list) => columnKey(list, mixed) === current?.key)
          .map(({ discipline, apparatus, scores }) => (
            <ScoreTable
              key={columnKey({ discipline, apparatus }, mixed)}
              apparatus={apparatus}
              discipline={mixed ? discipline : undefined}
              scores={scores}
              qualification={false}
              athleteId={athleteId}
            />
          ))}
        {results.apparatusStandings
          .filter(({ apparatus }) => apparatus === current?.key)
          .map(({ apparatus, rows }) => (
            <StandingsTable key={apparatus} apparatus={apparatus} rows={rows} athleteId={athleteId} />
          ))}
      </div>
      <SourceNote
        eventTitle={results.event.title}
        rankBasis={current?.key === "teams" ? results.teamRankBasis : null}
      />
    </>
  );
}

function Competition({ id, title, eventSlug }: { id: number; title: string; eventSlug: string }) {
  const { data: results } = useSuspenseQuery(competitionResultsQuery(id));
  const { competition } = results;

  // Q columns only where the standings qualify to a later competition, not where they decided a title
  const { purposes } = competition;
  const qualifying = {
    teams: purposes.team === "QUALIFYING",
    allAround: purposes.allAround === "QUALIFYING",
    apparatus: purposes.apparatus === "QUALIFYING",
  };
  const rankedOnFirstVault = ranksFirstVault(competition);
  const columns = standingsApparatus(competition.discipline, results);
  const mixed = isMixed(columns);
  const views = viewsOf(results, rankedOnFirstVault, mixed);
  const { current, athleteId } = useViews(views);

  return (
    <>
      <Header
        eventSlug={eventSlug}
        slug={competition.slug}
        title={title}
        discipline={competition.discipline}
        ageCategory={competition.ageCategory}
        date={competition.startDate}
        endDate={competition.endDate}
        view={current?.key ?? null}
        athleteId={athleteId}
      />
      <ViewNav views={views} current={current} athleteId={athleteId} />

      <div className="mt-4">
        {!current && <p className="text-ink-muted">No results have been published for this competition.</p>}
        {current?.key === "teams" && (
          <TeamTable
            rows={results.teams}
            apparatus={teamApparatus(columns, results.teams)}
            qualification={qualifying.teams}
          />
        )}
        {current?.key === "all-around" && (
          <AllAroundTable
            rows={results.allAround}
            apparatus={columns.map((column) => column.apparatus)}
            qualification={qualifying.allAround}
            athleteId={athleteId}
          />
        )}
        {results.apparatus
          .filter((list) => columnKey(list, mixed) === current?.key)
          .map(({ discipline, apparatus, scores }) =>
            apparatus !== "VT" ? (
              <ScoreTable
                key={columnKey({ discipline, apparatus }, mixed)}
                apparatus={apparatus}
                discipline={mixed ? discipline : undefined}
                scores={scores}
                qualification={qualifying.apparatus}
                athleteId={athleteId}
              />
            ) : rankedOnFirstVault ? (
              // The vault final's qualifiers are marked in its own view
              <ScoreTable
                key={apparatus}
                apparatus={apparatus}
                scores={firstVaults(scores)}
                qualification={false}
                athleteId={athleteId}
              />
            ) : (
              <VaultTable key={apparatus} scores={scores} qualification={qualifying.apparatus} athleteId={athleteId} />
            ),
          )}
        {current?.key === VAULT_FINAL_QUALIFYING &&
          results.apparatus
            .filter(({ apparatus }) => apparatus === "VT")
            .map(({ scores }) => (
              <VaultTable
                key={VAULT_FINAL_QUALIFYING}
                scores={vaultFinalQualifying(scores)}
                qualification
                caption="Vault final qualification"
                athleteId={athleteId}
              />
            ))}
      </div>

      <SourceNote
        eventTitle={results.event.title}
        rankBasis={current?.key === "teams" ? results.teamRankBasis : null}
      />
    </>
  );
}
