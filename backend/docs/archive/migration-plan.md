# Migration plan, data model v1 → v2

> **Archived.** The migration was completed on 2026-12-06, in phases 0–6 on the `model-v2`
> branch. [data-model.md](../data-model.md) describes the model as it stands.

How to move the code and the database from the model as implemented
([data-model-v1.md](data-model-v1.md)) to the target model ([data-model.md](../data-model.md)),
decided in the [data design review](data-design-review.md).

## Starting point

- **No deployed database.** Every database is a local one, built by Flyway and filled by importing
  the files under `data/` ([development-run.md](../development-run.md)). If nothing in it was entered
  by hand, the migration needs no data-conversion SQL: build the new schema, then re-import.
- **The front end is already per division.** Its routes are `/events/:eventSlug` and
  `/events/:eventSlug/:discipline/:ageCategory`, so a merged Euros page and its four divisions fit
  the existing URLs. Only the event slugs of merged meets change.
- **Size.** About 140 Java files. `Participant` is used in 22 main and 11 test files, `EventFormat`
  in 5 and 2, and `Judge` in 5 and 4. The rest of the change is a different key: division instead
  of event, discipline and age category.
- **The import files stay as they are for now.** They are redesigned after the model is in place
  (agreed in the review). The importer maps today's files onto the new model, and a few file
  changes are unavoidable (phase 5).

## Decisions

All five agreed on 2026-12-06, as recommended.

| # | Question | Decision |
|---|---|---|
| 1 | Is the local database disposable: can every row be rebuilt by re-importing `data/`? Anything created or edited through the event API (`POST`/`PUT /api/events`) would be lost. | Yes, if nothing was entered by hand. Otherwise, list what was. |
| 2 | Flyway: add a `V12` that drops and rebuilds the changed tables, or **squash** `V1`–`V11` into a new `V1` of the v2 schema? | **Squash.** With no deployed database, the history only records the path to v1. A clean `V1` is the readable schema, and every local database is rebuilt anyway (`flyway:clean`). |
| 3 | Merged events: how does the importer know which divisions belong to one meet? | **A shared `Slug`, plus a new optional `Event Title` column in `EVENT.csv`** (blank: the division's `Title`). The importer finds the event by slug, and the division by discipline and age category. The FIG event number no longer identifies an event. |
| 4 | API: keep the response shapes, or change them with the model? | **Keep them where possible.** Change only what the model changes: `figEventNumber` moves from event to division, a competition's `date` becomes `startDate`/`endDate`, and the event list holds merged meets. Regenerate the front end's types (`npm run api:types`). |
| 5 | Work on a branch? | **Yes, `model-v2`** off `development`, merged when phase 6 passes. Each phase is a commit with every test passing. |

## Phases

Each phase ends with `mvn -q test` (and, from phase 4, `npm test` and `npm run typecheck`)
passing.

### Phase 0: Snapshot (done, 2026-12-06)

- **Database:** `gymmeet_v1`, a separate database in the local Postgres container (`gymmeet` is
  untouched). Built by Flyway V1–V11 and filled from `data/2026` and `data/athletes` at commit
  `61af478`: 67 of 67 manifests, 35 events, 17,934 scores, 6,870 judge rows. One warning, already
  known from the book: West Asia Championships WAG JR, bib 203's C1 all-around total 37.53 differs
  from the sum of its scores, 36.630. Keep this database until phase 5 has been compared.
- **Script:** [`backend/tools/migration/snapshot_v1.sh`](../../tools/migration/snapshot_v1.sh) writes
  `snapshot-v1/*.csv` (git-ignored; regenerate with the script):
  - divisions and their formats
  - counts per division
  - competitions
  - participants
  - scores
  - each result type
  - team result scores
  - judges

  Rows are keyed by values that survive the move:
  - a division: its v1 event title (the v2 division title), discipline and age category
  - an athlete: surname, given name and discipline
  - a competition: type, apparatus, round and part

  Two runs give identical files, and no file has a duplicate row.

### Phase 1: Schema and entities (done, 2026-12-06)

What was done, beyond the list below:
- **The rest of the backend follows, keeping v1 behaviour.** The importer and the services had to
  change to compile. They read and write the new tables the v1 way (phases 2 and 3 change that):
  - an event is still found by FIG event number (now its divisions'), or by title and dates
  - a replaced division keeps its row and takes the manifest's title, FIG number, dates and formats
  - a mixed team's scores still belong to its gymnasts' MAG and WAG entrants
  - a split competition still has its whole row
  - `Competition`, `Ranking` and `Team` have `getEvent()`, `getDiscipline()` and
    `getAgeCategory()`, read from their division, so most callers didn't change
- **API, ahead of phase 3:** `figEventNumber` left `EventRequest` and `EventResponse`. The event
  detail's divisions carry it, with the division's `title`. The front end's types aren't
  regenerated yet (phase 4); no page shows the field.
- **Renamed:** `ParticipantImporter` to `EntrantImporter`. Import report counts: `entrants`,
  `entrants replaced`, `judge seats` and `judges created`.
- **Tests:** new `CompetitionJudgeRepositoryTest` and `EventServiceTest` (the file was empty). A
  test helper, `TestDivisions`, builds a division.
- **Checked against real data:** `data/2026` imported into a scratch database, `gymmeet_v2`. Every
  row count equals the phase 0 snapshot's: 35 events, 67 divisions (formats), 3,981 entrants
  (participants), 17,934 scores, 6,870 judge seats (judge rows), held by 993 officials. The same
  one warning (West Asia bib 203).
- **`gymmeet` isn't rebuilt yet.** On this branch it fails Flyway's validation (the scripts were
  squashed). Clear it and import again when the app is to run on `model-v2`
  ([development-run.md](../development-run.md#after-the-schema-was-squashed)).

The plan as written:

- **Flyway:** the v2 schema (decision 2): `event`, `event_division` (replaces `event_format`),
  `competition`, `division_entrant` (replaces `participant`), `score`, `ranking`, `team`, the
  result tables, `team_result_score`, `judge` and `competition_judge`, `club`, `athlete`,
  `athlete_name_variant`, `import_run`.
- **Entities:**
  - New: `EventDivision` (entity; the repository record of the same name is renamed),
    `DivisionEntrant`, `CompetitionJudge`.
  - Changed: `Event`, `Competition`, `Score`, `Ranking`, `Team`, the results, `TeamResultScore`,
    `Judge`.
  - Removed: `EventFormat`, `Participant`.
- **Repositories** follow the entities. Queries keyed by `(event, discipline, ageCategory)` take a
  division.
- **Tests:** the repository tests are rewritten for the new entities, including the
  `NULLS NOT DISTINCT` keys of `competition` and `competition_judge`.

**Hand edits to carry into the squashed `V1`.** The entities generate most of the schema
(`ddl-auto: validate` checks the two agree), but these are in the scripts only. Each must be kept
or re-applied:

| Edit | Where today | In v2 |
|---|---|---|
| No `CHECK` constraint on enum `*_code` columns, so enums such as `JudgeFunction` can grow without a migration | V1 header note; every table | Keep, for every enum column |
| `UNIQUE NULLS NOT DISTINCT` (JPA can't express it) | `uk_competition`, `uk_judge` | `uk_competition` (adds `match`), and `uk_competition_judge` |
| Index on a join table's second column (no entity to annotate) | `ix_ranking_competition_competition` on `ranking_competition (competition_id)` | Keep |
| Named composite primary keys | `pk_ranking_competition`, `pk_team_result_score` | Keep |
| Column default | `participant.entry_status_code default 'COMPETITOR'` (V4, for rows existing then) | Not needed: the table starts empty and the entity sets the value. Drop, or keep on `division_entrant` for hand-written SQL |
| Identity ids | `generated by default as identity` on every table | Keep |

Every other index and unique key is declared on its entity (`@Index`, `@UniqueConstraint`) and
matches the database.

### Phase 2: Importer (done, 2026-12-06)

What was done, beyond the plan below:
- **Events by slug.** A manifest's event is the one with its slug (the manifest's, or its prefix's), or
  a new one. A manifest whose dates don't overlap that event's is an error (two meets given one slug).
  The FIG event number and the title-and-dates match no longer find an event; a different title only
  warns. The manifest's optional `eventTitle` (EVENT.csv `Event Title`, copied by `common.py`) titles
  a new event.
- **Six meets given one slug.** The 2026 Asian Games, Central American and Caribbean Games,
  Commonwealth Games, South American Games, South American Youth Games and West Asia Championships
  were one event each only through their shared FIG number; their EVENT.csv rows and manifests had a
  slug per division (`2026-asian-games-mag-sr`). Both rows now carry the meet's (`2026-asian-games`),
  so they stay one event, now under that address. `fig_events.py` drafts the folder's slug on every row.
- **Mixed entrants** as planned, for the 2026 Youth Olympic Games and American Cup.
- **Team members:** an entrant gets its team where the links show it: a counting score, or a role the
  file states (`COUNTING` or `DROPPED`). A member whose scores were all dropped, worked out from the
  totals, gets none, and nor does anyone in a NOC where no group fitted. "team members" in the report.
- **Moved to phase 3: no whole-row competition.** The services and the split-competition API tests
  (US Championships, imported through the importer) need the whole row, so it goes with them.
- **Not needed:** `FormatChecker` already read the division (phase 1), and `JudgeImporter` already
  found judges by name (phase 1). No file carries an end date yet, so every competition's ends the
  day it starts.
- **Tests:** `EventImporterTest` (merged meet with `eventTitle`, same slug on other dates fails,
  another title warns, team members) and `MixedTeamImportTest` (mixed entrants, final-round scores on
  them, removed with the division). 349 tests pass.
- **Checked against real data** (`gymmeet_v2`, rebuilt): every count equals the phase 0 snapshot's
  (35 events, 430 competitions, 17,934 scores, 6,870 seats …), with the same one warning, except
  4,099 entrants: the 3,981 plus 118 mixed (YOG 78, American Cup 40). 1,926 entrants are on a team;
  every team has members, and every score's entrant is in its competition's division.

The plan as written:

Maps today's files onto the new model.

| File | v2 mapping |
|---|---|
| `EVENT.csv` / manifest | Event by `Slug` (decision 3), created with `Event Title` or `Title`. Division by discipline and age category: `Title`, `FIG Event Number`, dates, formats. `rules` stays null until written. |
| `PARTICIPANTS` | One `DivisionEntrant` per row, in the manifest's division. |
| A mixed division without `PARTICIPANTS` (YOG) | A MIX entrant is created for each MAG or WAG entrant (same bib) whose scores the mixed team uses, copying bib, NOC and club. |
| `SCORES` | `entrantId`: the entrant in the competition's division. `subdivision` and `startOrder` null (not in the files yet). |
| `RANKING` | Ranking per division. A mixed qualification still ranks the MAG and WAG `C1`. Combined totals of parts rank the parts directly: no whole-row competition is created. |
| Team links | As today, plus `DivisionEntrant.teamId` from the score links (no roster column yet). `countedScore` null. |
| `JUDGES` | `Judge` found by surname and given name, or created. `CompetitionJudge` per row, with the row's NOC. |
| Competition dates | `startDate` from the files, `endDate` the same. Two-day competitions are corrected when the files carry an end date. |

- `FormatChecker` reads the formats from the division.
- `ResultReconciler` (mixed links, the best score per apparatus) is unchanged in behaviour.
- Replacing a division's import replaces its own rows only. A MIX division that depends on a
  MAG or WAG division is handled as today.
- **Tests:** `EventImporterTest`, `MixedTeamImportTest` and the rest updated. New tests cover a
  merged meet (two manifests, one slug, one event, two divisions), mixed entrants created from MAG
  and WAG entrants, and one `Judge` across two competitions.

### Phase 3: Services and API (done, 2026-12-06)

What was done, beyond the plan below:
- **Combined standings are a ranking page.** With no whole row, a split competition's combined
  standings are listed with the division's rankings and served by `/api/rankings/{id}/results`: the
  combined all-around with each part's result, the combined team and the combined apparatus
  standings. The lead ranking (all-around, else team, else the first apparatus) stands for the page
  and keeps the slug the whole row had. `CompetitionResultsResponse.apparatusStandings` moved there;
  a part's page shows that part alone. A part is named after the combined standings it counts for.
- **Event API:** a division's `rankingOutcomes` give a ranking page's medallists and participation,
  as `outcomes` do a competition's.
- **Athlete API:** an athlete's entrants in one meet (MAG or WAG and MIX) make one entry. An entry's
  `rankings` hold its combined standings.
- **Dates:** competition and ranking summaries carry `startDate` (was `date`) and `endDate`.
- **Tests:** combined tests moved to the ranking API; new tests for the event's combined page, the
  athlete's merged entry, part naming and the stored name. 355 tests pass.
- **Checked against real data** (`gymmeet_v2`, rebuilt): 425 competitions (the 5 whole rows gone),
  32 rankings ranking several parts, every other count unchanged. Every event, competition, ranking
  and athlete page answered (2,402 requests, no errors, no duplicate slugs). US Championships MAG:
  the combined page shows the all-around champion's 170.015 from parts of 84.326 and 85.689.
- **Front end:** breaks on the changed fields until phase 4.

The plan as written:

- `CompetitionService`, `EventQueryService`, `CompetitionResultsService`,
  `RankingResultsService`, `AthleteQueryService`, highlights and naming: read through divisions
  and entrants.
- **Whole row removed** (moved from phase 2): the importer no longer creates a split competition's
  whole row; its combined rankings rank the parts directly, the reconciler checks combined totals
  against the parts, and a judge without a part sits on every part. `SplitRound` and the US
  Championships' combined pages read the combined rankings of the parts.
- **Competition names:** use `Competition.name` when set, and the ranking-based name otherwise.
- **Event API (`POST`/`PUT`):** the request carries the event's own fields (done in phase 1:
  `figEventNumber` removed). Divisions are created by import (or a later endpoint).
- **Docs:** `api/*.md` updated for every changed field.
- **Tests:** controller and service tests updated. `MixedTeamApiTest` keeps passing unchanged
  where the API shape is unchanged.

### Phase 4: Front end (done, 2026-12-06)

What was done, beyond the plan below:
- **Types regenerated** from the phase 3 API (they were last generated before phase 1): `date` is
  `startDate`, the event's `figEventNumber` is the division's, divisions carry `title` and
  `rankingOutcomes`, athlete entries carry `rankings`.
- **A split competition's combined standings** are a ranking page: its tab opens on "Combined", then
  each part, under the slug the whole row had. The page shows the team and all-around with each
  part's scores, and an apparatus view for each combined apparatus standing (`?view=FX`, the key a
  part uses too, so switching between them keeps the apparatus). The event's division card lists it
  before its parts with its field and podium, from `rankingOutcomes`.
- **Athlete page:** an athlete in a division and in the mixed team has one entry for the meet, its
  rounds in the order they end; a split competition's combined standings follow its parts.
- **Division titles:** a division's card shows its own title where it isn't the event's. Nothing on
  the page shows the FIG event number, so it moved with no change to the page.
- **`Competition.name`:** the API already names a competition by it, so the page needs nothing.
- **Tests:** tabs, schedule, division card (combined standings, division title), athlete page
  (parts then combined standings) and `standingsApparatus` updated or added. 143 tests pass.
- **Checked in the browser** against `gymmeet_v2`: the US Championships' event, combined and part
  pages, Fred Richard's and Yang Lanbin's athlete pages, the YOG mixed qualification.

The plan as written:

- Regenerate the API types, and fix what the type check reports: an event's FIG number per
  division, competition dates as a range.
- An event page lists several divisions with their own titles (Euros: "37th Senior European
  Championships" beside "36th Senior European Championships").
- Show `Competition.name` where present.

### Phase 5: Data (done, 2026-12-06)

What was done, beyond the plan below:
- **Slugs and Event Titles.** Every 2026 EVENT.csv now has `Slug` (the folder's name lowercased) and
  `Event Title` columns. `Event Title` is filled for the five merged meets: "2026 African
  Championships", "2026 Asian Championships", "2026 European Championships", "2026 Oceania
  Championships", "2026 Pan American Championships". `fig_events.py` drafts it blank. The unparsed
  meets' rows got the same columns, so their slugs are normalised too (International Gymnix has two
  titles and no Event Title yet).
- **Same meet on other dates.** The Euros held the women's championships on 13–16 August and the
  men's on 19–23 August, so their manifests' dates don't overlap. A manifest whose `eventTitle` is
  the event's title is now the same meet whatever its dates (`EventImporter`).
- **American Cup:** one MIX manifest with its own PARTICIPANTS. The importer takes a mixed slice's own
  entry list when it has one, each row with the gymnast's discipline (`MIX` is an error), and loads the
  MAG and WAG siblings only when it has none.
- **Team roles:** `common.Output.team_roles(prefix, members)` writes the `Team Role` column from the
  book's team lists. It is called by the Worlds, Asian, African and Pan American (junior and senior)
  Championships, the Commonwealth, Mediterranean, Central American and Caribbean, and South
  American Youth Games, and the YOG parsers, and by the Euros parser, which reads each book's "Team
  Results" pages and now also writes the Euros WAG manifests. A member's `DNS` is `DROPPED`, so a
  member who started nothing is on the team. The Asian Games, South American Games and West Asia
  needed no hook: the totals already found every member. Every parser, run twice, writes
  identical files.
- **Tests:** `EventImporterTest` (same Event Title on other dates shares one event),
  `MixedTeamImportTest` (a meet that is only a mixed team enters its gymnasts from its own
  PARTICIPANTS; a gymnast entered as `MIX` fails), `test_fig_events` (blank Event Title drafted).
- **Compared with the phase 0 snapshot** (`gymmeet_v2` rebuilt, 65 manifests, the same one known
  warning). Scores (17,934, same sums), all-around results (2,138), apparatus results (17,423), team
  results (547), rankings (799), athletes (1,950), clubs and name variants are unchanged. The
  differences:
  - **26 events, not 35:** African, Oceania and Pan American Championships 2 → 1, Asian 4 → 1,
    Europeans 2 → 1 (in v1 the WAG manifests already shared the MAG ones' events).
  - **4,059 entrants, not 3,981 participants:** 78 YOG mixed entrants. The American Cup's 43 are
    now MIX entrants, not MAG and WAG (phase 2 had 40 mixed beside them: 3 were never put up).
  - **6,870 seats** for the 6,870 judge rows, by 993 judges.
  - **425 competitions, not 430:** the US Championships' five whole-row competitions are gone, so their
    31 combined rankings link to both parts (831 ranking links, not 800).
  - **8,913 team score links, not 8,850:** 97 more `DROPPED` links (team members whose scores were left
    out, and the not-started routines of members who scratched), and 34 fewer (individuals' scores
    v1 linked as `DROPPED`: 30 at the Euros MAG seniors, 4 at the African WAG seniors). Four pairs of
    tied scores (11.8, 12.3, 12.7, 10.766) swapped `COUNTING` and `DROPPED`; the tie is arbitrary.
  - **Team members:** no entrant now has team links without being on their division's team (117 in
    phase 2). The three American Cup gymnasts never put up (PAES, WEISBERG, ANDREW) are on no team
    until the files carry rosters.
  - **Ten athletes named differently**, all American Cup gymnasts: an athlete takes the name of the
    first book that creates them, and the mixed manifest now imports last, so they take another
    meet's spelling (Bouças, Nuñez Farfan, Rojas Quintero, Guerra Valdez, Gómez).
  - Every API page answers (2,384 requests, 1,901 athletes).

The plan as written:

- **`EVENT.csv`:** one shared `Slug` and an `Event Title` for the meets that merge: the 2026 Euros,
  Asian, African, Oceania and Pan American Championships. Fill missing `Slug` columns (US
  Championships, World Cups). (Six meets already one event got their shared slug in phase 2.)
- **American Cup:** re-parse, so its gymnasts are entered in the MIX division (its PARTICIPANTS in
  the MIX manifest, each row keeping its athlete's discipline). The MAG and WAG manifests, which
  only held entry lists, go.
- **Team roles where the book shows the teams** (agreed 2026-12-06): a team member whose scores were
  all dropped isn't recorded on the team when the roles are worked out from the totals (phase 2: 117
  entrants have team score links but no team, members and individuals alike). Wherever a book shows
  who was on each team, the parser writes the `Team Role` column (as the Oceania Championships'
  does), or the roster once the files carry one. Re-parse those meets.
- **Re-import everything** into a clean database.
- **Compare with the phase 0 snapshot.** Expected differences:
  - Fewer events (the merges).
  - Mixed entrants added.
  - Judge rows split into judges and seats (the seat count equals the old judge-row count).
  - No whole-row competitions.

  Every score, total and rank should otherwise be the same. Explain each difference that isn't
  one of these.

### Phase 6: Documentation and close-out (done, 2026-12-06)

What was done, beyond the plan below:
- **Archived, not deleted** (the user's choice): this plan, the data design review and the v1 model
  moved to `backend/docs/archive/`, without their `wip-` prefix, each with a note that it is
  historical.
- **"After the migration"** (below) moved into data-model.md §8, "Not filled yet".
- **competition-models.md** keeps its design history: a rollout step 7 for v2, and a note that
  data-model.md supersedes §7–8 where they differ. Its "as implemented" parts (§7.4 model G, §8.4,
  §8.5) describe v2.
- **import-file-model.md**'s metadata columns map onto the division (`EventDivision.title`,
  `.discipline`, `.ageCategory`, `.startDate`) and `Competition.startDate`; api-event.md describes
  an event made of divisions.
- **Merge:** `model-v2` into `development`, locally; nothing pushed.

The plan as written:

- `data-model.md` drops its "not implemented" status. `data-model-v1.md` and the WIP review are
  deleted, or moved to an archive folder if you'd rather keep them.
- `import-process.md`, `import-file-model.md`, `competition-models.md`,
  `instructions-results-parsing.md` and the parse-results skill: describe v2 (the skill points back
  to `data-model.md`).
- `CLAUDE.md`'s docs table updated.
- Merge `model-v2` into `development`.

## After the migration

- **Import file redesign:** files that say everything the model can hold: rosters (`teamId`),
  subdivision and start order, competition end dates, `match` and `name`, `countedScore`, and the
  division's `rules`.
- **FIG judges:** a tool, like `fig_athletes.py`, that fills `figJudgeId`, birth date, discipline,
  category and NOC from FIG's judges database.
- **DTB Mixed Cup and Swiss Cup:** parse them, the first meets to use `match`, `name` and
  `countedScore`.
- **Rules summaries** for the mixed divisions already imported (YOG, American Cup).
