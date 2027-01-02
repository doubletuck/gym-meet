# Import File Model

Reference for the CSV files produced by parsing an official artistic gymnastics results PDF into a shape ready for import into this
application's database.

Every table below has three columns: **Column** (the CSV header), **Description**
(what it represents), and **Entity Mapping** (the domain attribute it maps
to). Entity Mapping is left blank where no attribute exists yet — that's a
gap to close before that column can be imported as more than a
cross-check/reference value, not an oversight in this document.

## File families

| File | Scope | One file per |
|---|---|---|
| `EVENT.csv` | The competition(s) itself | One row per discipline+age sub-event |
| `<PREFIX>-PARTICIPANTS.csv` | Entry list | Discipline + Age Category |
| `<PREFIX>-JUDGES.csv` | Judging panels, all rounds | Discipline + Age Category |
| `<PREFIX>-SCORES-<COMPETITION>-<APP>.csv` | Individual results, one apparatus | Discipline + Age Category + Competition + Apparatus |
| `<PREFIX>-SCORES-<COMPETITION>-<MAG\|WAG>-<APP>.csv` | A mixed team's results, one discipline's apparatus (both have floor; see [Mixed team](#mixed-team-mix)) | Age Category + Competition + Discipline + Apparatus |
| `<PREFIX>-RANKING-{QUAL,FINAL}-{TEAM,AA}.csv` | Team/all-around standings: a qualifying or a final ranking | Discipline + Age Category + Purpose + Type |
| `<PREFIX>-RANKING-FINAL-<APP>.csv` | Combined standings on one apparatus for a competition split into parts (US Championships' two-day apparatus titles) | Discipline + Age Category + Apparatus |
| `<PREFIX>-IMPORT.json` | Manifest: the event's metadata plus every file above that belongs to this discipline+age | Discipline + Age Category |
| `<EVENT>-CORRECTIONS.csv` | Log of values written differently from the results book (not imported) | Event folder |
| `data/athletes/FIG-LICENSES.csv`, `data/athletes/ATHLETES.csv` | Athlete reference files: FIG's licenses, and hand-curated birth dates (see [Athlete reference files](#athlete-reference-files)) | One each, for all meets |
| `data/judges/FIG-JUDGES.csv`, `data/judges/JUDGES.csv` | Judge reference files: FIG's judges, and the books' officials tied to them (see [Judge reference files](#judge-reference-files)); read with every `JUDGES` file | One each, for all meets |

`<PREFIX>` is exactly the `Prefix` column of the event's `EVENT.csv`:
`<EVENT-SLUG>-<DISCIPLINE>-<AGE-CATEGORY>`, e.g.
`2026-EUROPEAN-CHAMPIONSHIPS-MAG-SR`. `<COMPETITION>` is one of `C1` / `C2` /
`C3` / `C4`, matching the `CompetitionType` enum in `data-model.md` exactly
(Competition I, which every entrant takes part in; the all-around final; the
apparatus finals; the team final), and `<APP>` is the two-letter `Apparatus` code.

Naming notes:

- `SCORES` files are per-athlete routine detail; `RANKING` files are the
  standings (team or all-around, or multi-part combined standings), as published
  except where [mag-wag-meets.md](mag-wag-meets.md#31-which-rules-apply) §3.1 or
  [mixed-teams.md](mixed-teams.md#4-store-the-rankings) §4 calls for another value.
- A ranking file's segment after `RANKING` is its purpose: `QUAL` for a
  ranking that qualifies for a later competition, `FINAL` for the one that
  decides the title. Its `Competition` column names the competition whose
  routines it ranks, which isn't always a final: the 2026 South American
  Games' `RANKING-FINAL-TEAM` is `C1`, since Competition I decided the team
  title, while the World Championships' is `C4`.
- `SR` is both the Senior age code and the Still Rings apparatus code;
  position disambiguates (`…-MAG-SR-SCORES-C1-SR.csv` is Senior Rings).
- Older files used other names (in git history; converted to these in 2026, rollout steps 2–3 in
  [archive/competition-models.md](archive/competition-models.md)):
  - before the competition codes, `SCORES-QUAL-`, `SCORES-AA-`,
    `SCORES-EVENT-` and `SCORES-TEAM-` for `C1`, `C2`, `C3` and `C4` (a meet
    whose only competition was Competition I called it `AA`); `SUMMARY-` for
    `RANKING-`; a `Round` column for `Competition`, with a `Scores Round`
    column naming the competition ranked where it wasn't the row's own;
    `Session Start Date` for `Competition Start Date`;
  - earlier still, `QUALS-<APP>`, `FINALS-<APP>`, `TEAM-<APP>`, `AA-<APP>`,
    `QUALS-TEAM` and `FINALS-TEAM`.

  The old `Round` column (the competition code) is unrelated to today's `Round`, an elimination
  round within a competition.

Not every competition/file combination exists for every meet — a competition
only gets a `SCORES` file, and a ranking a `RANKING` file, if the source PDF
has an actual results report for it, independent of what a schedule page might
list (`instructions-results-parsing.md` §4.4, §4.9). The event's format
(`EVENT.csv`) says which rankings and finals there must be.

## General conventions

These apply to every file below.

- **Empty means empty.** An empty cell for "not applicable / not printed" —
  never `N/A`, `-` or a placeholder `0`. A penalty that wasn't applied is
  blank, not `0`.
- **`Status` is always written** (`COMPLETED`, `DNS`, `INVALID_VAULT`), never
  blank to mean completed, because `Routine.status` is required. The one
  exception is `Status2` on vault, where blank means "no second attempt was
  expected".
- **Values are copied as printed**: `0.0` stays `0.0`, `5.70` stays `5.70`,
  `-0.10` keeps its sign, and a leading `!` on a D score (under inquiry) stays
  part of the value (on import it's stripped and sets
  `Routine.difficultyInquiry`). The exceptions are documented per column (a `+` sign on a
  bonus and tie markers on ranks are dropped; a vault bonus asterisk becomes
  `Combined Bonus`).
- **Ties**: duplicate `Rank` values are copied as printed; ranks are never
  recomputed.
- **Every file states its own context** through the metadata prefix below,
  including a `Competition` column that is constant within most files.

## Self-describing metadata prefix

Every file below opens with a fixed run of metadata columns before its own
content, so the file is meaningful on its own without its filename intact.

| Column | Description | Entity Mapping |
|---|---|---|
| Event Name | The title of this discipline+age division (e.g. `37th Senior European Championships`) — not a coarser shared label. One meet, such as the European Championships, has several divisions, each with its own title, FIG event number and dates; this column always matches the division this file belongs to. | `EventDivision.title` |
| Discipline | `MAG` / `WAG`, or `MIX` for a mixed team's files. Present in every file mainly to resolve which `Competition` (or, for `PARTICIPANTS`, which `Athlete`) the row belongs to. | `EventDivision.discipline` (in `PARTICIPANTS`, `Athlete.discipline`) |
| Competition | `C1` / `C2` / `C3` / `C4`: [CompetitionType](../src/main/java/doubletuck/meet/domain/CompetitionType.java). The competition a `SCORES` row was performed in, or a `JUDGES` row judged; on a `RANKING` row, the competition whose routines are ranked. Present on `SCORES`, `JUDGES` and `RANKING`. | `Competition.type` |
| Age Category | `SR` / `JR` / `JR16` / `JR17`: with `Discipline`, the division the row belongs to. | `EventDivision.ageCategory` |
| Event Start Date | The division's first day. Exists to disambiguate one year's edition from another, since `Event Name` alone doesn't carry a year. Present on `PARTICIPANTS`, `JUDGES`, `RANKING`. | `EventDivision.startDate` |
| Competition Start Date | The calendar date this specific competition (and, for `C3`, this specific apparatus; for a competition split into parts, this part) was actually competed — sourced from the PDF's Competition Schedule pages, **never** from a page footer's report-generation timestamp (the two can disagree by a day or more). Present on `SCORES` only, in place of `Event Start Date`. Named "Start" because a large-field competition can in principle span more than one calendar day. | `Competition.startDate` (and `endDate`: no file gives a later end yet) |
| Round | **Optional**, right after `Competition`: the elimination round within a competition held in rounds, scores reset each round (`1`, `2`, `3` — the Youth Olympic Games' mixed team final). Blank or absent otherwise; on `JUDGES`, blank means every round. Present on `SCORES`, `JUDGES` and `RANKING`. | `Competition.round` |
| Part | Which part of a competition split across several days this row belongs to (`1`, `2`, … — US Championships' Day 1 and Day 2). Blank for an ordinary competition, and on `RANKING` rows holding the combined standings of a split competition (which rank all its parts together). Present on `SCORES` and `RANKING`, after `Competition` (and `Round`). | `Competition.part` |
| Match | **Optional**, after `Part`: one of several contests held side by side in the same competition, each with its own teams (`1`, `2` — the 2026 DTB Mixed Cup's Gold Final and Bronze Final). Blank or absent otherwise; on a `RANKING` row, blank ranks every match together (the DTB's final placings, 1-4); on `JUDGES`, blank means every match. Present on `SCORES`, `JUDGES` and `RANKING`. | `Competition.match` |
| Competition Name | **Optional**, `SCORES` only, after `Match`: the competition's name as the book prints it, where it prints one (`Gold Final`, `Bronze Final`). The same on every row of the competition. Blank: the site names the competition from its rankings. | `Competition.name` |

## `EVENT.csv`

One row per discipline+age sub-event making up the competition.

| Column | Description | Entity Mapping |
|---|---|---|
| Prefix | The `<PREFIX>` used to name every other file for this sub-event | |
| Slug | Optional. The event's address on the site, lowercase words separated by hyphens (`2026-asian-games`). Rows sharing a slug are one event, each row a division of it; without it, the slug comes from the prefix (see [import-process.md](import-process.md)). Give every row of a meet the same slug: rows with different slugs are different events | `Event.slug` |
| Event Title | Optional. The meet's title, where its divisions have titles of their own (the 2026 European Championships: "37th Senior European Championships" beside "36th Junior European Championships"). Blank: the row's `Title`. Copied to the manifest as `eventTitle` | a new event's `Event.title` |
| Title | The sub-event's official title | `EventDivision.title`, and a new event's `Event.title` when there is no `Event Title` |
| Short Name | The name readers use, then the year, at most 40 characters; the same for every event in the folder: `Euros 2026`, `Worlds 2026`, `Pan Ams 2026`, `African Champs 2026`, `Oceania Champs 2026`, `US Champs 2026`, `Baku WC 2026` (Apparatus World Cup), `Paris WCC 2026` (World Challenge Cup) | `Event.shortName` |
| Discipline | The discipline of this sub-event covers | `EventDivision.discipline` |
| Age Category | Age category of this sub-event: [AgeCategory](../src/main/java/doubletuck/meet/domain/AgeCategory.java) | `EventDivision.ageCategory` |
| Level | The competition's tier: [EventLevel](../src/main/java/doubletuck/meet/domain/EventLevel.java) | `Event.level` |
| Start Date | The first day of competition of the event | `EventDivision.startDate`, widening the event's dates |
| End Date | The final day of competition of the event | `EventDivision.endDate`, widening the event's dates |
| City | The city where the event is hosted | `Event.city` |
| Country | The IOC code of the country hosting the event (`GER`, `NED` — not ISO `DEU`, `NLD`) | `Event.countryCode` |
| Venue | The name of the venue where the event is hosted | `Event.venue` |
| FIG Event Number | The FIG number that identifies the event if a FIG associated competition | `EventDivision.figEventNumber` |
| Apparatus Suppliers | The equipment manufacturer for this competition | `Event.apparatusSuppliers` |
| Team Format | Where the team title was decided: `C1` (in Competition I), `FINAL` (in the team final, `C4`) or `NONE` (not contested): [TitleFormat](../src/main/java/doubletuck/meet/domain/TitleFormat.java). Required | `EventDivision.teamFormat` |
| AA Format | Likewise the all-around title (`FINAL`: the all-around final, `C2`). Required | `EventDivision.allAroundFormat` |
| Apparatus Format | Likewise the apparatus titles (`FINAL`: the apparatus finals, `C3`; `C1`: Competition I's placings, or for a split competition its combined standings, decide them). Required | `EventDivision.apparatusFormat` |
| Rules | **Optional.** A short, plain-language summary of how the division was run, with a link to its source. Write one for every mixed division. Copied to the manifest as `rules` | `EventDivision.rules` |

The format is copied into each manifest (`teamFormat`, `aaFormat`,
`apparatusFormat`), and the importer checks the files against it
([import-process.md](import-process.md#checks)): each title held has a
`FINAL` ranking of the competition the format names, qualifying rankings exist
only for a title decided in a later final, and no final is held for a title not
decided in one. Competition I is held per apparatus (an apparatus World Cup)
when the team and all-around formats are both `NONE`.

## `PARTICIPANTS.csv`

One row per athlete entry.

| Column | Description | Entity Mapping |
|---|---|---|
| Order | Entry-list position, as printed | |
| NOC Code | Country code the athlete is entered under, as printed — 3 characters, or 4 for FIG's numbered neutral-athlete codes (`AIN1`, `AIN2`). Some entry lists print it only on each country's first row; it applies to the rows below until the next one | `DivisionEntrant.noc` |
| Team | **Optional**, right after `NOC Code`: the team the gymnast is designated for, where the book lists each team's members. It is the team's name as the ranking files give it, which is the NOC for a NOC's only team. The gymnast is on the team even if they never compete (2026 American Cup) | `DivisionEntrant.team` |
| Bib Number | Assigned bib number to uniquely identify the athlete in the division: the one the results print, where an entry list prints other numbers (2026 South American Games) | `DivisionEntrant.bibNumber` |
| FIG License | FIG license number assigned to the gymnast | `Athlete.licenseNumber` |
| Name | Combined name exactly as printed — `SURNAME Given Name` in FIG sources, `Given Surname` in US Championships | |
| Surname | Athlete's surname | `Athlete.surname` |
| Given Name | Athlete's given name | `Athlete.givenName` |
| Birth Year | Athlete's birth year. Blank where the source prints none (US Championships) | `Athlete.birthYear` |
| Birth Date | Athlete's full birth date (`YYYY-MM-DD`), when the entry list publishes one (FIG World Championships does; European Championships prints only a year). Blank otherwise | `Athlete.birthDate` |
| Club | **US Championships only.** The athlete's gym/club as printed | `DivisionEntrant.club` → `Club.name` (the club's country is the entrant's NOC) |
| Entry Status | **Optional.** How the entry list shows the athlete: `COMPETITOR`, `RESERVE` (marked as a reserve), `WITHDRAWN` (struck through) or `HORS_CONCOURS` (marked `(Hors Concours)`: competes out of competition). A missing column or blank cell means `COMPETITOR`. Written where the entry list shows reserves or withdrawals (2026 Senior Pan Americans) or hors concours entries (2026 Varna World Challenge Cup) | `DivisionEntrant.entryStatus` |

## `JUDGES.csv`

One row per judge per apparatus panel per round — every round bundled into
one file per discipline+age.

| Column | Description | Entity Mapping |
|---|---|---|
| Competition | The competition the judge is evaluating: see the metadata prefix | `CompetitionJudge.competition` (with `Apparatus`, identifies the competition) |
| Panel | **Mixed team only**, before `Apparatus`, and required there: `MAG` or `WAG`, the discipline of the judge's panel (the men's and the women's floor have panels of their own). The apparatus must be that discipline's | `CompetitionJudge.discipline` |
| Apparatus | The apparatus the judge is evaluating: [Apparatus](../src/main/java/doubletuck/meet/domain/Apparatus.java) | `CompetitionJudge.apparatus` |
| Function | The function the judge is in when evaluating: [JudgeFunction](../src/main/java/doubletuck/meet/domain/JudgeFunction.java). Superior Jury roles are written as printed (`President`, `Vice-President`, `Member`, `TD` — the Technical Delegate at a World Cup, `TDA` — the Technical Delegate Assistant) and resolve through `JudgeFunction.find`; reserve judges are `R` (single, unnumbered) or `R1`…`R6` (printed `RES`/`RES 1`… at the Mediterranean Games); World Cup panels print `DS1` (Difficulty Supervisor) and, on beam, `pen5` — written as `T2` (mapping table: `instructions-results-parsing.md` §4.7) | `CompetitionJudge.function` |
| Name | Combined name of judge as printed | |
| Surname | Judge's surname | `Judge.surname` (the judge is the FIG judge the [judge reference files](#judge-reference-files) give, else found by name and NOC, or created) |
| Given Name | Judge's given name | `Judge.givenName` |
| NOC Code | Federation the judge is credited to, as printed. Blank when none is printed (e.g. a Superior Jury member) | `CompetitionJudge.noc`; `Judge.noc` for an official who isn't a FIG judge |

## `SCORES-<COMPETITION>-<APP>.csv`

One row per athlete's result on one apparatus per competition. Column shape
depends on two independent things: whether the apparatus is Vault (a
double-attempt structure everywhere except Team/AA finals) and which
competition it is (Competition I carries extra qualification-tracking columns
that finals don't need). The `C1`/`C3`/`C4`/`C2` columns below mark which
competition(s) a column actually appears in.

The placings printed with the scores are stored as apparatus rankings
(data-model.md §5.1), whose purpose follows the competition and the event's
apparatus format: in a `C1` that qualifies for apparatus finals (apparatus
format `FINAL`), `Rank` is the qualifying ranking (on vault, the single-vault
list, which decides nothing, and `Qualification Rank` the qualifying two-vault
list); in a `C1` that decides the apparatus titles itself (`C1`), `Rank` is the
final ranking; a `C3`'s `Rank` is final; every other `Rank` (a `C2` or `C4`, a
split competition's parts, a meet with no apparatus titles) decides nothing.
`Qualification` and `Qualification Rank` may be filled only in a `C1` that
qualifies for apparatus finals.

### Non-vault apparatus (`FX`, `PH`, `SR`, `PB`, `HB` for MAG; `FX`, `BB`, `UB` for WAG)

| Column | C1 | C3 | C4 | C2 | Description | Entity Mapping |
|---|:-:|:-:|:-:|:-:|---|---|
| Competition | ✓ | ✓ | ✓ | ✓ | Which competition this result is from | `Competition.type` |
| Apparatus | ✓ | ✓ | ✓ | ✓ | Two-letter code | `Score.apparatus` (also `Competition.apparatus` for `C3`, and for `C1` at an apparatus World Cup) |
| Rotation | ✓ | ✓ | ✓ | ✓ | **Optional**, right after `Apparatus`: the rotation the routine was in, as a number, when the competition has several and the book prints them (2026 DTB Mixed Cup and Swiss Cup, `C1`). Applies to vault files too. Blank otherwise | `Score.rotation` |
| Rank | ✓ | ✓ | ✓ | ✓ | Published apparatus placement. Duplicate values for ties are legitimate, copied as printed. Blank where the source prints no per-apparatus rank (e.g. the 2026 Worlds Team Final) | `ApparatusResult.rank` in the competition's apparatus ranking (data-model.md §5.1) |
| Rank Status | ✓ | ✓ | ✓ | ✓ | **Optional**, right after `Rank`: why `Rank` is blank, as on the rankings ([RankStatus](../src/main/java/doubletuck/meet/domain/RankStatus.java)); blank where ranked (a status given with a rank fails the import). Use it where the published ranking itself leaves an athlete out. An athlete whom the book ranks keeps the rank, even where the limit per country costs them the medal: see `Medal`. A missing column or blank cell on an unranked row leaves the result's rank status empty | `ApparatusResult.rankStatus` in the competition's apparatus ranking |
| Rank Basis | ✓ | ✓ | ✓ | ✓ | **Optional**, after `Rank` and `Rank Status`: how the ranks of the file's ranking were set, the same on every row: `PRINTED`, `ADJUSTED` or `CALCULATED`, by the rule in [mag-wag-meets.md](mag-wag-meets.md#33-ranks) §3.3. A missing column or blank cell means `PRINTED`. `common.py` writes `ADJUSTED` where `CORRECTIONS.csv` corrects a rank | `Ranking.rankBasis` of the competition's apparatus ranking |
| Medal | ✓ | ✓ | | | **Optional**, after `Rank`, `Rank Status` and `Rank Basis`: `GOLD`, `SILVER` or `BRONZE`, by the same rules as on the [rankings](#ranking-qualfinal-teamaacsv). Only where the file decides the apparatus title: a `C3`, or a `C1` with the apparatus format `C1`. Written for the senior floor final of the 2026 International Gymnix, and for five junior men's titles of the 2026 West Asia Championships | `ApparatusResult.medal` in the competition's apparatus ranking |
| Bib | ✓ | ✓ | ✓ | ✓ | Identifies the athlete, joins to `PARTICIPANTS.csv` | *(join key to `DivisionEntrant.bibNumber` — not re-stored on `Score`)* |
| Name | ✓ | ✓ | ✓ | ✓ | As printed on this report — cross-check against `PARTICIPANTS.csv` by Bib rather than trusting a possibly-truncated column here | *(not stored — verification only)* |
| NOC Code | ✓ | ✓ | ✓ | ✓ | | *(not stored — already on `DivisionEntrant.noc`)* |
| Status | ✓ | ✓ | ✓ | ✓ | `COMPLETED`, `DNS`, or `INVALID_VAULT` — always written explicitly, never blank. Mirrors `Routine.status` being required | `Score.routine.status` |
| D | ✓ | ✓ | ✓ | ✓ | Difficulty score. A leading `!` marks it under inquiry | `Score.routine.difficulty`, `Score.routine.difficultyInquiry` |
| E | ✓ | ✓ | ✓ | ✓ | Execution score. Some sources print `E` before `D` (MAG PH and every WAG apparatus at the 2026 Europeans); the CSV always writes to these fixed column names regardless of source order | `Score.routine.execution` |
| B | ✓ | ✓ | ✓ | ✓ | Bonus. Populated for MAG (blank on every MAG PH row specifically — PH has no bonus). Present but always blank for WAG — kept for column alignment between disciplines rather than omitted | `Score.routine.bonus` |
| Penalty | ✓ | ✓ | ✓ | ✓ | Blank when no penalty applied — never `0`. Where a source splits penalties into several columns (2026 Szombathely World Challenge Cup: time, line, other), their sum | `Score.routine.penalty` |
| SJ Penalty | ✓ | ✓ | ✓ | ✓ | Superior Jury Penalty, distinct from `Penalty`, written negative: the 2026 West Asia Championships' wrong-attire deduction (`-0.3`), taken on every apparatus score of the athlete | `Score.routine.sjPenalty` |
| Total | ✓ | ✓ | ✓ | ✓ | Blank when `Status` is `DNS` | `Score.routine.score` (and `Score.totalScore`, which equals it for a single routine) |
| Qualification | ✓ | | | | `Q`/`R1`–`R4`/`NR`/blank, matching `QualificationResult` exactly. Only where the apparatus format is `FINAL` (there's a further competition to qualify into); anywhere else the import fails. Sources that number the qualifiers (`Q1`…`Q8`, sporttech.io) are written as `Q`. Where the qualification table prints no markers but the final's start list names the finalists and ordered reserves (2026 Cottbus World Cup), they're taken from the start list | `ApparatusResult.qualificationResult` in the double-vault (`QUALIFYING`) ranking |
| Qualification Rank | ✓ | | | | Placement in the ranking that decides the apparatus final. On every non-vault apparatus that's the same ranking as `Rank`, so the value is always equal to `Rank` — written out anyway so every `C1` file pairs `Qualification` with its own rank, vault included. Like `Qualification`, only where the apparatus format is `FINAL` | `ApparatusResult.rank` in the qualification's `QUALIFYING` apparatus ranking |
| Team | ✓ | | | | **Optional**, just before `Team Role`, where a NOC entered more than one team (2026 International Gymnix seniors: `CAN 1`, `CAN 2`): the team the gymnast competed for, named as on the team ranking's `Team` (the NOC for a NOC's only team), blank for an individual. Needs `Team Role`. Without it, a team's scores are its NOC's | *(not stored — picks the `TeamResult` a score is linked to, and the `Team` its entrant is on)* |
| Team Role | ✓ | | ✓ | ✓ | **Optional**, last column (but for `Counted Score`), on any `SCORES` file (vault's too). What the score did for its country's team: `COUNTING` (one of the scores making up the team's apparatus total), `DROPPED` (a team member's score left out of it) or `INDIVIDUAL` (an athlete competing as an individual on this apparatus, e.g. a team's fifth athlete up for World Championships qualification only). Written where a source says who was up for the team on each apparatus (2026 Oceania Championships, from the Elevien results site), or where the book lists each team's gymnasts: then the members' best scores, as many as the meet counts on an apparatus (a `0.000` too where the team has no more), are `COUNTING`, the members' others `DROPPED` (a `DNS` too), and the NOC's other athletes `INDIVIDUAL` (`common.Output.team_roles`, by the rules in [mag-wag-meets.md](mag-wag-meets.md#4-team-membership) §4; the 2026 Worlds, Europeans, Asian, African and Pan American Championships, Commonwealth, Mediterranean, Central American and Caribbean, Asian, South American, and South American Youth Games, the YOG and the Senior Team International). A missing column, or a NOC whose cells are all blank, means the importer works the roles out from the team summary's apparatus totals. Blank on a `DNS` row with no team role known | `TeamResultScore.role` (`INDIVIDUAL`: no link) |
| Counted Score | ✓ | | ✓ | ✓ | **Optional**, after `Team Role`, on a `COUNTING` score only (else the import fails): what the score added to its team's apparatus total where that isn't its routine score (for vault, the first vault). The 2026 Swiss Cup: a buzzer score counted twice (27.400 for 13.700), and every two-vault result, which its teams count (`Total`, or twice it). Blank: the routine score counted | `TeamResultScore.countedScore` |

### Vault, double-attempt shape (`C1` and `C3` only)

Built by joining a single-vault listing (everyone, one row per bib) and a
double-vault listing (only those attempting a second vault) — see
`instructions-results-parsing.md` §4.5 for the join logic. In `C1`, the two
listings are two different rankings over the same attempts: `Rank` ranks the
whole field on the first vault (the one that counts for all-around and team);
`Qualification Rank` ranks only the two-vault entrants on their combined
result, which decides the Vault final.

| Column | C1 | C3 | Description | Entity Mapping |
|---|:-:|:-:|---|---|
| Competition | ✓ | ✓ | | `Competition.type` |
| Apparatus | ✓ | ✓ | | `Score.apparatus` |
| Rank | ✓ | ✓ | `C1`: from the single-vault list (whole field, ranked on vault 1), or the all-around report's vault rank column where that is the only such ranking (2026 African Championships; at the 2026 Commonwealth Games it ranks only the all-arounders' first vaults against the field, and the other rows are blank); blank where the source has neither (2026 Junior Pan Americans, whose first vaults come from the all-around report; 2026 South American Games MAG, from the team and all-around reports). `C3`: the final's placement | `ApparatusResult.rank` in the competition's apparatus ranking (data-model.md §5.1) |
| Rank Status | ✓ | ✓ | **Optional**, right after `Rank`: as on the non-vault apparatus | `ApparatusResult.rankStatus` |
| Rank Basis | ✓ | ✓ | **Optional**, after `Rank` and `Rank Status`: as on the non-vault apparatus, for the ranking that `Rank` gives. In a `C1` that qualifies for the Vault final, that is the single-vault list | `Ranking.rankBasis` of that ranking |
| Medal | ✓ | ✓ | **Optional**, after `Rank`, `Rank Status` and `Rank Basis`: as on the non-vault apparatus | `ApparatusResult.medal` |
| Bib | ✓ | ✓ | | *(join key)* |
| Name | ✓ | ✓ | | *(not stored — verification only)* |
| NOC Code | ✓ | ✓ | | *(not stored)* |
| Status1 | ✓ | ✓ | Status of attempt 1: `COMPLETED`, `DNS`, or `INVALID_VAULT`. Always populated | `Score.routine.status` |
| D1 | ✓ | ✓ | | `Score.routine.difficulty`, `Score.routine.difficultyInquiry` |
| E1 | ✓ | ✓ | | `Score.routine.execution` |
| B1 | ✓ | ✓ | Bonus applied to attempt 1 itself. Populated for MAG, always blank for WAG so far | `Score.routine.bonus` |
| Penalty1 | ✓ | ✓ | | `Score.routine.penalty` |
| SJ Penalty1 | ✓ | ✓ | Superior Jury Penalty, attempt 1 — distinct from the ordinary `Penalty1`. Seen for WAG at the 2026 Europeans | `Score.routine.sjPenalty` |
| Total1 | ✓ | ✓ | | `Score.routine.score` |
| Status2 | ✓ | ✓ | Status of attempt 2, **four-state**: blank = no second attempt was expected at all (`Score.secondRoutine` is null); `COMPLETED`; `DNS` = a second attempt was expected (on the double-vault list) but not completed; `INVALID_VAULT` | `Score.secondRoutine.status` |
| D2 | ✓ | ✓ | | `Score.secondRoutine.difficulty`, `Score.secondRoutine.difficultyInquiry` |
| E2 | ✓ | ✓ | | `Score.secondRoutine.execution` |
| B2 | ✓ | ✓ | Bonus applied to attempt 2 itself. Same MAG/WAG split as `B1` | `Score.secondRoutine.bonus` |
| Penalty2 | ✓ | ✓ | | `Score.secondRoutine.penalty` |
| SJ Penalty2 | ✓ | ✓ | Superior Jury Penalty, attempt 2 | `Score.secondRoutine.sjPenalty` |
| Total2 | ✓ | ✓ | Blank whenever `Status2` is blank or `DNS` | `Score.secondRoutine.score` |
| Combined Bonus | ✓ | ✓ | A bonus applied to the *combined* two-vault result, not either attempt — distinct from `B1`/`B2`. Some sources print it as a `*` on the combined `Total` (WAG's +0.2, [seniors only](mag-wag-meets.md#39-what-differs-between-mag-and-wag)), others as its own `Vault Bonus` column; either way it lands here as a number or blank, with `Total` holding the clean number. Present for MAG too (always blank so far) for column alignment | `Score.combinedBonus` |
| Combined SJ Penalty | ✓ | ✓ | **Optional.** A Superior Jury penalty on the *combined* two-vault result, not either attempt — distinct from `SJ Penalty1`/`SJ Penalty2`. Written negative, as deducted, though the source prints it unsigned in its `SJ Pen.` column beside the vault score (2026 Baku World Cup WAG qualification: `-0.3`); already deducted from `Total`. A missing column or blank cell means none. Written on every vault file of the 2026 Baku World Cup and the 2026 West Asia Championships (a wrong-attire deduction, `-0.3`, taken off the average) | `Score.combinedSjPenalty` |
| Total | ✓ | ✓ | The result the Vault final is decided on — `Total1` alone for a single-vault athlete, the published average plus `Combined Bonus` (and `Combined SJ Penalty`) for a completed two-vault athlete, blank when there's no valid combined result | `Score.totalScore` |
| Qualification | ✓ | | Only ever set from the double-vault list; blank for single-vault-only athletes | `ApparatusResult.qualificationResult` in the double-vault (`QUALIFYING`) ranking |
| Qualification Rank | ✓ | | Rank **within the double-vault list** — distinct from `Rank`. Blank for single-vault-only athletes | `ApparatusResult.rank` in the qualification's `QUALIFYING` apparatus ranking |
| Qualification Rank Basis | ✓ | | **Optional**, right after `Qualification Rank`: the basis of the double-vault list, which can differ from the single-vault list's (2026 Trofeo Città di Jesolo juniors). The import fails if it is filled in any other file, because only this vault has two rankings | `Ranking.rankBasis` of the `QUALIFYING` ranking |

### Vault, single-attempt shape (`C4` and `C2`)

Team Final and All-Around Final vault routines are performed once, not
twice — same columns and same Entity Mapping as the non-vault apparatus
table above (`Status`→`Score.routine.status`, `D`→`Score.routine.difficulty`,
etc.), **not** the `1`/`2` split. Don't assume "Vault" always means the
double-attempt shape — check the actual page: US Championships' `C1` vault
uses the **double-attempt** shape (without `Qualification` columns) for the
levels that hold a two-vault vault event, since the same competition decides the
vault title.

### Bonus breakdown columns (US Championships)

USA Gymnastics MAG scoring itemizes bonuses that FIG folds into one `B`.
Those files carry the standard columns (`B` is the sum of the parts) plus
the itemized parts as trailing columns, so nothing printed is lost. Absent
from FIG files.

| Column | Description | Entity Mapping |
|---|---|---|
| D+ | Difficulty bonus | `Score.routine.bonusDetail` entry, description "Difficulty bonus" |
| E+ | Execution bonus (printed `0.0` on every routine in 2026) | `Score.routine.bonusDetail` entry, description "Execution bonus" |
| S+ | Stick bonus | `Score.routine.bonusDetail` entry, description "Stick bonus" |

On the double-attempt vault shape they're `D+1`/`E+1`/`S+1` and
`D+2`/`E+2`/`S+2`, mapping to `routine` and `secondRoutine` respectively.
`E+2` is always blank: the second-vault listings don't print it. US `ND`
(neutral deduction) is written to the standard `Penalty` column. WAG files
carry the breakdown columns too, always blank.

## `RANKING-{QUAL,FINAL}-{TEAM,AA}.csv`

Team or all-around standings only — one row per NOC (Team) or per athlete
(All-Around) — not the detailed per-athlete/per-apparatus scores feeding
into it (those live in `SCORES-<COMPETITION>-<APP>.csv` instead). A ranking
file exists only where the source PDF prints the standings (see "File
families" above).

- `RANKING-QUAL-*` is a **qualifying** ranking: it picks who goes on to the
  title's final, so it exists only where the event's format for the title is
  `FINAL`, and it ranks `C1`.
- `RANKING-FINAL-*` is the **final** ranking, deciding the title. It ranks the
  competition the format names: `C1` where Competition I decided the title
  (2026 South American Games, African Championships, Oceania Championships),
  otherwise the title's own final (`C4` team, `C2` all-around). Where a book
  prints both a qualifying and a final ranking over the same `C1` routines for
  a title Competition I decided (2026 Asian Championships), only the final one
  is written.

For a competition split into parts (US Championships), `RANKING-FINAL-AA`
holds a row per athlete per part (`Part` = 1, 2; `Purpose` `INFORMATIONAL`)
plus a row per athlete with `Part` blank for the combined standings — the
result the title is decided on. The combined rows leave the `<APP> Total`
columns blank (the source prints only the combined grand total).

| Column | Description | Entity Mapping |
|---|---|---|
| Competition | The competition whose routines are ranked (metadata prefix). A mixed team's `C1`: the event's MAG and WAG Competition I of its age category | `Ranking.competitions` |
| Round | **Optional**: see the metadata prefix | `Competition.round` |
| Part | See the metadata prefix. Blank on combined rows of a split competition | `Competition.part` (blank → every part of the split competition, ranked together) |
| Match | **Optional**: see the metadata prefix. Blank on a ranking of every match (the 2026 DTB Mixed Cup's final placings) | `Competition.match` (blank → every match, ranked together) |
| Purpose | `QUALIFYING` in a `RANKING-QUAL-*` file, `FINAL` in a `RANKING-FINAL-*` file, `INFORMATIONAL` on a split competition's part rows (daily standings that decide nothing): [RankingPurpose](../src/main/java/doubletuck/meet/domain/RankingPurpose.java). Required, and must agree with the file name and part | `Ranking.purpose` |
| Rank | Placement in the standings | `TeamResult.rank` / `AllAroundResult.rank` |
| Rank Status | Blank when `Rank` is printed. Otherwise required, saying why there's no rank: `INCOMPLETE` (a partial all-around, including an entry who started no apparatus at all, or a team with no score at all on an apparatus), `NOC_LIMIT` (left out under two-per-country, or a final ranking's per-country limit; what a qualifying ranking marks `NR`), `HORS_CONCOURS`, `DID_NOT_FINISH`, `UNPLACED` (the source prints no place, as on US Part 2 rows or below the places a final ranking prints): [RankStatus](../src/main/java/doubletuck/meet/domain/RankStatus.java) | `TeamResult.rankStatus` / `AllAroundResult.rankStatus` (`RANKED` where ranked) |
| Rank Basis | **Optional**, right after `Rank Status`: how the ranking's ranks were set, the same on all its rows. `PRINTED`, `ADJUSTED` (at least one rank comes from another official source or replaces a printed one, such as the final places written over a match's printed ranks at the 2026 DTB Mixed Cup) or `CALCULATED` (no source prints the ranking), by the rules in [mag-wag-meets.md](mag-wag-meets.md#33-ranks) §3.3: [RankBasis](../src/main/java/doubletuck/meet/domain/RankBasis.java). Blank means `PRINTED` | `Ranking.rankBasis` |
| Medal | **Optional**, after `Rank`, `Rank Status` and `Rank Basis`, on `FINAL` rankings only: `GOLD`, `SILVER` or `BRONZE` ([Medal](../src/main/java/doubletuck/meet/domain/Medal.java)). Write the column only where the medals do not go to the first three ranks, which is where a limit per country applies to medals ([mag-wag-meets.md](mag-wag-meets.md#35-limits-per-country) §3.5). Once the column is there, it states every medal of the ranking, and a blank means no medal: at the 2026 African Championships (MAG JR) the third Egyptian has rank 3 and a blank, and the South African has rank 4 and `BRONZE`. Without the column, the importer gives ranks 1–3 the medals. A medal without a rank, or on a ranking that is not `FINAL`, fails the import | `TeamResult.medal` / `AllAroundResult.medal` |
| Bib | Identifies the athlete. **All-Around ranking only** | |
| Name | Athlete name as printed. **All-Around ranking only** | |
| NOC Code | Country/federation the row represents | `Team.noc` (and `Team.name`, unless `Team` is given) of the `TeamResult` |
| Team | **Optional**, team rankings only, right after `NOC Code`: the team's name where a NOC entered more than one (2026 International Gymnix seniors: `CAN 1`, `CAN 2`, the book's `CANADA 1`, `CANADA 2`), blank for a NOC's only team. Each name is a team of its own, ranked apart; the `SCORES` files then say which gymnasts were on it (their `Team` column) | `Team.name` of the `TeamResult` |
| `<APP> Total` (one column per apparatus) | Already the sum/drop-lowest total printed by the source, not recomputed. Apparatus set and column order is discipline-specific: `FX, PH, SR, VT, PB, HB` for MAG, `FX, BB, UB, VT` for WAG; a mixed team's name the discipline too, `MAG FX Total` … `MAG HB Total`, `WAG VT Total` … `WAG FX Total` (the YOG and the American Cup use the men's floor, parallel bars and high bar and the women's bars, beam and floor), each its best single score there, or where the scores state their team roles the sum of its `COUNTING` scores, each its `Counted Score` where given (the 2026 DTB Mixed Cup: a pair's two; the 2026 Swiss Cup: a doubled score, two-vault averages). The exceptions, where the source prints no apparatus totals: the 2026 African Championships' are the sums of the member scores its team report prints in bold (the counting ones); the 2026 Oceania Championships' are the sums of the `COUNTING` scores, from the team line-ups. The 2026 Senior Team International's are each team's best four (MAG) or three (WAG) scores, starred as counting on British Gymnastics' Team Scores print. Either way checked against the printed team total | *(not stored — on a team ranking, used to check or work out `TeamResultScore.role` (`INDIVIDUAL`: no link))* |
| SJ Penalty | Penalty on the row as a whole, distinct from an individual routine's `Penalty`, as printed (negative) and already deducted from `Total` — e.g. a team penalty (2026 Senior Pan Americans MAG CUB, `-1.000`). Where a book takes part of a team penalty off an apparatus total (2026 Asian Championships WAG juniors LBN, beam), the whole penalty is written here and the apparatus total as the sum of its counting scores | `TeamResult.sjPenalty` / `AllAroundResult.sjPenalty` |
| Total | Grand total | `TeamResult.totalScore` / `AllAroundResult.totalScore` |
| Qualification | [QualificationResult](../src/main/java/doubletuck/meet/domain/QualificationResult.java). `RANKING-QUAL-*` only: a final ranking qualifies no one, and a marker on one fails the import. The 2026 Worlds All-Around qualification also uses `R4` | `TeamResult.qualificationResult` / `AllAroundResult.qualificationResult` |
| Next Round, Next Match | **Optional**, last columns, `RANKING-QUAL-TEAM` only: the `Round` and `Match` of the team final (`C4`) that a team marked `Q` went on to. Leave one blank where the competition has none: the DTB Mixed Cup's finals have only a match. The import fails if they name no competition, several, or the row's own, or if the team isn't marked `Q` | `TeamResult.nextCompetition` |

## `RANKING-FINAL-<APP>.csv`

Combined standings on one apparatus for a competition split into parts — US
Championships' two-day apparatus titles. One row per athlete in the source's
two-day apparatus report, which lists only athletes who competed on that
apparatus on both days; for vault, only the two-vault entrants who contested
the vault title. The rows rank the parts together, so `Part` is always
blank, and `Purpose` is `FINAL` (the apparatus format is `C1`).

| Column | Description | Entity Mapping |
|---|---|---|
| Event Name, Discipline, Age Category, Event Start Date, Competition, Part | Metadata prefix | the parts (`Competition.part` 1, 2 …) the ranking ranks together: `Ranking.competitions` |
| Purpose | `FINAL` | `Ranking.purpose` |
| Apparatus | Two-letter code | `Ranking.apparatus` |
| Rank | Combined placement, as published | `ApparatusResult.rank` |
| Rank Status | As on the team and all-around rankings | `ApparatusResult.rankStatus` |
| Medal | **Optional**, as on the team and all-around rankings | `ApparatusResult.medal` |
| Bib | Joins to `PARTICIPANTS.csv` | *(join key)* |
| Name | As printed | *(not stored — verification only)* |
| NOC Code | | *(not stored)* |
| Part 1 Total, Part 2 Total | Each part's result as printed in the combined report — for vault, the two-vault result. Cross-check against that part's `SCORES` row `Total` | *(not stored — already `Score.totalScore` on each part)* |
| Total | Combined total | `ApparatusResult.totalScore` |

## Mixed team (`MIX`)

Complete the meet's format sheet in [mixed-teams.md](mixed-teams.md#2-format-sheet) before you write these files.

A mixed team (the Youth Olympic Games: one NOC's men and women together)
is a slice of its own, prefix `<EVENT>-MIX-<AGE>`, whose `EVENT.csv` row has `Disciplines` `MIX`.

- **Its gymnasts.** At a meet with MAG and WAG competitions too (the YOG), the mixed slice has no
  `PARTICIPANTS` file: its gymnasts are the event's MAG and WAG entries, found by bib, so its
  manifest is imported after theirs (the importer orders it last, and fails on a bib they don't have).
  The importer enters each gymnast whose score the mixed team uses in the mixed division, copying
  their MAG or WAG entry. At a meet that is only a mixed team, the mixed slice has its own
  `PARTICIPANTS`, each row with the gymnast's own `Discipline`, `MAG` or `WAG` (below).
- **Qualification with no routines of its own**: `RANKING-QUAL-TEAM` rows of `C1` rank the MAG and WAG
  Competition I. Each apparatus total is the NOC's best score on it; the importer links that score as
  counting (both, where two gymnasts tie), and no other, since the members are the gymnasts whose
  scores counted.
- **The final, in elimination rounds**: `C4` with `Round` 1, 2, 3, each round's routines in
  `SCORES-C4-<MAG|WAG>-<APP>` (the gymnast's discipline must be the file's). Rounds before the last
  rank in `RANKING-QUAL-TEAM` (with Q), the last in `RANKING-FINAL-TEAM`.
- **Judges**: `Panel` names each judge's discipline; one sheet for every round is written with
  `Round` blank, and a judge of one round only with that `Round` (2026 American Cup women's panels).
- **No `Rank` on its scores.** A ranking has no discipline, so the men's and the women's floor of one
  mixed competition can't be ranked apart; a mixed `SCORES` row with a `Rank` fails the import. The
  placings a book prints with them (the 2026 DTB Mixed Cup) are checked by the parser, not written.
- **A meet that is only a mixed team** (2026 American Cup): one slice, `MIX`, with its own
  `PARTICIPANTS` (the whole entry list, gymnasts never put up included) and no qualification ranking.
  There are no MAG or WAG slices.
- **A mixed team's own qualification, and a final in matches** (2026 DTB Mixed Cup): its routines in
  `SCORES-C1-<MAG|WAG>-<APP>`, ranked by its `RANKING-QUAL-TEAM` of `C1`; the final's two matches in
  `SCORES-C4-<MAG|WAG>-<APP>` with `Match` (1 Gold Final, 2 Bronze Final) and `Competition Name`, placed
  together in `RANKING-FINAL-TEAM` with `Match` blank. Every score states its `Team Role`: a pair's two
  scores both count toward its apparatus total.
- **Summed rounds, a doubled score, and a knockout in matches** (2026 Swiss Cup): the preliminary rounds
  are one `C1` (`SCORES-C1-<MAG|WAG>-<APP>`, its rounds rotations, not parts: `Rotation`); then `C4` rounds 1–3, round
  1 held as two matches (`Round` 1, `Match` 1 and 2), each competition with its `Competition Name` as
  printed. `RANKING-QUAL-TEAM` holds the rankings of `C1`, of each round 1 match (ranked 1–2
  as printed) and of round 2; `RANKING-FINAL-TEAM` round 3. Vault is the two-attempt shape in every
  competition. A score counted twice, and every two-vault result, gives its `Counted Score`, and the
  apparatus totals add those.

## `CORRECTIONS.csv`

`<EVENT>-CORRECTIONS.csv` (the event folder's name, without a discipline or
age category) logs every value in the files above that differs from what the
results book prints, and why: a tie-break the book doesn't show, a status or
score taken from a better source, a misspelled judge. The files hold the
corrected value; this log keeps the printed one. It is written by hand,
applied by the parsers as they write each file (`common.Corrections`), and
not imported. A correction whose `Printed` value isn't the row's, or that
matches no file written, fails the parser, so the log can't drift from the
files. Because the parsers apply the log every time, a corrected value survives
when the meet is parsed again. `check_rescrape.py` confirms this
([instructions-results-parsing.md](instructions-results-parsing.md#3-checks) §3).

| Column | Description |
|---|---|
| File | The corrected file's name without the event prefix and `.csv`, e.g. `MAG-JR-SCORES-C1-FX` or `WAG-JR-RANKING-FINAL-TEAM` |
| Key | The row: its `Bib` as printed (`Bib Number` in `PARTICIPANTS`), a team ranking's `NOC Code` (its `Team` where given; where the file ranks the team in more than one competition, with the competition and round before it, e.g. `C4 1 GER`), or a judge's `Competition Apparatus Function` (`-` for a blank apparatus), e.g. `C1 FX E1`; a mixed team's judge with its round, if any, and `Panel` after the competition, e.g. `C4 2 WAG FX E2`. In `JUDGES`, the judge's `Name` as printed instead corrects every row with that name. Keys match the rows as printed, before any correction |
| Field | The corrected column, by its header |
| Printed | The value as the book prints it (blank when the book prints nothing) |
| Corrected | The value written |
| Category | `TIE_BREAK`, `RANK`, `SCORE`, `STATUS`, `NAME`, `JUDGE_NAME`, `LICENCE`, `BIRTH_DATE`, `NOC` (an entry printed under the wrong country), `ROW` (a row or value the book leaves out), `BIB` (a result printed with another athlete's bib) |
| Source | Where the corrected value comes from: `sporttech export`, `FIG athlete database`, `other panels`, … |
| Note | Why the value was corrected, in free text |

Follow these conventions for the last two columns:

- **Make every `Note` complete on its own.** Never write "as above", because the reference is lost when the rows
  are sorted again. Repeat the reason on each row.
- **Cite FIG alone when FIG supports the value.** FIG is the source of truth. Use The Gymternet, a respected fan
  site, to double-check a value. Cite it only when FIG has no record of the value.

For example, two rows for the same athlete each give the whole reason:

```csv
File,Key,Field,Printed,Corrected,Category,Source,Note
MAG-SR-PARTICIPANTS,101,Birth Year,2001,2002,BIRTH_DATE,FIG athlete database,FIG lists 2002-03-14
MAG-SR-PARTICIPANTS,101,Birth Date,2001-03-14,2002-03-14,BIRTH_DATE,FIG athlete database,FIG lists 2002-03-14
```

## Athlete reference files

Two files in `data/athletes/`, for all meets, that fill in athletes' birth dates and licenses
after the results are imported (`--import.athletes`; see
[import-process.md](import-process.md#athlete-reference-files) and
[results-sourcing.md](results-sourcing.md#athletes)).

### `FIG-LICENSES.csv`

FIG's athlete licenses, written only by `fig_athletes.py`; never edit it. One row per license,
sorted by discipline and name.

| Column | Description | Entity Mapping |
|---|---|---|
| FIG License | FIG's license number (`idgymnastlicense`), as results books print it | `Athlete.licenseNumber` |
| Gymnast ID | FIG's id for the person (`gymnastid`), which stays the same when a license is replaced | |
| Discipline | `MAG` or `WAG` | `Athlete.discipline` (to match) |
| Surname | Preferred surname, as FIG lists it (capitalised) | (to match) |
| Given Name | Preferred given name, as FIG lists it | (to match) |
| NOC Code | The athlete's federation | (to match) |
| Birth Date | `YYYY-MM-DD` | `Athlete.birthDate`, and `Athlete.birthYear` from it |
| Licensed On | When the license was issued or last renewed (FIG's `licensestatus`) | |
| Valid To | When the license expires | |
| First Seen | When a sync first found the license | |
| Last Seen | When a sync last found it. Earlier than the latest sync means FIG no longer lists it | |

### `ATHLETES.csv`

Hand-curated: birth dates (and licenses) that FIG doesn't have, mostly for athletes who have
competed only nationally. `fig_athletes.py missing` lists the athletes still without a full
birth date, in these columns.

| Column | Description | Entity Mapping |
|---|---|---|
| Discipline | `MAG` or `WAG` | `Athlete.discipline` (to match) |
| NOC Code | A country the athlete has competed for, as an entry list prints it | (to match) |
| FIG License | The athlete's license, if any; blank otherwise | `Athlete.licenseNumber` |
| Surname | As a results book prints it | (to match) |
| Given Name | As a results book prints it | (to match) |
| Birth Date | `YYYY-MM-DD` | `Athlete.birthDate`, and `Athlete.birthYear` from it |
| Source | Where the date comes from: a federation's athlete page, a news article, … | |
| Note | Free text | |

## Judge reference files

Two files in `data/judges/`, for all meets, that tie the officials of the `JUDGES` files to FIG's
judges (see [results-sourcing.md](results-sourcing.md#judges)). The importer reads them from the
`judges` folder of the nearest folder above a manifest that has one (see
[import-process.md](import-process.md#judges)).

### `FIG-JUDGES.csv`

FIG's MAG and WAG judges, written only by `fig_judges.py`; never edit it. One row per judge and
discipline: a judge holding both brevets has two rows with the same id. Sorted by name.

| Column | Description | Entity Mapping |
|---|---|---|
| FIG Judge ID | FIG's id for the judge (`idfig`), the same in both disciplines | `Judge.figJudgeId` |
| Discipline | `MAG` or `WAG`: the brevet this row is | |
| Category | FIG category, `1`–`4`, in this discipline, as FIG lists it now (FIG gives no validity period) | `Judge.magCategory` or `Judge.wagCategory`, while `Last Seen` is the discipline's latest sync |
| Surname | Preferred surname, as FIG lists it (capitalised). A few have none, and FIG writes `-` or `.` | `Judge.surname` (and to match) |
| Given Name | Preferred given name, as FIG lists it | `Judge.givenName` (and to match) |
| NOC Code | The judge's federation | `Judge.noc` |
| Birth Date | `YYYY-MM-DD` | `Judge.birthDate` |
| Gender | As FIG lists it (`Male`, `Female`) | |
| First Seen | When a sync first found the judge in this discipline | |
| Last Seen | When a sync last found them. Earlier than the latest sync means FIG no longer lists them in this discipline | |

### `JUDGES.csv`

Hand-curated: the officials as results books print them, each tied to a FIG judge, or recorded
as not one. One row per printed name and NOC; a judge printed in two forms has two rows.
`fig_judges.py check --rows` prints the ones it finds a FIG judge for, in these columns, to review.

| Column | Description | Entity Mapping |
|---|---|---|
| NOC Code | As a `JUDGES` file prints it (`EG` included) | (to match) |
| Surname | As a `JUDGES` file has it (after `CORRECTIONS.csv`) | (to match) |
| Given Name | As a `JUDGES` file has it | (to match) |
| FIG Judge ID | The FIG judge this is; blank for an official FIG doesn't list (a national judge, a Technical Delegate) | `Judge.figJudgeId` |
| Source | Where the link comes from: `FIG judges database`, a federation's page, … | |
| Note | Free text | |
