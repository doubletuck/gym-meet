# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Architecture
Gym Meet is an application for managing mens and womens elite artistic gymnastics competition events, participants and results. 

### Backend
The backend service is in the `backend` directory.

The backend service is a Spring Boot 4 and Java 25 application. The data is stored in a Postgres database and versioned using Flyway.

### Frontend
The frontend user interface is in the `frontend` directory.

The frontend user interface is a React, TypeScript and Vite application, built with React Router 8 (as a single-page app for now), TanStack Query and Tailwind CSS. It reads results from the backend's public read API (`/api/**`); its types are generated from the backend's OpenAPI spec (`npm run api:types`). See `frontend/README.md`.

## Tests

- When adding a new capability, relevant tests should be added.
- When modifying capability, impacted tests should be updated accordingly.
- All test must run successfully.

### Backend Testing
Tests are found in `backend/src/test/java/`. Run them with `mvn -q test` from `backend/`.

### Tools Testing
The tests of the results-sourcing and results-parsing scripts sit beside them. Run them from the repository root:

```bash
python3 -I -m unittest discover -s backend/tools/results-sourcing
python3 -I -m unittest discover -s backend/tools/results-parsing
```

After changing a parser, `common.py` or a `CORRECTIONS.csv`, run `python3 -I backend/tools/results-parsing/check_rescrape.py`. It parses every 2026 meet again in a temporary folder and fails if a file would change.

### Frontend Testing
Tests sit beside the code they test (`*.test.ts(x)` under `frontend/app/`). Run them with `npm test` from `frontend/`, and `npm run typecheck` to check types.

## Design system
The frontend follows the **Gym Meet Arena** design system. Before changing any styling, colors, fonts, or layout in `frontend/`, read `frontend/docs/design-system.md` (rules and component guidelines). The raw values are in `frontend/docs/design-tokens.json`.

- Use the semantic Tailwind tokens (`bg-surface`, `text-ink-muted`, `border-line`, `text-berry`…) defined in `frontend/app/app.css`. Don't use raw Tailwind palette colors (`gray-*`, `blue-*`) or new hex values.
- Every token carries its own dark value, so don't add `dark:` color variants.
- Numbers that line up or get compared use `tabular-nums` and are right-aligned. Print scores to 3 decimals, and write deductions with a true minus (−0.300).
- `berry` is the only accent: action links, the active nav item, selected chips, focus rings, the best score, the highlighted athlete row. Content links (athlete, event and competition names) stay in their text color and underline on hover.
- Text takes a role's size token (`text-title`, `text-heading`, `text-card-title`, `text-body`, `text-body-sm`, `text-eyebrow`, `text-tag`, `text-score*`), never Tailwind's own sizes (`text-sm`, `text-xs` …).
- Headings use `font-display` (Manrope). Everything else uses Inter.

## Competition results data

Meets are tracked in `data/<year>/<year>-ARTISTIC-GYMNASTICS-MEETS.csv` (hand-curated, with priorities) and `data/<year>/<year>-FIG-EVENTS.csv` (generated from the FIG calendar). `backend/tools/results-sourcing/fig_events.py` syncs the FIG calendar and downloads a meet's results books, FIG records and a draft EVENT.csv into its folder (see `backend/docs/results-sourcing.md`).

Athletes' birth dates and licenses that books don't print come from the athlete reference files in `data/athletes/`: `FIG-LICENSES.csv`, FIG's licenses kept by `backend/tools/results-sourcing/fig_athletes.py` (which also checks entry lists against them), and the hand-curated `ATHLETES.csv`. The importer applies them with `--import.athletes` (see `backend/docs/results-sourcing.md`).

Judges are tied to FIG's judges through the judge reference files in `data/judges/`: `FIG-JUDGES.csv`, FIG's judges kept by `backend/tools/results-sourcing/fig_judges.py` (which also checks the meets' judges against them), and the hand-curated `JUDGES.csv`, the books' officials (name and NOC as printed) tied to a FIG judge or recorded as not one. The importer reads them with every meet's judges, so an official is one `Judge` per FIG judge (see `backend/docs/results-sourcing.md`).

Results PDFs are parsed into import CSVs under `data/<year>/<event>/`, which the importer (`doubletuck.meet.importer`, see `backend/docs/import-process.md`) loads into the database. Use the `parse-results` skill (`.claude/skills/parse-results/`) for any new results document. Parsers live in `backend/tools/results-parsing/` (one per meet, sharing `common.py`).

## Style for writing documentation

When writing or updating documentation, follow these principles:

1. **Write complete sentences.** Use full, grammatical sentences, including in list items that explain something. Keep articles and connecting words such as "because" and "so". Fragments are fine only in headings, table cells, and short lists of names or values.
2. **Be concise.** Cut filler, conversational intros, and repetition. Shorten by removing ideas the reader doesn't need, not by dropping words from sentences.
3. **Use active voice and imperatives.** Write "Run the script", not "You can run the script".
4. **Lead with the action or answer.** Put background and edge cases afterward. Put prerequisites and warnings about data loss before the step they affect.
5. **Choose the format that fits the content.** Use numbered lists for sequential steps, bullets or tables for parameters and options, and prose for explanations of how or why something works. Keep paragraphs short, usually 2–4 sentences.
6. **Format consistently.** Use `code formatting` for file names, commands, and identifiers. Use bold for UI elements only.
7. **Use one term per concept.** Do not vary terms for style.
8. **Show examples.** Follow an instruction with a minimal, copy-pasteable example when it involves a command or code. Check commands, paths, and options against the codebase, and do not invent them.
9. **Keep rules apart from decisions.** A requirements or rules document holds only the current rules. Put the decisions behind them, with their dates, reasons and evidence, in `<document-name>-decisions.md`, such as `mag-wag-meets-decisions.md`.

Example of the intended style:

- Too terse: "Config: `.env`. Restart required."
- Too wordy: "In order to configure the application, you will first want to go ahead and edit the `.env` file, after which a restart will be necessary."
- Right: "Set the configuration values in `.env`, and then restart the server so the changes take effect."

## Documentation

If changes to the code changes, then any documentation that refers to the changed code should be updated so that the documentation is accurate.

| document | description |
| --- | --- |
| TODO.md | The one list of open work: meets to import, data rules to settle, gaps and planned features. Add an item when work is put off, and remove it when it is done. |
| backend/docs/data-model.md | The data model: events and their divisions, entrants, competitions, scores, rankings, teams and judges, as the schema, importer, services and front end implement it; what changed from v1, and what the import files don't fill yet. |
| backend/docs/mag-wag-meets.md | The requirements and rules for MAG and WAG meets: the format sheet to complete before parsing, the rules for ranks, ties, limits per country, penalties, vault and team membership, how to store and display each format, the gaps in the application, and each meet's format. |
| backend/docs/mag-wag-meets-decisions.md | The decisions behind those rules, with their reasons and evidence, and the follow-ups for meets that do not follow them yet. |
| backend/docs/mixed-teams.md | The requirements for mixed team competitions: the format sheet to complete before parsing, how to store and display the stages, the gaps in the application, and the expected results of each meet. |
| backend/docs/mixed-teams-decisions.md | The decisions behind the mixed team rules, with their reasons, evidence and the meets they came from. |
| backend/docs/import-file-model.md | The columns and descriptions of the CSV files (EVENT, PARTICIPANTS, JUDGES, SCORES, RANKING, CORRECTIONS) and manifests used to import competition data. |
| backend/docs/import-process.md | How the importer loads those CSV files into the database: running it, event, division and athlete matching rules, and the checks it reports. |
| backend/docs/results-sourcing.md | How meets are tracked (meets list, FIG events list, meet folders) and the script that syncs the FIG calendar and downloads results books; the athlete and judge reference files and the scripts that keep FIG's athlete licenses and judges. |
| backend/docs/instructions-results-parsing.md | How results PDFs are turned into those CSV files: techniques, required checks, conventions, and notes per source format. |
| backend/docs/development-setup.md | Setting up the local development environment. |
| backend/docs/development-run.md | Running the backend locally, and importing results. |
| backend/docs/api/api-event.md | The Event API: listing events, an event's competitions with their medallists, its medal table and best routines, and creating or changing events. |
| backend/docs/api/api-competition.md | The Competition API: a competition's results as published, and how competitions are named from their rankings. |
| backend/docs/api/api-ranking.md | The Ranking API: a ranking with no competition of its own, such as a mixed team's qualification. |
| backend/docs/api/api-athlete.md | The Athlete API: athlete search and an athlete's career. |
| frontend/README.md | Running, testing and the layout of the front end. |
| backend/docs/archive/ | Historical: the v1 data model, the mixed team rules and first proposals, the data design review that replaced them, the design of the competition models (`competition-models.md`), and the plan of the migration to v2 (completed December 2026). |
