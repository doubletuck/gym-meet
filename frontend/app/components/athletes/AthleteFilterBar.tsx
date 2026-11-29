import { Choice, PRESSED } from "~/components/Choice";
import { Country } from "~/components/results/parts";
import type { AthleteDiscipline, AthleteFilters } from "~/lib/athleteFilters";
import { countryName } from "~/lib/countries";

/**
 * The athletes page's filters: name search, with a hint beneath it, and discipline. A country picked
 * from the countries to browse shows beside the disciplines, and clicking it clears it.
 */
export function AthleteFilterBar({
  text,
  onTextChange,
  hint,
  filters,
  onChange,
}: {
  text: string;
  onTextChange: (text: string) => void;
  hint?: string;
  filters: AthleteFilters;
  onChange: (filters: AthleteFilters) => void;
}) {
  return (
    <div className="mt-4 space-y-3">
      <div>
        <label className="block">
          <span className="sr-only">Search by name</span>
          <input
            type="search"
            value={text}
            onChange={(e) => onTextChange(e.target.value)}
            placeholder="Search by name"
            autoFocus
            aria-describedby={hint ? "athlete-search-hint" : undefined}
            className="w-full rounded-lg border border-gray-300 bg-transparent px-3 py-2 dark:border-gray-700"
          />
        </label>
        {hint && (
          <p id="athlete-search-hint" className="mt-1.5 text-sm text-gray-500">
            {hint}
          </p>
        )}
      </div>
      <div className="flex flex-wrap items-center gap-1.5">
        <Choice<AthleteDiscipline>
          label="Discipline"
          options={[
            { value: "MAG", label: "MAG" },
            { value: "WAG", label: "WAG" },
          ]}
          value={filters.discipline}
          onChange={(discipline) => onChange({ ...filters, discipline })}
        />
        {filters.noc && (
          <button
            type="button"
            onClick={() => onChange({ ...filters, noc: null })}
            aria-label={`Clear country: ${countryName(filters.noc)}`}
            className={`rounded-full border px-3 py-1 text-sm ${PRESSED}`}
          >
            <Country noc={filters.noc} />
            <span aria-hidden className="ml-1.5">
              ×
            </span>
          </button>
        )}
      </div>
    </div>
  );
}
