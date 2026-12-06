# Data design review

> **Archived.** The review's decisions are folded into [data-model.md](../data-model.md) and were
> implemented in the [migration](migration-plan.md) completed on 2026-12-06. Kept for the reasoning
> behind them.

A top-down review of the data model against every meet parsed so far. It follows the order a meet
is processed, one level at a time. The goal is a database that archives each meet fully and
accurately. The import files come later: they will be redesigned to fit the model, not the other
way round, so they are left out here.

Each level covers:

- **Works as is**: what the model gets right, with a real meet as the example.
- **Gap**: the meet that breaks it.
- **Options**: pros and cons.
- **Verdict**: keep, tweak or redesign, and what would change in the database.

**Done.** All seven sections are decided and folded into [data-model.md](../data-model.md). The model as
implemented is kept in [data-model-v1.md](data-model-v1.md).

Mixed teams are the main test, but not the only one. The rules research is in
[wip-mixed-team-decisions.md](../wip-mixed-team-decisions.md); this review replaces that file's
decisions once it is done.

```mermaid
flowchart TD
    E[1. Event] --> F[2. EventFormat<br/>how each division was run]
    E --> P[3. Entrants<br/>Athlete → Participant → Team]
    F --> C[4. Competition<br/>C1–C4, rounds, parts]
    C --> S[5. Score]
    C --> R[6. Ranking and results]
    S --> R
    C --> J[7. Officials<br/>Judge]
```

| Level | Status |
|---|---|
| 1. Event | Decided: one event per meet, with divisions |
| 2. EventFormat | Decided: keep the formats; add a written rules summary |
| 3. Entrants | Decided: `DivisionEntrant` with `teamId` |
| 4. Competition | Decided: `match`, `name`, start and end dates; no whole row |
| 5. Score | Decided: `entrantId`; subdivision and start order when printed |
| 6. Ranking and results | Decided: `countedScore`; apparatus totals derived |
| 7. Officials | Decided: `Judge` (person, with FIG data) and `CompetitionJudge` (seat) |

**Division** below means one discipline and age category of an event (MAG SR, WAG JR, MIX JR).
Today a division has no table of its own. It is the `(event, discipline, age category)` key that
`EventFormat`, `Competition`, `Ranking` and `Team` each carry.

**Part, round and match** split a stage in different ways: parts are added up, rounds reset and
eliminate, and matches run side by side. See [section 4](#part-round-and-match).

**TR** means World Gymnastics' (FIG's) Technical Regulations, the rulebook for its
competitions. It is revised each year, so "TR 2027" is the
[2027 edition](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202027.pdf)
(Section 2, v1.1, June 2026). That edition is the first with a mixed team final, for the
Olympic Games and the World Championships.

---

## 1. Event

### Today

An `Event` row has a title, short name, start and end dates, city, country, venue, level,
apparatus suppliers and an optional FIG event number. The model has no rule for what one event
is. In practice it is one row per meet as FIG registered it:

| Meet | FIG registrations | `Event` rows | Divisions per event |
|---|---|---|---|
| Worlds 2026 | 1 | 1 | MAG SR, WAG SR |
| YOG 2026 | 1 | 1 | MAG JR, WAG JR, MIX JR |
| American Cup 2026 | 1 | 1 | MAG SR, WAG SR, MIX SR |
| Singapore Open 2026 | 1 | 1 | MAG and WAG, SR and JR |
| US Championships 2026 | none | 1 | 5 |
| African Championships 2026 | 2 (SR, JR) | 2 | MAG, WAG |
| Euros 2026 | 4 | 4 | 1 each |
| Asian Championships 2026 | 4 | 4 | 1 each |

```mermaid
flowchart LR
    subgraph "Worlds 2026: one Event"
        W1[MAG SR] --- W2[WAG SR]
    end
    subgraph "Euros 2026: four Events"
        E1[MAG SR]
        E2[WAG SR]
        E3[MAG JR]
        E4[WAG JR]
    end
```

The glossary in [competition-models.md §9.2](../competition-models.md#92-glossary) defines Event as
"a meet: one entry on the calendar". Euros 2026 is one entry on the calendar but four rows in
`Event`. Only the shared short name (`Euros 2026`) ties them together.

### Works as is

- **One event with several divisions.** Worlds, YOG and US Championships are each one meet,
  with each division's format, competitions and rankings kept apart by discipline and age category.
- **Divisions on different days.** The event's dates span them all (US Championships: MAG 6–8
  August, WAG 7–9 August).
- **Mixed team as a division.** At the YOG and the American Cup, MIX is one more division of the
  same event. Its qualification ranks the MAG and WAG Competition I of that event. At the event
  level this needs nothing new.

### Gaps

1. **What an event is depends on FIG's registration.** Euros, Asian Championships and Oceania are
   4, 4 and 2 rows. Worlds, YOG and Singapore Open are one. "Euros 2026" appears four times as an
   event.
2. **A mixed team can't span events.** A mixed division's gymnasts, qualification and team
   belong to *its own* event. At a meet whose men and women are separate `Event` rows (Euros,
   Asian Championships), there is no event for a mixed team to belong to. No such meet has
   happened yet. But mixed teams are in the 2027 TR, and continental championships tend to
   follow the TR.
3. **Some facts belong to a division, not the event.** These include the FIG event number
   (Euros: one per division), the published title (African Championships: "19th Senior…" vs
   "19th Junior…"), and the dates (Asian Championships: MAG 18–21 June, WAG 25–28 June). A
   split meet keeps them only because each division is its own event. An event with several
   divisions keeps one title, one FIG number and one widened date range, so the rest are lost.

### Options

**A. Keep it.** An event stays whatever FIG registered.
- Pros: no migration, and URLs stay the same.
- Cons: none of the three gaps is fixed. A mixed team at a split meet has nowhere to go.

**B. One Event per meet, plus a `Division` table.** Euros 2026 becomes one event. A new
`Division` row (event, discipline, age category) holds what is particular to it: FIG event
number, published title, its own dates. `EventFormat` folds into it, and `Competition`,
`Ranking` and `Team` point to their division instead of repeating the key.
- Pros: matches the glossary and the calendar, and a mixed division always sits beside its MAG
  and WAG divisions. No division fact is lost. The youth age groups that are on hold become more
  divisions of the same event.
- Cons: a migration that merges events (Euros, Asian Championships, African, Oceania, Pan Ams),
  and their URLs change. The event title becomes ours ("2026 European Championships"), with the
  published titles kept on the divisions.

**C. A `Meet` above `Event`.** Events stay as FIG registered them, and a new parent groups them.
- Pros: no merging; each FIG-registered event keeps its page.
- Cons: two words for nearly the same thing, and the front end must choose which one to show. A
  mixed team still needs one event to belong to, so gap 2 moves up a level but isn't fixed.
  Gap 3 remains for single-registration meets.

### Recommendation

**B.** It is the only option that fixes all three gaps. It also gives level 2 (how each
division was run) a natural home: the division row itself. The cost is a one-time migration over
a handful of meets.

### Answers

1. One event umbrella with divisions under it, even though the divisions can have different
   titles. Separate FIG registrations seem to be historical: the men's Europeans are older than
   the women's (37th vs 36th edition), and the junior Asian Championships are older than the
   senior ones (19th vs 13th).
2. Keep each division's published title, because its edition number (37th, 36th, 19th, 13th)
   matters. The event's title can be a general one ("2026 European Championships").
3. Not seen so far, but possible.

### Proposed shape

```mermaid
erDiagram
    EVENT ||--|{ EVENT_DIVISION : "divided into"
    EVENT_DIVISION ||--o{ COMPETITION : holds
    EVENT_DIVISION ||--o{ RANKING : publishes
    EVENT_DIVISION ||--o{ TEAM : "teams entered"
```

**`Event`**: the meet, one entry on the calendar.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| title | String | No | The meet's general title, e.g. "2026 European Championships". At a meet whose divisions share one title (Worlds, YOG), that title. |
| slug | String | No | |
| shortName | String | No | |
| startDate, endDate | LocalDate | No | The span of its divisions: the earliest start and the latest end. |
| city, countryCode, venue | | city and country no; venue yes | As today. |
| apparatusSuppliers | String | Yes | |
| level | EventLevel | No | Every 2026 meet has one level for all its divisions. |

`figEventNumber` moves to the division.

**`EventDivision`**: one discipline and age category of the meet. It absorbs `EventFormat`, since
both have the same key and one row each.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| eventId | FK → `Event` | No | |
| discipline | Discipline | No | `MAG`, `WAG` or `MIX` |
| ageCategory | AgeCategory | No | |
| title | String | No | As published, e.g. "37th Senior European Championships". Stored even when it is the same as the event's, so each division keeps its own record. |
| figEventNumber | String | Yes | Not unique: one FIG registration can cover several divisions (Worlds, Singapore Open). |
| startDate, endDate | LocalDate | No | |
| teamFormat, allAroundFormat, apparatusFormat | TitleFormat | No | Carried over from `EventFormat` for now. Level 2 asks whether these three are enough. |

Unique key: `(eventId, discipline, ageCategory)`. `Competition`, `Ranking` and `Team` reference
`divisionId` instead of repeating `(event, discipline, ageCategory)`.

**Venue and city** stay on the event. Every meet so far has held all its divisions in one place.
If a meet ever splits venues, the fix is a nullable `venue` and `city` on the division.

**Mixed teams:** a MIX division is an ordinary division with its own formats, competitions,
rankings and teams. The MAG and WAG divisions it draws from are its siblings: same event, same age
category. It needs no column to link them. What makes it different is where its members come
from, how it qualifies (it ranks its siblings' Competition I) and how its final counts. Those
belong to levels 3, 4 and 6.

### Examples

| Event | Division | Title (published) | FIG | Dates |
|---|---|---|---|---|
| 2026 European Championships<br/>Zagreb, 13–23 Aug | MAG SR | 37th Senior European Championships | 18235 | 19–23 Aug |
| | WAG SR | 36th Senior European Championships | 18233 | 13–16 Aug |
| | MAG JR | 37th Junior European Championships | 18236 | 19–23 Aug |
| | WAG JR | 36th Junior European Championships | 18234 | 13–16 Aug |
| Youth Olympic Games of the IV Olympiad<br/>Dakar, 7–11 Nov | MAG JR | Youth Olympic Games of the IV Olympiad | 18178 | 7–10 Nov |
| | WAG JR | (same) | 18178 | 8–10 Nov |
| | MIX JR | (same) | 18178 | 7–11 Nov |

### Future consideration: series and editions

The meets that make up one family ("European Championships" year after year) form a series. The
edition number belongs to the division (MAG 37th, WAG 36th). The published title already holds
it, so an `edition` number or a `Series` table waits until there is a clear use for it.

### Verdict

**Decided: option B.**

- `Event` is the meet: one entry on the calendar, with a general title, the span of its
  divisions' dates, and one place (city, country, venue), level and set of apparatus suppliers.
  It loses `figEventNumber`.
- `EventDivision` (event, discipline `MAG`/`WAG`/`MIX`, age category) replaces `EventFormat`. It
  holds the published title, the FIG event number, its own dates and the formats (which level 2
  will revisit).
- `Competition`, `Ranking` and `Team` reference their division.
- Meets FIG registered as several events merge into one: Euros, Asian, African, Oceania and Pan
  American Championships 2026.
- Not now: a venue per division, and edition numbers or a series.

---

## 2. EventFormat (now part of `EventDivision`)

### Today

Each division declares, for each of its three titles, where the title was decided:

| Value | Meaning |
|---|---|
| `C1` | Competition I decided it. |
| `FINAL` | Its own final decided it: C4 (team), C2 (all-around) or C3 (apparatus). |
| `NONE` | Not contested. |

| Meet, division | Team | AA | Apparatus |
|---|---|---|---|
| Worlds MAG SR | FINAL | FINAL | FINAL |
| Asian Championships MAG SR | C1 | C1 | FINAL |
| Oceania MAG SR | C1 | C1 | NONE |
| US Championships MAG SR | NONE | C1 | C1 |
| Apparatus World Cup | NONE | NONE | FINAL |
| YOG MIX JR | FINAL | NONE | NONE |
| American Cup MIX SR | FINAL | NONE | NONE |

The site never reads these values. The importer uses them to give each ranking its purpose, and to
check that the competitions and rankings agree with what was declared.

### Works as is

- **Where each title was decided.** Every 2026 meet fits these three values, mixed divisions
  included. The table also covers the mixed meets not yet parsed: DTB Mixed Cup and Swiss Cup
  both end in a final that decides the team title (`FINAL`). The format says *where* a title was
  decided, and for mixed teams that is easy.
- **"Not held" is stated.** `NONE` records that a meet had no all-around title. Without it, a
  missing ranking could mean either "not held" or "not loaded".

### Gaps

The format records *where* a title was decided, not *how*. The rules that shaped each competition
are stored nowhere:

| Rule | MAG/WAG example | Mixed example | In the data today? |
|---|---|---|---|
| Team size | Worlds: 5 | TR 2027: 3 men + 3 women | No |
| Up and counting per apparatus | Worlds qualification: 4 up, 3 count; team final: 3 up, 3 count | TR 2027 qualification: best 2 per apparatus; final: 2 + 2 up, all count; DTB: all count; Swiss Cup: one score ×2 | Only as each score's COUNTING or DROPPED role |
| Who goes on | Top 8, two per NOC | 8 → 6 → 4 by round | Only as Q/R marks and `NOC_LIMIT` |
| Stages | Qualification, then finals | Rounds; gold and bronze matches; knockout | Partly, as competitions (level 4) |
| Apparatus used | The discipline's six or four | The organiser's choice from all ten | Only as the scores present |
| Tie-break | TR Art. 7 | TR 2027 Art. 7.1.4, or as the directives say | No |
| Source | TR edition | TR 2027, YOG rules, meet directives | No |

For MAG and WAG the rules are nearly always the TR's, so the gap rarely matters. Mixed meets are
different: each has its own rules (see [the comparison](../wip-mixed-team-decisions.md#what-world-gymnastics-rules-say)).
Without the rules recorded, an archived mixed meet shows *what* happened but not *why*, for
example why a dropped score was dropped.

### Options considered

- **A. Store no rules.** The archive couldn't say how a mixed meet was run.
- **B. A written summary per division.** Chosen.
- **C. A rules table** (`RuleSet` and one `Rule` row per rule, scoped by title, stage, round,
  discipline and apparatus). It could be queried and checked, but it was too heavy for now.
- **D. A structured JSON document** in a shared `DivisionRules` table. It sat between B and C,
  but it was still more machinery than the archive needs today.

### Verdict

**Decided: B, a written summary.**

- `EventDivision` keeps the three title formats (`C1`, `FINAL`, `NONE`). They say where each title
  was decided, and `NONE` separates "not held" from "not loaded".
- `EventDivision` gains a nullable text field, `rules`: a short, plain-language summary of how the
  division was run. It may include a link to its source (a TR edition or the meet's directives).
  Null means the rules weren't recorded.
- Mixed divisions get a summary from their directives. MAG and WAG divisions get one when it
  helps, for example "TR 2026" with its link, or a note where a meet departed from it.
- Rules that the stored data must obey are modelled where they act: stages in section 4, team
  membership in section 3, counting in section 6.
- Not now: a structured or queryable rules model (C or D). A summary can be turned into one later.

For example, the American Cup 2026 MIX SR division:

> Eight invited teams of 2–3 men and 2–3 women. No qualification. Final in three rounds
> (8 → 6 → 4), scores reset each round; 2 men and 2 women up per round, one routine each; each
> apparatus used across the three rounds. Men FX, PB, HB; women UB, BB, FX. Run under the
> [TR 2027](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202027.pdf)
> mixed team final, a year early, per the meet's directives.

## 3. Entrants

### Today

```mermaid
erDiagram
    ATHLETE ||--o{ PARTICIPANT : "competes as"
    EVENT ||--o{ PARTICIPANT : entrants
    PARTICIPANT ||--o{ SCORE : scores
    TEAM ||--o{ TEAM_RESULT : "placed in"
    TEAM_RESULT ||--o{ TEAM_RESULT_SCORE : counts
    SCORE ||--o{ TEAM_RESULT_SCORE : "counted in"
```

- **`Athlete`**: the person. Name, licence, birth date, and a discipline (`MAG` or `WAG`, never `MIX`).
- **`Participant`**: one athlete's entrant record in one **event**. Bib, NOC, club, and entry status
  (`COMPETITOR`, `RESERVE`, `WITHDRAWN`, `HORS_CONCOURS`). It has no division: its discipline is
  the athlete's, and its age category is the division of the competitions it scored in.
- **`Team`**: a name and an optional NOC, per division. Its **members aren't stored**. They are
  the gymnasts whose scores are linked to its results. (A `TeamMember` table was proposed once and
  dropped, because it would repeat those links.)

### Works as is

- **One athlete across meets.** `Athlete` holds the person, and `Participant` holds what can change
  per meet (NOC, club). A neutral athlete or a change of federation needs nothing new.
- **One entrant, several divisions.** At the YOG, ZHAO Ruiyang is one participant (entrant). His floor score
  counts for CHN's men's team and is dropped by CHN's mixed team. The same score sits in two
  teams' results, and nothing is copied.
- **Teams that aren't one NOC.** `Team.noc` is optional, so a team named by the organiser (the
  Swiss Cup's mixed-nationality teams, `WG1` and `WG2`) fits already. Each member keeps their own
  NOC on their participant.

### Gaps

1. **A participant has no division.** Today that works because the Euros' senior and junior
   divisions are separate events. Once they are one event (section 1), an entrant with no scores
   can't be placed: a junior reserve and a senior reserve look the same. The division would be
   guessed from scores, and some entrants have none.
2. **The American Cup's empty divisions.** Its gymnasts competed only in the mixed team, but
   because a participant's discipline comes from the athlete, the meet needs MAG SR and WAG SR
   divisions with no competitions, rankings or formats, just to hold the entry list.
3. **Team members who never scored aren't members.** Diogo PAES was on BRA's American Cup
   team, planned for rounds 2 and 3. BRA competed in round 1 but placed 7th of 8, so it was
   eliminated before PAES was put up. With members derived from scores,
   PAES isn't on BRA's team. TR 2027 has the same issue: a mixed team of 3 + 3 puts up 2 + 2, so
   a member may never compete in a round. Reserves and travelling alternates can't be stored
   either. The derived rule also says nothing about which gymnasts were on the team before the
   meet, which an entry list states.
4. **Medals follow membership.** TR 2027 awards mixed team medals to "the members of the Mixed
   Team" and to those whose scores counted in qualification. With members derived from scores,
   an entered member who didn't compete gets no medal.

### Options

**For gaps 1 and 2: where an entrant's division lives.**

**A. `Participant` per division.** Add `divisionId`, with the key `(division, athlete)`. At the YOG
ZHAO Ruiyang has two rows, MAG JR and MIX JR, each with its own bib, NOC and status.
- Pros: one simple change, and every entrant is placed.
- Cons: bib, NOC and club are repeated per division. "Who was at the meet" needs a distinct
  count. Which participant row a mixed qualification score belongs to (MAG or MIX) is a choice
  the data has to make.

**B. `Participant` per event, plus `DivisionEntrant`.** `Participant` keeps what is the same across
divisions (athlete, bib, NOC, club). A new `DivisionEntrant` (participant, division, entry status)
says which divisions it entered, and how.
- Pros: nothing is repeated, scores keep pointing to the one participant, and entry status can
  differ by division (a competitor in MAG, a reserve in MIX). The American Cup's gymnasts have
  MIX entrant records only, so no empty divisions.
- Cons: one more table, and one more join to answer "who entered this division".

**For gaps 3 and 4: team membership.**

**C. Keep members derived from score links.**
- Pros: nothing to build or keep consistent.
- Cons: gaps 3 and 4 stay. The archive can't show a team as entered.

**D. Store `TeamMember`** (team, participant, role: `MEMBER` or `RESERVE`), from the entry list
or the team composition the book prints. The score links stay as they are, and they still say
who counted.
- Pros: team rosters as entered. Members who didn't compete get their medals. Reserves are
  recorded. The importer can check that every scoring gymnast was a member.
- Cons: membership and score links can disagree, and the importer has to check them. Books that
  print no team composition give no members, so the rule falls back to derived members.

### Recommendation

**B and D.** `Participant` stays per event. `DivisionEntrant` places each entrant in its divisions
(fixing gaps 1 and 2), and `TeamMember` records teams as entered (fixing gaps 3 and 4). The
earlier reason for dropping `TeamMember` was that it repeats the score links, but PAES and the
TR 2027 medal rule show it says something the links can't.

```mermaid
erDiagram
    ATHLETE ||--o{ PARTICIPANT : "competes as"
    EVENT ||--o{ PARTICIPANT : entrants
    PARTICIPANT ||--|{ DIVISION_ENTRANT : "entered in"
    EVENT_DIVISION ||--o{ DIVISION_ENTRANT : entrants
    EVENT_DIVISION ||--o{ TEAM : "teams entered"
    TEAM ||--o{ TEAM_MEMBER : members
    PARTICIPANT ||--o{ TEAM_MEMBER : "member of"
```

| Meet | Participant | Division entrant records | Team members |
|---|---|---|---|
| YOG 2026 | ZHAO Ruiyang (CHN) | MAG JR, MIX JR | CHN mixed team |
| American Cup 2026 | PAES (BRA) | MIX SR | BRA, never put up |
| Euros 2026 | a junior reserve | WAG JR, `RESERVE` | none |
| Swiss Cup 2026 | a gymnast in a mixed-nationality team | MIX SR | the organiser's named team |

### Questions for you

1. **B or A?** Per-event participants with division entrant records, or one entrant row per division?
2. **`TeamMember`:** store it? With reserves, or members only?
3. **Where membership isn't printed** (many books print only scores): fall back to members derived
   from the scores, or leave the team without members?

### Discussion so far

- **Vocabulary:** use *entrant*, not *entry*.
- **Leaning to A:** a `DivisionEntrant` (athlete, division) row per division, so an athlete can
  appear twice (YOG: MAG JR and MIX JR). It replaces `Participant`, and bib, NOC, club and entry
  status move onto it.
- **Decided: `DivisionEntrant` replaces `Participant`.**
- **`TeamMember`: not decided.** Books don't print team composition consistently. Members derived
  from score links are always available.

### Team membership as a column

An entrant belongs to at most one team in its division: their country's team in MAG or WAG, or one
mixed team in MIX. So membership can be a nullable `teamId` on the entrant instead of a table.

```mermaid
erDiagram
    EVENT_DIVISION ||--o{ DIVISION_ENTRANT : entrants
    ATHLETE ||--o{ DIVISION_ENTRANT : "entered as"
    EVENT_DIVISION ||--o{ TEAM : "teams entered"
    TEAM |o--o{ DIVISION_ENTRANT : members
    DIVISION_ENTRANT ||--o{ SCORE : scores
```

**`DivisionEntrant`**

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| divisionId | FK → `EventDivision` | No | |
| athleteId | FK → `Athlete` | No | |
| bibNumber | String | Yes | |
| noc | Country | No | |
| clubId | FK → `Club` | Yes | |
| entryStatus | EntryStatus | No | `COMPETITOR`, `RESERVE`, `WITHDRAWN`, `HORS_CONCOURS` |
| teamId | FK → `Team` | Yes | The team this entrant was a member of, in this division. Null: an individual. |

Unique key: `(divisionId, athleteId)`. A team's reserve is `teamId` set with `entryStatus`
`RESERVE`.

**`Team`** (exists today, keyed to the division instead of event, discipline and age category)

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | What `DivisionEntrant.teamId` points to. |
| divisionId | FK → `EventDivision` | No | |
| name | String | No | The team's name: the NOC code for a country's team (`BRA`), the organiser's name otherwise (`SUI 2`). |
| noc | Country | Yes | The country the team represents. Null for a team that represents none (a mixed-nationality team). |

Unique key: `(divisionId, name)`. A country's team repeats its code in `name` and `noc`, and its
members' `noc` usually matches too. They are three different facts that agree for a country's
team and differ for a team like `SUI 2`.

| Team id | Division | name | noc |
|---|---|---|---|
| 41 | American Cup 2026 MIX SR | BRA | BRA |
| 42 | American Cup 2026 MIX SR | CHN | CHN |
| 57 | Swiss Cup 2026 MIX SR | SUI 2 | (none) |

**Example: BRA at the American Cup 2026.** The Gym Roster lists six gymnasts. In round 1, four
competed, and BRA placed 7th and was eliminated.

| Entrant (MIX SR) | Bib | `teamId` (team) | Competed |
|---|---|---|---|
| GUIMARAES Vitaliy | 203 | 41 (BRA) | FX, round 1 |
| SOARES Diogo | 202 | 41 (BRA) | PB, round 1 |
| LIMA Ana Luiza | 204 | 41 (BRA) | UB, round 1 |
| BOUCAS Gabriela | 205 | 41 (BRA) | BB, round 1 |
| PAES Diogo | 201 | 41 (BRA) | no (planned for rounds 2 and 3) |
| WEISBERG Sophia | 206 | 41 (BRA) | no |

- **With a roster** (as here): all six are BRA members. The score links still say that the four
  counted.
- **Without one:** the import sets `teamId` from the score links, giving the four who competed.
  PAES and WEISBERG would be entrants with no team.

**Example: ZHAO Ruiyang at the YOG 2026.** Two entrant rows: MAG JR with `teamId` = CHN (the men's
team), and MIX JR with `teamId` = CHN's mixed team.

What it means:

- **A team's members:** the entrants with its `teamId`. The same query works whether the roster
  was printed or the members were derived.
- **Who counted:** still `TeamResultScore` (`COUNTING`, `DROPPED`), as today.
- **Check:** every entrant whose score is linked to a team's result must have that team's
  `teamId`. The import reports any that don't.
- **Medals:** the members of the medalling team, which includes PAES when a roster was printed.
- **Complete or not:** with a roster, BRA has 6 members. Without one, it has the 4 who competed.
  Read later, "4 members" could mean "the team had 4" or "we know only the 4 who competed". A
  field on `Team`, `membersFrom` (`ROSTER` or `SCORES`), would say which.

### Verdict

**Decided.**

- **`DivisionEntrant` replaces `Participant`:** one row per athlete per division (athlete,
  division, bib, NOC, club, entry status, team). An athlete in two divisions (YOG: MAG JR and
  MIX JR) has two rows. The American Cup needs no empty MAG and WAG divisions.
- **Team membership is `DivisionEntrant.teamId`**, a nullable FK to `Team`. A team's reserve is
  `teamId` with `entryStatus` `RESERVE`. Medals go to the members.
- **Where it comes from:** the roster when the book prints one. Otherwise the score links, giving
  the gymnasts who competed.
- **Not now:** `Team.membersFrom`. It can be added if it becomes important to tell a full roster
  from members derived from scores.
- **`Team` stays as it is** (name required, noc optional), keyed to the division.
- `TeamResultScore` still records who counted (`COUNTING`, `DROPPED`). Every entrant whose score
  is linked to a team's result must carry that team's `teamId`.

---

## 4. Competition

### Today

A `Competition` is routines performed in front of judges: one of FIG's Competitions I–IV.

| Field | Notes |
|---|---|
| event, discipline, ageCategory | Becomes `divisionId` (section 1). |
| date | One date. A competition over several days uses its first. |
| type | `C1` (qualification), `C2` (all-around final), `C3` (apparatus final), `C4` (team final) |
| apparatus | Set for a `C3`, and for a World Cup's `C1`, which is held per apparatus. |
| round | An elimination round, scores reset each round (YOG, American Cup mixed finals). |
| part | A share of a competition decided on the combined total (US Championships, day 1 and day 2). Null on the **whole row**, which holds the combined standings and no scores. |

Unique key: `(event, type, discipline, ageCategory, apparatus, round, part)`.

| Meet, division | Competitions |
|---|---|
| Worlds MAG SR | `C1`, `C4`, `C2`, `C3` × 6 |
| Apparatus World Cup MAG SR | `C1` × 6 (one per apparatus), `C3` × 6 |
| US Championships MAG SR | `C1` part 1, part 2, and the whole row |
| Oceania MAG SR | `C1` only; every title ranks its routines |
| YOG MIX JR | `C4` rounds 1–3; the qualification ranks MAG and WAG `C1` |
| American Cup MIX SR | `C4` rounds 1–3 |

### Works as is

- **FIG's numbering** covers every men's and women's meet so far. A title decided in another
  competition's routines has a ranking, not a competition of its own (Oceania).
- **Rounds and parts** are different, and both are needed: rounds reset (mixed finals), parts sum
  (US Championships).
- **Mixed competitions** are ordinary competitions in the MIX division. A mixed `C1` with its
  own routines (DTB, Swiss Cup) fits too: the gymnasts are MIX entrants (section 3).

### Gaps

1. **Competitions held side by side.** The DTB Mixed Cup ends with a gold final (1st v 2nd) and a
   bronze final (3rd v 4th). The Swiss Cup's knockout is two matches (2nd v 5th, 3rd v 4th). Each
   pair has the same type and round, so the key can't tell them apart, and nothing says which is
   which.
2. **The whole row.** A split competition (US Championships) has an extra row with no routines,
   no judges and no date of its own, only to hold the combined standings. It records a competition
   that didn't take place. The model already plans to remove it once the combined rankings rank
   the parts directly.
3. **Competitions over several days.** Worlds qualification and the 2026 South American Youth Games'
   qualification each ran over two days. Only the first is stored, so a gymnast who competed on
   day two appears to have competed on day one.
4. **What the meet called it.** "Bronze final", "Semi-final", "Knockout 2 v 5": the published name
   isn't kept. Today the site names a competition from its rankings ("Qualification", "Team
   Final"), which works for TR-shaped meets but can't name a bronze match.

### Options

**Gap 1: side-by-side competitions**

- **A. `match` (Integer, nullable), plus a published `name`.** Matches held in the same stage are
  numbered 1, 2…, and the key gains `match`. The name says which is which.
- **B. A `match` enum** (`GOLD`, `BRONZE`, `KO1`, `KO2`). Self-describing, but each new format adds
  values (a third knockout, a repechage).
- **C. One competition, with a ranking per match.** No new column, but the two matches lose their
  own judges, times and scores, and two `FINAL` team rankings of one competition still need a
  label to tell them apart.

**Gap 2: the whole row.** Remove it. The combined rankings rank part 1 and part 2 directly, as a
mixed qualification ranks the MAG and WAG `C1`. Its only use today is naming pages, and that
belongs to the API.

**Gap 3: several days.** Add `endDate` (nullable; null means one day). Alternatively, store each day
as a part, but parts mean "summed", and a two-day qualification is one competition, not two.

**Gap 4: the published name.** Add `name` (String, nullable), as printed: "Bronze Final",
"Semi-final". Null when the book prints only the standard name. The site uses it when present,
and the ranking-based name otherwise.

### Recommendation

- **Gap 1: A.** `match` (Integer) plus `name`. Numbers keep the key simple, and the name carries
  the meaning, so no enum has to grow.
- **Gap 2:** remove the whole row.
- **Gap 3:** `startDate` and `endDate`.
- **Gap 4:** `name`.

The proposed `Competition`:

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| divisionId | FK → `EventDivision` | No | Replaces event, discipline and age category. |
| type | CompetitionType | No | `C1`–`C4` |
| apparatus | Apparatus | Yes | |
| round | Integer | Yes | Reset each round. |
| part | Integer | Yes | Summed across parts. No whole row. |
| match | Integer | Yes | New. Competitions held side by side in the same stage. |
| name | String | Yes | New. The published name, when it isn't the standard one. |
| startDate | LocalDate | No | Today's `date`, renamed. |
| endDate | LocalDate | No | New. The same as `startDate` for a one-day competition. |

Unique key: `(divisionId, type, apparatus, round, part, match)`.

### Verdict

**Decided.**

- **`divisionId`** replaces event, discipline and age category.
- **`match` (Integer, nullable)** tells apart competitions held side by side in the same stage,
  and joins the unique key: `(divisionId, type, apparatus, round, part, match)`.
- **`name` (String, nullable):** the published name, when the book prints one ("Gold Final",
  "Semi-final", "2 v 5").
- **`startDate` and `endDate`**, both required, equal for a one-day competition. They replace
  `date`. Worlds qualification runs over two days.
- **No whole row.** A combined total (US Championships, day 1 + day 2) is a ranking of the parts,
  not a competition.

#### Part, round and match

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

A round can hold matches. The Swiss Cup's round 1 is two matches (2 v 5, 3 v 4), whose winners go
on to round 2.

| Meet | Competitions |
|---|---|
| YOG 2026, Worlds 2027 | `C4` rounds 1, 2, 3 (qualification: a ranking of MAG and WAG `C1`) |
| American Cup 2026 | `C4` rounds 1, 2, 3 |
| DTB Mixed Cup 2026 | `C1`; `C4` match 1 "Gold Final", `C4` match 2 "Bronze Final" |
| Swiss Cup 2026 | `C1` parts 1, 2, 3; `C4` round 1 match 1 "2 v 5", round 1 match 2 "3 v 4"; round 2 "Semi-final"; round 3 "Final" |

---

## 5. Score

### Today

A `Score` is one gymnast's result on one apparatus in one competition.

| Field | Notes |
|---|---|
| participantId | Becomes `entrantId` (section 3): the entrant in the competition's division. |
| competitionId | |
| apparatus | `VT`, `UB`, `BB`, `FX`, `PH`, `SR`, `PB`, `HB` |
| routine | The routine: D, E, bonus, penalty, SJ penalty, score, status. For vault, the first vault. |
| secondRoutine | Vault's second attempt, when there is one. |
| combinedBonus, combinedSjPenalty | Applied to the two-vault result as a whole. |
| totalScore | What an apparatus final is decided on: the routine's score, or the two-vault result as published. |

Unique key: `(participant, competition, apparatus)`: one row per gymnast, apparatus and
competition.

### Works as is

- **Every apparatus, one row.** Vaulted once, twice or not at all, it is one row. The two-vault
  result is stored as published, because the Code of Points sets how it is combined.
- **Mixed competitions.** A mixed round's scores are ordinary scores. Men's and women's floor are
  told apart by the gymnast's discipline: an American Cup round 1 floor score by a MAG entrant is
  men's floor.
- **One routine, several uses.** A YOG qualification score counts once for CHN's men's team and is
  dropped by CHN's mixed team. It is stored once and linked to both (section 6).
- **One routine per apparatus per competition** holds for every meet so far, mixed finals included,
  because each round is its own competition. TR 2027 forbids a gymnast doing one apparatus twice
  across the rounds anyway.

### Gaps

1. **A score that counts differently for a team.** The Swiss Cup's buzzer doubles one score in a
   team's total (SUI round 2: 40.450 = 12.850 + 2 × 13.800). Its two-vault average counts for the
   team, where elsewhere only the first vault does. The routine itself is still 13.800, so the
   score is unchanged. What differs is how it counted for the team. That belongs to
   `TeamResultScore` (section 6), not here.
2. **When and in what order a gymnast competed.** The subdivision (or rotation group) and start
   order aren't stored. Books print them in start lists and results. They are archive detail, not
   results.

### Options

**Gap 1:** nothing at this level; section 6 takes it.

**Gap 2:**

- **A. Leave it out.** Results don't depend on it.
- **B. Add `subdivision` (Integer) and `startOrder` (Integer), both nullable.** Filled when the book
  prints them.

### Recommendation

- **Keep `Score` as it is,** with `entrantId` in place of `participantId`.
- **Gap 1** moves to section 6.
- **Gap 2: A for now.** It is detail few books print consistently, and it can be added later as
  nullable columns without changing anything else.

### Verdict

**Decided.**

- **`Score` stays as it is,** with `entrantId` in place of `participantId`.
- **New, nullable, filled when the book prints them:**
  - `subdivision` (Integer): the subdivision the gymnast competed in. It is the same on all of a
    gymnast's scores in one competition.
  - `startOrder` (Integer): the gymnast's place in the order on that apparatus.
- **A score that counts differently for a team** (the Swiss Cup's doubled score, a two-vault
  average in a team total) is about how it counted, so section 6 handles it. The score itself
  doesn't change.

---

## 6. Ranking and results

### Today

```mermaid
erDiagram
    RANKING }o--|{ COMPETITION : "ranks the routines of"
    RANKING ||--o{ TEAM_RESULT : ""
    RANKING ||--o{ ALL_AROUND_RESULT : ""
    RANKING ||--o{ APPARATUS_RESULT : ""
    TEAM ||--o{ TEAM_RESULT : "placed in"
    TEAM_RESULT ||--o{ TEAM_RESULT_SCORE : ""
    SCORE ||--o{ TEAM_RESULT_SCORE : ""
```

- **`Ranking`**: an ordering of one or more competitions' routines. Type (`TEAM`, `AA`,
  `APPARATUS` + apparatus) and purpose (`QUALIFYING`, `FINAL`, `INFORMATIONAL`). Keyed today by
  event, discipline and age category, which becomes `divisionId`.
- **Results**: one line per team or gymnast. Total, rank, rank status and Q/R, all as published.
  `TeamResult` points to a `Team`. `AllAroundResult` and `ApparatusResult` point to a participant,
  which becomes the entrant.
- **`TeamResultScore`**: how one score figured in one team result, `COUNTING` or `DROPPED`. A
  team's apparatus totals aren't stored. They are the sum of its counting scores.

### Works as is

- **Several competitions in one ranking.** It covers all of these:
  - A mixed qualification ranking the MAG and WAG `C1`, which belong to other divisions (YOG,
    Worlds 2027).
  - The US Championships' combined totals ranking part 1 and part 2, which replaces the whole row
    (section 4).
  - The DTB's final placings ranking both matches: 1–2 from the gold final, 3–4 from the bronze.
- **One ranking per purpose.** Mixed rounds 1 and 2 are `QUALIFYING` (Q to the next round), and
  round 3 is `FINAL`. The Swiss Cup's knockout is a `QUALIFYING` ranking of round 1's two matches.
- **Counting rules.** Two best per apparatus (TR 2027 qualification), all four (American Cup), the
  best one (YOG): each is just which scores are `COUNTING`. The rule itself is in the division's
  rules summary (section 2).
- **Published, not computed.** Totals and ranks are stored as printed, tie-breaks included.

### Gaps

1. **A counting score's value isn't always its routine score.**
   - Swiss Cup buzzer: SUI's round 2 total of 40.450 = 12.850 + **2 × 13.800**. The 13.800 counts
     as 27.600.
   - Swiss Cup vault: the team counts the **two-vault average**. Everywhere else, team and
     all-around totals count only the first vault.

   `COUNTING` alone can't say either of these. A team's apparatus total no longer equals the sum
   of its counting routine scores, so the stored data can't explain its own total.

### Options

- **A. `weight` (Integer, default 1) on `TeamResultScore`.** It covers the buzzer (2), but not the
  vault average.
- **B. `countedScore` (Double, nullable) on `TeamResultScore`:** the value that went into the
  total, as published. Null means the routine score, the usual case.
  - Buzzer: 27.600 on the doubled 13.800.
  - Vault average: the score's two-vault result.
  - Every team's apparatus total becomes the sum of its `countedScore`s (or routine scores).
- **C. Store each team's apparatus totals** (a `TeamApparatusResult`: team result, apparatus,
  total), as printed. This explains the total, but not which score was doubled.

### Recommendation

**B.** One nullable column covers both Swiss Cup cases and anything similar later. Each stored
total stays explainable from its parts. In the usual case nothing is stored, and the rules
summary says why a value differs. C isn't needed: with B, a team's apparatus totals are derived
exactly.

Mechanical changes from earlier sections:

- `Ranking` gets `divisionId` instead of event, discipline and age category. Its competitions may
  belong to other divisions of the same event (a mixed qualification).
- `AllAroundResult` and `ApparatusResult` point to the entrant.

### Verdict

**Decided.**

- **`TeamResultScore.countedScore` (Double, nullable):** the value a counting score added to the
  team's total, as published. Null means its routine score counted, the usual case.
  - Swiss Cup buzzer: 27.600 for a doubled 13.800.
  - Swiss Cup vault: the two-vault average.
- **Team apparatus totals are derived,** not stored: the sum of each counting score's
  `countedScore`, or its routine score when that is null. Team totals and ranks stay stored as
  published.
- **`Ranking`** gets `divisionId`. Its competitions may belong to other divisions of the same event
  (a mixed qualification ranks the MAG and WAG `C1`).
- **`AllAroundResult` and `ApparatusResult`** point to the entrant.
- **No change** to ranking types, purposes, rank statuses or Q/R. Counting rules stay as which
  scores are `COUNTING`, explained by the division's rules summary.

---

## 7. Officials

### Today

One `Judge` row per official, per seat, per competition, with the name stored on the row:

| Field | Notes |
|---|---|
| competitionId | |
| discipline | The panel's discipline, in a mixed competition only (men's and women's floor have separate panels). |
| apparatus | Null for a competition-wide role (Superior Jury). |
| function | `PRESIDENT`, `TD`, `D1`, `E1`–`E7`, `L1`, `T`, `R1`… |
| givenName, surname | As printed. |
| nocCode | The federation or body credited, as printed (`GEO`, `EG`). |

The 2026 judge files hold 6,164 rows for 992 distinct names. Anzhella ABDULLAYEVA has 37 rows across
9 meets. In the database these are 37 unrelated rows.

### Works as is

- **Seats.** Function, apparatus and panel discipline describe every panel seen so far, World Cup
  supervisors and mixed floor panels included.
- **Rounds.** Each mixed round is its own competition, so a judge of rounds 1 and 3 only (American
  Cup women's panels) is seated in exactly those.

### Gaps

1. **No person.** "Which meets did ABDULLAYEVA judge?" can only be answered by matching names, and
   the names vary (spelling, glued words, Cyrillic letters).
2. **What belongs to the person, and what to the seat.**
   - **Discipline belongs to the seat.** 11 officials appear on both MAG and WAG panels
     (SANCHEZ VILLALOBOS Carlos Alberto, HAUPTFLEISCH Elizabeth), so the person can't have one
     discipline the way an athlete does.
   - **NOC belongs to the seat.** 40 officials are credited to different bodies at different meets:
     GIORGADZE Ilia as `GEO` and as `EG` (European Gymnastics), PADDOCK Samantha as `GBR` and, at
     the Commonwealth Games, `ENG`.

### Proposal

Your split, mirroring `Athlete` and `DivisionEntrant`:

```mermaid
erDiagram
    JUDGE ||--o{ JUDGE_NAME_VARIANT : "also known as"
    JUDGE ||--o{ COMPETITION_JUDGE : "sits on"
    COMPETITION ||--o{ COMPETITION_JUDGE : "judged by"
```

**`Judge`**: the person.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| surname | String | No | Written form, as for athletes. |
| givenName | String | No | |

Unique key: `(surname, givenName)`. There's no discipline (see gap 2), and no NOC (it varies by
meet).

**`JudgeNameVariant`**: other spellings of the same person, as `AthleteNameVariant`: `judgeId`,
`surname`, `givenName`.

**`CompetitionJudge`**: one seat in one competition.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| competitionId | FK → `Competition` | No | |
| judgeId | FK → `Judge` | No | |
| discipline | Discipline | Yes | The panel's discipline, in a mixed competition only. |
| apparatus | Apparatus | Yes | Null for a competition-wide role. |
| function | JudgeFunction | No | |
| noc | String | Yes | As credited at this meet (`GEO`, `EG`, `ENG`). |

Unique key: `(competitionId, discipline, apparatus, function, judgeId)`.

**Example:** ESCOBAR GOMEZ Catalina Elena (COL), women's floor E2 at the American Cup, rounds 1 and 3:

| Table | Rows |
|---|---|
| `Judge` | one: ESCOBAR GOMEZ, Catalina Elena |
| `CompetitionJudge` | C4 round 1, WAG, FX, E2, COL · C4 round 3, WAG, FX, E2, COL |

### FIG's judges database

World Gymnastics keeps a judges' database, searchable at
`https://www.gymnastics.sport/api/judges.php?function=search&discipline=WAG&country=ARG&id=&category=&lastname=`.
Each record has `idfig`, `discipline`, `category` (`1`–`4`), `preferredfirstname`,
`preferredlastname`, `birth`, `gender` and `country`:

```json
{"idfig":"1960","discipline":"WAG","category":"1","preferredfirstname":"Monica",
 "preferredlastname":"CALABRO","birth":"1966-07-11","gender":"Female","country":"ARG"}
```

A record is for one discipline. Its category is the current one. No validity period or cycle is
given, so a judge's category at a past meet can't be read from it.

### Verdict

**Decided.**

**`Judge`**: the person, filled from the books and completed from FIG's judges database.

| Field | Type | Nullable | Notes |
|---|---|---|---|
| id | Long | No | |
| figJudgeId | String | Yes | FIG's `idfig`, as `Athlete.licenseNumber` is for athletes. Unique when set. |
| surname | String | No | Written form, as for athletes. |
| givenName | String | No | |
| birthDate | LocalDate | Yes | From FIG. Helps tell same-named officials apart. |
| discipline | Discipline | Yes | The discipline of their FIG record (brevet), `MAG` or `WAG`. A panel's discipline is the seat's, below. |
| category | Integer | Yes | FIG category `1`–`4`, **as FIG lists it now**, not at the time of each meet. |
| noc | String | Yes | FIG's country for the judge. |

Unique key: `(surname, givenName)`. Two officials with the same name would be told apart by hand,
using `figJudgeId`.

**`CompetitionJudge`**: one seat in one competition: `competitionId`, `judgeId`, `discipline` (the
panel's, in a mixed competition), `apparatus` (null for a competition-wide role), `function`, and
`noc` **as credited at that meet**. Unique key: `(competitionId, discipline, apparatus, function,
judgeId)`.

- **NOC on both.** `Judge.noc` is FIG's record and `CompetitionJudge.noc` is the book's. They
  differ when an official is credited to a body rather than a country: the books credit
  GIORGADZE Ilia as `GEO` at one meet and `EG` (European Gymnastics) at another. In the 2026 files, 40 of the 992 officials are credited to more than one body.
- **Not now:** `JudgeNameVariant`. Gender, which FIG also gives, isn't stored.
- **Open:** whether someone holding both a MAG and a WAG brevet has one FIG record or two. None of
  the ARG judges do. Check this when matching to FIG first finds such a case.
