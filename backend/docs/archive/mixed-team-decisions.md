# Mixed team competitions: rules and model decisions

> **Archived.** These proposals were superseded by the [data design review](data-design-review.md),
> whose decisions [data-model.md](../data-model.md) implements (an integer `match` with a `name`,
> `countedScore` instead of a weight, and `team`). Kept for the rules comparison, the format-sheet
> idea and the links to each mixed meet's rules, for parsing the DTB Mixed Cup and Swiss Cup.

Proposed 2026-12-01. Mixed team meets are run differently at every event, so before parsing
more we record how each meet was run and extend the model with additive pieces that leave MAG,
WAG and the two mixed meets already parsed (YOG, American Cup) unchanged. Background:
[competition-models.md §8](../competition-models.md#8-mixed-teams-youth-olympic-games-dakar-2026).

## What World Gymnastics' rules say

The [2027 Technical Regulations](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202027.pdf)
(Section 2, v1.1, June 2026) add a Mixed Team Final to the Olympic programme and, optionally, to
the team World Championships. The 2026 edition has no mixed team. The American Cup 2026 ran the
2027 final a year early. The YOG ran its own version, and invitationals write their own rules.

| Rule | TR 2027: Worlds, Olympics (Art. 5.1.6, 5.1.7.5, 7.1.4, 7.2.4) | YOG 2026 (Rules §7.4) | American Cup 2026 (directives) |
| --- | --- | --- | --- |
| Eligible | NFs with ≥ 2 men and ≥ 2 women in Qualifications | NOCs with ≥ 1 man and ≥ 1 woman | 8 invited teams, 2–3 per gender |
| Qualification | From Competition I: the **two best** scores per apparatus (men FX PB HB, women UB BB FX) | From Competition I: the **best single** score per apparatus | None |
| Final field | 8 → 6 → 4 | 12 → 8 → 4 | 8 → 6 → 4 |
| Up each round | 2 men + 2 women, from up to 3 + 3 | 1 man + 1 woman, the same pair every round | 2 + 2 (as printed) |
| Apparatus | Each used exactly twice across the rounds; no gymnast twice on one apparatus | Each gymnast a different apparatus each round | "Each apparatus must be used across three rounds" |
| Scores between rounds | Reset | Reset | Reset ("new life each round") |
| Ties | Sum of the 3, then 2, then 1 best apparatus scores; then E; then D; else shared | As TR | Not stated |
| Medals | The final's members and those whose scores counted in qualification | The same | Not stated |

What this means for us: Worlds 2027 qualification will sum **two** scores per apparatus. Our
importer links only a team's single best score per apparatus (the YOG rule), so it would mis-link
every team.

## How mixed meets differ

Each box is one competition; arrows show who goes on. Highlighted: stages today's model can't store.

```mermaid
flowchart LR
    subgraph YOG["YOG 2026 · Worlds 2027 (TR)"]
        direction LR
        Y0["Qualification<br/>MAG + WAG C1"] --> Y1["Round 1<br/>YOG 12 · TR 8"] --> Y2["Round 2<br/>YOG 8 · TR 6"] --> Y3["Round 3<br/>4 · medals"]
    end
    subgraph AC["American Cup 2026 (TR format, no qualification)"]
        direction LR
        A1["Round 1<br/>8 teams"] --> A2["Round 2<br/>6 teams"] --> A3["Round 3<br/>4 · medals"]
    end
    subgraph DTB["DTB Mixed Cup 2026"]
        direction LR
        D0["Rotations 1–3<br/>all scores sum"] -- "1st–2nd" --> DG["Gold final<br/>places 1–2"]
        D0 -- "3rd–4th" --> DB["Bronze final<br/>places 3–4"]
    end
    subgraph SW["Swiss Cup 2026"]
        direction LR
        S0["Rounds 1–3<br/>summed, one ×2"] -- "1st" --> SS["Semi-final<br/>3 teams"]
        S0 -- "2nd–5th" --> SK["Knockout<br/>2 v 5 · 3 v 4"] -- "best match" --> SS
        SS --> SF["Final<br/>2 · medals"]
    end
    classDef gap fill:#e7f1fb,stroke:#2f6fb3,stroke-width:2px
    class D0,DG,DB,S0,SK gap
```

The YOG and the TR 2027 final (which the American Cup ran) are the shapes we store today, except
TR 2027's two-best qualification. DTB's side-by-side finals and the Swiss Cup's summed rounds,
doubled score and knockout are not: decisions 1–4 below.

## Rule: record how the meet was run

Every mixed meet gets a format sheet, filled from its directives or rules before its parser is
written and checked against the book. The parser reads it; nothing about a meet's rules is
hard-coded.

| Question | Values | American Cup 2026 |
| --- | --- | --- |
| Where are the gymnasts entered? | MAG/WAG entry lists, or the mixed slice's own | MAG/WAG entry lists |
| Team = | one NOC, or a named team (`SUI 2`) | one NOC |
| Team size | men + women | up to 3 + 3 |
| Apparatus used | each discipline's list | MAG FX PB HB, WAG UB BB FX |
| Stages, in order | name, competition, rounds or parts | C4 rounds 1–3 |
| Per stage: who is up | gymnasts per discipline, routines each | 2 + 2, one routine each |
| Per stage: how an apparatus total is made | best one, sum of all, best n of m, joker ×2 | the one score (one gymnast per apparatus) |
| Per stage: scores carried or reset | carried (parts) or reset (rounds) | reset |
| Per stage: who goes on | top n, bracket (gold/bronze), repechage | top 6, then top 4 |
| Vault | one vault, or average of two | not used |
| Tie-break | as printed, rule from the directives | printed ranks kept (ESP and MEX, 50.150) |
| Source | directives, rules, book page | FIG directives, book pp. 2, 21–23 |

The sheet lives in the parsing doc beside the meet's §5 section, and its answers drive the checks:
a book that disagrees with its sheet stops the parser.

## Decisions

Seven choices, each additive: a new value or optional column whose default is today's behaviour,
so MAG, WAG, the YOG and the American Cup files import unchanged.

| # | Question | Example that forces it | Recommendation | Change | Decision |
| --- | --- | --- | --- | --- | --- |
| 1 | How does a team's apparatus total count? | TR 2027 qualification: two best. DTB: all 2 men summed (GER floor 24.150 = 11.850 + 12.300). YOG: best one | The parser writes each score's `Team Role` (`COUNTING` / `DROPPED`), as MAG/WAG files already can; the importer checks the sums. Show the sum, not the max | Importer and API: mixed uses stated roles; today's best-one rule stays the default when no roles are given | Proposed |
| 2 | How is a score that counts double stored? | Swiss Cup buzzer: SUI round 2 40.450 = 12.850 + 2 × 13.800 | Optional `Team Weight` on SCORES (default 1) → `TeamResultScore.weight` | New column and field, default 1 | Proposed |
| 3 | Can a mixed `C1` hold its own routines? | DTB and Swiss Cup: the first competition is mixed, not built from MAG/WAG | Yes. A mixed ranking of `C1` reads the MAG and WAG `C1` only when the mixed slice has no `C1` scores (the YOG) | One rule in `ImportContext` | Proposed |
| 4 | How are stages that are neither summed parts nor reset rounds stored? | DTB gold and bronze finals side by side. Swiss Cup knockout: 2 v 5 and 3 v 4 | Summed rounds = `Part` (exists). Reset rounds = `Round` (exists). New optional `Match` (`GOLD`, `BRONZE`, `KO1`, `KO2`) for competitions held side by side | New nullable `Competition.match` and file column | Proposed |
| 5 | Where are a mixed-only meet's gymnasts entered? | American Cup: MAG/WAG slices hold only entry lists, showing as empty divisions | The mixed slice's own `PARTICIPANTS`, each row's `Discipline` MAG or WAG. MAG/WAG entry lists stay for meets that also hold MAG/WAG competitions (the YOG). Re-parse the American Cup | Importer: allow `PARTICIPANTS` in a mixed slice | Proposed |
| 6 | What is a team? | Swiss Cup rules: the organiser may form a team "of athletes of different nationalities" | Optional `Team` column (a name, default the NOC), added when a book first needs it | Deferred `Team` column; none in 2026 so far | Proposed |
| 7 | Which apparatus can a mixed team use? | DTB and Swiss Cup: all ten, two-vault averages at the Swiss Cup | Any apparatus of either discipline; the meet's format sheet lists the ones used | Parsers only: `common.APPARATUS['MIX']` becomes per meet | Proposed |

## Data model

The **new** lines are the three additions; each has a default that keeps today's files and data valid.

```mermaid
flowchart TB
    E["<b>Event · EventFormat</b><br/>one event; a format per division<br/>MIX: team FINAL, AA and apparatus NONE"]
    C["<b>Competition</b><br/>type C1–C4; part = summed stage<br/>round = reset stage<br/><b>new:</b> match GOLD, BRONZE, KO1, KO2"]
    S["<b>Score</b><br/>one routine: apparatus, D, E, total<br/>discipline from its athlete"]
    P["<b>Participant</b><br/>an athlete entered by bib<br/><b>new:</b> may be entered in the MIX slice"]
    R["<b>Ranking</b><br/>TEAM, QUALIFYING or FINAL<br/>ranks one or more competitions"]
    T["<b>TeamResult</b><br/>team (NOC), rank, total<br/>team name: deferred (decision 6)"]
    L["<b>TeamResultScore</b><br/>role COUNTING or DROPPED<br/>roles stated by the parser for MIX<br/><b>new:</b> weight, default 1 (×2 joker)"]
    E --> C
    C -- holds --> S
    P -- performed by --> S
    R -- ranks --> C
    R -- one per team --> T
    T --> L
    L -- links --> S
    classDef new fill:#e7f1fb,stroke:#2f6fb3,stroke-width:2px
    class C,P,L new
```

Everything else already exists: `Part` and `Round` (US Championships, YOG), rankings over several
competitions (the YOG qualification), stated team roles (MAG/WAG). A mixed meet's rules live in its
format sheet; the data records what happened.

## Worked examples

Every format seen so far fits the model with decisions 1–7; no meet needs anything else.

| Meet | Competitions (`type` · `Part` / `Round` / `Match`) | How a total counts (decision 1) | Rankings |
| --- | --- | --- | --- |
| YOG 2026 (imported) | Qualification: no routines, ranks MAG + WAG `C1` · `C4` rounds 1, 2, 3 | Qualification: best one per apparatus. Rounds: the pair's two scores | QUAL-TEAM of `C1` and rounds 1–2; FINAL-TEAM of round 3 |
| Worlds 2027 (TR 2027) | As the YOG | Qualification: **two best** per apparatus. Rounds: all four | As the YOG |
| American Cup 2026 (parsed) | `C4` rounds 1, 2, 3 | All four | QUAL-TEAM of rounds 1–2; FINAL-TEAM of round 3 |
| DTB Mixed Cup 2026 | `C1` (3 rotations, 4 MAG + 4 WAG apparatus) · `C4` match `GOLD`, `C4` match `BRONZE` | All: 2 men or 2 women per apparatus, summed | QUAL-TEAM of `C1` (seeds the finals); FINAL-TEAM of both matches (1–2 from gold, 3–4 from bronze) |
| Swiss Cup 2026 | `C1` parts 1, 2, 3 (summed) · `C4` round 1 matches `KO1` (2 v 5), `KO2` (3 v 4) · round 2 (semi-final, 3 teams) · round 3 (final, 2 teams) | All, one score per team ×2 in `C1` (decision 2) | QUAL-TEAM of `C1` (1st to the semi-final, 2nd–5th to the knockout) and of rounds 1–2; FINAL-TEAM of round 3 |

After the decisions, a team's members and medallists are still derived from its counting scores, as
the TR's awards rule asks: "all the gymnasts … who are members of the Mixed Team, as well as … the
team members who have contributed to the overall result in the Qualifications".

## Sources

- [Technical Regulations 2027](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202027.pdf), Section 2 v1.1 (June 2026): Art. 2.2.1.1, 5.1.6, 5.1.7.5, 7.1.4, 7.2.4; Section 1 awards
- [Technical Regulations 2026](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202026%20%28Mark-up%29.pdf): no mixed team event
- [Rules for the Youth Olympic Games 2026](https://www.gymnastics.sport/publicdir/rules/files/en_1.7%20-%20Rules%20for%20the%20Youth%20Olympic%20Games%202026.pdf) (10 March 2026): Mixed Team Event, §7.4
- [American Cup 2026 directives](https://www.gymnastics.sport/asset.php?id=fidb_21015): Event Format
- [DTB Pokal Mixed Cup 2026 directives](https://www.gymnastics.sport/asset.php?id=fidb_20937): Planned Competition Format
- [Swiss Cup Zürich 2026 competition rules](https://www.gymnastics.sport/asset.php?id=fidb_22266) (26 March 2026): §1–5
- Results books in `data/2026/`: 2026-AMERICAN-CUP, 2026-DTB-POKAL-MIXED-CUP, 2026-SWISS-CUP, 2026-YOUTH-OLYMPIC-GAMES
