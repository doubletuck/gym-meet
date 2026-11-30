# Gym Meet front end

The public website for browsing elite artistic gymnastics results. It reads
everything from the backend's public API (`backend/docs/api/`) and changes
nothing.

Built with React Router 8 on Vite, React and TypeScript, TanStack Query for
loading data, and Tailwind CSS. It runs as a single-page app for now
(`ssr: false` in `react-router.config.ts`); pages can be pre-rendered later for
link previews.

## Running locally

Requires Node 24. Start the backend first (`backend/docs/development-run.md`);
the dev server forwards `/api` requests to it on port 8080.

```shell
npm install
npm run dev
```

The site is at http://localhost:5173.

If a page stays on "Loading…", the browser is likely holding a stale copy of a
script from before the dev server finished preparing its dependencies (usually
the first run after `npm install`). Reload without the cache: Cmd+Shift+R in
Chrome; in Safari, Develop → Empty Caches, then Option+Cmd+R.

## Commands

| Command | Does |
|---|---|
| `npm run dev` | Development server with hot reload |
| `npm test` | Runs the tests (Vitest) |
| `npm run typecheck` | Generates route types and checks TypeScript |
| `npm run build` | Production build into `build/client/` |
| `npm run format` | Formats the code with Prettier |
| `npm run api:types` | Regenerates `app/api/schema.d.ts` from the running backend's OpenAPI spec |

Run `npm run api:types` after changing the backend's API, with the backend
running, and commit the regenerated file.

## Layout

| Path | Holds |
|---|---|
| `app/app.css` | The Gym Meet Arena design tokens (`docs/design-system.md`, values from `docs/design-tokens.json`) as Tailwind theme variables: colours with their dark values, the fonts (Inter for text, Manrope for headings, bundled from `@fontsource-variable` and imported in `root.tsx`), the type scale, `rounded-panel` and the card shadow. A token becomes a utility (`bg-surface`, `text-ink-muted`, `font-display`, `text-title`) that follows the theme with no `dark:` variant. Arena's other radii are Tailwind's own: `radius-sm` is `rounded-sm`, `radius-md` is `rounded-lg` |
| `app/routes.ts` | The pages and their addresses |
| `app/routes/` | Events list (`/`), a year at a time (the latest by default), with filters by level tier, discipline, age and name or place, kept in the address (`?year=2025&tier=global,continental&d=wag&age=jr&q=euros`); its events grouped by the month they start in, each card opening its event and its division chips opening that division's results (see `app/components/events/EventList.tsx`, and `app/lib/eventFilters.ts` for the tiers and the filtering); an event (`/events/:eventSlug`), its competitions listed by division with what each decided (see `app/components/events/`); a division (`/events/:eventSlug/:discipline/:ageCategory`), which opens its first competition; a competition's results (`/events/:eventSlug/:discipline/:ageCategory/:competitionSlug`, e.g. `/events/2026-world-championships/wag/sr/beam-final`), titled with the event and the name the API gives the competition from its rankings ("Qualification", "Team and All-Around Final · Apparatus Qualification"); the same address names a ranking with no competition of its own (a mixed team's qualification), listed first in its division; athletes (`/athletes`), found by name, discipline and a country they have entered for, kept in the address (`?q=nemour&noc=alg&d=wag`); before a name or country is given every country is offered to browse, a name search's results offer their countries to narrow to, and a country picked shows as a pill beside the disciplines that clears it (see `app/components/athletes/` and `app/lib/athleteFilters.ts`); an athlete's page (`/athletes/:athleteId`) |
| `app/components/results/CompetitionNav.tsx` | The way around an event's results from any of them: the event's divisions (each opened on the same competition and view where it held one), the division's competitions as tabs, and under a tab its apparatus finals, a mixed team final's rounds or a split competition's parts (combined, then each part). A tab opens on the apparatus being viewed, so qualification's UB view opens the uneven bars final. How competitions become tabs is in `app/lib/competitionTabs.ts`: one per competition, with a meet's apparatus finals (or an apparatus-format meet's qualifications) as one tab, and a competition's rounds or parts as one |
| `app/api/` | The typed API client, its queries, and the generated types |
| `app/components/results/` | The results tables, which sort by a tapped column header. On a phone the values of the hidden columns are listed under the gymnast or team (D, E, bonus and penalty; or the apparatus scores); a vault final puts each gymnast's two vaults on two lines. Qualification marks (Q, R, NR) are shown only on standings that qualify to a later competition, not on those that decided a title. A blank rank shows why there is none, as a code with its meaning as a tooltip: HC (hors concours), NR (over the limit per country), INC (incomplete), DNF, or – (unplaced). A championship qualification's vault is two views: the first vault, which counts for team and all-around, and the two-vault ranking for the vault final. A competition held in parts (a two-day all-around) shows each part's scores, labelled P1, P2, under the combined ones. A mixed team's columns and views name the discipline ("M FX", "W FX": both have floor), and its final round lists the teams earlier rounds eliminated, each marked with the round that printed its place. A team expands to its members, each with their score under every apparatus total it went into; a score dropped from the total is struck through and faded. Gymnast names link to their athlete pages. A link from an athlete's page (`?athlete=<id>`) highlights their rows, keeps them highlighted across the views, scrolls to them and opens their details. Gymnasts are shown with their club where the entry names one (national meets), the flag standing for the country, and with their country otherwise. Rows expand on tap only where there is more to show. Each table is Arena's ScoreTable: apparatus columns are headed by their apparatus tag, D, E, bonus and penalty are set like the athlete's results (the total alone in bold), and deductions have a true minus sign (−0.300) |
| `app/components/athletes/` | The athlete page's personal bests, a tile per apparatus and one for the all-around: the score, what it's made of (D and E, and bonus and penalties where there are any), and where (the meet's short name, e.g. Worlds 2026, and the competition's short name). A tile links to the athlete's row in those results. Then their results, a table per meet with the same columns throughout (bonus, penalty and qualification columns appear only when one of their results has them; the penalty column includes any Superior Jury penalty). A World Cup's per-apparatus qualifications are one round, as are a meet's apparatus finals. Two vaults show as their result with each vault under it, and the all-around and their team's result close the round. A mixed team the athlete counted for closes the meet: its qualification and final rounds, with the medal every member shares. A medal-winning rank is tagged gold, silver or bronze, like a qualification mark (colours set in `app.css`), on a top-three place in a final ranking: the apparatus in an apparatus final, the all-around (not each apparatus) in an all-around final, the team in a team final, and the team or all-around where Competition I decided the title (e.g. the South American Games). A blank rank shows its status code, as in the results tables. Each line links to the athlete's row in those results |
| `app/components/events/` | The events list's filter bar and list: tier chips each showing how many events they'd show under the other filters, and, when the filters hide every event, which filters hide how many. The event page's sections. A schedule, day by day with rest days, each session linking to its results; a division's apparatus finals (or an apparatus-format meet's qualifications) on a day are one session listed by apparatus, a split competition is listed by its parts, and a meet of three days or fewer has no schedule (its competitions' dates say as much). Each division's competitions, headed by who competed (athletes, nations where there's more than one, teams), each linking to its results: a final shows its podium, each medallist on a line of their own with the scores in a column, every place set alike beside its medal disc, tagged where the medal was shared (Tied), equal scores were split by the tie-break (Tie-break), or the winner's margin was under a tenth per apparatus counted (Won by 0.233); a competition deciding several titles lists each one's winner; a qualification shows who competed and who led its team and all-around rankings (an apparatus-format meet's, its apparatus). Names link to their athletes. Then, loaded after the page: Best of the meet, each division's highest score, D and E on every apparatus (the first of those tied by surname, then how many more, named in a tooltip), with box plots of the D and E scores in qualification, where every gymnast competes once (dots for a field under 20 routines); and the medal summary, for the event or one division, its top eight nations then all of them, left out where one nation won every medal (a national championship). How the schedule, finishes and medal table are worked out is in `app/lib/schedule.ts`, `app/lib/finish.ts` and `app/lib/medals.ts` |
| `app/components/ApparatusIcon.tsx` | A small line drawing of each apparatus, drawn in the text colour, set beside the code on the personal-best tiles, apparatus tags and apparatus chips. The code always carries the meaning, and the drawing is hidden from screen readers |
| `app/components/ApparatusTag.tsx` | Arena's ApparatusTag: an apparatus's code and drawing on the apparatus's tint, heading apparatus columns in the results tables. The tints (`APPARATUS_TINT`) also colour the apparatus chips that pick a competition's apparatus or view |
| `app/components/Abbreviation.tsx` | Short forms with their full form as a tooltip. Apparatus are shown everywhere outside headings and competition names by their FIG code (VT, UB, BB, FX, PH, SR, PB, HB; VT1 and VT2 for two vaults), which screen readers read out in full ("Pommel Horse"). Disciplines are shown by their code too (MAG, WAG; "WAG Senior" for a division), read out as "Women's Artistic Gymnastics" |
| `app/components/Choice.tsx` | The filter toggles and one-of-several choices, and the two shared control styles: Arena's FilterChip (a pill for a filter or a link to results, berry when selected) and the segmented switch (a sunken track whose selected segment is raised) for a few views, rounds or divisions |
| `app/components/ThemeToggle.tsx` | The header's System / Light / Dark switch. A picked theme is remembered in the browser; System (the default) follows the device and changes with it |
| `app/lib/` | Labels, country names and flags (by IOC code; flags from `flag-icons`, by ISO code), number and date formatting, and the theme choice. Dark styles key on a `dark` class on `<html>` (set in `app.css`), which a script in the page head applies before the first paint so a remembered theme shows without a flash |
