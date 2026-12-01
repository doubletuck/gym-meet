import type { ReactNode } from "react";

import type { Apparatus } from "~/api/types";
import { ApparatusIcon } from "./ApparatusIcon";
import { APPARATUS_TINT } from "./ApparatusTag";

/** Arena's FilterChip: a pill for a filter, or for a link to results. Add PRESSED or UNPRESSED. */
export const CHIP = "inline-flex h-7 items-center gap-1 rounded-full border px-3 text-body-sm whitespace-nowrap";
export const PRESSED = "border-berry bg-berry-soft font-semibold text-berry";
export const UNPRESSED = "border-line bg-surface-raised text-ink hover:border-berry hover:text-berry";

/**
 * A FilterChip for one apparatus, on that apparatus's tint: berry edges it on hover and when it's the one
 * shown. Its content is an ApparatusChipLabel.
 */
export const apparatusChipClass = (apparatus: Apparatus, selected: boolean) =>
  `${CHIP} text-ink ${APPARATUS_TINT[apparatus]} ${selected ? "border-berry font-semibold ring-1 ring-berry" : "border-transparent hover:border-berry"}`;

/** An apparatus chip's content: the apparatus's drawing, then its code. */
export function ApparatusChipLabel({ apparatus, children }: { apparatus: Apparatus; children: ReactNode }) {
  return (
    <>
      <ApparatusIcon apparatus={apparatus} className="size-4" />
      {children}
    </>
  );
}

/** A segmented switch (one of a few views, rounds or divisions): a sunken track whose selected segment is raised. */
export const SEGMENTS = "inline-flex flex-wrap gap-1 rounded-lg bg-surface-sunken p-1";
export const SEGMENT = "block whitespace-nowrap rounded-md px-2.5 py-1 text-body-sm";
export const SEGMENT_ON = "bg-surface-raised font-semibold text-ink shadow-card";
export const SEGMENT_OFF = "text-ink-muted hover:text-ink";

/** A button that stays pressed while its filter is on. */
export function Toggle({ pressed, onClick, children }: { pressed: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      onClick={onClick}
      className={`${CHIP} ${pressed ? PRESSED : UNPRESSED}`}
    >
      {children}
    </button>
  );
}

/** One choice of several, "All" first: a filter that is off or set to one value. */
export function Choice<T extends string>({
  label,
  options,
  value,
  onChange,
}: {
  label: string;
  options: { value: T; label: string }[];
  value: T | null;
  onChange: (value: T | null) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      <Toggle pressed={value == null} onClick={() => onChange(null)}>
        All
      </Toggle>
      {options.map((option) => (
        <Toggle key={option.value} pressed={value === option.value} onClick={() => onChange(option.value)}>
          {option.label}
        </Toggle>
      ))}
    </div>
  );
}
