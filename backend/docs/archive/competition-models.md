# Competition models

> **Archived.** This is the design behind the competitions and rankings of the data model, with the rollout of its
> changes, completed in December 2026. [data-model.md](../data-model.md) describes the model as it stands. The current
> rules are in [mag-wag-meets.md](../mag-wag-meets.md) and [mixed-teams.md](../mixed-teams.md). Kept for the
> reasoning.

A design palette for deciding how each way a competition is run should be stored and shown.
It lists every meet parsed so far, what its first session decided, and how the files stored
it before the model change. The rules settled here move into
`instructions-results-parsing.md` §4.9 and `import-file-model.md` as each step lands.

**Rollout** (see §7):

| Step | What | Status |
|---|---|---|
| 1 | Schema and domain: `Competition`, `Ranking`, `Team`, `TeamResultScore`, rank status; data rebuilt by re-importing | Done ([data-model.md](../data-model.md)) |
| 2 | Import file standard: `RANKING-*`, `C1`–`C4`, `Purpose`, `Rank Status`, format columns, `EventFormat`; the importer reads only the new files, and `convert_file_standard.py` makes the mechanical renames. The `Team` column moved to step 6 | Done ([import-file-model.md](../import-file-model.md)) |
| 3 | Reshape the existing files: formats in `EVENT.csv`, `data/` converted, then `reshape_2026_files.py`: title-deciding `RANKING-QUAL` → `RANKING-FINAL` of `C1`, a rank status for every blank rank, Asian Championships' qualifying rankings dropped (the whole field in the final ranking); Europeans MAG JR all-around final ranking parsed. `CORRECTIONS.csv` keys move with the parsers in step 4 | Done |
| 4 | Parsers and the parsing doc: every parser writes the standard itself (`common.Output.ranking` names ranking files and sets purposes and rank statuses from the format), reproducing `data/` byte for byte; `CORRECTIONS.csv` keys converted; the step 2–3 scripts retired | Done ([instructions-results-parsing.md](../instructions-results-parsing.md)) |
| 5 | API and front end aligned with the model: "session" becomes "competition" (`/api/competitions/{id}/results`); `round` becomes `type` (`C1`–`C4`); names, short names and slugs come from the rankings, with each ranking type's purpose in `purposes`; `rankStatus` on team and all-around results, shown as a code (HC, NR, INC, DNF, –) where the rank is blank; Q marks and medals follow the ranking's purpose | Done ([api-competition.md](../api/api-competition.md)) |
| 6 | Youth Olympic Games, mixed team included: `parse_2026_youth_olympic_games.py`; one event with MAG, WAG and MIX divisions; a mixed slice with no entry list, its qualification a ranking over the MAG and WAG Competition I, its final in `C4` rounds 1–3; `Round` and (judges) `Panel` columns; `Judge.discipline` (V11); the qualification as a ranking page (`/api/rankings/{id}/results`), round 3 reading back through the rounds, members' careers sharing the medal | Done (§8.5) |

| 7 | Data model v2 ([data-model.md](../data-model.md)): an event made of divisions, entrants per division with their team, judges and their seats, a ranking with competitions of its own (a split competition's combined standings rank its parts, with no whole-row competition), a meet that is only a mixed team entered in its MIX division | Done (December 2026) |
| 8 | DTB Mixed Cup (§8.7): `Match` and `Competition Name` columns filling `Competition.match` and `name`; a mixed slice with a Competition I of its own; a mixed team's stated team roles (two scores counting) | Done (December 2026) |
| 9 | Swiss Cup (§8.8): the `Counted Score` column filling `TeamResultScore.countedScore` (a doubled score, a two-vault average); a round held in matches, read back on the final's page; a mixed team's apparatus totals shown as sums (only the qualification over the men's and women's Competition I shows its best score) | Done (December 2026) |

Sections 1–6 describe the model before step 1 and keep its terms. Sections 7 and 8 record the
design as it was decided, step by step; the entities as they stand are in
[data-model.md](../data-model.md), which supersedes them where they differ: `EventDivision` holds the
format (§7's `EventFormat`), a `DivisionEntrant` is an athlete's entry in one division (§7's
`Participant`, per event) and records their team, and a `CompetitionJudge` is a judge's seat on a
panel.

## 1. Terms

A meet's **first session** is the competition every entrant takes part in (what the books
usually call "Qualification"). For each title (team, all-around, each apparatus), it does one
of three things:

| Value | Meaning |
|---|---|
| **Qual** | It qualifies teams or athletes to a later round with its own routines, which decides the title. |
| **Final** | It decides the title itself. No later round has routines for that title. |
| **—** | The title isn't contested. |

Each title is exactly one of these, so Qual and Final are a toggle, with a third state for
titles that aren't held.

## 2. What each meet's first session decided

| Meet | Prefixes | Team | AA | Apparatus | Model |
|---|---|---|---|---|---|
| World Championships | MAG SR, WAG SR | Qual | Qual | Qual | A |
| European Championships | MAG SR | Qual | Final (ranked from the scores, §7.6 item 11) | Qual | C |
| European Championships | WAG SR | Qual | Final | Qual | C |
| Asian Games | MAG SR, WAG SR | Qual | Final | Qual | C |
| European Championships | MAG JR | Final | Qual | Qual | D |
| Pan American Championships | MAG SR, WAG SR | Final | Qual | Qual | D |
| Mediterranean Games | MAG SR, WAG SR | Final | Qual | Qual | D |
| Commonwealth Games | MAG SR, WAG SR | Final | Qual | Qual | D |
| Central American and Caribbean Games | MAG SR, WAG SR | Final | Qual | Qual | D |
| European Championships | WAG JR | Final | Final | Qual | E |
| Pan American Championships | MAG JR, WAG JR | Final | Final | Qual | E |
| African Championships | MAG/WAG JR, SR | Final | Final | Qual | E |
| Asian Championships | MAG/WAG JR, SR | Final | Final | Qual | E |
| South American Games | MAG SR, WAG SR | Final | Final | Qual | E |
| South American Youth Games | MAG JR, WAG JR | Final | Final | Qual | E |
| International Gymnix (Senior Cup, Junior Cup: two FIG events) | WAG SR, WAG JR | Final | Final | Qual | E |
| Trofeo Città di Jesolo | WAG SR, WAG JR | Final | Final | Qual | E |
| Luxembourg Open | MAG/WAG JR, SR | Final | Final | Qual | E |
| Oceania Championships | MAG/WAG JR, SR | Final | Final | — | F |
| Senior Team International | WAG SR | Final | Final | — | F |
| Senior Team International | MAG SR | Final | — | — | F (no all-around title) |
| US Championships | MAG JR16, JR17, SR; WAG JR, SR | — | Final (two days combined) | Final (two days combined) | G |
| West Asia Championships | MAG JR, WAG JR | — | Final | Final | I |
| Apparatus World Cups (Antalya, Baku, Cairo, Cottbus, Osijek) | MAG SR, WAG SR | — | — | Qual | H |
| World Challenge Cups (Koper, Paris, Szombathely, Tashkent, Varna) | MAG SR, WAG SR | — | — | Qual | H |

Models:

- **A.** Every title is decided in a final.
- **B.** As A, but without an all-around title. No meet now: Europeans MAG SR, first read as B, held
  its all-around title in the first session (model C, §7.6 item 11).
- **C.** The team title goes to a final. The all-around title is decided in the first session.
- **D.** The team title is decided in the first session. The all-around title goes to a final.
- **E.** The team and all-around titles are decided in the first session. Apparatus finals follow.
- **F.** One session decides everything. There are no apparatus titles and nothing follows it.
  Senior Team International MAG has no all-around title either: the session decides only the team
  title (format `C1`, `NONE`, `NONE`).
- **G.** The all-around is competed twice, on two days. The all-around and apparatus titles go
  to the combined totals. There is no team title.
- **H.** Apparatus titles only.
- **I.** One session decides the all-around and apparatus titles. There is no team title (for these
  age categories) and nothing follows it.

## 3. How each is stored today

Session codes are the `Round` values. "Routines" means the session holds `SCORES-*` files. A
summary "in AA (Scores Round QUAL)" means an AA session holding only standings that rank the
QUAL routines.

| Model | Meet | Routines in | Team title standings | AA title standings |
|---|---|---|---|---|
| A | Worlds | QUAL, TEAM, AA, EVENT | `SUMMARY-FINAL-TEAM` in TEAM (own routines) | `SUMMARY-FINAL-AA` in AA (own routines) |
| B | Europeans MAG SR | QUAL, TEAM, EVENT | `SUMMARY-FINAL-TEAM` in TEAM | — |
| C | Europeans WAG SR | QUAL, TEAM, EVENT | `SUMMARY-FINAL-TEAM` in TEAM | **`SUMMARY-QUAL-AA` in QUAL** |
| C | Asian Games | QUAL, TEAM, EVENT | `SUMMARY-FINAL-TEAM` in TEAM | **`SUMMARY-FINAL-AA` in AA (Scores Round QUAL)** |
| D | Europeans MAG JR | QUAL, AA, EVENT | `SUMMARY-QUAL-TEAM` in QUAL | none built (§6 item 2) |
| D | Pan Ams SR, Med Games, Commonwealth, CAC Games | QUAL, AA, EVENT | `SUMMARY-QUAL-TEAM` in QUAL | `SUMMARY-FINAL-AA` in AA (own routines) |
| E | Europeans WAG JR, Pan Ams JR, African | QUAL, EVENT | **`SUMMARY-QUAL-TEAM` in QUAL** | **`SUMMARY-QUAL-AA` in QUAL** |
| E | Asian Championships | QUAL, EVENT | **both**: `SUMMARY-QUAL-TEAM` in QUAL, and `SUMMARY-FINAL-TEAM` in TEAM (Scores Round QUAL) | **both**: `SUMMARY-QUAL-AA` in QUAL, and `SUMMARY-FINAL-AA` in AA (Scores Round QUAL) |
| E | South American Games | QUAL, EVENT | **`SUMMARY-FINAL-TEAM` in TEAM (Scores Round QUAL)** | **`SUMMARY-FINAL-AA` in AA (Scores Round QUAL)** |
| F | Oceania | AA | `SUMMARY-FINAL-TEAM` in TEAM (Scores Round AA) | `SUMMARY-FINAL-AA` in AA |
| G | US Championships | AA Part 1, AA Part 2 | — | `SUMMARY-FINAL-AA` in AA (Part 1 and 2 rows, plus combined rows with Part blank); `SUMMARY-FINAL-<APP>` for apparatus titles |
| H | World Cups | QUAL, EVENT | — | — |

The rows in bold show where the same model is stored in different ways.

## 4. How the all-around field is ranked when the first session decides the title

Rows for athletes who missed out under two-per-country, or who competed outside the
competition, appear in one of several ways.

| Meet | Model | What the summary holds | Two-per-country athletes | Q/R/NR markers |
|---|---|---|---|---|
| Europeans WAG SR | C | 91 rows, all ranked | not visible: whole field ranked as printed | none |
| Asian Games | C | MAG 23 rows / 5 unranked; WAG 38 / 14 | listed with totals, rank blank | none |
| Europeans WAG JR, Pan Ams JR, African | E | whole field, partial all-arounds unranked | not visible: whole field ranked as printed | none |
| Asian Championships | E | QUAL-AA: whole field ranked; FINAL-AA: only the 24 who counted | QUAL-AA: ranked, marked `NR`; FINAL-AA: left out | Q/R/NR on QUAL-AA, though no later AA round had routines |
| South American Games | E | MAG 23 rows / 6 unranked; WAG 26 / 10 | listed with totals, rank blank (WAG via RANK corrections) | none |
| South American Youth Games | E | MAG 26 rows, all ranked; WAG 34 / 2 unranked (`DNF`: started, then withdrew) | not visible: whole field ranked as printed | none |
| Oceania | F | every all-arounder | none applied | none |

Other things seen:

- **Hors concours.** The Asian Championships MAG SR qualification lists two AUS guests with full
  all-around totals and no rank.
- **Partial all-arounds.** Every meet leaves them unranked, with a blank or partial total.
- **US Part 2 rows.** These are unranked because the book prints no per-day places on day 2.
  (Of 42 unranked MAG SR rows, 32 are full all-arounds.)

## 5. What the database can't tell apart

An `AllAroundResult` with a null rank can mean any of these:

1. A partial all-around (not every apparatus competed).
2. The athlete missed out under two-per-country.
3. Hors concours or a guest.
4. A day with no per-day places (US Part 2).
5. A DNF or withdrawal.

The site shows "–" for all of them and sorts them last. Nothing records which one it is.

## 6. Questions this raises

1. **Where do a first-session title's standings live?** Three answers exist today for model E:
   - in QUAL (African),
   - in both QUAL and a final-only session (Asian Championships),
   - in the final-only session only (South American Games).

   Models C and D have the same split: Europeans WAG SR AA versus Asian Games AA, and Pan Ams
   SR team versus South American Games team.
2. **Should the site show a "Team Final" / "All-Around Final" for a title decided in the first
   session?** If yes, every Final-state title gets a final-only session (`Scores Round QUAL`).
   If no, the standings stay in QUAL and the session's name has to say it decided the title.
3. **Two-per-country.** Should every Final-state all-around list the whole field? If so,
   athletes who missed out would be marked as such rather than given a blank rank, and when a
   book prints both, the whole-field rank would sit alongside the title rank.
4. **Q/R/NR on a Final-state title.** Should they be kept or dropped? So far only the Asian
   Championships print them.
5. **Models F and G** store the first session as `AA`, not `QUAL`, because nothing follows it.
   Is that still right once model E has a rule? Model F is model E without apparatus finals.

## 7. Proposed model

### 7.1 Why the current model can't say how a meet was run

`Session` stands for two things at once:

- **a competition**: where and when routines were performed (`Score` rows), and
- **a ranking**: standings over those routines (`TeamResult`, `AllAroundResult`,
  `ApparatusResult`).

When the first session decides a title, the two come apart, and each meet got its own
workaround:

- **Final-only sessions** (`scoresSession`, V7; SA Games, Asian Championships). These are
  sessions that were never competed, with dates and page addresses.
- **Qualification summaries that are really the title** (African, Europeans WAG). Nothing
  marks them as the title.
- **Single rounds stored as `AA`** (Oceania, US). The code was picked for the name the site
  shows.

As a result, the database can't say:

- where a title was decided;
- whether a title was not held or simply never parsed;
- why a rank is blank.

It also accepts Q/R/NR on standings that qualified nobody.

### 7.2 Changes

1. **Sessions become `Competition`s, and are competitions only.** A competition has a date, a
   part, judges and routines.
   - Its `type` (today `Round`) says which competition it was, using FIG's numbering (§9):

     | Code | Competition |
     |---|---|
     | `C1` (today `QUAL`) | Competition I, which every entrant competes in |
     | `C2` (today `AA`) | Competition II, the all-around final |
     | `C3` (today `EVENT`) | Competition III, the apparatus finals |
     | `C4` (today `TEAM`) | Competition IV, the team final |

   - `C1` doesn't claim to be a qualification. Oceania's and the US's single round is `C1`, like
     everyone else's.
   - `scoresSession` goes away.
2. **A new `Ranking` entity holds standings.** It has:
   - a **type** (`TEAM`, `AA`, `APPARATUS` + apparatus): *what* is ranked;
   - a **purpose**: *what the standings are for*:
     - `QUALIFYING` picks who goes to a later round (Q/R/NR allowed);
     - `FINAL` gives the final placings and medals;
     - `INFORMATIONAL` orders results but decides nothing (vault's single-vault list in
       qualification; the US day-by-day all-around rankings).

   There is one ranking per competition, type, apparatus and purpose.

   It ranks the routines of one or more sessions (more than one for a mixed team, below).
   `TeamResult`, `AllAroundResult` and `ApparatusResult` belong to a ranking, not a session.
3. **The format is declared per event, discipline and age category** (`EventFormat`). These are
   your toggles, saying where each title was decided:
   - **Team:** `C1`, `FINAL` or `NONE`.
   - **All-around:** `C1`, `FINAL` or `NONE`.
   - **Apparatus:** `C1`, `FINAL` or `NONE`.

   `C1` means Competition I decided the title. `FINAL` means the title's own final decided it
   (Competition II, III or IV). `NONE` means it wasn't held. The importer checks the files
   against it:
   - a title declared with no `FINAL` ranking is an error (this catches Europeans MAG JR AA,
     never parsed);
   - a `FINAL` format with no final session is an error.
4. **A `rankStatus` on each result explains a blank rank.** Ranks stay exactly as printed.

   | Value | Meaning |
   |---|---|
   | `RANKED` | has a rank |
   | `INCOMPLETE` | a partial all-around, or a team short of counting scores |
   | `NOC_LIMIT` | missed out under two-per-country (or a final's per-country limit) |
   | `HORS_CONCOURS` | a guest or out-of-competition entry |
   | `DID_NOT_FINISH` | withdrew partway |
   | `UNPLACED` | the source prints no places (US Part 2 rows) |
5. **Q/R/NR only on `QUALIFYING` rankings.** On a `FINAL` ranking, NR becomes the `NOC_LIMIT`
   `rankStatus`.
6. **Teams become entities.** A `Team` has a name and an optional NOC. Its members aren't
   stored: they're the gymnasts with a score linked to any of its results (`TeamResultScore`).
   (A `TeamMember` table was proposed and dropped in step 1, since it would repeat the links.)
   - Today a team is just an NOC string on `TeamResult`, with its members implied by
     `Participant.noc`. That breaks for Europeans' `WG1`/`WG2` and for **mixed teams**.
   - A mixed team has MAG and WAG members, so its ranking ranks routines from sessions of both
     disciplines. That's why a ranking can link to more than one session, and why its discipline
     can be `MIXED`.
   - Mixed teams may need more modelling: line-ups, and whether the team counts across
     disciplines. Leave them open until we look at a book, such as the Youth Olympic Games.
7. **Session names on the site come from the rankings.** For example:

   | Session | Name |
   |---|---|
   | Worlds' C1 | "Qualification" |
   | SA Games' C1 | "Team and All-Around Final · Apparatus Qualification" |
   | Oceania's C1 | "Team and All-Around Final" |

   No session is called a final it wasn't. Done in step 5: the rule, and the slugs, are in
   [api-competition.md](../api/api-competition.md#names-and-slugs).

Apparatus standings inside a session stay on `Score` (`rank`, `qualificationRank`,
`qualificationResult`). An `APPARATUS` ranking is needed only where standings combine
sessions, as with the US two-day totals (today's `ApparatusResult`). Whether every apparatus
ranking should also become a `Ranking` row, for uniformity, is a later choice.

**Competition versus ranking.** A competition is something that *happened*: gymnasts
performed routines on a date, in front of judges. A ranking is an *ordering* of those routines'
results, by a rule and for a purpose. Scores and judges belong to competitions. Ranks, Q/R/NR
and standings belong to rankings. They need to be separate because they don't pair up one to
one:

| Case | Competitions | Rankings |
|---|---|---|
| Worlds C1 | 1 | 9: team, AA, six apparatus, plus vault's single list |
| SA Games C1 | 1 | team `FINAL`, AA `FINAL`, apparatus `QUALIFYING` and more |
| US combined all-around | 2 (Part 1, Part 2) | 1 |
| Mixed team qualification | 2 (MAG C1, WAG C1) | 1 |
| Worlds team final | 1 | 1 |

Only the finals pair up one to one, and that is the case today's model was built around.

### 7.3 Entity diagram (proposed)

As proposed for step 1, before v2; [data-model.md](../data-model.md) has the entities as they stand.
Bold relationships are new. `Event`, `Athlete`, `Club`, `Judge` and `ImportRun` are unchanged
and partly omitted.

```mermaid
erDiagram
    Event ||--o{ EventFormat : "declares"
    Event ||--o{ Competition : "holds"
    Event ||--o{ Participant : "enters"
    Event ||--o{ Ranking : "publishes"
    Event ||--o{ Team : "enters"
    Athlete ||--o{ Participant : "is"
    Club |o--o{ Participant : "represents"
    Competition ||--o{ Score : "contains"
    Competition ||--o{ Judge : "judged by"
    Participant ||--o{ Score : "performs"
    Ranking }o--|{ Competition : "ranks routines of"
    Ranking ||--o{ TeamResult : "orders"
    Ranking ||--o{ AllAroundResult : "orders"
    Ranking ||--o{ ApparatusResult : "orders"
    TeamResult ||--o{ TeamResultScore : "counts"
    Score ||--o{ TeamResultScore : "counted in"
    Team ||--o{ TeamResult : "placed in"
    Participant ||--o{ AllAroundResult : "placed in"
    Participant ||--o{ ApparatusResult : "placed in"

    EventFormat {
        enum discipline "MAG, WAG or MIX"
        enum ageCategory
        enum teamDecidedIn "C1, FINAL, NONE"
        enum allAroundDecidedIn "C1, FINAL, NONE"
        enum apparatusDecidedIn "C1, FINAL, NONE"
    }
    Competition {
        enum ageCategory
        enum discipline "MAG, WAG or MIX"
        enum type "C1, C2, C3, C4"
        enum apparatus "C3 only"
        int round "elimination round"
        int part "days added together"
        date date
    }
    Ranking {
        enum discipline "MAG, WAG or MIX"
        enum ageCategory
        enum type "TEAM, AA, APPARATUS"
        enum apparatus "APPARATUS only"
        enum purpose "QUALIFYING, FINAL, INFORMATIONAL"
    }
    Team {
        string name
        string noc "optional"
    }
    Score {
        enum apparatus
        decimal totalScore
    }
    TeamResultScore {
        bigint team_result_id FK
        bigint score_id FK
        enum role "COUNTING or DROPPED"
    }
    TeamResult {
        decimal totalScore
        int rank
        enum rankStatus
        enum qualificationResult "QUALIFYING only"
    }
    AllAroundResult {
        decimal totalScore
        int rank
        enum rankStatus
        enum qualificationResult "QUALIFYING only"
    }
    ApparatusResult {
        enum apparatus
        decimal totalScore
        int rank
        enum rankStatus
    }
    Participant {
        string bibNumber
        string noc
        enum entryStatus
    }
```

**How to read the lines.** Each line joins two entities. The marks at each end say how many of
the entity at *that* end go with one of the other.

| Mark | Meaning |
|---|---|
| `\|\|` | exactly one |
| `\|o` / `o\|` | zero or one |
| `\|{` / `}\|` | one or more |
| `o{` / `}o` | zero or more |

For example:

- `Event ||--o{ Competition`: one event holds zero or more competitions, and each competition
  belongs to exactly one event.
- `Ranking }o--|{ Competition`: a ranking ranks the routines of one or more competitions (two
  for a mixed team), and a competition can be ranked by zero or more rankings.

**Which table holds which row.** These are the rows for one apparatus in a qualification
(Worlds MAG C1, floor, 100 gymnasts), under §7.6 decision 4:

| Table | Rows | One row is |
|---|---|---|
| `Score` | 100 | one gymnast's routine: D, E, penalties, total (for vault, both vaults) |
| `Ranking` | 1 | "C1 floor, `QUALIFYING`" |
| `ApparatusResult` | 100 | one gymnast's place in that ranking: rank, rankStatus, Q/R/NR, total |

The all-around works the same way already: `Score` holds the routines, and `AllAroundResult`
holds each gymnast's place in the all-around ranking. "One extra row per score" means the
`ApparatusResult` row. `Score` doesn't change in number.

### 7.4 The models as competitions and rankings

| Model | Example | Competitions | Rankings |
|---|---|---|---|
| A | Worlds | C1, C4, C2, C3×n | C1: team and AA `QUALIFYING`. C4: team `FINAL`. C2: AA `FINAL` |
| C | Asian Games | C1, C4, C3×n | C1: team `QUALIFYING`, **AA `FINAL`**. C4: team `FINAL` |
| D | Commonwealth | C1, C2, C3×n | C1: **team `FINAL`**, AA `QUALIFYING`. C2: AA `FINAL` |
| E | SA Games, African | C1, C3×n | C1: **team `FINAL`, AA `FINAL`** |
| E | Asian Championships | C1, C3×n | C1: team and AA `FINAL` only; the printed qualifying rankings aren't stored (§7.6) |
| F | Oceania | C1 | C1: team `FINAL`, AA `FINAL` |
| G | US | C1 part 1, C1 part 2 | C1 parts: AA per day, `INFORMATIONAL`. Both parts: AA `FINAL`, apparatus `FINAL` (combined; until v2, a whole `C1` held them) |
| H | World Cups | C1, C3×n | none beyond the scores' own ranks |
| I | West Asia | C1 | C1: AA `FINAL`, apparatus `FINAL` (the scores' own ranks), each two per country: the third compatriot `NOC_LIMIT` |

### 7.5 Files

- **`SUMMARY-*` files become `RANKING-*`.** `RANKING-QUAL-<X>` and `RANKING-FINAL-<X>` map to
  `QUALIFYING` and `FINAL` rankings. On a FINAL ranking file, the competition column (today
  `Round`) names the competition whose routines it ranks, which replaces `Scores Round`.
- **Competition codes in files.** `SCORES-QUAL-*`, `-AA-*`, `-EVENT-*` and `-TEAM-*` become
  `SCORES-C1-*`, `-C2-*`, `-C3-*` and `-C4-*`.
- **A new `Rank Status` column.** It's blank when the row is ranked.
- **`EVENT.csv`** gains `Team Format`, `AA Format` and `Apparatus Format`.
- **A `Team` column** (team name) on summaries and scores. It's needed only where a team isn't
  simply the NOC, such as mixed teams. (Moved to step 6: every team so far, `WG1`/`WG2` and
  each YOG mixed team included, is one NOC.)
- **A `Purpose` column** on ranking files (added in step 2), so a file states its own context:
  `QUALIFYING`, `FINAL`, or `INFORMATIONAL` on a split competition's part rows.
- **Re-shaping existing files:**
  - title-deciding `SUMMARY-QUAL-*` become `RANKING-FINAL-*` with competition `C1` (African,
    Pan Ams, Europeans, Commonwealth, Mediterranean Games, CAC Games);
  - Oceania and US `AA` become `C1`;
  - `QUAL`, `AA`, `EVENT` and `TEAM` become `C1`–`C4` everywhere.

### 7.6 Decisions and open questions

Decided:

1. **The `Ranking` entity.** Yes.
2. **Format values.** `C1` / `FINAL` / `NONE`.
3. **One ranking per title and purpose.** Where a book prints a qualifying ranking and a final
   ranking over the same routines for a title Competition I decided (Asian Championships),
   only the `FINAL` ranking is stored.
   - It holds the whole field, as the Asian Games and SA Games summaries do.
   - Athletes the book marked `NR` get the `NOC_LIMIT` `rankStatus`.
   - The Q/R/NR markers are dropped, since they qualified no one to a later round.

4. **Places outside the final ranking.** Where the final ranking printed fewer places than the
   field (Asian Championships: 24 athletes, 8 teams), the rest are unranked with `UNPLACED`.
   Places from the qualifying ranking aren't borrowed.
5. **Apparatus rankings are rankings.** Every set of standings has the same shape: a `Ranking` with
   result rows (`TeamResult`, `AllAroundResult`, `ApparatusResult`).
   - `Score` keeps only the routine values.
   - Its `rank`, `qualificationRank` and `qualificationResult` move to `ApparatusResult`.

   The previous wording, kept for reference: Today an apparatus's standings are kept on the scores themselves:
   - an apparatus final's places are `Score.rank` in the EVENT session;
   - a qualification's per-apparatus places, the vault two-vault ranking and the Q/R/NR
     markers are `Score.rank`, `Score.qualificationRank` and `Score.qualificationResult`.

   Team and all-around standings are separate rows (`TeamResult`, `AllAroundResult`), because
   they sum several scores. The question is whether apparatus standings should also become
   `Ranking` + `ApparatusResult` rows, so that every set of standings has the same shape:
   - **For:**
     - one way to ask "who won what, and where was it decided";
     - a `rankStatus` on apparatus results (`NOC_LIMIT` for apparatus two-per-country, now an
       `NR` marker on a score);
     - the vault qualifying ranking stops needing its own `qualificationRank` column.
   - **Against:** one extra row per score in every session, repeating the score's total. The
     scores would then hold only routine values.

   Recommend making them rankings, for uniformity, unless the duplication bothers you.
6. **Vault's two lists are two rankings.** In qualification, the same vault scores are ranked
   twice:
   - the single-vault list (first vault, which counts for the all-around), `INFORMATIONAL`,
     with every vaulter;
   - the two-vault list (the average), `QUALIFYING` with Q/R/NR, only for those who did two
     vaults.

   Each is written only when the book prints it. This keeps both ranks that today sit on the
   score row (`rank`, `qualificationRank`).

7. **Terminology** (§9).

8. **Mixed teams** are modelled in §8.

Decided in step 3:

9. **Unranked rows below a printed top** (Asian Games, South American Games: 24 ranked, two per
   country): `NOC_LIMIT` when two compatriots are ranked and the total beats the lowest ranked
   total, otherwise `UNPLACED`.
10. **An entry who started no apparatus** but is listed in an all-around ranking (Worlds MAG,
    Commonwealth MAG, Pan Ams WAG JR, Asian Championships MAG JR): `INCOMPLETE`.

Decided after step 6:

11. **Europeans MAG SR all-around.** The title exists and Competition I decided it: the book's
    medallists (gold KOVTUN Illia, CRO) are dated on qualification day, but the senior book prints
    no all-around ranking, only the three medallists. The AA format is `C1`, and the `FINAL`
    ranking of `C1` is computed from the C1 scores, the one exception to ranks copied as printed:
    - its rows are the 81 gymnasts with all six apparatus, each apparatus total the C1 score (the
      first vault on vault), ranked by their sum;
    - the sums put the printed medallists first, second and third (82.833, 82.832, 81.899);
    - the one tie, 77.798, is broken on the higher execution total (CASSAM CHENAI 28th, SPONEVIK
      29th), as `TIE_BREAK` corrections.

## 8. Mixed teams (Youth Olympic Games, Dakar 2026)

[mixed-teams.md](../mixed-teams.md) states the current requirements for mixed teams, and it takes precedence where
the two documents differ. This section records how each meet was first analyzed and is stored today.

Source: `data/2026/2026-YOUTH-OLYMPIC-GAMES/18178-ResultsbookMedia.pdf` (123 pages, FIG
layout). The format is on pages 3–6, the mixed team on pages 103–119. Rules:
[Rules for the Youth Olympic Games 2026](https://www.gymnastics.sport/publicdir/rules/files/en_1.7%20-%20Rules%20for%20the%20Youth%20Olympic%20Games%202026.pdf).

### 8.1 How the YOG ran

**MAG and WAG.** These follow model A without apparatus finals. The book says "the apparatus
finals have been replaced by team finals and a Mixed Team event".

| Day | Competition |
|---|---|
| 7 Nov (men), 8 Nov (women) | C1 |
| 9 Nov | Team final (C4): top 8 teams, three a team, two counting per apparatus |
| 10 Nov | All-around final (C2): top 18 |

Format: team `FINAL`, AA `FINAL`, apparatus `NONE`.

**Mixed team.** One NOC is one mixed team.

- **Qualification has no routines of its own.** A ranking (pages 104–109) is built from the MAG
  and WAG C1 routines:
  - only MAG FX, PB, HB and WAG UB, BB, FX count;
  - each NOC counts its best single score per apparatus;
  - each apparatus total carries a printed rank in parentheses;
  - the top 12 are marked Q;
  - an NOC without a full set is `DNF` and unranked.

  It lists every gymnast the NOC entered (CHN: three women, three men).
- **The final is three rounds on 11 Nov.** Each round is its own competition with its own
  routines, start list and results (`QFNL`, `SFNL`, `FNL` in the footers). One judges
  assignment covers all three.
  - In each round a pair (one man, one woman) does one apparatus each, and the team total is
    the sum of the two scores.
  - Scores reset each round. Rounds 1 and 2 mark Q for the top 8 and top 4.
  - Round 1 prints places 9–12 for the teams it eliminates, and round 2 prints places 5–8.
  - Round 3 decides the medals.
  - Both members can't do FX in the same round. Each gymnast uses all three of their apparatus
    across the final (round 3 prints `CR-1`/`CR-2`, "completed in round 1/2", for the rest).
- **Medallists are the counting gymnasts plus the final pair** (page 7).
  - CHN gold: CHEN Ziyan, XIE Guying, ZHONG Qi, YANG Lanbin. These are the four whose scores
    counted in the mixed qualification. YANG and CHEN also made up the final pair.
  - LI Lezheng and ZHAO Ruiyang, entered but not counting, aren't medallists.
  - JPN's five medallists follow the same rule.

### 8.2 What fits the proposed model

| Need | How the model takes it |
|---|---|
| A ranking with no routines of its own, across two disciplines | `Ranking` (type `TEAM`, discipline `MIX`, purpose `QUALIFYING`) over the MAG C1 and WAG C1 competitions. This is the many-to-many from §7.3. |
| Final rounds | Each round is a `Competition` (type `C4`, discipline `MIX`). Rounds 1 and 2 have a `QUALIFYING` team ranking, round 3 a `FINAL` one. |
| A team that isn't one discipline | `Team`, with members derived from its score links (§7.2, point 6) |
| `DNF` NOCs in qualification | rank status `INCOMPLETE` |
| A title outside MAG and WAG | an `EventFormat` row for discipline `MIX`: team `FINAL`, AA `NONE`, apparatus `NONE` |

### 8.3 What the model needs added

1. **Discipline `MIX`** for `Competition`, `Ranking` and `EventFormat`. A score's own
   discipline comes from its athlete, since floor exists in both.
2. **`Competition.round`**: an elimination round (1, 2, 3) within one competition type, with
   scores reset.
   - It's not `part`. Parts are added together (US), while rounds eliminate.
   - The name frees up because `Round` becomes `type` (§9).
3. **A score's team role belongs to a ranking, not to the score.** The same C1 score can count
   for one ranking and be dropped by another. ZHAO Ruiyang's FX (13.666) counts for CHN's men's
   team (FX total 27.432 = YANG 13.766 + ZHAO 13.666). It's dropped from CHN's mixed team,
   which counts only YANG's best single score.
   - So `Score.teamScoreRole` (V8) moves to a new link, **`TeamResultScore`** (team result,
     score, role `COUNTING`/`DROPPED`).
   - This also gives the medallists: the members whose scores count in any of the team's
     rankings.
4. **Files.** A mixed prefix (e.g. `2026-YOUTH-OLYMPIC-GAMES-MIX-JR`) whose import uses the MAG
   and WAG prefixes' participants, so it's imported after them.
   - Its files need the discipline beside the apparatus, because floor appears twice: columns
     `MAG FX Total`, `WAG FX Total`, and scores files named by discipline and apparatus, or
     with a `Discipline` column.
   - The per-apparatus ranks in parentheses fit an `INFORMATIONAL` apparatus ranking within the
     team ranking, or can be left out.

### 8.4 Decisions and recommendations

Decided:

1. **Medallists are derived** from `TeamResultScore`, not stored.
2. **Mixed team members** are only the gymnasts who counted in qualification or competed in a
   final round.

3. **Final placings 5–12 stay where the book prints them.**
   - The round 3 `FINAL` ranking holds its 4 teams.
   - Places 5–8 stay in the round 2 ranking and places 9–12 in the round 1 ranking, both
     `QUALIFYING`, as printed.
   - The site shows the overall classification by reading back through the rounds: round 3's
     places, then the teams round 2 eliminated, then those round 1 eliminated. Every place
     shown is one the book printed; nothing is computed or stored twice.
4. **Per-apparatus ranks inside a team ranking aren't stored.**
   - The mixed qualification prints each NOC's place on each apparatus in parentheses, e.g.
     CHN "(1) 13.766" on men's floor.
   - For men's PB and HB it prints `(0)` for every NOC, which is clearly a printing fault. The
     right values are printed nowhere, so a correction would have to compute them.
   - Regular team rankings print the same parenthesised ranks, and we already don't store them
     (`SUMMARY-*-TEAM` and `TeamResult` have no apparatus ranks).
   - Leaving them out for mixed teams too is consistent, and makes the fault irrelevant. The
     apparatus totals are still kept in the file and checked.

Decided in step 6:

5. **One event.** MAG, WAG and the mixed team share FIG event 18178: one event
   (`2026-youth-olympic-games`) with three divisions, each EVENT.csv row dated by its own days.
6. **Files**: the mixed slice's scores files name the discipline beside the apparatus
   (`SCORES-C4-MAG-FX`, `SCORES-C4-WAG-FX`), with a `Round` column; its ranking files use `MAG FX Total`
   … `WAG FX Total` (import-file-model.md, Mixed team).
7. **The qualification is a page of its own** in the MIX division ("Qualification"), a ranking with no
   competition: `GET /api/rankings/{id}/results` (api-ranking.md).
8. **A tie for a mixed team's best score counts both**: GER men's floor (CSUKA and MIHAI, 12.366).
   The team's apparatus total shown is then the best counting score, not the sum.
9. **Mixed judges keep their panel's discipline** (`CompetitionJudge.discipline`): the men's and women's
   floor panels judge the same competition. The one finals sheet is recorded against each round.

### 8.5 As implemented

| Need (§8.3) | Where |
|---|---|
| Discipline `MIX` | `EventDivision` (team `FINAL`, AA and apparatus `NONE`), whose competitions, rankings and teams are the mixed team's |
| Mixed team members | a `DivisionEntrant` of the MIX division for each gymnast whose score the team uses, on the NOC's team (`DivisionEntrant.team`); their final-round scores belong to it |
| `Competition.round` | `C4` rounds 1–3 on 11 November; rounds 1–2 `QUALIFYING` (Q), round 3 `FINAL` |
| `TeamResultScore` | qualification: only each NOC's best score per apparatus, linked as counting; rounds: the pair's two scores |
| Files | above, and no `PARTICIPANTS`: the gymnasts are the MAG and WAG entries, so the mixed manifest imports after theirs, and replacing either deletes it (import-process.md). A meet that is only a mixed team has its own `PARTICIPANTS` (§8.6) |

### 8.6 A meet that is only a mixed team (American Cup, Las Vegas 2026)

The 2026 American Cup (`data/2026/2026-AMERICAN-CUP/`, §5.26 of the parsing doc) has no individual
competition. Eight NOCs' mixed teams compete in three elimination rounds on 7 March: 8 teams, then 6,
then 4, scores reset each round. In each round a team puts up two men and two women, one routine
each, on the men's floor, parallel bars and high bar and the women's bars, beam and floor; its total
is the sum of the four. Rounds 1 and 2 print Q on the top 6 and top 4, and places 7–8 and 5–6 for
the teams they eliminate. Each gymnast does up to three routines (the selection pages plan one per
round).

Stored as the YOG mixed final without its qualification (agreed with the user):

- **MIX SR**: `C4` rounds 1–3, rounds 1 and 2 `QUALIFYING` (Q), round 3 `FINAL`; format team `FINAL`,
  AA and apparatus `NONE`. There is no `RANKING-QUAL-TEAM` of `C1`, as there is no Competition I.
- **Its gymnasts**: the MIX slice's own `PARTICIPANTS` (the Gym Roster), each row with the gymnast's
  discipline, `MAG` or `WAG`. There are no MAG or WAG slices: until the v2 migration (December 2026) the
  MAG and WAG prefixes held only the entry lists, as empty divisions. Gymnasts entered but never put
  up (BRA's PAES, planned for rounds 2 and 3, after BRA was out) are entrants with no results, and
  are on their team through the file's `Team` column.
- **Members and medallists**: the roster's gymnasts. Every member of the three medalling teams
  competed. The Medal Winners page lists exactly these (CHN and USA six each, JPN four).
- **One gymnast per discipline's apparatus per team per round**, which the importer needs to link
  each apparatus total to its score; the parser checks it.

### 8.7 A mixed team's own qualification, and a final in matches (DTB Mixed Cup, Stuttgart 2026)

The 2026 DTB Pokal Stuttgart Mixed Cup (`data/2026/2026-DTB-POKAL-MIXED-CUP/`, §5.28 of the parsing
doc), all on 21 March: four NOCs' teams of three men and three women. A qualification in three
rotations, each team choosing three men's and three women's apparatus and putting up two gymnasts on
each, both scores counting. Then the top two meet in the Gold Final and the third and fourth in the
Bronze Final, held side by side, each team on one men's and one women's apparatus, two gymnasts each,
both counting.

Stored as (agreed with the user):

- **MIX SR** only, with its own `PARTICIPANTS`, as at the American Cup (§8.6); format team `FINAL`, AA
  and apparatus `NONE`.
- **`C1`**, the qualification, with routines of its own (unlike the YOG's, a ranking of the MAG and WAG
  Competition I): `RANKING-QUAL-TEAM` of it, every team `Q` (each went on to a match).
- **`C4` match 1 "Gold Final" and match 2 "Bronze Final"** (`Competition.match`, `name`), placed
  together by one `FINAL` ranking of both: GER 1, SUI 2 from the Gold Final, AUS 3, CAN 4 from the
  Bronze Final, which the book ranks 1 and 2 (`RANK` corrections, `Rank Basis` `ADJUSTED`). The ranking has no page of its
  own: each match's page lists its two teams at their places in it, and the Bronze Final's medallist is
  AUS alone.
- **Every score `COUNTING`**, stated in the files (`Team Role`): the importer's rule for mixed teams
  without stated roles, the best single score, doesn't fit a pair.
- **No apparatus placings**: the book ranks each apparatus, but a ranking has no discipline, so the
  men's and women's floor would be ranked together (data-model.md §8).

### 8.8 Summed rounds with a doubled score, then a knockout (Swiss Cup Zürich 2026)

The 2026 Swiss Cup Zürich (`data/2026/2026-SWISS-CUP/`, §5.31 of the parsing doc; the meet's
[competition rules](https://www.gymnastics.sport/asset.php?id=fidb_22266)), all on 7 November: five
NOCs' teams of two men and two women.

- **Preliminary rounds 1–3**, summed, in one session (16:10): round 1 one man and one woman a team, round
  2 the other two, round 3 one of each again, each on an apparatus of their choice (women only on vault
  in round 1, men only in round 2). Each team may press a buzzer before one routine, which then counts
  twice. The winner goes to the semi-finals, 2nd–5th to the knockout.
- **Knockout** (2 v 5, 3 v 4), the two gymnasts who didn't do round 3; **semi-finals**, three teams, one
  man and one woman; **final**, two teams, all four gymnasts. Scores reset each round.
- **Every vault is two vaults**, averaged (WAG adds 0.2 for two vaults), and the team counts the average.

Stored as (agreed with the user):

- **MIX SR** only, with its own `PARTICIPANTS`, as at the DTB (§8.7); format team `FINAL`, AA and
  apparatus `NONE`.
- **`C1` "Preliminary Rounds"**, one competition: its rounds are rotations, not parts (data-model.md §6).
  `RANKING-QUAL-TEAM` of it, all five `Q`: the book prints `Q` (to the semi-finals) and `*` (to the
  knockout), and every team went on.
- **`C4` round 1, matches 1 "Knockout Round 2 vs 5" and 2 "Knockout Round 3 vs 4"**, each with a
  `QUALIFYING` ranking of its own, 1–2 as the book prints (FRA 1, CHN 2; GER 1, USA 2). They decide only
  who goes on, so they are not ranked together as the DTB's finals are ([mixed-teams.md](../mixed-teams.md#41-ranks)).
  The rules use the knockout's best score to set the semi-finals' order.
- **`C4` round 2 "Semi-finals"** (`QUALIFYING`, FRA and GER `Q`, SUI 3rd) and **round 3 "Final"**
  (`FINAL`, FRA 1, GER 2). Places 3–5 stay where those rounds give them (§8.4, decision 3): the final's
  page lists SUI 3rd from the semi-finals, then USA and CHN with no place from the knockout, by total. No
  bronze is stored.
- **The buzzer and the vault average as counted scores** (`TeamResultScore.countedScore`, data-model.md
  §5.5; the archived mixed-team decisions chose it over a weight): each such score states what it added
  to the team's total (`Counted Score`: LANGENEGGER's vault 13.800, doubled, 27.600; every two-vault
  result), and the apparatus totals add those. Every score `COUNTING`.
- **No apparatus placings**, as at the DTB.

## 9. Terminology

Decided, and in use since the model change (data model v2, December 2026). Sections 1–6 describe
the model before it and keep its terms.

### 9.1 Competitions

FIG's Technical Regulations number a meet's competitions I to IV:

| Code | FIG name | What it is | Today |
|---|---|---|---|
| `C1` | Competition I | The competition every entrant takes part in. It may qualify to the finals, decide titles itself, or both. Usually called "Qualification". | `QUAL` (or `AA` for Oceania, US) |
| `C2` | Competition II | The all-around final | `AA` |
| `C3` | Competition III | The apparatus finals, one competition per apparatus | `EVENT` |
| `C4` | Competition IV | The team final | `TEAM` |

The site never shows these codes. It names a competition from the rankings it holds (§7.2,
point 7), for example "Qualification", "All-Around Final" or "Team and All-Around Final".

### 9.2 Glossary

| Term | Meaning | Replaces |
|---|---|---|
| **Event** | A meet: one entry on the calendar, such as the 2026 World Championships. FIG's word for it. | (kept) |
| **Apparatus** | Floor, pommel horse, vault and so on. "Event" is never used for an apparatus. | `Round.EVENT`, "event final" |
| **Competition** | Routines performed on a date, in front of judges: one of C1–C4, for one discipline and age category (and apparatus, for C3). | `Session` |
| **Competition type** | The `C1`–`C4` code. | `Round` |
| **Part** | A share of a competition held over several days and decided on the combined total (US Part 1, Part 2). | (kept) |
| **Round** | An elimination round within a competition, with scores reset each round (YOG mixed team final, rounds 1–3). | (new; the old `Round` is now the competition type) |
| **`MIX`** | The discipline of a mixed team's competitions, rankings and format: men and women together. | (new) |
| **Team result score** | How one score counts in one team result: `COUNTING` or `DROPPED`. | `Score.teamScoreRole` |
| **Score** | One gymnast's performance on one apparatus in one competition: a routine, or vault's two. | (kept) |
| **Ranking** | An ordering of one or more competitions' results by a rule, for a purpose. | standings held by `Session` |
| **Ranking type** | What is ranked: `TEAM`, `AA` or `APPARATUS` (+ apparatus). | |
| **Purpose** | What a ranking is for: `QUALIFYING` (picks who goes to a later competition; Q/R/NR), `FINAL` (final placings and medals), `INFORMATIONAL` (decides nothing). | |
| **Result** | One team's or gymnast's line in a ranking: `TeamResult`, `AllAroundResult`, `ApparatusResult`. | |
| **Rank status** | Why a result has or lacks a rank: `RANKED`, `INCOMPLETE`, `NOC_LIMIT`, `HORS_CONCOURS`, `DID_NOT_FINISH`, `UNPLACED`. | |
| **Event format** | For each event, discipline and age category, which competition decided each title: team, all-around and apparatus, each `C1`, `FINAL` or `NONE`. | |
| **Team** | A group of participants ranked together. Usually one NOC's team, but not always (mixed teams, `WG1`/`WG2`). | the NOC on `TeamResult` |
| **`SCORES-<code>-<apparatus>`** | Import file of one competition's scores, e.g. `SCORES-C3-FX`. | `SCORES-QUAL/AA/EVENT/TEAM-*` |
| **`RANKING-<QUAL\|FINAL>-<type>`** | Import file of one ranking. | `SUMMARY-*` |
