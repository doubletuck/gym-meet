# Mixed teams

This document states how to record, store and display a mixed team competition. Every mixed meet sets its
own rules, so complete a [format sheet](#2-format-sheet) before you write a parser.

These are requirements, and the application does not meet all of them yet.
[Section 7](#7-gaps-in-the-application) lists the gaps. The [data model](data-model.md) defines the entities,
and the [import file model](import-file-model.md#mixed-team-mix) defines the columns.

## 1. Terms

| Term | Meaning |
|---|---|
| Mixed team | Men and women ranked together as one team. It usually represents one NOC. |
| Mixed division | The `EventDivision` with discipline `MIX`, which holds the mixed teams and their competitions and rankings. |
| Stage | A step of the meet as its rules describe it, such as qualification, knockout or final. |
| Part | A share of a competition held on a separate day. Scores are added across parts. |
| Round | A step of an elimination. Scores reset, and fewer teams take part each time. |
| Match | One of several contests held side by side, each with different teams. |
| Rotation | A share of a competition held within one session. Scores are added across rotations. |
| Member | A gymnast designated for a mixed team. |
| Contributor | A member with a counting score. |
| Counting score | A score that contributes to a team's total. |
| Counted score | What a counting score added to the total, when that differs from the score itself. |
| Book | The published results book. |

## 2. Format sheet

Complete a format sheet for each mixed meet before you write its parser:

1. Find the meet's directives or competition rules. FIG's event page usually links to them.
2. Answer every question in the two tables below. Write "Not stated" when no source gives an answer.
3. Compare the answers with the book, and note any disagreement.
4. Ask the user to confirm the sheet.
5. Add the sheet and its expected results to [section 8](#8-meets).

Answer these questions once for the meet:

| Question | Possible answers |
|---|---|
| Which sources give the rules? | Directives, competition rules, book pages |
| Where are the gymnasts entered? | The meet's MAG and WAG entry lists, or a mixed entry list |
| Where are each team's members listed? | A mixed roster or entry list, or not printed |
| What is a team? | One NOC, or a named team |
| How large is a team? | Number of men and women |
| Which apparatus can be used? | A list for the men and a list for the women |
| How is vault scored? | One vault, the average of two, or not used |
| How are ties broken? | The published rule |
| Who receives medals? | The places that receive one, and the gymnasts included |

Answer these questions for each stage, in the order the stages are held:

| Question | Possible answers |
|---|---|
| What does the book call the stage? | The printed name |
| Which teams take part? | Number of teams, and how they are paired in matches |
| Who competes for each team? | Number of men and women, and routines each |
| Which scores count? | The best one per apparatus, the best two, or all |
| Does any score count differently? | A doubled score, or none |
| Do scores carry over from the previous stage? | Carried over, or reset |
| Who goes on, and to which stage? | The top teams, or the winner of each match |
| Which places does the stage decide? | Final places, places for the eliminated teams, or none |

## 3. Store the stages

Answer these questions for each stage to choose its competitions:

1. Does the stage have routines of its own? If it only ranks scores from the men's and women's
   Competition I, store a ranking of those competitions and no new competition.
2. Is it the first stage, open to every team? If so, store it as `C1`. Store later stages as `C4`. A meet
   that starts directly with elimination rounds has no `C1`.
3. Are scores added across several shares of the stage? Use a `part` for each share held on a separate day.
   Shares held in one session are rotations, so store one competition and record the rotation of each routine
   when the book prints it.
4. Does the stage decide which teams go on to another `C4` stage, with scores reset? Give each of these
   stages a `round`, including the last one.
5. Are contests held side by side with different teams? Give each contest a `match`. A round can hold matches.

When the book prints a name for a stage or match, write it in `Competition Name`. Write each rotation as a
number in the `Rotation` column of `SCORES`, and leave it blank when a competition has only one rotation.

## 4. Store the rankings

Each team ranking has one purpose:

| Stage | Ranking | Purpose |
|---|---|---|
| Qualification, or any round before the last | One ranking of the stage | `QUALIFYING` |
| Matches that decide who goes on | One ranking per match | `QUALIFYING` |
| Last round | One ranking of the round | `FINAL` |
| Matches that decide final places | One ranking of all the matches | `FINAL` |

### 4.1 Ranks

Store the rank that the book prints. Do not recalculate a printed rank, and do not resolve a tie that the book
leaves shared.

There are two exceptions:

- A stage may have [no printed ranking](#45-rankings-that-the-book-does-not-print), so you must calculate one.
- When matches decide consecutive final places, store those places even if the book ranks each match from 1.
  For example, the winner of a bronze final is 3rd, not 1st. Record each changed rank in `CORRECTIONS.csv`,
  and write `ADJUSTED` as the ranking's `Rank Basis`.

The second exception does not apply to matches that only decide who goes on. The Swiss Cup's knockout sends two
winners to the semi-finals and gives the losers no place, so each match keeps its ranks of 1 and 2:

| Competition | Round | Match | Purpose | Rank | NOC Code | Total | Qualification |
|---|---|---|---|---|---|---|---|
| C4 | 1 | 1 | QUALIFYING | 1 | FRA | 27.450 | Q |
| C4 | 1 | 1 | QUALIFYING | 2 | CHN | 24.850 | |
| C4 | 1 | 2 | QUALIFYING | 1 | GER | 27.375 | Q |
| C4 | 1 | 2 | QUALIFYING | 2 | USA | 26.600 | |

### 4.2 Counting scores

State a `Team Role` for every score in the mixed team's `SCORES` files when more than one of a team's scores can
count on an apparatus. Without stated roles, the importer counts only the team's best score on each apparatus.

Write a `Counted Score` when a score adds something other than its routine score to the total. This applies
to a doubled score and to a result from two vaults. For example, a vault result of 13.800 that counts twice
has a `Counted Score` of 27.600.

### 4.3 Members and medallists

A member is a gymnast designated for the team, whether or not they competed. Use the first of these sources that
the meet has:

1. The mixed entry list or team roster that the book prints. Every gymnast listed for a team is a member. A
   gymnast marked as a reserve or as withdrawn keeps that entry status.
2. The counting scores, when the book has no mixed roster. Only gymnasts with a counting score are members.

Write each listed gymnast's team in the `Team` column of `PARTICIPANTS`. The importer then adds them to the team
even if they never compete.

The MAG and WAG entry lists of a larger meet are not a mixed roster, because they do not say who was designated
for the mixed team. The 2026 Youth Olympic Games therefore use the second source.

A contributor is a member with a counting score. A member can have none because the team was eliminated before
their turn. For example, Diogo Paes was on BRA's roster for the 2026 American Cup and was planned for later
rounds, but BRA went out in round 1.

The medallists are the members of the teams that win a medal. Compare them with the book's list of medallists
or the meet's rules, and ask the user if they differ. Medals go to the top three places of the `FINAL` ranking.
If that ranking has only two teams, the meet has no bronze medal.

### 4.4 Where a team goes next

Record the stage that each team goes on to, as well as its `Q`. Teams from one ranking can go to different
stages. In the Swiss Cup's preliminary rounds, the book marks SUI with `Q` for the semi-finals and the other four
teams with `*` for the knockout. In the DTB Mixed Cup's qualification, the top two teams go to the Gold Final and
the other two to the Bronze Final.

Write the stage in the `Next Round` and `Next Match` columns of `RANKING-QUAL-TEAM`. For example, the Swiss
Cup's FRA goes from the preliminary rounds to round 1, match 1, and SUI goes straight to round 2:

| Competition | Rank | NOC Code | Qualification | Next Round | Next Match |
|---|---|---|---|---|---|
| C1 | 1 | SUI | Q | 2 | |
| C1 | 2 | FRA | Q | 1 | 1 |

### 4.5 Rankings that the book does not print

When the book prints a stage's scores but no team ranking, calculate the ranking from the meet's rules:

1. Confirm that the format sheet says which scores count and how ties are broken, and that the book prints
   every score needed. If anything is missing, ask the user.
2. Add each team's counting scores, and rank the teams by their totals.
3. Break ties with the published rule. If that rule needs information the book does not have, ask the user.
4. Check the result against the teams that took part in the next stage. If they do not match, ask the user.
5. Record each calculated total and rank in `CORRECTIONS.csv`, with `Printed` blank and `Calculated` as the
   source.
6. Write `CALCULATED` as the ranking's `Rank Basis`.

For example, the 2023 DTB Mixed Cup prints no qualification ranking for the teams. If all scores count, as in
2026, the totals are JPN 161.081, GER 159.030, USA 157.330 and BRA 147.781. This matches the finals, because JPN
and GER met in the Gold Final. The rows for JPN would be:

```csv
File,Key,Field,Printed,Corrected,Category,Source,Note
MIX-SR-RANKING-QUAL-TEAM,JPN,Total,,161.081,SCORE,Calculated,The book prints no team ranking; the sum of the team's 12 scores
MIX-SR-RANKING-QUAL-TEAM,JPN,Rank,,1,RANK,Calculated,As above
```

## 5. Display the results

### 5.1 Tabs

- Every stage has a tab, in the order the stages were held.
- A stage with a stored name uses that name for its tab. The tab never takes the name of another stage.
- Rounds without stored names share one **Team Final** tab, with a **Round 1**, **Round 2** and so on inside it.
- Matches of the same stage share one tab. The tab uses the words that their names have in common, and each
  match inside it uses the remaining words. If the names share no words, the tab uses the generated
  competition name, such as **Team Final**.

For example, "Knockout Round 2 vs 5" and "Knockout Round 3 vs 4" become a **Knockout Round** tab that
contains **2 vs 5** and **3 vs 4**. "Gold Final" and "Bronze Final" become a **Final** tab that contains
**Gold** and **Bronze**.

### 5.2 Match pages

A match page lists only the teams in that match, at their stored ranks. The winner of a Swiss Cup knockout
match is therefore 1st, and the winner of the DTB Mixed Cup's Bronze Final is 3rd. An athlete's page shows the
same rank for that match.

### 5.3 Final standings

The page of the last round lists its own teams first. The teams eliminated in earlier rounds follow, starting
with the most recent round:

- If the round had one ranking, show each eliminated team's rank from it and the name of the stage.
- If the round was held in matches, show no rank. Show "Eliminated in" and the name of the stage instead, and
  order the teams by their totals, highest first.

Use the stored stage name, and use "Round 2" only when the stage has none. The Swiss Cup's **Final** tab
therefore shows:

| Rank | Team | Note |
|---|---|---|
| 1 | FRA | |
| 2 | GER | |
| 3 | SUI | Semi-finals |
| | USA | Eliminated in Knockout Round |
| | CHN | Eliminated in Knockout Round |

### 5.4 Team tables

- The total and the qualification mark are visible without sideways scrolling on a desktop screen, however
  many apparatus the stage uses.
- An apparatus total is the sum of what each counting score added. When gymnasts tie for a team's single best
  score, the total is that score once.
- A score that counted twice is marked as doubled wherever it appears, including the apparatus view. The mark
  shows both values, such as 13.800 and 27.600. The average of two vaults is a normal result and has no mark.
- Where the book prints the rotation of each routine, the expanded team row shows it.
- A team's members who did not compete are listed after its contributors and marked "Did not compete".
- The qualification mark names the stage that the team went on to when teams from the same ranking went to
  different stages.
- The note about ranks says that they are as printed only when they are. Calculated rankings, and matches whose
  ranks were changed to final places, need a different note.

### 5.5 Participation counts

Count athletes, nations and teams from the same group: every mixed team in the division and its contributors.
Do not count members who did not compete. The 2026 Youth Olympic Games therefore show 78 athletes, 29 nations and 29 teams, not the 24 athletes and
12 nations of the final.

## 6. Supported formats

| Format | Supported | Example |
|---|---|---|
| Qualification from the best score per apparatus in the men's and women's Competition I | Yes | YOG 2026 |
| Qualification from the two best scores per apparatus in the men's and women's Competition I | No | Worlds 2027 |
| Qualification with routines of its own | Yes | DTB Mixed Cup 2026 |
| Elimination rounds | Yes | American Cup 2026 |
| Matches that decide final places | Yes | DTB Mixed Cup 2026 |
| Matches that decide who goes on | Yes | Swiss Cup 2026 |
| A score that counts twice | Yes | Swiss Cup 2026 |
| A qualification with no printed team ranking | Yes, with `Rank Basis` `CALCULATED` | None yet |
| Two mixed teams from one NOC, or a team of several nationalities | No | Allowed by the Swiss Cup rules |

Extend the importer before you import a meet that uses an unsupported format. The importer selects a mixed
team's scores by NOC, so it would link the wrong scores for the last format in the table.

## 7. Gaps in the application

Remove a row from this table when the application meets the requirement.

| Requirement | Current behavior | Where to change it |
|---|---|---|
| [4.2](#42-counting-scores) Two best scores per apparatus | The importer links one score, and the results page shows the highest score instead of the sum. | `ResultReconciler`, `CompetitionResultsService` |
| [3](#3-store-the-stages) Rotation of each routine | The rotation is stored, but the API does not return it. | The API and the team tables |
| [4.3](#43-members-and-medallists) Members who did not compete | Every rostered gymnast is stored on their team, but the API returns only the members with a score. | `CompetitionResultsService` and the team tables |
| [4.4](#44-where-a-team-goes-next) Where a team goes next | The next competition is stored, but the API returns only `Q`. | The API and the team tables |
| [4.5](#45-rankings-that-the-book-does-not-print) Calculated and adjusted rankings | How the ranks were set is stored, but the API does not return it. | The API and the rank note |
| [5.1](#51-tabs) A tab for each stage | The Swiss Cup's final is under **Semi-finals** as **Round 3**. Each match has its own top-level tab. | `competitionTabs.ts`, and `CompetitionSummaryResponse`, which does not return `match` |
| [5.3](#53-final-standings) Final standings | Eliminated teams are marked "Round 1" or "Round 2" instead of with the name of the stage. | `CompetitionResultsService`, `tables.tsx` |
| [5.4](#54-team-tables) Visible totals | The Swiss Cup's preliminary table hides the total and the qualification mark. The DTB Mixed Cup's qualification table hides the mark. | `tables.tsx`, `ExpandableTable.tsx` |
| [5.4](#54-team-tables) Doubled scores | The counted score appears only in an expanded team row. | `tables.tsx` |
| [5.4](#54-team-tables) Rank note | The note always says that ranks are as printed. | `competition.tsx` |
| [5.5](#55-participation-counts) Participation counts | Teams include qualification, but athletes and nations do not when it has no routines of its own. | `EventOutcomes` |
| [2](#2-format-sheet) Rules summary | The summary is stored, but the application does not show it. | The API and the event page |

## 8. Meets

Use the expected results as test cases. The tabs follow [section 5.1](#51-tabs).

### 8.1 Youth Olympic Games 2026

| Question | Answer |
|---|---|
| Sources | [Rules for the YOG 2026](https://www.gymnastics.sport/publicdir/rules/files/en_1.7%20-%20Rules%20for%20the%20Youth%20Olympic%20Games%202026.pdf), §7.4; book pages 103–119 |
| Entries | The MAG and WAG entry lists |
| Members | Not printed, so they are the gymnasts with counting scores |
| Team | One NOC, with at least one man and one woman |
| Apparatus | Men: FX, PB, HB. Women: UB, BB, FX. |
| Vault | Not used |
| Ties | The best apparatus scores, then E, then D; otherwise the tie is shared |
| Medals | 1st to 3rd: the final pair, and those whose scores counted in qualification |

| Stage | Teams | Competes | Counts | Scores | Goes on | Stored as |
|---|---|---|---|---|---|---|
| Qualification | 29 | No new routines | Best one per apparatus | Taken from Competition I | Top 12 | `QUALIFYING` ranking of MAG and WAG `C1` |
| Round 1 | 12 | 1 man, 1 woman | Both | Reset | Top 8 | `C4` round 1 |
| Round 2 | 8 | 1 man, 1 woman | Both | Reset | Top 4 | `C4` round 2 |
| Round 3 | 4 | 1 man, 1 woman | Both | Reset | | `C4` round 3 |

Expected results:

- The tabs are **Qualification** and **Team Final**, which contains **Round 1**, **Round 2** and **Round 3**.
- CHN wins with 27.832, JPN is 2nd with 25.966, ISR is 3rd with 24.366, and ITA is 4th with 23.200.
- The final standings continue with places 5–8 from round 2 (BEL, EGY, ESP, AUS) and places 9–12 from
  round 1 (GBR, CAN, FRA, RUS).
- The medallists are four gymnasts for CHN, five for JPN and two for ISR.
- GER's men's floor total in qualification is 12.366. Two gymnasts tied for it, and both count as members.

### 8.2 American Cup 2026

| Question | Answer |
|---|---|
| Sources | [Directives](https://www.gymnastics.sport/asset.php?id=fidb_21015); book pages 2 and 21–23 |
| Entries | A mixed entry list |
| Members | The Gym Roster |
| Team | One NOC, with two or three men and two or three women |
| Apparatus | Men: FX, PB, HB. Women: UB, BB, FX. |
| Vault | Not used |
| Ties | Not stated |
| Medals | 1st to 3rd: every member |

| Stage | Teams | Competes | Counts | Scores | Goes on | Stored as |
|---|---|---|---|---|---|---|
| Round 1 | 8 | 2 men, 2 women | All four | | Top 6 | `C4` round 1 |
| Round 2 | 6 | 2 men, 2 women | All four | Reset | Top 4 | `C4` round 2 |
| Round 3 | 4 | 2 men, 2 women | All four | Reset | | `C4` round 3 |

Expected results:

- The only tab is **Team Final**, which contains **Round 1**, **Round 2** and **Round 3**.
- CHN wins with 57.250, USA is 2nd with 54.700, JPN is 3rd with 54.100, and ESP is 4th with 47.900.
- The final standings continue with GBR 5th and MEX 6th from round 2, then BRA 7th and PHI 8th from round 1.
- The medallists are six gymnasts each for CHN and USA, and four for JPN.
- BRA's members include Diogo Paes and Sophia Weisberg, and PHI's include Chiara Dawn Andrew. None of them
  competed. The division has 43 members and 40 contributors.
- ESP and MEX both have 50.150 in round 1. They keep their printed ranks of 4 and 5.

### 8.3 DTB Mixed Cup 2026

| Question | Answer |
|---|---|
| Sources | [Directives](https://www.gymnastics.sport/asset.php?id=fidb_20937); the book |
| Entries | A mixed entry list |
| Members | The entry lists |
| Team | One NOC, with three men and three women |
| Apparatus | Four men's apparatus that the team chooses, and all four women's. Three of each are used in qualification, and the last of each in the final. |
| Vault | One vault |
| Ties | The FIG Technical Regulations 2025, Section 2, Art. 7 |
| Medals | 1st to 3rd: every member |

| Stage | Teams | Competes | Counts | Scores | Goes on | Stored as |
|---|---|---|---|---|---|---|
| Qualification | 4 | Two gymnasts on each of three men's and three women's apparatus | All | Added across three rotations | 1st and 2nd to the Gold Final, 3rd and 4th to the Bronze Final | `C1` |
| Gold Final | 2 | Two gymnasts on one men's and one women's apparatus | All four | Reset | | `C4` match 1 |
| Bronze Final | 2 | Two gymnasts on one men's and one women's apparatus | All four | Reset | | `C4` match 2 |

One `FINAL` ranking covers both matches, because they decide places 1–4.

Expected results:

- The tabs are **Qualification** and **Final**, which contains **Gold** and **Bronze**.
- GER is 1st with 54.150 and SUI is 2nd with 53.600 on the Gold Final's page.
- AUS is 3rd with 49.100 and CAN is 4th with 48.750 on the Bronze Final's page. The book prints 1 and 2.
- The medallists are six gymnasts each for GER, SUI and AUS.

### 8.4 Swiss Cup 2026

| Question | Answer |
|---|---|
| Sources | [Competition rules](https://www.gymnastics.sport/asset.php?id=fidb_22266); the book |
| Entries | A mixed entry list |
| Members | The Choice of Apparatus page |
| Team | Two men and two women, usually from one NOC. The organizer may form a team of several nationalities, but did not in 2026. |
| Apparatus | Any. Until the final, a gymnast chooses a new apparatus for each routine. |
| Vault | The average of two vaults |
| Ties | The best result of the stage, then the total of the E scores, then the results of earlier stages. A doubled score counts once. |
| Medals | 1st and 2nd: all four gymnasts of each finalist. The meet has no bronze medal. |

| Stage | Teams | Competes | Counts | Scores | Goes on | Stored as |
|---|---|---|---|---|---|---|
| Preliminary Rounds | 5 | 1 man, 1 woman in each of three rotations | All six, one of them twice | Added across the rotations | 1st to the semi-finals, 2nd–5th to the knockout | `C1` |
| Knockout Round | 4, as 2nd v 5th and 3rd v 4th | 1 man, 1 woman | Both | Reset | The winner of each match | `C4` round 1, matches 1 and 2 |
| Semi-finals | 3 | 1 man, 1 woman | Both | Reset | Top 2 | `C4` round 2 |
| Final | 2 | 2 men, 2 women | All four | Reset | | `C4` round 3 |

Expected results:

- The tabs are **Preliminary Rounds**, **Knockout Round** (which contains **2 vs 5** and **3 vs 4**),
  **Semi-finals** and **Final**.
- SUI goes from the preliminary rounds to the semi-finals. FRA, GER, USA and CHN go to the knockout.
- SUI leads the preliminary rounds with 91.150. Each team has one doubled score:

  | Team | Gymnast | Apparatus | Score | Counted score |
  |---|---|---|---|---|
  | SUI | Florian Langenegger | VT | 13.800 | 27.600 |
  | FRA | Anthony Mansard | PB | 13.700 | 27.400 |
  | GER | Timo Eder | PH | 12.950 | 25.900 |
  | USA | Yul Moldauer | PB | 14.500 | 29.000 |
  | CHN | Yangyu Zhang | HB | 11.600 | 23.200 |

- FRA and GER are each 1st in their knockout match. CHN and USA are each 2nd in theirs.
- FRA wins the final with 53.050, and GER is 2nd with 52.750.
- The final standings are those in [section 5.3](#53-final-standings).
