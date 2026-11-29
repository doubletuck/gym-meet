import { Link } from "react-router";

import type {
  CompetitionOutcome,
  CompetitionSummary,
  Discipline,
  DivisionCompetitions,
  Participation,
  RankingSummary,
  Standing,
  StandingPlacing,
} from "~/api/types";
import { ApparatusCode, Division } from "~/components/Abbreviation";
import { Country, Placing } from "~/components/results/parts";
import { finishOf, type Finish } from "~/lib/finish";
import { athleteName, formatCompetitionDate, formatScore } from "~/lib/format";
import { competitionPath } from "~/lib/labels";
import { Nation } from "./Nation";

/** "199 athletes · 70 nations · 24 teams"; a nation is left out where everyone shares it (a national meet). */
export function participationText(participation: Participation): string {
  const { athletes, nations, teams } = participation;
  return [
    plural(athletes, "athlete"),
    nations > 1 ? plural(nations, "nation") : null,
    teams > 0 ? plural(teams, "team") : null,
  ]
    .filter(Boolean)
    .join(" · ");
}

function plural(count: number, noun: string): string {
  return `${count.toLocaleString("en-GB")} ${noun}${count === 1 ? "" : "s"}`;
}

/** A division's competitions in the order held, each with what it decided. */
export function DivisionCard({ eventSlug, division }: { eventSlug: string; division: DivisionCompetitions }) {
  const outcomes = new Map(division.outcomes.map((outcome) => [outcome.competitionId, outcome]));
  return (
    <section className="flex min-w-0 flex-col gap-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <h2 className="font-semibold">
          <Division discipline={division.discipline} ageCategory={division.ageCategory} />
        </h2>
        {division.participation.athletes > 0 && (
          <p className="text-sm text-gray-600 dark:text-gray-400">{participationText(division.participation)}</p>
        )}
      </div>
      <ul className="divide-y divide-gray-200 rounded-lg border border-gray-200 dark:divide-gray-800 dark:border-gray-800">
        {/* A ranking with no competition of its own (a mixed team's qualification) comes first */}
        {division.rankings.map((ranking) => (
          <CompetitionRow key={ranking.slug} eventSlug={eventSlug} competition={ranking} />
        ))}
        {division.competitions.map((competition) => (
          <CompetitionRow
            key={competition.slug}
            eventSlug={eventSlug}
            competition={competition}
            outcome={outcomes.get(competition.id)}
            discipline={division.discipline}
          />
        ))}
      </ul>
    </section>
  );
}

function CompetitionRow({
  eventSlug,
  competition,
  outcome,
  discipline = competition.discipline,
}: {
  eventSlug: string;
  competition: CompetitionSummary | RankingSummary;
  outcome?: CompetitionOutcome;
  discipline?: Discipline;
}) {
  const finals = outcome?.standings.filter((standing) => standing.purpose === "FINAL") ?? [];
  const leaders = outcome?.standings.filter((standing) => standing.purpose !== "FINAL") ?? [];
  const finish = finals.length === 1 ? finishOf(finals[0], discipline) : null;
  const showField = "type" in competition && competition.type === "C1" && outcome && outcome.participation.athletes > 0;
  return (
    // The title's link covers the row; the names in it link to their athletes over it
    <li className="relative px-4 py-3 hover:bg-gray-50 dark:hover:bg-gray-900">
      <div className="flex items-baseline justify-between gap-4">
        <span className="flex flex-wrap items-baseline gap-x-2 gap-y-1">
          <Link
            to={competitionPath(eventSlug, competition)}
            className="font-medium after:absolute after:inset-0 hover:underline"
          >
            {competition.name}
          </Link>
          {finish && <FinishTag finish={finish} />}
        </span>
        <span className="shrink-0 text-sm text-gray-500">
          {formatCompetitionDate(competition.date, competition.endDate)}
        </span>
      </div>
      {showField && (
        <p className="mt-1 text-sm text-gray-600 dark:text-gray-400">
          {participationText(outcome.participation)} · {plural(outcome.participation.routines, "routine")}
        </p>
      )}
      {finals.length === 1 && <Podium standing={finals[0]} />}
      {finals.length > 1 && (
        <ul className="mt-2 space-y-1 text-sm">
          {finals.map((standing) => (
            <li key={standingKey(standing)} className="flex flex-wrap items-center gap-x-2 gap-y-1">
              <span className="w-10 shrink-0 text-gray-500">
                <StandingLabel standing={standing} />
              </span>
              {standing.placings
                .filter((placing) => placing.rank === 1)
                .map((placing) => (
                  <Placed key={placingKey(placing)} placing={placing} />
                ))}
            </li>
          ))}
        </ul>
      )}
      {leaders.length > 0 && (
        <p className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-sm text-gray-600 dark:text-gray-400">
          {leaders.map((standing) => (
            <span key={standingKey(standing)} className="inline-flex flex-wrap items-center gap-x-1.5">
              {LEADER_LABELS[standing.type]}:
              {standing.placings.map((placing) => (
                <Placed key={placingKey(placing)} placing={placing} plain />
              ))}
            </span>
          ))}
        </p>
      )}
    </li>
  );
}

const LEADER_LABELS: Record<Standing["type"], string> = {
  TEAM: "Top team",
  AA: "Top all-around",
  APPARATUS: "Top qualifier",
};

function StandingLabel({ standing }: { standing: Standing }) {
  if (standing.apparatus) {
    return <ApparatusCode apparatus={standing.apparatus} />;
  }
  return standing.type === "TEAM" ? (
    "Team"
  ) : (
    <abbr title="All-Around" className="no-underline">
      AA
    </abbr>
  );
}

/** The medallists in order, a line each, the gold medallists stressed. */
function Podium({ standing }: { standing: Standing }) {
  return (
    <ol className="mt-2 space-y-1">
      {standing.placings.map((placing) => {
        const gold = placing.rank === 1;
        return (
          <li
            key={placingKey(placing)}
            className={`flex items-center gap-2 ${gold ? "" : "text-sm text-gray-600 dark:text-gray-400"}`}
          >
            <Placing rank={placing.rank} medal />
            <Name placing={placing} className={gold ? "font-medium" : ""} />
            <span className={`ml-auto pl-2 tabular-nums ${gold ? "font-semibold" : ""}`}>
              {formatScore(placing.score)}
            </span>
          </li>
        );
      })}
    </ol>
  );
}

/** A medallist or leader with their score, inline. */
function Placed({ placing, plain = false }: { placing: StandingPlacing; plain?: boolean }) {
  return (
    <span className="inline-flex items-center gap-1.5">
      {!plain && <Placing rank={placing.rank} medal />}
      <Name placing={placing} className="font-medium text-gray-900 dark:text-gray-100" />
      <span className="tabular-nums">{formatScore(placing.score)}</span>
    </span>
  );
}

/** An athlete's name linking to their page, with their NOC; or a team's country. */
function Name({ placing, className = "" }: { placing: StandingPlacing; className?: string }) {
  if (placing.athlete) {
    return (
      <span className="inline-flex items-center gap-1.5">
        <Link to={`/athletes/${placing.athlete.id}`} className={`relative hover:underline ${className}`}>
          {athleteName(placing.athlete)}
        </Link>
        {placing.noc && <Nation noc={placing.noc} />}
      </span>
    );
  }
  return <span className={className}>{placing.noc ? <Country noc={placing.noc} /> : placing.team}</span>;
}

function FinishTag({ finish }: { finish: Finish }) {
  const text =
    finish.kind === "close" ? `Won by ${formatScore(finish.margin)}` : finish.kind === "tied" ? "Tied" : "Tie-break";
  return (
    <span className="rounded bg-yellow-100 px-1.5 py-0.5 text-xs font-semibold text-yellow-800 dark:bg-yellow-900 dark:text-yellow-100">
      {text}
    </span>
  );
}

function standingKey(standing: Standing): string {
  return `${standing.type}-${standing.apparatus ?? ""}-${standing.purpose}`;
}

function placingKey(placing: StandingPlacing): string {
  return `${placing.rank}-${placing.athlete?.id ?? placing.team}`;
}
