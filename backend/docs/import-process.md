# Importing Results

How the parsed results files under `data/` (at the repository root) get into the database. The
files themselves are described in [import-file-model.md](import-file-model.md);
how they are produced from results PDFs is in
[instructions-results-parsing.md](instructions-results-parsing.md).

## Running an import

The importer runs from the command line under the `import` profile, alongside
the profile that supplies the database (`local` for a workstation):

```shell
mvn spring-boot:run -Dspring-boot.run.profiles=local,import \
  -Dspring-boot.run.arguments="--import.path=../data/2026/2026-WORLD-CHAMPIONSHIPS"
```

| Argument | Description |
|---|---|
| `--import.path` | A manifest (`*-IMPORT.json`), or a directory searched recursively for them — a single meet's folder, or a whole year. Can be given more than once. |
| `--import.replace` | Reimport a discipline and age category that is already in the database (see [Importing again](#importing-again)). Without it, that is an error. |
| `--import.status` | Import nothing; report each manifest as up to date, changed since it was imported, or not imported (see [What has been imported](#what-has-been-imported)). |
| `--import.athletes` | A directory holding the athlete reference files (`../data/athletes`), applied after the manifests, or on its own without `--import.path` (see [Athlete reference files](#athlete-reference-files)). |

The app imports and then exits; it doesn't start the web server. For each
manifest it logs a report: how many of each record it created, how many
athletes it created rather than matched, and any warnings. Each manifest is
imported on its own, so one failing doesn't stop the others; the run exits with
an error if any failed.

## What has been imported

Each manifest imported is recorded as an `ImportRun` in the same transaction:
its event, discipline and age category, whether it replaced an earlier import,
its warning count and report, and a SHA-256 hash of the manifest and every file
it lists. A failed import leaves no record, as it leaves no results.

`--import.status` compares each manifest's files with its latest import's hash:

```shell
mvn spring-boot:run -Dspring-boot.run.profiles=local,import \
  -Dspring-boot.run.arguments="--import.path=../data/2026 --import.status"
```

```text
2026-WORLD-CHAMPIONSHIPS-MAG-SR-IMPORT.json: up to date, imported 2026-11-17T01:56:53Z
2026-US-CHAMPIONSHIPS-WAG-SR-IMPORT.json: changed since it was imported 2026-11-17T01:56:51Z
```

A changed manifest is brought up to date by importing it again with
`--import.replace`. Changing a file's line endings counts as a change. A mixed team's manifest
removed with the slice it depends on (below) reports `removed when its WAG JR slice was replaced;
import it again`.

## What a manifest import does

A manifest covers one discipline and age category of a competition (e.g. the
2026 Worlds WAG seniors). It's imported in a single transaction: a problem
anywhere in its files rolls back everything from that manifest, and the error
names the file and line.

1. **Event and division.** The event is found by its slug, or created. Manifests sharing a slug
   are one meet: the 2026 Worlds' MAG and WAG import into one `Event`, each as an
   `EventDivision`. The slug is the manifest's `slug`, when it has one (lowercase words
   separated by hyphens). Without one, it is the manifest's prefix without the discipline
   and age category, lowercased: `2026-WORLD-CHAMPIONSHIPS-WAG-SR-IMPORT.json` gives
   `2026-world-championships`. The FIG event number doesn't identify the event: each
   division keeps its own.
   A new event takes the manifest's `eventTitle`, or its `title` when there is none (a meet
   whose divisions have titles of their own, such as "37th Senior European Championships"
   beside "36th Junior European Championships", names itself in `eventTitle`). An existing event
   whose title differs from that is reported as a warning, and keeps its own.
   A meet's divisions can run on different days (the 2026 US Championships: MAG 6–8 August,
   WAG 7–9 August; the 2026 Youth Olympic Games: MAG 7–10, WAG 8–10, the mixed team
   7–11 November), so a manifest widens its event's dates to cover its own ("event dates
   widened"). A manifest whose dates don't overlap the event's at all is an error: the
   same slug for two meets is a mistake in the files. A manifest whose `eventTitle` is the
   event's title is the same meet however its dates fall: the 2026 European Championships
   held the women's championships on 13–16 August and the men's on 19–23 August.
   Every manifest needs a `shortName`; an existing event takes the
   manifest's when it differs ("event short names updated"). The manifest's
   `teamFormat`, `aaFormat` and `apparatusFormat` (each `C1`, `FINAL` or
   `NONE`; required) say where each title was decided. They are stored on the manifest's
   `EventDivision` (one per event, discipline and age category), with its `title`, FIG event
   number and dates; the files are checked against them (see [Checks](#checks)).
2. **Entrants.** Each entry-list row is matched to an `Athlete` (below) and
   entered into the division (a `DivisionEntrant`). A club is found or created by name within the
   entrant's NOC. Some entry lists print a country's NOC only on its first
   row; it carries down to the rows below. A mixed team with an entry list of its own (a meet
   that is only a mixed team: the 2026 American Cup) enters its gymnasts from it, each with
   their own discipline, `MAG` or `WAG` (a row giving `MIX` is an error). A row's optional `Team`
   puts the gymnast on that team, whether or not they compete. Otherwise its files
   name its gymnasts by their bibs in the same event and age category's MAG and WAG divisions.
   Each gymnast whose score the mixed team uses (a routine in its final rounds, or a
   Competition I score counting toward its qualification) gets an entrant of the mixed division
   (a gymnast already entered in it from its own entry list keeps that entrant),
   copying the bib, NOC, club and entry status, and their final-round scores belong to it.
3. **Scores.** Each row creates a `Score`, and the first score of a competition
   creates the `Competition` (see [Competitions](#competitions)). A `!` before a D
   score is stripped and sets `difficultyInquiry`. The itemized US bonus columns
   (`D+`, `E+`, `S+`) become `bonusDetail` entries. Once every scores file is read,
   the placings printed with the scores become apparatus rankings (see
   [Rankings](#rankings)).
4. **Rankings.** Team, all-around and combined apparatus standings
   (`RANKING-*` files) become rankings of the competition their `Competition`,
   `Round`, `Part` and `Match` identify (see [Rankings](#rankings)); a mixed team's `C1`
   ranking ranks the MAG and WAG Competition I together, unless the mixed slice has a
   Competition I of its own (the 2026 DTB Mixed Cup). Then the competitions and
   rankings are checked against the format.
5. **Judges.** Each row is an official's seat (`CompetitionJudge`) on the competition its
   `Competition` and apparatus identify; with no `Round` in a competition held in rounds, on
   every round, and with no `Match` in one held in matches, on every match. The official (`Judge`) is found or created as [Judges](#judges) says, so one
   official holds seats across competitions and meets. A seat keeps the row's NOC, and in a
   mixed team's competition its panel's discipline (`Panel`).
6. **Reconciling.** The imported scores are checked against the published
   totals (see [Checks](#checks)).

### Competitions

The files name a competition by its type, `C1`–`C4` ([data-model.md](data-model.md)
§2). A score's competition is its `Competition`, `Round`, `Part` and `Match`, plus its
apparatus when the competition is held one per apparatus:

- **Apparatus finals** (`C3`) — always one competition per apparatus.
- **Competition I at an apparatus World Cup** — one competition per apparatus. A
  meet is one when its format holds no team or all-around title (both `NONE`).
- **Everything else** (championship Competition I, team and all-around finals)
  — one competition covering every apparatus.

The competition's start date is the `Competition Start Date` of its scores, and it ends the
same day (no file gives an end date yet). A split competition is a competition per part; its
combined standings (rows with `Part` blank) are rankings of all its parts, and no competition is
created for them. A competition held in matches side by side (the 2026 DTB Mixed Cup's Gold
Final, match 1, and Bronze Final, match 2) is a competition per match, named by its scores'
`Competition Name` (a competition's rows giving two names are reported); ranking rows with
`Match` blank rank every match together (the final placings, 1-4). Every ranking row ranks
competitions whose scores must already be imported:
a final ranking of `C1`
(2026 Asian Championships and South American Games: the team and all-around titles;
2026 Asian Games: the all-around title; 2026 Oceania Championships: both) creates
no competition of its own.

A judge with no apparatus (Superior Jury) in a competition held one per apparatus
is attached to each of those competitions: the finals' Superior Jury presides over
every apparatus final. A judge of a split competition sits on every part.

### Rankings

Each ranking is one competition's routines ranked for one purpose
([data-model.md](data-model.md) §5), created the first time a row needs it. A split competition's
combined standings rank all its parts, and a mixed team's qualification the men's and women's
Competition I (or the mixed slice's own, where it has one):

| File content | Ranking |
|---|---|
| `RANKING-QUAL-<X>` rows | `QUALIFYING` team or all-around ranking (Q/R/NR kept) |
| `RANKING-FINAL-<X>` rows | `FINAL` ranking; Q/R/NR on one fails the import |
| A split competition's part rows (`Part` set) | `INFORMATIONAL`: the day's standings decide nothing |
| `RANKING-FINAL-<APP>` rows (US) | `FINAL` apparatus ranking of all the parts |
| Score `Rank`/`Qualification Rank`/`Qualification`, `C1` with apparatus format `FINAL`, not vault | one `QUALIFYING` apparatus ranking (the two columns always agree) |
| Same, vault | `Rank`: an `INFORMATIONAL` single-vault list of every vaulter on the first vault; `Qualification Rank` + `Qualification`: a `QUALIFYING` double-vault list of those who vaulted twice |
| Score `Rank`, `C1` (not a part) with apparatus format `C1` | `FINAL` apparatus ranking |
| Score `Rank`, apparatus final (`C3`) | `FINAL` apparatus ranking |
| Score `Rank`, all-around or team final, a part, or apparatus format `NONE` | `INFORMATIONAL` apparatus ranking |

A ranking row's `Purpose` must agree with its file name (`QUALIFYING` in
`RANKING-QUAL-*`, `FINAL` in `RANKING-FINAL-*`) or, on a part's row, be
`INFORMATIONAL`. `Qualification` or `Qualification Rank` on a score where
Competition I qualifies no one to apparatus finals fails the import.

An apparatus ranking is created only where some row places a score in it. A mixed team's
scores give no `Rank` (one that does fails the import): a ranking has no discipline, so the
men's and the women's floor of one mixed competition would be ranked together. Team rows
find or create the slice's `Team` by name: the row's `Team` where given (a NOC's second team,
2026 International Gymnix `CAN 2`), otherwise the NOC. A ranking row with a printed rank
gets the rank status `RANKED`, and must leave `Rank Status` blank; one without a
rank must state its `Rank Status`. The optional `Rank Basis` says how the ranks were set, and blank
means `PRINTED`; rows of one ranking that disagree fail the import. On scores, `Rank Basis` is for the apparatus ranking that `Rank`
gives, and `Qualification Rank Basis` for the double-vault list, the only ranking it can be filled for. A team row's optional `Next Round`
and `Next Match` link it to the `C4` competition the team went on to. The import fails if they don't
name exactly one other competition, or if the team isn't marked `Q`, and reports a team with no scores
there. Results worked out from scores are `RANKED`
where ranked and otherwise unstated (the score's own status explains a DNS).

### Medals

Each result of a `FINAL` ranking stores its medal apart from its rank, because a limit per country can give the bronze
to an athlete who was fourth ([mag-wag-meets.md](mag-wag-meets.md#35-limits-per-country) §3.5). The importer sets the medal
in one of two ways:

| The file | Medals |
|---|---|
| Has no `Medal` column | Ranks 1, 2 and 3 receive gold, silver and bronze. Tied athletes share a medal. |
| Has a `Medal` column | Exactly as the column states. A blank means no medal, whatever the rank. |

Results of `QUALIFYING` and `INFORMATIONAL` rankings have no medal. The import fails if the `Medal` column states a medal:

- on a ranking that is not `FINAL`, or on the scores of a competition that does not decide the apparatus title;
- on a row without a rank.

### Matching athletes

1. A **FIG license** identifies an athlete outright. If the license is already
   recorded under a different spelling of the name, that spelling is kept as an
   `AthleteNameVariant`.
2. Otherwise an athlete with the same **name and discipline**, ignoring case, or
   a known name variant of one, is the same person.
3. Otherwise a new athlete is created and listed in the report.

A name match whose FIG license, birth date or birth year contradicts the row
fails the import rather than merging two people. Since the athlete unique key
is name and discipline, two different athletes with the same name can't both
be stored. A matched athlete gains any license, birth date or birth year the
row adds; existing values are never overwritten.

Athletes' birth dates, and licenses that no results book prints, also come from the
[athlete reference files](#athlete-reference-files), applied after the results.

### Judges

A `JUDGES` row's official is resolved through the judge reference files (`FIG-JUDGES.csv` and
`JUDGES.csv`, [results-sourcing.md](results-sourcing.md#judges)), read from the `judges` folder
of the nearest folder above the manifest that has one: `data/judges/` for `data/2026/<meet>/`.

1. A `JUDGES.csv` row for the official's printed **name and NOC** says who they are: a FIG
   judge, or, with `FIG Judge ID` blank, no FIG judge.
2. Otherwise the one FIG judge with the **same name** (case, accents and punctuation aside)
   whose country is the NOC's is them. Home nations are FIG's GBR, and an official credited to
   European Gymnastics (`EG`), or printed with no NOC, may be any federation's.
3. A **FIG judge** is found by FIG id, or created, and takes FIG's names, country, birth date
   and categories each import: `magCategory` and `wagCategory` for the brevets FIG lists in its
   latest sync, null for one it no longer lists. "RODRIGUEZ Francisco" (CHI) and "RODRIGUEZ
   SILVA Francisco" are one judge, Rodriguez Silva Francisco; the COL RODRIGUEZ Francisco is
   another.
4. **Anyone else** is found by name and the NOC printed, among judges with no FIG id, or
   created with that NOC.

The looser matches (a shorter surname, a misspelling) are `fig_judges.py check`'s to suggest,
before a meet is imported; the importer doesn't guess. A `JUDGES.csv` row naming a FIG id
`FIG-JUDGES.csv` lacks, or a name and NOC that several FIG judges share, is warned about once,
and the official is treated as no FIG judge. With no `judges` folder, no official is a FIG
judge.

Names (athletes, name variants and judges) are stored in written form whatever
capitalisation the source printed: each run of two or more capitals becomes a
capital followed by lowercase, so FIG's "BLAKELY" and "McDONALD" are stored as
"Blakely" and "McDonald", and "van POL" as "van Pol". The entities' name setters
apply this (`PersonName`), so it holds for every write, not only imports.

## Athlete reference files

`--import.athletes=../data/athletes` applies `ATHLETES.csv` (hand-curated), then
`FIG-LICENSES.csv` (FIG's licenses, kept by `fig_athletes.py`; see
[results-sourcing.md](results-sourcing.md#athletes)) to the athletes the results created. Run it
after importing, and again after either file changes; applying them again changes nothing.

```shell
mvn spring-boot:run -Dspring-boot.run.profiles=local,import \
  -Dspring-boot.run.arguments="--import.path=../data/2026 --import.athletes=../data/athletes"
```

It only adds to athletes already in the database, in one transaction:

1. A row finds its athlete by **FIG license**; or, when the license is in no athlete's record,
   by **name and discipline** (or a known name variant), ignoring case and accents, where
   exactly one such athlete has an entry for the row's country. A home nation's or Crown
   dependency's entry counts as GBR (Northern Ireland's as GBR or IRL), and a neutral athlete's
   (AIN, AIN1/AIN2, WG1/WG2) as any country. A row whose athlete has competed for no matching
   country, or who isn't in the database, is counted and skipped.
2. The athlete gains the row's license, birth date, and the birth year from that date, where
   these are empty. A value already recorded is never changed.
3. A row that disagrees is a warning, and that row's values aren't applied: a license under
   another discipline, a name match recorded with another license, a birth date other than
   the recorded one, or one outside the recorded birth year. Most are a book's misprint (a
   day and month swapped): correct it in the meet's `CORRECTIONS.csv` and import it again.

`ATHLETES.csv` comes first, so where it and FIG disagree its date is the one applied and FIG's
is reported. It isn't recorded in the import log, and FIG's names aren't kept as name variants:
a preferred name ("BEITIA Ana" for "BEITIA DELGADO Ana Lucia") is often too short to tell
athletes apart.

A meet imported after the reference files have been applied is checked against what they
added: a book whose birth date differs from FIG's fails the import (see
[Matching athletes](#matching-athletes)). `fig_athletes.py check` finds these before importing.

## Checks

**Format.** These fail the import:

- a qualifying ranking of a title whose format isn't `FINAL`, or that doesn't
  rank `C1` (a title Competition I decided has a `FINAL` ranking of `C1`, not a
  qualifying one);
- a final ranking that doesn't rank the competition the format names (`C1`
  for `C1`; `C4`, `C2` or `C3` for a team, all-around or apparatus `FINAL`);
- a qualifying or final ranking of a title whose format is `NONE`;
- a title whose format isn't `NONE` with no `FINAL` ranking (a book never
  parsed, such as the 2026 Junior Europeans MAG all-around final);
- a `C4`, `C2` or `C3` competition whose title's format isn't `FINAL`.

**Totals.** Totals are stored as published, never recomputed
([data-model.md](data-model.md) §5), so the importer checks them against the
scores and reports any that don't agree as a warning:

- **Team totals.** How each score figured in each team result is recorded as a
  `TeamResultScore` link (`COUNTING` or `DROPPED`), per team result, so a score
  can count for one ranking and be dropped by another. Where a scores file states
  each score's team role (the optional `Team Role` column: `COUNTING`, `DROPPED`,
  `INDIVIDUAL`), the links follow it — an `INDIVIDUAL` score gets none, a `DNS`
  with a stated role is linked too — and each published team apparatus total is
  checked against the sum of the NOC's `COUNTING` scores; a NOC with roles stated
  for only some of its scored routines is reported too. A `COUNTING` score's optional
  `Counted Score` is what it added to the total where that isn't its routine score (the
  2026 Swiss Cup: a score counted twice, a two-vault average); it is stored on the link
  (`TeamResultScore.countedScore`) and taken in the sum instead. Given on a score that isn't
  `COUNTING`, it fails the import. Where a NOC entered more
  than one team, a team's scores are those whose `Team` names it; a NOC with
  several teams and member scores naming none is reported. Otherwise the results files don't say which
  scores were dropped from a team total, or which of a NOC's athletes were on
  the team — a NOC can enter individual athletes alongside its team (the 2026
  Europeans let teams add a sixth). So the importer works it out from the
  published team apparatus totals: it tries every group of the NOC's athletes,
  and a group is the team if, on every apparatus, some number of its members'
  top scores adds up to the published total. Those top scores counted; every
  other score of the NOC on that apparatus is linked as `DROPPED`, including the
  individuals' (the totals can't tell them apart). Groups that
  differ only by athletes whose scores never counted agree on what counted. If
  no group fits, or groups that fit disagree, every score is linked as counting
  and a warning is reported. This assumes an athlete is on the team for every
  apparatus or none; where the team's line-up changes by apparatus (the 2026
  Oceania Championships' fifth athlete), only stated roles get it right. The
  team total is then checked against the sum of its published apparatus totals
  plus any team penalty (`SJ Penalty`). Each team ranking is worked out on its
  own, including a final ranking of the qualification's routines.
- **Team members.** An entrant is recorded as on the team (`DivisionEntrant.team`) where the entry
  list states it (`Team`), or else where the links show it: one of their scores counted, or the scores file states their role as `COUNTING`
  or `DROPPED`. A member none of whose scores counted, worked out from the totals, isn't recorded,
  and nor is anyone where every score was left counting because no group fitted. Where the entry list
  states no team, a mixed team's members are the gymnasts whose scores counted, through their entrants of the mixed division.
  Without stated roles, each of its apparatus totals is its best score there (both, on a tie);
  with them (the 2026 DTB Mixed Cup, a pair's two scores counting), they are followed as above,
  each total checked on its discipline's apparatus (`MAG FX Total` against the men's floor).
- **All-around totals** against the sum of the athlete's scores in the ranked
  competition, plus any penalty on the result (`SJ Penalty`); for a split
  competition's combined total, against the sum of the parts' totals. A published
  `0.000` for an athlete with no scores that day is not reported.
- **Combined apparatus totals** (split competitions) against the sum of the parts'
  `Score.totalScore`.

A score's NOC differing from its entrant's, a competition's scores having
different dates, and judges for a competition with no scores are also reported.

## Importing again

With `--import.replace`, a discipline and age category already in the event is
emptied and imported again: its rankings with their results and team score links, its
competitions with their scores and judges' seats, its entrants (a mixed division's included) and its
teams. The division itself
is kept and takes the manifest's title, FIG event number, dates and formats.
Athletes and clubs are kept, so the reimport matches them again. Other
disciplines and age categories sharing the event aren't touched, with one exception: a mixed team
(`MIX`) ranks its age category's MAG and WAG Competition I and uses their gymnasts, so replacing
either deletes the mixed division too, reports it, and records it in the import log as removed. Import
its manifest again afterwards. Importing a folder does this in order: a mixed team's manifest is
imported after the event's others.
