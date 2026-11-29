import type { ReactNode } from "react";

export const PRESSED =
  "border-blue-700 bg-blue-50 text-blue-800 dark:border-blue-400 dark:bg-blue-950 dark:text-blue-300";
export const UNPRESSED =
  "border-gray-200 bg-gray-100 hover:border-gray-400 dark:border-gray-700 dark:bg-gray-800 dark:hover:border-gray-500";

/** A button that stays pressed while its filter is on. */
export function Toggle({ pressed, onClick, children }: { pressed: boolean; onClick: () => void; children: ReactNode }) {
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
