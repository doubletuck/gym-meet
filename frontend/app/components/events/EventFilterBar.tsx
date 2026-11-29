import { Choice, Toggle } from "~/components/Choice";
import { type Age, type EventFilters, type Tier, TIERS } from "~/lib/eventFilters";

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
