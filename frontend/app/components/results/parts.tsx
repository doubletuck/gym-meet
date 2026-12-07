import type { ReactNode } from "react";
import { Link } from "react-router";

import type { Athlete, QualificationResult, RankStatus, Routine } from "~/api/types";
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

export function QualificationBadge({ result }: { result: QualificationResult | null }) {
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
      title={QUALIFICATION_LABELS[result]}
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

const MEDALS: Record<number, [name: string, colors: string]> = {
  1: ["Gold", "bg-gold-fill text-gold-text"],
  2: ["Silver", "bg-silver-fill text-silver-text"],
  3: ["Bronze", "bg-bronze-fill text-bronze-text"],
};

/** The box every placing sits in, so ranks line up whether or not they're on a medal disc. */
const PLACE =
  "inline-flex h-[26px] min-w-[26px] items-center justify-center rounded-full text-body-sm font-bold tabular-nums";

/**
 * A placing, on a disc in its medal's colour for the top three where `medal`
 * says the result wins one.
 */
export function Placing({
  rank,
  status,
  medal: awarded,
}: {
  rank: number | null | undefined;
  status?: RankStatus | null;
  medal: boolean;
}) {
  if (rank == null) {
    return status && status !== "RANKED" ? (
      <span className={`${PLACE} text-ink-subtle`}>
        <RankStatusCode status={status} />
      </span>
    ) : null;
  }
  const medal = awarded ? MEDALS[rank] : undefined;
  if (!medal) {
    return <span className={`${PLACE} text-ink-subtle`}>{rank}</span>;
  }
  const [name, colors] = medal;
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
