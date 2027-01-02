import { Link } from "react-router";

import type {
  CompetitionOutcome,
  CompetitionSummary,
  Discipline,
  DivisionCompetitions,
  Participation,
  RankingOutcome,
  RankingSummary,
  Standing,
  StandingPlacing,
} from "~/api/types";
import { ApparatusCode, Division } from "~/components/Abbreviation";
import { Placing, TeamName } from "~/components/results/parts";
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

type Row =
  | { kind: "competition"; summary: CompetitionSummary; outcome?: CompetitionOutcome }
  | { kind: "ranking"; summary: RankingSummary; outcome?: RankingOutcome };

/**
 * A division's competitions in the order held, each with what it decided. A ranking listed as a page of
 * its own (a mixed team's qualification, a split competition's combined standings) comes before the
 * competitions starting the same day. The division's own title is shown where it isn't the event's
 * (a meet holding two championships).
 */
export function DivisionCard({
  eventSlug,
  eventTitle,
  division,
}: {
  eventSlug: string;
  eventTitle?: string;
  division: DivisionCompetitions;
}) {
  const outcomes = new Map(division.outcomes.map((outcome) => [outcome.competitionId, outcome]));
  const rankingOutcomes = new Map(division.rankingOutcomes.map((outcome) => [outcome.rankingId, outcome]));
  const rows: Row[] = [
    ...division.rankings.map((summary): Row => ({
      kind: "ranking",
      summary,
      outcome: rankingOutcomes.get(summary.id),
    })),
    ...division.competitions.map((summary): Row => ({
      kind: "competition",
      summary,
      outcome: outcomes.get(summary.id),
    })),
  ].sort((a, b) => a.summary.startDate.localeCompare(b.summary.startDate));
  return (
    <section className="flex min-w-0 flex-col gap-2">
      <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1">
        <h2 className="font-display text-heading">
          <Division discipline={division.discipline} ageCategory={division.ageCategory} />
        </h2>
        {division.participation.athletes > 0 && (
          <p className="text-body-sm text-ink-muted">{participationText(division.participation)}</p>
        )}
      </div>
      {eventTitle != null && division.title !== eventTitle && (
        <p className="-mt-1 text-body-sm text-ink-muted">{division.title}</p>
      )}
      {division.rules != null && <Rules rules={division.rules} />}
      <ul className="divide-y divide-line rounded-lg border border-line bg-surface-raised shadow-card">
        {rows.map((row) => (
          <CompetitionRow
            key={`${row.kind}-${row.summary.slug}`}
            eventSlug={eventSlug}
            competition={row.summary}
            outcome={row.outcome}
            discipline={division.discipline}
          />
        ))}
      </ul>
    </section>
  );
}

const RULES_SOURCE = /\s*Source: (https?:\/\/\S+)(?: \((.+)\))?\s*$/;

/** How the division was run, closed until asked for: a summary ending with its source, shown as a link. */
function Rules({ rules }: { rules: string }) {
  const source = rules.match(RULES_SOURCE);
  return (
    <details className="text-body-sm text-ink-muted">
      <summary className="w-fit cursor-pointer text-berry hover:text-berry-strong hover:underline">
        How this competition works
      </summary>
      <p className="mt-1">{rules.replace(RULES_SOURCE, "")}</p>
      {source && (
        <p className="mt-1">
          <a href={source[1]} className="text-berry hover:text-berry-strong hover:underline">
            Read the published rules
          </a>
          {source[2] && ` (${source[2]})`}
        </p>
      )}
    </details>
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
  outcome?: CompetitionOutcome | RankingOutcome;
  discipline?: Discipline;
}) {
  const finals = outcome?.standings.filter((standing) => standing.purpose === "FINAL") ?? [];
  const leaders = outcome?.standings.filter((standing) => standing.purpose !== "FINAL") ?? [];
  const finish = finals.length === 1 ? finishOf(finals[0], discipline) : null;
  // A combined standings page counts its parts' field; a mixed qualification has no field of its own
  const participation = outcome?.participation;
  const showField =
    participation != null &&
    participation.athletes > 0 &&
    ("purposes" in competition ? competition.type === "C1" : competition.purpose === "FINAL");
  return (
    // The title's link covers the row; the names in it link to their athletes over it
    <li className="relative px-4 py-3 hover:bg-surface-hover">
      <div className="flex items-baseline justify-between gap-4">
        <span className="flex flex-wrap items-baseline gap-x-2 gap-y-1">
          <Link
            to={competitionPath(eventSlug, competition)}
            className="font-semibold after:absolute after:inset-0 hover:underline"
          >
            {competition.name}
          </Link>
          {finish && <FinishTag finish={finish} />}
        </span>
        <span className="shrink-0 text-body-sm text-ink-subtle">
          {formatCompetitionDate(competition.startDate, competition.endDate)}
        </span>
      </div>
      {showField && (
        <p className="mt-1 text-body-sm text-ink-muted">
          {participationText(participation)} · {plural(participation.routines, "routine")}
        </p>
      )}
      {finals.length === 1 && <Podium standing={finals[0]} />}
      {finals.length > 1 && (
        <ul className="mt-2 space-y-1">
          {finals.map((standing) => (
            <li key={standingKey(standing)} className="flex flex-wrap items-center gap-x-2 gap-y-1">
              <span className="w-10 shrink-0 text-ink-subtle">
                <StandingLabel standing={standing} />
              </span>
              {standing.placings
                .filter((placing) => placing.medal === "GOLD")
                .map((placing) => (
                  <Placed key={placingKey(placing)} placing={placing} />
                ))}
            </li>
          ))}
        </ul>
      )}
      {leaders.length > 0 && (
        <p className="mt-1 flex flex-wrap gap-x-3 gap-y-1 text-body-sm text-ink-muted">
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

/** The medallists in order, a line each, alike: the medal discs tell the places apart. */
function Podium({ standing }: { standing: Standing }) {
  return (
    <ol className="mt-2 space-y-1 text-body text-ink-muted">
      {standing.placings.map((placing) => (
        <li key={placingKey(placing)} className="flex items-center gap-2">
          <Placing rank={placing.rank} medal={placing.medal} />
          <Name placing={placing} />
          <span className="ml-auto pl-2 tabular-nums">{formatScore(placing.score)}</span>
        </li>
      ))}
    </ol>
  );
}

/** A medallist or leader with their score, inline. */
function Placed({ placing, plain = false }: { placing: StandingPlacing; plain?: boolean }) {
  return (
    <span className="inline-flex items-center gap-1.5">
      {!plain && <Placing rank={placing.rank} medal={placing.medal} />}
      <Name placing={placing} className="font-medium text-ink" />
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
  return (
    <span className={className}>{placing.noc ? <TeamName noc={placing.noc} team={placing.team} /> : placing.team}</span>
  );
}

function FinishTag({ finish }: { finish: Finish }) {
  const text =
    finish.kind === "close" ? `Won by ${formatScore(finish.margin)}` : finish.kind === "tied" ? "Tied" : "Tie-break";
  return <span className="rounded-sm bg-surface-sunken px-1.5 py-0.5 text-tag text-ink-muted">{text}</span>;
}

function standingKey(standing: Standing): string {
  return `${standing.type}-${standing.apparatus ?? ""}-${standing.purpose}`;
}

function placingKey(placing: StandingPlacing): string {
  return `${placing.rank}-${placing.athlete?.id ?? placing.team}`;
}
