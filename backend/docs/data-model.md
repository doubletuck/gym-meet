# Design: Elite Gymnastics Data Model

A data repository for elite men's and women's artistic gymnastics competitions and results:
meets, the athletes entered in them, the competitions held, their scores, rankings and judges.

> **Status: implemented.** This document folds in the decisions of the
> [data design review](archive/data-design-review.md) (December 2026), implemented by the
> [migration](archive/migration-plan.md) completed on 2026-12-06: the schema, the importer, the
> services, the front end and the data. What changed from v1: §7. What the import files don't
> fill yet: §8.

## Contents

- [1. Overview](#1-overview)
- [2. Enumerations](#2-enumerations)
  - [`Discipline`](#discipline)
  - [`EventLevel`](#eventlevel)
  - [`CompetitionType`](#competitiontype)
  - [`TitleFormat`](#titleformat)
  - [`AgeCategory`](#agecategory)
  - [`Apparatus`](#apparatus)
  - [`ScoreStatus`](#scorestatus)
  - [`QualificationResult`](#qualificationresult)
  - [`EntryStatus`](#entrystatus)
  - [`Country`](#country)
  - [`JudgeFunction`](#judgefunction)
- [3. Entities](#3-entities)
  - [`Athlete`](#athlete)
  - [`AthleteNameVariant`](#athletenamevariant)
  - [`Event`](#event)
  - [`EventDivision`](#eventdivision)
  - [`Competition`](#competition)
  - [`Judge`](#judge)
  - [`CompetitionJudge`](#competitionjudge)
  - [`Club`](#club)
  - [`DivisionEntrant`](#divisionentrant)
  - [`Score`](#score)
    - [`Routine` (embedded)](#routine-embedded)
  - [`ImportRun`](#importrun)
- [4. Vault: two scored attempts, one row](#4-vault-two-scored-attempts-one-row)
- [5. Rankings and results](#5-rankings-and-results)
  - [5.1 `Ranking`](#51-ranking)
    - [`RankStatus`](#rankstatus)
    - [`Medal`](#medal)
  - [5.2 Why results are stored](#52-why-results-are-stored)
  - [5.3 `Team`](#53-team)
  - [5.4 Results](#54-results)
  - [5.5 `TeamResultScore`](#55-teamresultscore)
- [6. Part, round and match](#6-part-round-and-match)
- [7. Changes from v1](#7-changes-from-v1)
- [8. Not filled yet](#8-not-filled-yet)

## 1. Overview

```mermaid
erDiagram
    EVENT ||--|{ EVENT_DIVISION : "divided into"
    EVENT_DIVISION ||--o{ COMPETITION : holds
    EVENT_DIVISION ||--o{ DIVISION_ENTRANT : entrants
    EVENT_DIVISION ||--o{ RANKING : publishes
    EVENT_DIVISION ||--o{ TEAM : "teams entered"
    ATHLETE ||--o{ DIVISION_ENTRANT : "entered as"
    ATHLETE ||--o{ ATHLETE_NAME_VARIANT : "also known as"
    CLUB ||--o{ DIVISION_ENTRANT : "trains at"
    TEAM |o--o{ DIVISION_ENTRANT : members
    DIVISION_ENTRANT ||--o{ SCORE : scores
    COMPETITION ||--o{ SCORE : scored
    JUDGE ||--o{ COMPETITION_JUDGE : "sits on"
    COMPETITION ||--o{ COMPETITION_JUDGE : "judged by"
    RANKING }o--|{ COMPETITION : "ranks the routines of"
    RANKING ||--o{ TEAM_RESULT : "team standings"
    RANKING ||--o{ ALL_AROUND_RESULT : "all-around standings"
    RANKING ||--o{ APPARATUS_RESULT : "apparatus standings"
    TEAM ||--o{ TEAM_RESULT : "placed in"
    DIVISION_ENTRANT ||--o{ ALL_AROUND_RESULT : "placed in"
    DIVISION_ENTRANT ||--o{ APPARATUS_RESULT : "placed in"
    TEAM_RESULT ||--o{ TEAM_RESULT_SCORE : "counts"
    SCORE ||--o{ TEAM_RESULT_SCORE : "counted in"
    EVENT ||--o{ IMPORT_RUN : "imported by"
```

An `Event` is a meet: one entry on the calendar, such as the 2026 European Championships, even
when FIG registers its divisions as separate events. An `EventDivision` is one discipline and age
category of it (MAG SR, WAG JR, MIX JR), with its published title, FIG event number, dates, the
formats of its titles and a summary of its rules.

A `Competition` is something that *happened*: routines performed in front of judges. It is one
of FIG's Competitions I (qualification, which every entrant takes part in), II (all-around final),
III (an apparatus final) or IV (team final), possibly in rounds, parts or matches (§6). A
`Ranking` is an *ordering* of one or more competitions' routines, by a rule and for a purpose:
who goes on to a later competition, a title's final placings, or an order that decides nothing.

A `DivisionEntrant` is one athlete entered in one division, with their bib, NOC, club, entry
status and team. An athlete in two divisions (a YOG gymnast in MAG JR and the mixed team) has
two. A `Score` is one routine (or vault's two) by one entrant in one competition. A `Judge` is
an official, and a `CompetitionJudge` is their seat on one competition's panel.

Competitions and rankings don't pair up one to one, which is why both exist. A qualification is
one competition with several rankings (teams, all-arounders, each apparatus, and vault's
single-vault list). A two-day all-around (US Championships) and a mixed team's qualification
across the men's and women's competitions are one ranking over two competitions. A team or
all-around title decided in qualification is a ranking of the qualification's routines, with no
competition of its own. The rules for storing each format are in [mag-wag-meets.md](mag-wag-meets.md#5-store-each-format)
and [mixed-teams.md](mixed-teams.md#3-store-the-stages).

## 2. Enumerations

Every enum used below is defined once here and referenced by name in the entity
tables, rather than spelled out inline at each use.

Enums that are shown to users carry a `longName` display label (the **Long
Name** column below), exposed through `getLongName()`. Their `find(text)`
matches either the code or the long name, case-insensitively, so an import
file can use either one.

#### `Discipline`

| Value | Description |
|---|---|
| MAG | Men's Artistic Gymnastics |
| WAG | Women's Artistic Gymnastics |
| MIX | Men and women together: a mixed team's division, with its competitions, rankings and teams (2026 Youth Olympic Games, American Cup). Never an athlete's or a judge's discipline. |

#### `EventLevel`

| Value | Long Name | Description |
|---|---|---|
| OLYMPIC_GAMES | Olympic Games | |
| WORLD_CHAMPIONSHIPS | World Championships | |
| YOUTH_OLYMPIC_GAMES | Youth Olympic Games | |
| CONTINENTAL_GAMES | Continental Games | A continent's multi-sport games, e.g. Asian Games, Pan American Games |
| CONTINENTAL_CHAMPIONSHIPS | Continental Championships | e.g. European Championships |
| REGIONAL_GAMES | Regional Games | e.g. Mediterranean Games, Commonwealth Games |
| REGIONAL_COMPETITION | Regional Competition | e.g. Central American and Caribbean Games, South American Games |
| WORLD_CUP | World Cup | |
| WORLD_CHALLENGE_CUP | World Challenge Cup | |
| INTERNATIONAL_TOURNAMENTS | International Tournament | Invitational events with international entries, below World Cup status |
| NATIONAL_CHAMPIONSHIPS | National Championships | A federation's own domestic championship, e.g. US Championships |
| DOMESTIC_COMPETITION | Domestic Competition | Other domestic, non-championship competition |
| UNKNOWN | Unknown | Used instead of leaving `Event.level` null when the tier can't be confidently classified at import time |

These levels mix FIG's competition categories with its competition groups (Groups 1–4, in the
General Judges' Rules); how events are classified is still to be settled.

#### `CompetitionType`

| Value | Long Name | Description |
|---|---|---|
| C1 | Competition I | The competition every entrant takes part in, usually called "Qualification". It may qualify to the finals, decide titles itself, or both. |
| C2 | Competition II | The all-around final. |
| C3 | Competition III | An apparatus final; one `Competition` per apparatus. |
| C4 | Competition IV | The team final. |

FIG's own numbering (Technical Regulations). The code says which competition it was, not
what it decided: what a competition decided is in its rankings (§5), and the site names it
from them ([api-competition.md](api/api-competition.md#names-and-slugs)). An apparatus final's
apparatus lives on `Competition.apparatus`, matching how `Score` carries its own
`apparatus`. The import files use these codes too.

#### `TitleFormat`

| Value | Long Name | Description |
|---|---|---|
| C1 | Competition I | Competition I decided the title. |
| FINAL | Final | The title's own final decided it: Competition IV (team), II (all-around) or III (apparatus). |
| NONE | Not held | The title wasn't contested. |

Where a title was decided, per `EventDivision`.

#### `AgeCategory`

| Value | Description |
|---|---|
| SR | Senior |
| JR | Junior, for federations that don't subdivide further |
| JR16 | Junior, age-16 division — used by federations that subdivide (e.g. USA Gymnastics' domestic championships) |
| JR17 | Junior, age-17 division |

#### `Apparatus`

| Value | Long Name | Description |
|---|---|---|
| VT | Vault | Vault |
| UB | Uneven Bars | Uneven bars (WAG) |
| BB | Balance Beam | Balance beam (WAG) |
| FX | Floor Exercise | Floor exercise |
| PH | Pommel Horse | Pommel horse (MAG) |
| SR | Still Rings | Still rings (MAG) |
| PB | Parallel Bars | Parallel bars (MAG) |
| HB | Horizontal Bar | Horizontal/high bar (MAG) |

No `AA` value — all-around is a computed summary (`AllAroundResult`, §5), not a
judged apparatus result.

#### `ScoreStatus`

| Value | Long Name | Description |
|---|---|---|
| COMPLETED | Completed | The attempt was performed and scored normally. |
| DNS | Did Not Start | The athlete did not start / did not perform this apparatus. |
| INVALID_VAULT | Invalid Vault | The vault attempt was performed but ruled invalid and scored 0.000, which counts ([mag-wag-meets.md](mag-wag-meets.md#38-vault) §3.8). Applies to vault attempts only. |
| UNKNOWN | Unknown | |

#### `QualificationResult`

| Value | Long Name | Description |
|---|---|---|
| Q | Qualified | Qualified to the next round. |
| R1 | First Reserve | First reserve. Would advance if a qualified athlete withdraws. |
| R2 | Second Reserve | Second reserve. |
| R3 | Third Reserve | Third reserve. |
| R4 | Fourth Reserve | Fourth reserve (e.g. World Championships All-Around qualification). |
| NR | NOC Reserve | Had a score to qualify, but removed because of maximum of two per country in a final rule. "NOC Reserve" is FIG's own legend wording. |

#### `EntryStatus`

| Value | Long Name | Description |
|---|---|---|
| COMPETITOR | Competitor | Entered to compete. The default. |
| RESERVE | Reserve | Entered as a reserve (marked on the entry list); competes only if called up. |
| WITHDRAWN | Withdrawn | Struck through on the entry list. |
| HORS_CONCOURS | Hors Concours | Competes out of competition (marked `(Hors Concours)` / `(HC)` on the entry list): not ranked, and results books may leave their scores out (2026 Varna World Challenge Cup). |

#### `Country`

No enumerator or type will be used. Countries are the three-letter **IOC codes** World Gymnastics uses (`GER`, `NED`, `CRO`) — not ISO-3166 (`DEU`, `NLD`, `HRV`) — for both NOCs and an event's host country. At times, there will be FIG neutral athletes who are not associated with a country for the competition; they're published under a placeholder code, which can be four characters (`AIN1`, `AIN2` — Individual Neutral Athletes — at the 2026 Cottbus World Cup; `WG1`, `WG2` — World Gymnastics 1 and 2, each entering its own team — at the 2026 Europeans), so `DivisionEntrant.noc` and `Team.noc` accept 3–4 characters.

#### `JudgeFunction`

| Value | Long Name | Description |
|---|---|---|
| PRESIDENT | President | Superior Jury |
| VICE_PRESIDENT | Vice President | Superior Jury |
| MEMBER | Member | Superior Jury |
| TD | Technical Delegate | Superior Jury: the FIG Technical Delegate, the whole Superior Jury at a World Cup (2026 Baku) |
| TDA | Technical Delegate Assistant | Superior Jury: the Technical Delegate's assistant (2026 Paris World Challenge Cup) |
| D1 | Difficulty Judge 1 | |
| D2 | Difficulty Judge 2 | |
| E1–E7 | Execution Judge 1–7 | One constant per execution judge, `E1` through `E7` |
| L | Line Judge | A panel's only line judge |
| L1 | Line Judge 1 | |
| L2 | Line Judge 2 | |
| T | Time Judge | A panel's only time judge |
| T1 | Time Judge 1 | |
| T2 | Time Judge 2 | |
| SV | Supervisor | Apparatus supervisor |
| DS1 | Difficulty Supervisor | The supervisor on a World Cup apparatus panel (2 D judges, 5 E judges, 1 supervisor), whose D-score the Superior Jury compares against the D-panel's |
| R | Reserve Judge | A single reserve the source doesn't number |
| R1–R6 | Reserve Judge 1–6 | Numbered reserve judges, `R1` through `R6` |

When matching a code,
`JudgeFunction.find` also treats spaces and hyphens as underscores (e.g.
"Vice-President" → `VICE_PRESIDENT`). The unnumbered `L`/`T`/`R` forms are
used when the source lists only one of that role without a number. The
`L`, `T` and `SV` meanings were
confirmed by the 2026 World Championships Judges Assignments, which spell
them out ("Line Judge 1", "Time Judge", "Floor Exercise Supervisor").

## 3. Entities

### `Athlete`

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| licenseNumber | String | Yes | FIG license number assigned registered to athletes: from a results book, or the athlete reference files (`data/athletes/`) when no book prints it. |
| discipline | Discipline | No | The type of gymnastics program this athlete competes in. |
| surname | String | No | Athlete's family name, in written form ("Blakely", "McDonald", "van Pol") whatever capitalisation the source printed — FIG's capitalised surnames are converted by `PersonName`. |
| givenName | String | No | Athlete's given name, in the same written form. |
| birthplace | String | Yes | Where the athlete was born, when the source publishes it (rarely). A further way to tell apart athletes with the same name. |
| birthYear | Short | Yes | Birth year of the athlete — taken from `birthDate` when the source publishes a full date, otherwise from the year the source prints. Null when the source publishes neither (e.g. US Championships) and no athlete reference file gives a birth date. |
| birthDate | Date | Yes | Birth date of the athlete, when a results book publishes a full date; otherwise from the athlete reference files in `data/athletes/` (FIG's licenses, or hand-curated), applied after the results are imported. |

Unique key: `(surname, given_name, discipline)`. Neither `licenseNumber`
nor `birthYear` is part of it, since both can be null: athletes who only
compete nationally may have no FIG license (one is needed only for
international competition), and national results often publish no birth
year. Two different athletes with the same name in the same discipline
can't both be stored — none exist in the data so far. The athlete's country isn't stored here either; it's `DivisionEntrant.noc`,
recorded per division.

### `AthleteNameVariant`

Additional names by which the athlete has had.


| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| athleteId | Long, FK → `Athlete` | No | The athlete this alternate name belongs to. |
| surname | String | No | Family name, as published by the source, in the same written form as `Athlete.surname`. |
| givenName | String | No | Given name, as published by the source. |

Unique key: `(athlete_id, surname, given_name)`.

### `Event`

A meet: one entry on the calendar. FIG sometimes registers a meet's divisions as separate events,
for historical reasons (the men's European Championships are older than the women's, the junior
Asian Championships older than the senior). They are still one `Event`, and each division keeps
its own published title and FIG event number.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| slug | String | No | The event's name in addresses, e.g. `2026-european-championships`: lowercase words separated by hyphens, unique across events. |
| title | String | No | The meet's title. A general one when its divisions publish different titles ("2026 European Championships"). Otherwise the title they share ("54th Artistic Gymnastics World Championships"). |
| shortName | String | No | A few words for where the title won't fit, such as an athlete's personal bests: the name readers use, then the year, e.g. `Euros 2026`. At most 40 characters. |
| startDate | LocalDate | No | The first day of its earliest division. |
| endDate | LocalDate | No | The last day of its latest division. |
| city | String | No | Host city. Every meet so far has held all its divisions in one place. If one ever doesn't, a nullable `city` and `venue` on `EventDivision` would cover it. |
| countryCode | Country | No | Host country, as an IOC code (§2, `Country`). Distinct from any athlete's or team's NOC. |
| venue | String | Yes | Venue/arena name, when published. |
| apparatusSuppliers | String | Yes | The equipment manufacturer(s) supplying the apparatus, as published (e.g. `Spieth`). |
| level | EventLevel | No | The competitive tier of this event. Every meet so far has one level for all its divisions. `UNKNOWN` is used instead of leaving this null. |

Unique keys: `(title, start_date)` and `(slug)`.

A series of editions (the European Championships year after year, each division with its own
edition number) is a future consideration. The published titles already carry the numbers.

### `EventDivision`

One discipline and age category of an event: how it was published and how it was run. It replaces
v1's `EventFormat`, which had the same key.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| eventId | Long, FK → `Event` | No | The meet. |
| discipline | Discipline | No | `MAG`, `WAG` or `MIX`. |
| ageCategory | AgeCategory | No | |
| title | String | No | The division's title as published, e.g. "37th Senior European Championships" (men) beside "36th Senior European Championships" (women). Stored even when it is the event's title. |
| figEventNumber | String | Yes | FIG's event number, when FIG-sanctioned. Not unique: one FIG event can cover several divisions (Worlds' MAG and WAG, all four of the Singapore Open's). Null for a meet run entirely by a domestic federation. |
| startDate | LocalDate | No | First day of the division's competitions. |
| endDate | LocalDate | No | Last day. The Asian Championships' men competed 18–21 June and the women 25–28 June. |
| teamFormat | TitleFormat | No | Where the team title was decided. |
| allAroundFormat | TitleFormat | No | Where the all-around title was decided. |
| apparatusFormat | TitleFormat | No | Where the apparatus titles were decided. |
| rules | Text | Yes | A short, plain-language summary of how the division was run, with a link to its source when there is one (a TR edition, the meet's directives). Null: not recorded. Every mixed division gets one, because mixed meets each set their own rules. |

Unique key: `(event_id, discipline, age_category)`. With no team or all-around title (both
`NONE`), Competition I is held one per apparatus, as at an apparatus World Cup.

A mixed division draws on its siblings, the MAG and WAG divisions of the same event and age
category. Its qualification can rank their Competition I. No column links them.

The formats say where each title was decided, and `NONE` separates "not held" from "not loaded".
The rules summary says how. For example, American Cup 2026, MIX SR:

> Eight invited teams of 2–3 men and 2–3 women. No qualification. Final in three rounds
> (8 → 6 → 4), scores reset each round; 2 men and 2 women up per round, one routine each; each
> apparatus used across the three rounds. Men FX, PB, HB; women UB, BB, FX. Run under the TR 2027
> mixed team final, a year early, per the meet's directives.

The rules the stored data has to obey are modelled where they apply: stages as competitions (§6),
team membership on the entrant, counting on `TeamResultScore` (§5.5).

### `Competition`

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| divisionId | Long, FK → `EventDivision` | No | The division competing. A WAG floor final and a MAG floor final are in different divisions. A mixed team's competitions are in its MIX division. |
| type | CompetitionType | No | Which of FIG's Competitions I–IV it was. |
| apparatus | Apparatus | Yes | Set for an apparatus final (`C3`, one competition per apparatus) and for `C1` at an apparatus-format event (a World Cup), where qualification on each apparatus is its own competition with its own day and judges. Null otherwise: a championship's `C1`, `C2` and `C4` each cover every apparatus. |
| round | Integer | Yes | An elimination round, scores reset each round (§6). Null when not held in rounds. |
| part | Integer | Yes | A share of a competition decided on the combined total (§6). Null when not split. |
| match | Integer | Yes | One of several contests held side by side in the same stage (§6). Null when there is only one. |
| name | String | Yes | The published name, when the book prints one: "Gold Final", "Semi-final", "2 v 5". The site uses it when present, and names the competition from its rankings otherwise. |
| startDate | LocalDate | No | The day it was held, or its first day. Several competitions commonly share a date, such as several apparatus finals. |
| endDate | LocalDate | No | Its last day: the same as `startDate` for most competitions, the next day for a qualification held over two (Worlds). |

Unique key: `(division_id, type, apparatus, round, part, match)`, declared `NULLS NOT DISTINCT`.
A standard SQL unique constraint treats two nulls as different values, and nearly every
competition has a null `apparatus`, `round`, `part` or `match`, so without it the key would never
reject a duplicate. `NULLS NOT DISTINCT` can't be expressed in a JPA annotation, so it lives only
in the Flyway migration.

A combined total is not a competition. A competition held in parts (US Championships: day 1 and
day 2) has one row per part, each holding its routines. Its combined standings are rankings of
both parts (§5). v1's "whole row" (`part` null, no routines) is gone.

A title decided in another competition's routines has no competition of its own either. The
2026 Asian Championships' team and all-around titles were ranked from the qualification's routines,
so they are `FINAL` rankings of the `C1` competition (§5). The 2026 Oceania Championships' team
title was ranked from the all-around final's.

### `Judge`

An official, filled from the books and completed from FIG's judges database
(`https://www.gymnastics.sport/api/judges.php?function=search&…`), whose records give `idfig`,
`discipline`, `category`, names, `birth`, `gender` and `country`.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| figJudgeId | String | Yes | FIG's judge id (`idfig`), as `Athlete.licenseNumber` is for athletes. Unique when set. Null for an official FIG doesn't list (a national judge). |
| surname | String | No | Family name, in the same written form as `Athlete.surname`. FIG's for a FIG judge, whatever form a book prints. |
| givenName | String | No | Given name, in the same written form; FIG's for a FIG judge. |
| birthDate | LocalDate | Yes | From FIG. |
| magCategory | Integer | Yes | FIG category of the judge's MAG brevet, `1`–`4`, **as FIG lists it now**; null with no MAG brevet, or one FIG no longer lists. FIG gives no validity period, so a judge's category at a past meet isn't known. |
| wagCategory | Integer | Yes | The same for the WAG brevet. A judge holding both (VERNETTI FERREIRA Edgard: MAG 2, WAG 3) has one FIG id and both categories. A panel's discipline is the seat's (`CompetitionJudge.discipline`), not the brevet's. |
| noc | String | Yes | FIG's country for a FIG judge; for anyone else, the NOC printed. |

Unique keys: `fig_judge_id`, and `(surname, given_name, noc, fig_judge_id)` with nulls not
distinct, so officials with no FIG id are unique by name and NOC. A FIG judge is one `Judge`
whatever name or NOC the books print ("RODRIGUEZ Francisco" (CHI) at the South American Games
is FIG's RODRIGUEZ SILVA Francisco), and same-named judges are told apart by FIG id (FIG's
RODRIGUEZ Francisco of MEX and of COL). The importer resolves officials through the judge
reference files (import-process.md, Judges). The `Last Seen` dates of `FIG-JUDGES.csv` are sync
bookkeeping and stay there; a judge's categories are as of the latest sync.

### `CompetitionJudge`

One official's seat on one competition's panel.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| competitionId | Long, FK → `Competition` | No | The competition judged. A judge of mixed rounds 1 and 3 only has seats on those two competitions. |
| judgeId | Long, FK → `Judge` | No | The official. |
| discipline | Discipline | Yes | The panel's discipline, in a mixed competition only, where the men's and women's floor have separate panels. Null elsewhere, where the division says it. |
| apparatus | Apparatus | Yes | The apparatus judged. Null for a competition-wide role (Superior Jury `PRESIDENT`, `MEMBER`). |
| function | JudgeFunction | No | The role on the panel. |
| noc | String | Yes | The federation or body the book credits the official to at this meet. Not always a 3-letter IOC code: a continental union appointing a Superior Jury (`EG` for European Gymnastics), a home nation at the Commonwealth Games (`ENG`). It can differ from `Judge.noc`: 40 officials in the 2026 files are credited to more than one body. Null when the book credits none. |

Unique key: `(competition_id, discipline, apparatus, function, judge_id)`, declared
`NULLS NOT DISTINCT`. A function can be held by more than one official with no apparatus to tell
them apart (a Superior Jury's several `MEMBER`s), and the same official can sit on the men's and
the women's floor panel of a mixed final.

### `Club`

A gym or club an athlete trains with. Only national-level competitions
(e.g. US Championships) publish it; at best it's tracked at that level.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| name | String | No | The club's name, as published. |
| country | Country | No | The country the club is in — the NOC of the national competition it was published by. |

Unique key: `(name, country_code)`.

### `DivisionEntrant`

One athlete entered in one division. It replaces v1's `Participant`, which was one per event.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| divisionId | Long, FK → `EventDivision` | No | The division entered. |
| athleteId | Long, FK → `Athlete` | No | The athlete. |
| bibNumber | String | Yes | Competition bib/start number, when assigned. |
| noc | Country | No | Who the athlete competes for in this division. Kept per entrant, since an athlete can change federation or compete as a neutral athlete. A member of a mixed-nationality team keeps their own NOC. |
| clubId | Long, FK → `Club` | Yes | The club the athlete represented. Null when the source doesn't publish one: international results identify athletes by country only. |
| entryStatus | EntryStatus | No | How the entry list shows the athlete: `COMPETITOR` (the default), `RESERVE`, `WITHDRAWN` (struck through) or `HORS_CONCOURS` (out of competition). Reserves, withdrawn and hors concours athletes usually have no results. An entered competitor can also have none (didn't start at all). |
| teamId | Long, FK → `Team` | Yes | The team the athlete was a member of in this division. Null: an individual. A team's reserve has `teamId` set and `entryStatus` `RESERVE`. |

Unique key: `(division_id, athlete_id)`.

An athlete in two divisions has two entrants: a YOG gymnast in MAG JR (on their country's men's
team) and in MIX JR (on its mixed team). A meet that is only a mixed team (American Cup) has only
MIX entrants, with no empty MAG and WAG divisions.

**Team membership** is filled from the roster when the book prints one. Otherwise it comes from
the score links (§5.5), giving the gymnasts who competed. With a roster, a member who never
competed is still a member: Diogo PAES was on BRA's American Cup team, planned for rounds 2 and 3,
but BRA was eliminated in round 1. Medals go to a medalling team's members, as TR 2027 awards
mixed team medals.

From the score links, an entrant carries the team's `teamId` only where the links prove
membership: one of their scores counted, or the results files state their team role (`COUNTING`
or `DROPPED`). Where the roles are worked out from the totals, a score that didn't count can be a
member's dropped score or an individual's (a NOC can enter individuals beside its team), and the
two can't be told apart, so neither is recorded. A member none of whose scores counted is then
missing from the team. The fix is in the data: state the team roles, or the roster, wherever the
book shows who was on each team.

### `Score`

One athlete's result on one apparatus in one `Competition`. The judged
performance itself lives in an embedded [`Routine`](#routine-embedded) — one for
every apparatus, plus a second only for a vault entry with two attempts — while
the fields directly on `Score` describe the combined result. Where the score
placed is a ranking's business: its `ApparatusResult`s (§5), and how it counted
for a team, its `TeamResultScore`s.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| entrantId | Long, FK → `DivisionEntrant` | No | The athlete this score belongs to: their entrant in the competition's division. A YOG gymnast's qualification scores belong to their MAG or WAG entrant, and their mixed final scores to their MIX entrant. |
| competitionId | Long, FK → `Competition` | No | The competition this score was earned in. |
| apparatus | Apparatus | No | Which apparatus this row scores. One row per apparatus per `Competition`, always — vault's second attempt is `secondRoutine` on this same row, not a second apparatus value (§4). |
| routine | Routine | No | The routine performed — for vault, the first attempt. Its `score` is what counts toward team and all-around results, unless a team counted it differently (`TeamResultScore.countedScore`, §5.5). Columns: `difficulty`, `difficulty_inquiry`, `execution`, `bonus`, `bonus_detail`, `penalty`, `sj_penalty`, `score`, `status_code`. |
| secondRoutine | Routine | Yes | Vault's second attempt. Null means no second attempt was expected at all (the athlete only vaulted once); a second attempt that was expected but not performed is a `Routine` with status `DNS`. Same columns as `routine`, prefixed `second_`. |
| combinedBonus | Double | Yes | A bonus applied to the combined two-vault result rather than to either attempt (e.g. WAG's +0.2). Null otherwise. |
| combinedSjPenalty | Double | Yes | A Superior Jury penalty on the combined two-vault result rather than on either attempt, as printed (negative), already deducted from `totalScore` — 2026 Baku World Cup WAG qualification, MAKOVICKOVA Patricie: `-0.3`. Null otherwise. Whether this should instead be one SJ penalty per apparatus score is an open question (`instructions-results-parsing.md` §6). |
| subdivision | Integer | Yes | The subdivision the gymnast competed in, when the book prints it. The same on all of a gymnast's scores in one competition. |
| rotation | Integer | Yes | The rotation the routine was in, when the competition is held in several and the book prints them (2026 DTB Mixed Cup and Swiss Cup qualifications). |
| startOrder | Integer | Yes | The gymnast's place in the order on this apparatus, when the book prints it. |
| totalScore | Double | Yes | The result the apparatus final is decided on. For a two-vault entry, the combined result as published (the attempts' average plus `combinedBonus` and `combinedSjPenalty`); otherwise equal to `routine.score`. Null when there's no valid result (e.g. the first vault or an expected second vault was `DNS`). |

Unique key: `(entrant_id, competition_id, apparatus)`. One routine per gymnast, apparatus and
competition holds for mixed finals too, since each round is its own competition.

#### `Routine` (embedded)

Not an entity — a group of columns embedded in `Score` twice (`routine`,
`secondRoutine`), so every per-attempt field is defined once.

| Field | Type | Nullable | Description |
|---|---|---|---|
| difficulty | Double | Yes | Difficulty (D) score. |
| difficultyInquiry | Boolean | No (`routine`) | Whether the D score was under inquiry — results print it with a leading `!` (e.g. `!5.5`). `false` unless marked. |
| execution | Double | Yes | Execution (E) score. |
| bonus | Double | Yes | Total bonus applied to this routine. See `bonusDetail` for the itemized breakdown. |
| bonusDetail | JSON | Yes | Itemized breakdown backing `bonus`, shaped as `[{ "bonus": 0.0, "description": "" }]`. Exists because bonus rules change between Code of Points cycles and not every bonus point is FIG-standard — domestic MAG meets (US Championships-style) have awarded one-off incentive bonuses (a "difficulty bonus," say) that are real, scored, and reflected in the published total, but specific to that meet/season. Free-text `description` avoids needing a fixed enum of bonus types that can be redefined every quad. |
| penalty | Double | Yes | Penalty/neutral deduction applied to this routine. |
| sjPenalty | Double | Yes | Superior Jury penalty applied to this routine, distinct from `penalty`. |
| score | Double | Yes | This routine's own result. Null when `status` is `DNS`. |
| status | ScoreStatus | No | Whether the routine was completed, not started, or (vault) invalidated. Required whenever the `Routine` exists. |

### `ImportRun`

One import of a manifest (one discipline and age category of an event), so
what is in the database can be checked against the files it came from (see
[import-process.md](import-process.md#what-has-been-imported)).

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| manifest | String | No | The manifest's file name, e.g. `2026-WORLD-CHAMPIONSHIPS-WAG-SR-IMPORT.json`. |
| eventId | Long, FK → `Event` | Yes | The event imported into. Set to null if the event is deleted, so the record stays. |
| discipline | Discipline | No | The manifest's discipline. |
| ageCategory | AgeCategory | No | The manifest's age category. |
| contentHash | String | No | SHA-256 (hex) of the manifest and every file it lists, in the order it lists them. |
| replaced | Boolean | No | Whether it replaced an earlier import of the same discipline and age category. |
| warningCount | Integer | No | How many warnings the import reported. |
| report | Text | No | The import's report as logged: counts, new athletes and warnings. |

The import files are to be redesigned to fit this model (see the
[review](archive/data-design-review.md) and §8), so `ImportRun` keeps its v1 shape until then.

## 4. Vault: two scored attempts, one row

Vault is the only apparatus where an athlete can post two separately-judged
attempts that combine into one result. Two shapes were considered and set aside
before landing on the one below:

- **Two apparatus rows (`VT1`/`VT2`), no combined row** — simple, but leaves
  nothing representing the combined two-vault result, which is what decides
  qualification to the Vault final (and the result in the Vault final itself).
  Only athletes aiming for the Vault final perform a second vault in
  qualification; everyone else vaults once. All-around and team scores use the
  first vault alone (unless a team counts the average, §5.5), so the combined result only matters for the Vault
  final.
- **A `scoreDetail` JSON array** of attempt breakdowns — no wasted columns, but
  it pushes even the ordinary single-attempt case (every other apparatus, and
  most vault entries) behind a JSON lookup for what's normally a plain, commonly
  queried column.

**Settled on: a second embedded `Routine` on the same row** — null on every row
except a vault entry where a second attempt was expected. Those columns sit
empty for every other row, but the data stays visible as plain columns rather
than needing a JSON reach-in, and every apparatus's result — vaulted once,
vaulted twice, or not vaulted at all — is exactly one `Score` row.

In qualification, the same vault rows are ranked twice (two `Ranking`s, §5):

| Ranking | Purpose | Ranked on | Who's in it | `ApparatusResult.totalScore` |
|---|---|---|---|---|
| Single-vault list | `INFORMATIONAL` | First vault | The whole field | `routine.score` |
| Double-vault list | `QUALIFYING` (with Q/R/NR) | Combined result | Two-vault entrants only | `totalScore` |

Each is stored only when the source prints it. The two-vault placing is stored rather than derived from `totalScore` because
equal combined results are usually split by tie-break rules the scores don't
carry, and those rules change with the Code of Points (2026 Worlds WAG: two
13.816s placed 8th and 9th); not every meet splits them (2026 Cottbus WAG
leaves two 12.333s joint 17th). Where a source prints only the double-vault
list, it's the only vault ranking (2026 Junior Pan American Championships).

A single-vault entry and an ordinary beam score look identical in shape:

| apparatus | routine.difficulty | routine.execution | routine.score | secondRoutine | totalScore |
|---|---|---|---|---|---|
| BB | 5.8 | 8.200 | 14.000 | null | 14.000 |
| VT (one vault) | 5.0 | 9.033 | 14.033 | null | 14.033 |

A two-vault entry populates both routines. `totalScore` is the combined number
as published — the average of the two attempts ([mag-wag-meets.md](mag-wag-meets.md#38-vault) §3.8)
plus any `combinedBonus` (and minus any `combinedSjPenalty`). It's stored rather than recomputed because what earns
a combined bonus, and how the combination works, is set by the Code of Points
and changes between quads. The published number is authoritative. Taken from
the 2026 Europeans WAG qualification (KALMYKOVA Anna), where the first vault was
the best in the field but the combined result placed third among two-vault
entrants — 1st in the single-vault list, 3rd and `Q` in the double-vault list:

| routine.score | secondRoutine.score | combinedBonus | totalScore |
|---|---|---|---|
| 14.100 | 13.033 | 0.2 | 13.766 |

`difficulty`/`execution` stay per-routine — FIG doesn't publish a combined D or E
for a two-vault result, only combined totals, so there's no meaningful single
number to put anywhere else.

## 5. Rankings and results

### 5.1 `Ranking`

Standings over the routines of one or more competitions, published for a purpose.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| divisionId | Long, FK → `EventDivision` | No | The division whose title or stage it ranks. |
| type | RankingType | No | What it orders: `TEAM`, `AA` or `APPARATUS`. |
| apparatus | Apparatus | Yes | Set only on an `APPARATUS` ranking. |
| purpose | RankingPurpose | No | `QUALIFYING` (picks who goes to a later competition; the only purpose whose results carry Q/R/NR), `FINAL` (a title's final placings and medals), `INFORMATIONAL` (orders results but decides nothing: qualification's single-vault list, an all-around or team final's per-apparatus placings, one part's standings). |
| rankBasis | RankBasis | No | How its ranks were set: `PRINTED`, the default, `ADJUSTED` or `CALCULATED` (below). |
| competitions | Set of `Competition` (join table `ranking_competition`) | No | The competitions whose routines it ranks. Usually one. |

A ranking of several competitions:

- **Parts:** the US Championships' combined all-around ranks part 1 and part 2.
- **Other divisions:** a mixed qualification (YOG, Worlds 2027) ranks the MAG and WAG `C1` of
  the same event and age category.
- **Matches:** the DTB Mixed Cup's final placings rank the gold final (places 1–2) and the bronze
  final (3–4).
- **Rounds:** a mixed final's rounds 1 and 2 are each `QUALIFYING` (Q to the next round), and
  round 3 is `FINAL`. The Swiss Cup's knockout decides only who goes on, so each of its two matches
  has a `QUALIFYING` ranking of its own.

A competition's per-apparatus placings printed with its scores become `APPARATUS` rankings of it:
in a Competition I that qualifies for apparatus finals, `QUALIFYING` (vault: the two lists in
§4); in one that decides the apparatus titles itself, and in an apparatus final, `FINAL`;
elsewhere, `INFORMATIONAL`.

#### `RankBasis`

How a ranking's ranks were set. It applies to the whole ranking.

| Value | Long Name | Meaning |
|---|---|---|
| PRINTED | Printed | The source prints the ranks. |
| ADJUSTED | Adjusted | At least one rank comes from another official source, or replaces a printed one. For example, the DTB Mixed Cup's bronze final prints 1 and 2, stored as 3 and 4. |
| CALCULATED | Calculated | No source prints the ranking, so the ranks were worked out from the meet's rules. |

[mag-wag-meets.md](mag-wag-meets.md#33-ranks) §3.3 says when to use each value. Every
`RANKING` or `SCORES` file whose ranks have corrections in `CORRECTIONS.csv` states `ADJUSTED`. A qualification's two vault
rankings each have a basis of their own.

#### `RankStatus`

Why a result has a rank, or why it has none. The rank is the published one, except where the
[rules](mag-wag-meets.md#31-which-rules-apply) allow a correction. The same document says
[which status applies](mag-wag-meets.md#33-ranks).

| Value | Long Name | Meaning |
|---|---|---|
| RANKED | Ranked | Has a rank. |
| INCOMPLETE | Incomplete | A partial all-around, or a team with no score at all on an apparatus. |
| NOC_LIMIT | NOC Limit | The published ranking leaves the athlete out under its limit per country. An athlete who is ranked but misses a medal under the limit is `RANKED`, without a `medal`. |
| HORS_CONCOURS | Hors Concours | A guest or out-of-competition entry. |
| DID_NOT_FINISH | Did Not Finish | Withdrew partway. |
| UNPLACED | Unplaced | The source prints no place for this ranking. |

The ranking files state it (`Rank Status`) for every row without a rank. Apparatus
results worked out from the placings printed with the scores are `RANKED` where ranked and
otherwise null ("not stated"): the score's own status explains a DNS.

#### `Medal`

The medal that a result won in a `FINAL` ranking.

| Value | Long Name | Meaning |
|---|---|---|
| GOLD | Gold | The title. |
| SILVER | Silver | Second among those who can receive a medal. |
| BRONZE | Bronze | Third among those who can receive a medal. |

The medal is stored apart from the rank because they can differ. Some meets rank everyone but give medals to at most two
athletes per country ([mag-wag-meets.md](mag-wag-meets.md#35-limits-per-country) §3.5). For example, in the junior women's
all-around at the 2026 Pan American Championships:

| rank | athlete | noc | medal |
|---|---|---|---|
| 1 | PUGH BANKS | USA | `GOLD` |
| 2 | CRAIN | USA | `SILVER` |
| 3 | VANGRINSVEN | USA | null |
| 4 | WILLIAMS | USA | null |
| 5 | MACEY | CAN | `BRONZE` |

Read medals from this field, and never work them out from the rank. The `V3__result_medal.sql` migration added the field,
and gave ranks 1–3 of the `FINAL` rankings already stored their medals, except hors concours results. Importing a meet
again applies the medals that its files state.

### 5.2 Why results are stored

A team's total, an athlete's all-around total and a combined apparatus total *could* be computed
on read instead of stored: team totals from the scores linked as `COUNTING`, all-around totals by
summing an entrant's `Score.routine.score` values. They're stored anyway, for the same reason
vault's `totalScore` isn't recomputed from its two attempts (§4): the officially published number
is the source of truth, and a live recomputation isn't guaranteed to agree with it (a late
correction, a rounding difference, or which scores counted toward a team total). Ranks are stored
for the same reason, tie-breaks included.

A team's **apparatus totals** are not stored. They are derived: the sum of its counting scores'
`countedScore`, or their routine score where that is null (§5.5).

This does mean results carry a sync risk: if a `Score` is corrected after the fact, its results
don't update themselves. That's a concern for whatever imports or corrects data, not something
the schema can prevent.

### 5.3 `Team`

Gymnasts ranked together in a division: usually one NOC's team, but not always (a mixed team,
the organiser's mixed-nationality teams at the Swiss Cup, `WG1`/`WG2` at the Europeans). Its
members are the entrants whose `teamId` is the team.

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| divisionId | Long, FK → `EventDivision` | No | A mixed team's is its MIX division. |
| name | String | No | The team's name: the NOC code for a country's team (`BRA`), the organiser's name otherwise (`SUI 2`; `CAN 1` and `CAN 2`, Canada's two senior teams at the 2026 International Gymnix). |
| noc | Country | Yes | The country it represents. Null for a team that represents none. |

Unique key: `(division_id, name)`. For a country's team, its code appears in `name`, `noc` and
its members' `noc`: three different facts that agree for a country's team and differ for a team
like `SUI 2`. A NOC can enter more than one team in a division (2026 International Gymnix seniors:
`CAN 1` and `CAN 2`, each `noc` `CAN`, ranked apart); each is its own `Team`, and the import files
say which gymnasts were on which (import-file-model.md, the `Team` columns).

### 5.4 Results

One row per team or gymnast in a ranking. All three carry:

| Field | Type | Nullable | Description |
|---|---|---|---|
| id | Long | No | Generated primary key. |
| rankingId | Long, FK → `Ranking` | No | The ranking it's a line of. |
| totalScore | Double | Yes | The published total. |
| rank | Integer | Yes | The published placement, tie-breaks included. |
| rankStatus | RankStatus | Yes | Why it has a rank or none. `RANKED` with a rank, the stated reason without one (`NOC_LIMIT`: a third compatriot left out of the published final list, 2026 European Championships), otherwise null. |
| medal | Medal | Yes | The medal won, on a `FINAL` ranking only. Null for everyone else, including an athlete ranked third who misses the medal under a limit per country ([`Medal`](#medal)). |
| qualificationResult | QualificationResult | Yes | Q/R/NR, on a `QUALIFYING` ranking only. The limit per country shows up here as `NR`, and never changes a qualifying rank. |

**`TeamResult`** adds `teamId` (FK → `Team`) and `sjPenalty` (a penalty on the team as a whole,
as printed, negative, already deducted from `totalScore`, e.g. 2026 Senior Pan Americans MAG CUB,
`-1.0`). It also adds `nextCompetitionId` (FK → `Competition`), the competition the team went on to.
Teams from one ranking can go to different ones: the Swiss Cup's preliminary winner to the semi-finals,
the others to the knockout. It is null where the team went no further or the files don't say.
Unique key: `(ranking_id, team_id)`.

**`AllAroundResult`** adds `entrantId` and `sjPenalty`. `totalScore` is the sum of the athlete's
`Score.routine.score` values in the ranked competitions (vault: the first vault only). For a
ranking of several parts, it is the published combined total. Null if the athlete didn't
complete every apparatus, except where a source prints a partial total (US Championships), stored
as published. Unique key: `(ranking_id, entrant_id)`.

**`ApparatusResult`** adds `entrantId`; the apparatus is the ranking's. `totalScore` is what that
ranking is decided on: the routine's score; for the single-vault list, the first vault; for the
double-vault list and an apparatus final, the combined two-vault result; for a ranking of
several parts, the sum of the parts' results. Unique key: `(ranking_id, entrant_id)`.

### 5.5 `TeamResultScore`

How one score figured in one team result. It's per result, not per score: the same
qualification score can count for a NOC's team and be dropped by its mixed team (2026 Youth
Olympic Games: ZHAO Ruiyang's floor counts for CHN's men's team and is dropped by CHN's mixed
team, which counts only each NOC's best score).

| Field | Type | Nullable | Description |
|---|---|---|---|
| teamResultId | Long, FK → `TeamResult` | No | Part of the primary key. |
| scoreId | Long, FK → `Score` | No | Part of the primary key. |
| role | TeamContributionRole | No | `COUNTING` (one of the scores adding up to the team's apparatus total) or `DROPPED` (a team member's score left out). |
| countedScore | Double | Yes | What a counting score added to the team's total, as published, when that isn't its routine score. Null: the routine score counted, the usual case. Swiss Cup buzzer: 27.600 for a doubled 13.800 (SUI round 2: 40.450 = 12.850 + 2 × 13.800). Swiss Cup vault: the two-vault average. |

Counting rules (the best one, the two best, all four) are which scores are `COUNTING`. The
division's `rules` summary says which rule applied.

A score with no link to a team result wasn't part of that team: an individual competing alongside
the teams, or a team's extra athlete competing only for another title (2026 Oceania
Championships).

## 6. Part, round and match

Three ways a stage can be split, easily confused:

| Field | What it is | Scores | Who takes part | Example |
|---|---|---|---|---|
| `part` | One share of a competition held in pieces | **Added up** across parts | The same gymnasts or teams in every part | US Championships all-around: day 1 + day 2 |
| `round` | One step of an elimination, held one after another | **Reset** each round | Fewer each round: the next round takes the best of this one | American Cup mixed final: 8 → 6 → 4 teams |
| `match` | Contests held **side by side** in the same stage, each with its own teams | Separate; neither feeds the other | Different teams in each match | DTB: gold final (1st v 2nd) and bronze final (3rd v 4th) |

The tests, in order:
- Do the scores carry over? Then it's a `part`.
- Does each step decide who goes to the next? Then it's a `round`.
- Are the contests parallel, with different teams? Then they're `match`es.

For a mixed team, [mixed-teams.md](mixed-teams.md#3-store-the-stages) gives the full procedure for storing stages
and rankings.

A round can hold matches. The Swiss Cup's round 1 is two matches (2 v 5, 3 v 4), whose winners go
on to round 2. A ranking of a round's matches is each match's own ranking, not a page of its own: each
match's page lists its own teams at their places in it.

A meet's summed rounds held in one session are rotations, not parts: the DTB Mixed Cup's "Round 1 - 3"
and the Swiss Cup's preliminary rounds 1–3, where each gymnast is up in only some rounds, are one `C1`
(agreed with the user, December 2026). Parts are for a competition held over separate days.

| Meet | Competitions |
|---|---|
| YOG 2026, Worlds 2027 | `C4` rounds 1, 2, 3 (qualification: a ranking of MAG and WAG `C1`) |
| American Cup 2026 | `C4` rounds 1, 2, 3 |
| DTB Mixed Cup 2026 | `C1`; `C4` match 1 "Gold Final", `C4` match 2 "Bronze Final" |
| Swiss Cup 2026 | `C1` "Preliminary Rounds"; `C4` round 1 match 1 "Knockout Round 2 vs 5", round 1 match 2 "Knockout Round 3 vs 4"; round 2 "Semi-finals"; round 3 "Final" |

## 7. Changes from v1

From the [data design review](archive/data-design-review.md):

| Area | v1 ([data-model-v1.md](archive/data-model-v1.md)) | Now |
|---|---|---|
| Event | One per FIG registration (Euros 2026: four) | One per meet. `figEventNumber` moves to the division |
| Divisions | `EventFormat`: event, discipline, age category, three formats | `EventDivision`: adds published title, FIG event number, dates and a `rules` summary. Competitions, rankings and teams reference it |
| Entrants | `Participant`, one per event | `DivisionEntrant`, one per division, with `teamId` |
| Team members | Derived from score links only | `DivisionEntrant.teamId`, from the roster or else the score links that prove membership |
| Competition | `date`; a whole row for split competitions | `startDate`/`endDate`, `match`, `name`; no whole row |
| Score | `participantId` | `entrantId`, plus `subdivision` and `startOrder` when printed |
| Team result scores | `role` | Adds `countedScore` |
| Judges | `Judge`, one row per seat, name inline | `Judge` (the person, with FIG's data) and `CompetitionJudge` (the seat) |

Meets FIG registered as several events merge into one: the 2026 Euros and the Asian, African,
Oceania and Pan American Championships.

## 8. Not filled yet

The model holds more than today's import files say. Until the files are redesigned, these stay
empty or are worked out:

- **Rosters:** `DivisionEntrant.teamId` comes from the entry list's `Team` where the file has one (the
  2026 American Cup, DTB Mixed Cup and Swiss Cup). Elsewhere it comes from the score links (§5.5), so a
  gymnast on a roster who never competed is on no team.
- **Subdivision and start order** on `Score`, **competition end dates** (every competition ends the
  day it starts), and the division's `rules` summary outside the four mixed divisions of 2026.
- **Apparatus placings in a mixed competition.** A `Ranking` has no discipline, so the men's and the
  women's floor of one mixed competition can't be ranked apart. Mixed scores files give no `Rank`
  (the 2026 DTB Mixed Cup prints placings for each apparatus; they decide nothing). A discipline on
  the ranking would hold them.

`Competition.match` and `name` are filled from the files' `Match` and `Competition Name` columns,
first for the 2026 DTB Mixed Cup; `TeamResultScore.countedScore` from the scores' `Counted Score`, first for
the 2026 Swiss Cup.
