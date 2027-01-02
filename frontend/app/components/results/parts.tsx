import type { ReactNode } from "react";
import { Link } from "react-router";

import type { Athlete, Medal, QualificationResult, RankBasis, RankStatus, Routine } from "~/api/types";
import { Abbreviation } from "~/components/Abbreviation";
import { countryName, flagUrl } from "~/lib/countries";
import { athleteName, formatScore, formatValue } from "~/lib/format";
import { RANK_STATUS_LABELS } from "~/lib/labels";

const QUALIFICATION_LABELS: Record<QualificationResult, string> = {
  Q: "Qualified",
  R1: "First reserve",
  R2: "Second reserve",
  R3: "Third reserve",
  R4: "Fourth reserve",
  NR: "Not qualified: country already has two finalists",
};

/** @param next the competition qualified for, where the results say */
export function QualificationBadge({ result, next }: { result: QualificationResult | null; next?: string | null }) {
  if (!result) {
    return null;
  }
  const colors =
    result === "Q"
      ? "bg-qualified-fill text-qualified-text"
      : result === "NR"
        ? "bg-surface-sunken text-ink-muted"
        : "bg-reserve-fill text-reserve-text";
  return (
    <abbr
      title={result === "Q" && next ? `Qualified for ${next}` : QUALIFICATION_LABELS[result]}
      className={`rounded-sm px-1.5 py-0.5 text-tag tracking-[0.02em] no-underline ${colors}`}
    >
      {result}
    </abbr>
  );
}

/**
 * The gymnast's name, linking to their athlete page, over their country, the
 * way a narrow results column reads best; over their club instead where the
 * entry names one (national meets, where the country is everyone's).
 */
export function Gymnast({
  athlete,
  noc,
  club,
  children,
}: {
  athlete: Athlete;
  noc: string;
  club?: string | null;
  children?: ReactNode;
}) {
  return (
    <>
      <Link
        to={`/athletes/${athlete.id}`}
        // The row expands on a tap; following the link shouldn't also toggle it
        onClick={(e) => e.stopPropagation()}
        className="font-medium text-ink hover:underline"
      >
        {athleteName(athlete)}
      </Link>
      <span className="block text-body-sm text-ink-muted">
        <Country noc={noc} club={club} />
      </span>
      {children}
    </>
  );
}

/**
 * A country's name after its flag, where it has one; sized to the text around
 * it. Given a club, the club is named and the flag stands for the country,
 * which is named in full only when there's no flag.
 */
export function Country({ noc, club }: { noc: string; club?: string | null }) {
  const flag = flagUrl(noc);
  const country = countryName(noc);
  return (
    <>
      {flag && (
        <img
          src={flag}
          alt={club ? country : ""}
          title={club ? country : undefined}
          loading="lazy"
          className="mr-1.5 inline-block h-[0.75em] w-[1em] rounded-[1px] align-[-0.05em] ring-1 ring-black/10 dark:ring-white/15"
        />
      )}
      {club ? (flag ? club : `${club} · ${country}`) : country}
    </>
  );
}

/**
 * A team by its country, or by its own name where a NOC entered more than one ("CAN 1" reads
 * "Canada 1").
 */
export function TeamName({ noc, team }: { noc: string; team?: string | null }) {
  if (!team || team === noc) return <Country noc={noc} />;
  const number = team.startsWith(`${noc} `) ? team.slice(noc.length + 1) : null;
  return <Country noc={noc} club={number ? `${countryName(noc)} ${number}` : team} />;
}

/** A D score as published: a leading "!" marks one under inquiry. */
export function difficultyText(routine: Routine): string {
  const d = formatValue(routine.difficulty);
  return d && routine.difficultyInquiry ? `!${d}` : d;
}

export function statusLabel(routine: Routine): string {
  return { COMPLETED: "", DNS: "Did not start", INVALID_VAULT: "Invalid vault", UNKNOWN: "Unknown" }[routine.status];
}

/** A routine's score in a cell, with the status beside it when it isn't a completed routine (an invalid vault's 0.000). */
export function RoutineScore({ routine, score = routine.score }: { routine: Routine; score?: number | null }) {
  if (routine.status === "COMPLETED") {
    return formatScore(score);
  }
  if (score == null) {
    return <span className="font-normal text-ink-subtle">{statusLabel(routine)}</span>;
  }
  return (
    <>
      <span className="mr-1.5 text-body-sm font-normal whitespace-nowrap text-ink-subtle">{statusLabel(routine)}</span>
      {formatScore(score)}
    </>
  );
}

/**
 * Marks a score its team counted twice (one a team at the Swiss Cup), under the score. Beside the team's
 * total it gives the score itself, "13.800 ×2"; beside the score, what the total counted, "×2 = 27.600".
 */
export function DoubledMark({
  score,
  shows = "score",
  inline = false,
}: {
  /** The score, before doubling */
  score: number;
  shows?: "score" | "counted";
  /** On the same line, for a phone's line of scores */
  inline?: boolean;
}) {
  const counted = formatScore(score * 2);
  return (
    <span
      className={`text-score-part font-normal whitespace-nowrap text-ink-subtle no-underline ${inline ? "ml-1" : "block"}`}
      title={`Counted twice: ${formatScore(score)} added ${counted} to the team total`}
    >
      <span aria-hidden="true">{shows === "score" ? `${formatScore(score)} ×2` : `×2 = ${counted}`}</span>
      <span className="sr-only">
        (counted twice: {formatScore(score)} added {counted} to the team total)
      </span>
    </span>
  );
}

/** Why a result has no rank, as a short code with its meaning as a tooltip. */
export function RankStatusCode({ status }: { status: RankStatus }) {
  if (status === "RANKED") {
    return null;
  }
  const [short, label] = RANK_STATUS_LABELS[status];
  return <Abbreviation short={short} label={label} spoken />;
}

/** @param status why there's no rank, where the results say */
export function Rank({ rank, status }: { rank: number | null; status?: RankStatus | null }) {
  return (
    <span className="text-ink-subtle tabular-nums">
      {rank ?? (status && status !== "RANKED" ? <RankStatusCode status={status} /> : "–")}
    </span>
  );
}

const MEDALS: Record<Medal, [name: string, colors: string]> = {
  GOLD: ["Gold", "bg-gold-fill text-gold-text"],
  SILVER: ["Silver", "bg-silver-fill text-silver-text"],
  BRONZE: ["Bronze", "bg-bronze-fill text-bronze-text"],
};

/** The box every placing sits in, so ranks line up whether or not they're on a medal disc. */
const PLACE =
  "inline-flex h-[26px] min-w-[26px] items-center justify-center rounded-full text-body-sm font-bold tabular-nums";

/**
 * A placing, on a disc in the colour of the medal it won. The medal isn't always the
 * rank's: where awards are limited per country, the athlete ranked 4th can have the bronze.
 */
export function Placing({
  rank,
  status,
  medal,
}: {
  rank: number | null | undefined;
  status?: RankStatus | null;
  medal?: Medal | null;
}) {
  if (rank == null) {
    return status && status !== "RANKED" ? (
      <span className={`${PLACE} text-ink-subtle`}>
        <RankStatusCode status={status} />
      </span>
    ) : null;
  }
  if (!medal) {
    return <span className={`${PLACE} text-ink-subtle`}>{rank}</span>;
  }
  const [name, colors] = MEDALS[medal];
  return (
    <span title={`${name} medal`} className={`${PLACE} ${colors}`}>
      {rank}
      <span className="sr-only">, {name.toLowerCase()} medal</span>
    </span>
  );
}

/** A label-value list for an expanded row. */
export function DetailList({ items }: { items: [string, string][] }) {
  const shown = items.filter(([, value]) => value !== "");
  return (
    <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 sm:grid-cols-[auto_1fr_auto_1fr]">
      {shown.map(([label, value]) => (
        <div key={label} className="contents">
          <dt className="text-ink-subtle">{label}</dt>
          <dd className="tabular-nums">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

const RANK_NOTES: Record<RankBasis, string> = {
  PRINTED: "Ranks, ties and totals are shown as printed, not recalculated.",
  ADJUSTED:
    "Not every rank is as printed: some come from another official source or replace a printed one, for example to break a tie or give a final place.",
  CALCULATED: "The official results print no ranking here, so the ranks were calculated from the printed scores.",
};

/**
 * Where a page's results come from, and whether its ranks are the printed ones.
 *
 * @param rankBasis how the ranks of the view shown were set; null where it has none
 */
export function SourceNote({ eventTitle, rankBasis }: { eventTitle: string; rankBasis: RankBasis | null }) {
  return (
    <p className="mt-6 text-body-sm text-ink-subtle">
      Results as published in the official results of the {eventTitle}.{" "}
      {rankBasis ? RANK_NOTES[rankBasis] : "Scores are shown as printed, not recalculated."}
    </p>
  );
}

type Placed = { rank: number | null; medal: Medal | null };

/**
 * Under a final's table whose medals aren't those of its first three ranks, why: a limit per
 * country, the only reason the results have for it.
 */
export function MedalLimitNote({ rows }: { rows: Placed[] }) {
  const awarded = rows.some((row) => row.medal);
  if (!awarded || rows.every((row) => (row.rank != null && row.rank <= 3) === (row.medal != null))) {
    return null;
  }
  return (
    <p className="mt-2 text-body-sm text-ink-muted">
      Medals were limited to two per country. A third gymnast from the same country keeps the rank but receives no
      medal.
    </p>
  );
}
