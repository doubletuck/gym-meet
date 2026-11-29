import { Link } from "react-router";

import type { AthleteCountry } from "~/api/types";
import { Country } from "~/components/results/parts";
import { type AthleteFilters, countriesToBrowse, writeAthleteFilters } from "~/lib/athleteFilters";

/** Every country with athletes in the chosen discipline, each opening its athletes. */
export function CountryGrid({ countries, filters }: { countries: AthleteCountry[]; filters: AthleteFilters }) {
  const shown = countriesToBrowse(countries, filters.discipline);
  return (
    <section aria-labelledby="browse-countries" className="mt-6">
      <h2 id="browse-countries" className="text-lg font-semibold">
        Browse by country
      </h2>
      {shown.length === 0 ? (
        <p className="mt-2 text-sm text-gray-500">No athletes have results yet.</p>
      ) : (
        <ul className="mt-3 grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-4">
          {shown.map((country) => (
            <li key={country.noc}>
              <Link
                to={`?${writeAthleteFilters({ q: "", noc: country.noc, discipline: filters.discipline })}`}
                className="block h-full rounded-lg border border-gray-200 px-3 py-2 hover:border-gray-400 hover:bg-gray-50 dark:border-gray-800 dark:hover:border-gray-600 dark:hover:bg-gray-900"
              >
                <span className="block truncate text-sm font-medium">
                  <Country noc={country.noc} />
                </span>
                <span className="block text-xs text-gray-500">
                  {filters.discipline !== "WAG" && `MAG ${country.mag}`}
                  {filters.discipline == null && " · "}
                  {filters.discipline !== "MAG" && `WAG ${country.wag}`}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
