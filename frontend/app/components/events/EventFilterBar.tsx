import type { ReactNode } from "react";

import { type Age, type EventFilters, type Tier, TIERS } from "~/lib/eventFilters";

const PRESSED = "border-blue-700 bg-blue-50 text-blue-800 dark:border-blue-400 dark:bg-blue-950 dark:text-blue-300";
const UNPRESSED =
  "border-gray-200 bg-gray-100 hover:border-gray-400 dark:border-gray-700 dark:bg-gray-800 dark:hover:border-gray-500";

/** A button that stays pressed while its filter is on. */
function Toggle({ pressed, onClick, children }: { pressed: boolean; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-pressed={pressed}
      onClick={onClick}
      className={`rounded-full border px-3 py-1 text-sm ${pressed ? PRESSED : UNPRESSED}`}
    >
      {children}
    </button>
  );
}

/** One choice of several, "All" first: a filter that is off or set to one value. */
function Choice<T extends string>({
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
    <div role="group" aria-label={label} className="flex flex-wrap gap-1.5">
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

/**
 * The events list's filters: year, name search, level tiers (several at once, each with how many
 * events it would show), discipline and age.
 */
export function EventFilterBar({
  years,
  year,
  onYearChange,
  filters,
  onChange,
  onTextChange,
  tierCounts,
}: {
  years: number[];
  year: number;
  onYearChange: (year: number) => void;
  filters: EventFilters;
  onChange: (filters: EventFilters) => void;
  onTextChange: (text: string) => void;
  tierCounts: Record<Tier, number>;
}) {
  const toggleTier = (tier: Tier) =>
    onChange({
      ...filters,
      tiers: filters.tiers.includes(tier) ? filters.tiers.filter((t) => t !== tier) : [...filters.tiers, tier],
    });

  return (
    <div className="mt-4 space-y-3">
      <div className="flex gap-2">
        <label>
          <span className="sr-only">Year</span>
          <select
            value={year}
            onChange={(e) => onYearChange(Number(e.target.value))}
            className="h-full rounded-lg border border-gray-300 bg-transparent px-2 py-2 dark:border-gray-700"
          >
            {years.map((y) => (
              <option key={y} value={y}>
                {y}
              </option>
            ))}
          </select>
        </label>
        <label className="min-w-0 flex-1">
          <span className="sr-only">Search by name or place</span>
          <input
            type="search"
            value={filters.q}
            onChange={(e) => onTextChange(e.target.value)}
            placeholder="Search by name or place"
            className="w-full rounded-lg border border-gray-300 bg-transparent px-3 py-2 dark:border-gray-700"
          />
        </label>
      </div>
      <div role="group" aria-label="Level" className="flex flex-wrap gap-1.5">
        {TIERS.map(({ tier, label }) => (
          <Toggle key={tier} pressed={filters.tiers.includes(tier)} onClick={() => toggleTier(tier)}>
            {label} <span className="text-gray-500 dark:text-gray-400">{tierCounts[tier]}</span>
          </Toggle>
        ))}
      </div>
      <div className="flex flex-wrap gap-x-4 gap-y-2">
        <Choice
          label="Discipline"
          options={[
            { value: "MAG", label: "MAG" },
            { value: "WAG", label: "WAG" },
          ]}
          value={filters.discipline}
          onChange={(discipline) => onChange({ ...filters, discipline })}
        />
        <Choice<Age>
          label="Age"
          options={[
            { value: "SR", label: "Senior" },
            { value: "JR", label: "Junior" },
          ]}
          value={filters.age}
          onChange={(age) => onChange({ ...filters, age })}
        />
      </div>
    </div>
  );
}
