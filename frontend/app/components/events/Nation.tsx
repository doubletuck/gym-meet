import { countryName, flagUrl } from "~/lib/countries";

/** A NOC by its code after its flag, the country's name as a tooltip and read out in full. */
export function Nation({ noc }: { noc: string }) {
  const flag = flagUrl(noc);
  return (
    <abbr title={countryName(noc)} className="inline-flex items-center gap-1 text-body-sm text-ink-subtle no-underline">
      {flag && (
        <img
          src={flag}
          alt=""
          loading="lazy"
          className="inline-block h-[0.75em] w-[1em] rounded-[1px] ring-1 ring-black/10 dark:ring-white/15"
        />
      )}
      <span aria-hidden="true">{noc}</span>
      <span className="sr-only">{countryName(noc)}</span>
    </abbr>
  );
}
