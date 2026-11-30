import type { ReactNode } from "react";

import type { Apparatus } from "~/api/types";
import { ApparatusCode } from "./Abbreviation";
import { ApparatusIcon } from "./ApparatusIcon";

/** Each apparatus's soft tint: a wayfinding aid only, so the code is always shown with it. */
export const APPARATUS_TINT: Record<Apparatus, string> = {
  FX: "bg-app-fx",
  VT: "bg-app-vt",
  UB: "bg-app-ub",
  BB: "bg-app-bb",
  PH: "bg-app-ph",
  SR: "bg-app-sr",
  PB: "bg-app-pb",
  HB: "bg-app-hb",
};

/**
 * An apparatus's code beside its drawing, on the apparatus's tint.
 *
 * @param children the code as it should read, where it isn't just the apparatus's ("M FX")
 */
export function ApparatusTag({ apparatus, children }: { apparatus: Apparatus; children?: ReactNode }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-sm py-0.5 pr-2 pl-1.5 text-xs font-bold tracking-[0.03em] text-ink ${APPARATUS_TINT[apparatus]}`}
    >
      <ApparatusIcon apparatus={apparatus} className="size-4" />
      {children ?? <ApparatusCode apparatus={apparatus} />}
    </span>
  );
}
