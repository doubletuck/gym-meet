# MAG and WAG meets

This document states how to process, store and display a men's (MAG) or women's (WAG) artistic gymnastics
meet. Meets differ in what each competition decides and in how many scores count, so complete a
[format sheet](#2-format-sheet) before you write a parser.

These are the current rules. The reasons and evidence behind them are in
[mag-wag-meets-decisions.md](mag-wag-meets-decisions.md). [Section 8](#8-gaps-in-the-application) lists the rules
that the application does not meet yet. Mixed teams have their own rules in [mixed-teams.md](mixed-teams.md).

For related information, see:

- [data-model.md](data-model.md) for the entities.
- [import-file-model.md](import-file-model.md) for the files and columns.
- [instructions-results-parsing.md](instructions-results-parsing.md) for how to read each results book.

The rules cite these FIG documents, all published at <https://www.gymnastics.sport/rules/>:

| Short name | Document |
|---|---|
| TR | Technical Regulations 2026. Articles are from Section 2 (artistic gymnastics) unless Section 1 is named. |
| CoP | Code of Points 2025–2028, for men or for women |
| CoP Appendix | Appendix to the Code of Points 2025–2028, on gymnasts who do not start or finish |
| WCC rules | World Challenge Cup rules 2026 |

## 1. Terms

| Term | Meaning |
|---|---|
| Meet | One event on the calendar, such as the 2026 World Championships. |
| Competition I (`C1`) | The competition that every entrant takes part in. It can qualify athletes for finals, decide titles, or both. Books usually call it "Qualification". |
| Competition II (`C2`) | The all-around final. |
| Competition III (`C3`) | The apparatus finals, with one competition for each apparatus. |
| Competition IV (`C4`) | The team final. |
| Apparatus | Floor, vault, and so on. Do not call an apparatus an "event". |
| Part | A share of a competition held on a separate day. Scores are added across parts. |
| Ranking | An order of results, for a purpose: `QUALIFYING`, `FINAL` or `INFORMATIONAL`. |
| Format | For each title, the competition that decided it: `C1`, `FINAL` (its own final) or `NONE` (not held). |
| Counting score | A score that contributes to a team's total. |
| Dropped score | A team member's score that does not contribute to the total. |
| Individual | An athlete whose scores belong to no team. |
| Limit per country | The most athletes from one country that can take part in a final, be placed in a ranking, or receive a medal. Usually two. |
| Rank | An athlete's or team's place in a ranking. |
| Medal | The gold, silver or bronze that a `FINAL` ranking gives. It usually follows the rank, but a limit on medals can separate them ([3.5](#35-limits-per-country)). |
| Compatriot | Another athlete from the same country. |
| Directives | The organizer's rules for one meet, usually linked from its FIG event page. |
| Book | The published results book. |

## 2. Format sheet

Complete a format sheet for each meet before you write its parser:

1. Find the meet's directives or competition rules.
2. Answer every question below, separately for each division whose answer differs. Write "Not stated" when no
   source gives an answer.
3. Compare the answers with the book, and note any disagreement.
4. Compare the format with the [supported formats](#7-supported-formats).
5. Ask the user to confirm the sheet.
6. Add the meet to [section 9](#9-meets).

| Question | Possible answers |
|---|---|
| Which sources give the rules? | Directives, competition rules, Technical Regulations, book pages |
| Which divisions compete? | MAG or WAG, senior or junior |
| What decided the team title? | `C1`, `FINAL` or `NONE` |
| What decided the all-around title? | `C1`, `FINAL` or `NONE` |
| What decided the apparatus titles? | `C1`, `FINAL` or `NONE` |
| Is any competition held in parts? | The parts and their dates, or no |
| How large is a team? | Number of gymnasts and reserves |
| How many compete and count on each apparatus? | For example, four up and three counting. Answer for Competition I and the team final. |
| Can a country enter several teams, or individuals beside its team? | Yes or no, and how the book names them |
| Where are each team's members listed? | Team report, entry list, start lists, medallists page, or not printed |
| How many go through to each final? | Number of finalists and reserves |
| What is the limit per country? | Answer for each final, and for each title that Competition I decided. Say whether it limits who takes part, who is placed or who receives a medal. |
| How are ties broken? | The published rule, for seniors and for juniors |
| How is vault scored? | One vault or two in each competition, how the average is worked out, and any bonus |
| Can a vaulter's two vaults come from the same group? | Yes or no |
| Which athletes compete hors concours? | Their names, or none |

To find what decided a title, check the dates of its medallists. A title whose medals are dated on
qualification day was decided in Competition I, whatever the book calls the report.

## 3. Rules

### 3.1 Which rules apply

Use the first of these sources that answers the question:

1. The meet's directives or competition rules.
2. The rules that they adopt. For most international meets this is the TR, which also takes precedence over the
   CoP (TR Section 1, Art. 1.3–1.4).
3. For a national meet, the rules of its federation.

Continental unions and organizers can set their own program (TR Section 1, Art. 3.1–3.4), so do not assume that
a meet follows the World Championships format.

**The book is the primary source of truth.** Store what it prints unless evidence shows that it is wrong. When a book
only disagrees with a rule, keep the book's value, because a rule shows what should have happened, not what did.

**When a book does not add up, investigate it.** Books often have small flaws: a total that is not the sum of its parts,
ranks that do not follow the scores, a bib that belongs to someone else, or a name spelled two ways.

1. Compare the value with the book's other reports.
2. Look for outside evidence, best first: the organizer's or scoring provider's results, FIG or the federation, and then
   The Gymternet as a double-check. FIG is the source of truth where it has the value.
3. Decide which value the evidence supports, and show the user the sources with a recommendation. Ask before you change
   a score, total, rank or team.
4. Log the change in [`CORRECTIONS.csv`](import-file-model.md#correctionscsv), with its source and its reason. The parser
   applies the log, so the change survives when the meet is parsed again. Never edit an import file by hand.
5. If you find no evidence, keep the printed value, and describe the flaw in the meet's section of the
   [parsing instructions](instructions-results-parsing.md#5-source-formats).

Change a printed value only in these cases:

| Case | What to write | Category |
|---|---|---|
| The book gives a title's medallists but no ranking | Ranks calculated from the scores ([3.3](#33-ranks)) | `TIE_BREAK` for each tie broken |
| The organizer publishes a title's final ranking apart from the book | The ranks of that ranking | `RANK` |
| The book's own tie-break report disagrees with its results table | The rank in the tie-break report | `TIE_BREAK` |
| The book shares a rank, and the meet's official results published elsewhere break the tie ([3.4](#34-ties)) | The rank in those results | `TIE_BREAK` |
| A team total counts a gymnast who was not on the team | The total without them ([section 4](#4-team-membership)) | `SCORE` |
| Another source, or the book's own arithmetic, proves a misprint | The proven value | `SCORE`, `STATUS`, `ROW`, `RANK`, `BIB`, `NAME` or `NOC` |

A limit on medals is not one of these cases. It changes who receives a medal, and never a rank ([3.5](#35-limits-per-country)).

### 3.2 Formats

- Settle the format of each title with the user, and write it in `EVENT.csv`.
- Call the meet's first or only competition `C1`, even if the book calls it a final.
- Create `C2`, `C3` or `C4` only when that final had routines of its own. A "Team Final" report that ranks
  Competition I's routines is a final ranking of `C1`, not a competition.
- Finals start from zero. Scores do not carry over from Competition I (TR Art. 5.1.3–5.1.5).
- A qualification to another meet is not part of the format, and nothing records it.

### 3.3 Ranks

Store the rank that the book prints, including shared ranks. Do not recalculate it.

**A title with medallists but no printed ranking.** Look first for a ranking that the organizer publishes apart from the
book. If there is none, rank everyone who competed on every apparatus by their
total. Check that the medallists come out in the first three places, and break ties by the rule in
[3.4](#34-ties).

**Rank basis.** State how the ranks of each ranking were set, in the `Rank Basis` of its `RANKING` or `SCORES` file. In a
vault qualification, `Rank Basis` is for the first-vault list, and `Qualification Rank Basis` for the two-vault list.

| Value | When to use it |
|---|---|
| `PRINTED` | Every rank is the book's. This is the default. |
| `ADJUSTED` | At least one rank comes from another official source, or replaces a printed one. |
| `CALCULATED` | No source prints the ranking, so the ranks were worked out from the scores. |

**Results without a rank.** Give the first reason that applies as the `Rank Status`:

| Status | When to use it |
|---|---|
| `HORS_CONCOURS` | The athlete, or everyone on the team, competed out of competition. |
| `INCOMPLETE` | An all-arounder missed at least one apparatus, or a team has no score at all on one. |
| `NOC_LIMIT` | The published ranking leaves the athlete out because of the limit per country. Never use it for an athlete who is placed in that ranking. |
| `UNPLACED` | The book prints no place, as on one part of a competition or below a printed top 24. |

- **An athlete who missed an apparatus** is `DNF` and has no all-around rank under the CoP Appendix. Some books
  rank these athletes anyway. Keep a printed rank, and use `INCOMPLETE` only where the book gives none.
- **A team that is short of counting scores** still has a total and a rank, as long as it has one score on every
  apparatus (CoP Appendix).
- **A final ranking that prints only its top places** leaves the others without a rank. Use `NOC_LIMIT` for an
  athlete who has two ranked compatriots and a higher total than the last ranked athlete. Use `UNPLACED` for the
  rest.

### 3.4 Ties

**Seniors.** Books normally follow TR Art. 7. Compare each step in turn, and share the rank if the last step is
still equal:

| Ranking | Steps |
|---|---|
| Team | The sum of the best apparatus totals: the best five for men or three for women, then one fewer each time |
| All-around | The sum of the best apparatus scores, as for teams; then the total of the E scores; then the total of the D scores |
| Apparatus other than vault | The higher E score; then the higher D score |
| Two vaults | The higher score of either vault; then the highest E score of either; then the highest D score of either |

- Use this order when you must break a senior tie yourself.
- Keep a shared rank that the book prints, even if E or D would separate the athletes.
- If the book shares a rank but the meet's official results published elsewhere break the tie, write their rank as a
  `TIE_BREAK` correction. Official results are the scoring provider's, the organizer's or a federation's.

**Juniors.** Junior ties "may not be broken" at any level of meet (TR Art. 7). At the Junior World Championships,
ties in the team ranking, all-around final and apparatus finals are not broken. A meet's own rules can differ:
the Youth Olympic Games break ties. Many junior books also break them, mostly in qualification.

- Keep a junior rank as printed, whether it is shared or split, unless the meet's official results published elsewhere
  break the tie. Then write their rank, as for seniors.
- Never break a junior tie yourself from the scores.

A tie at the last qualifying place puts every tied athlete through when it is not broken, so a final can have
nine athletes.

### 3.5 Limits per country

FIG finals take at most two athletes from one country (TR Art. 5.1.4, 5.1.5 and 5.3.3). The TR does not say
what happens when Competition I itself decides the title, and meets differ.

**The limit never removes or changes a printed rank.** An athlete who finished third is stored as third, even if two
compatriots finished ahead. The limit can do three other things:

| What the limit restricts | The third compatriot | What to store |
|---|---|---|
| Who qualifies for a final | Keeps the rank, but does not go to the final | The printed rank, and `NR` as the `Qualification` |
| Who receives a medal | Keeps the rank, but receives no medal | The printed rank, and the medals in the `Medal` column |
| Who is placed in the published ranking | Has no rank in that ranking, because the organizer left the athlete out | No rank, and `NOC_LIMIT` as the `Rank Status` |

**When Competition I qualifies athletes for a final:**

- The limit never changes a qualifying rank. An athlete left out keeps the rank and is marked `NR`.
- Some books print no marker for these athletes. Leave `Qualification` blank for them.

**When a ranking decides a title**, use the first of these that answers whether medals are limited:

1. The meet's directives.
2. The podium published by the organizer, FIG or a federation.
3. The printed ranking. If nothing else shows a limit, the first three ranks receive the medals, and a third compatriot
   can win one.

Never apply the limit by default.

**When medals are limited**, go down the ranking and skip every athlete who already has two compatriots with a better
rank. The first three athletes who are left receive gold, silver and bronze. The athletes who were skipped keep their
ranks.

For example, this is the junior men's all-around at the African Championships, where "only 2 gymnasts per federation will
be awarded":

| Rank | Athlete | Country | Total | Medal |
|---|---|---|---|---|
| 1 | SHAARAWY | EGY | 74.532 | Gold |
| 2 | ELSAYED | EGY | 71.797 | Silver |
| 3 | ELGAZZAR | EGY | 71.398 | None, as the third Egyptian |
| 4 | DAVIES VANEETVELDE | RSA | 70.164 | Bronze |

- More than one athlete can be skipped. In the junior women's all-around at the Pan American Championships, two Americans
  are 3rd and 4th without a medal, and MACEY (CAN) is 5th with the bronze.
- Tied athletes within the limit share a medal.
- If the limit leaves fewer than three athletes, the remaining medals are not given. The junior men's rings at the
  West Asia Championships had only three gymnasts, all from Lebanon, so there is no bronze.

In a parser, pass the finished rows through `common.with_awards_limit`. It adds the `Medal` column only where the medals
differ from the first three ranks. Then check the medallists against the source that showed the limit. A medal is not a
correction, because it replaces nothing that the book prints, so do not log it in `CORRECTIONS.csv`.

**When the published ranking itself leaves athletes out**, as in a final list of 24 with two per country, store that
ranking as it is. The athletes whom it leaves out have a total, no rank, and the status given in [3.3](#33-ranks). Some books
still print a left-out athlete's rank from the whole field beside them, as at the South American Games. That number is
not a place in the final list, so leave the rank blank and log it as a `RANK` correction.

### 3.6 Totals and penalties

**Team totals.** A team's apparatus total is the sum of its counting scores. The number that count is the
meet's own rule: most meets count three, but some count two or four. Take it from the format sheet. Only the
first vault counts for the team and the all-around (TR Art. 5.1.2).

Most qualifications have four up and three counting. Most separate team finals have three up and three counting, so
every score there counts.

For example, four scores count at the South American Games. Bolivia had four gymnasts on bars, so ORTIZ's zero counted:
8.534 + 9.567 + 6.167 + 0.000 = 24.268.

**Team penalties.** Under the CoP, a wrong starting order comes off the team's total on that apparatus. Other team
penalties come off an apparatus total or the overall total, depending on the
[discipline](#39-what-differs-between-mag-and-wag). In every case, store the whole penalty in the team ranking's `SJ Penalty`, as a negative
number. Write each apparatus total as the sum of its counting scores, before the penalty. The apparatus totals plus
the penalty then make the team's total.

For example, a team is penalized 0.3 on beam and 0.3 overall:

| `BB Total` | `SJ Penalty` | `Total` |
|---|---|---|
| The sum of the beam counting scores | `-0.6` | As printed |

If the book prints the beam total after the penalty, log the change as a `SCORE` correction.

**Individual attire penalties.** The CoP takes this penalty once in a competition session or phase. Store what the book
did, even if it took the penalty on every apparatus:

| Where the penalty was taken | Column |
|---|---|
| An apparatus score | `SJ Penalty` in `SCORES` |
| The two-vault result | `Combined SJ Penalty` in `SCORES` |
| The all-around total | `SJ Penalty` in the all-around ranking |

The importer reports a warning when the apparatus scores and the all-around total include the penalty a different
number of times. Expect that warning.

**Scores below zero.** A score never goes below zero. If the penalties are larger than D plus E, write the parts as
printed, a total of `0.000` and the status `COMPLETED`.

### 3.7 Qualification markers and replacements

| Marker | Meaning |
|---|---|
| `Q` | Qualified for the final. |
| `R1`–`R4` | Reserves in order. The World Championships name four for the all-around final and three for each apparatus final (TR Art. 5.1.6.1). |
| `NR` | Ranked high enough to qualify, but left out by the limit per country. |

- Write markers only on a `QUALIFYING` ranking. Drop a marker that qualifies the athlete for nothing in this meet.
- Keep each athlete's marker from qualification, even if the finalists change later.
- A withdrawn finalist can be replaced by a compatriot who ranked above the first reserve, and otherwise by the
  first reserve (TR Art. 6). A finalist marked `NR`, or with no marker at all, is therefore not an error.
- Report each qualifier who missed a final and the athlete who took the place. Do not fail the parser because of it.
- If the host of a World Challenge Cup has nobody in the men's or women's finals, it can add one wild card for that
  discipline. The wild card competes in addition to the eight finalists, starts first and can win a medal (WCC rules,
  Art. 5). The athlete keeps the marker from qualification.

**Hors concours athletes.** Set `Entry Status` to `HORS_CONCOURS`. A World Challenge Cup host can enter athletes
hors concours. They cannot qualify, and their scores must not appear in the official results (WCC rules, Art. 5), so
do not treat a missing score as an error.

### 3.8 Vault

- **One vault** is performed in Competition I, the team final and the all-around final. **Two vaults** are needed
  to qualify for the vault final, and in that final.
- The two-vault result is the average of both vaults, plus any [bonus on the combined result](#39-what-differs-between-mag-and-wag)
  and less any penalty on it.
- Expect the average to be truncated to three decimals. Accept a book that rounds it, and note this in the book's
  section of the parsing instructions.
- Competition I can hold two vault rankings: every athlete on the first vault, and the two-vault athletes on their
  average. Store each one that the book prints.

| Case | Status | Result |
|---|---|---|
| Invalid vault, scored `0.000` | `INVALID_VAULT` | The zero counts. A two-vault result is half of the other vault (CoP). |
| First vault done, second not started | `DNS` on the second vault | No result and no rank (CoP Appendix) |
| Second vault blank, and the printed result is half of the first vault | `INVALID_VAULT` on the second vault, `Total2` `0.000` | As printed, with the printed rank, because the book counted a zero |

### 3.9 What differs between MAG and WAG

| Topic | MAG | WAG |
|---|---|---|
| Apparatus | FX, PH, SR, VT, PB, HB | VT, UB, BB, FX |
| Senior age, reached in the year (TR Section 1, Art. 5.2) | 18 | 16 |
| Junior age | 15–18. An 18-year-old's federation declares them junior or senior. | 14–15 |
| First step of a team or all-around tie | The best five apparatus | The best three apparatus |
| Bonus in an apparatus score (`B`) | 0.1 for a stuck landing, except on pommel horse | None. The dismount bonus is part of the D score, and juniors do not have it. |
| Bonus on a two-vault result (`Combined Bonus`) | None | Seniors: 0.2 for two vaults with saltos in different directions and no fall. Juniors: none. |
| Vaults for a two-vault result | From different groups | Seniors: from different groups, or 2.0 comes off the second vault. Juniors: the same group is allowed. |
| Team attire penalty | From the team's total, once per competition | From the apparatus where it was first seen, once per phase |

## 4. Team membership

A team member is a gymnast named for the team, whether or not their scores counted. A country can also enter
individuals beside its team, and they cannot count for it (TR Art. 5.1.2).

Use these sources as evidence of who was on a team, best first:

1. The team's line-up or team report, when it names every member.
2. The entry list or start lists, when they label teams, such as `AUS 1` and `AUS 2`.
3. The medallists page, for the teams that it lists.
4. The counting scores. They prove that a gymnast was on the team, but not that another gymnast was not.

Follow these rules:

- **State the roles whenever the book lists a team's members.** Write a `Team Role` for every Competition I score:
  `COUNTING`, `DROPPED` or `INDIVIDUAL`. `common.Output.team_roles` works them out from the members and the numbers
  up and counting, and checks them against the printed apparatus totals.
- **Work out what counted from the format.** If four are up and three count, the best three scores are `COUNTING` and
  the fourth is `DROPPED`. If a team has no more scores than count, all of them are `COUNTING`, including a `0.000`.
  A `DNS` is always `DROPPED`, because it has no score.
- **Follow the book when two teammates tie for the last counting place.** Most books mark the discarded score. If the
  book marks neither, count the first row of the scores file, and note the tie in the decisions document.
- **Keep a member who did not compete on the team** through `DNS` rows, as [section 4.1](#41-members-who-did-not-compete)
  describes.
- **Without a list of members, leave the roles out.** The importer then works them out from the totals. It cannot tell
  a member whose scores were all dropped from an individual, so it leaves both off the team.
- **Name the teams when a country enters more than one**, such as `CAN 1` and `CAN 2`, in the `Team` column.
- **Allow the line-up to change by apparatus.** A gymnast can be a member on some apparatus and an individual on
  others.

**Correct a printed total** when it counts a gymnast from the country's other team, or an individual:

1. Show the user the sources that place the gymnast outside the team, and the total without them.
2. After the user agrees, replace the gymnast's scores with the next best scores of the real members.
3. Log each changed apparatus total and the team total as `SCORE` corrections.
4. Write the gymnast's scores as `INDIVIDUAL`, or give their own team.
5. Check whether the new total changes the team's rank.

Fix missing membership in the import files. Do not make the importer guess it.

### 4.1 Members who did not compete

A team can name a gymnast who then competes on no apparatus, for example because of a slight injury, or because the
others were expected to score higher. The gymnast is still a member, and receives a medal with the team. The results
reports leave them out, so compare the entry list with the results at every meet that has a team title.

Add `DNS` rows when all of these conditions are true:

1. The gymnast is on the entry list, and has no row in any results report.
2. The book names them as a member of the team: on the team medallists page, in a team report, or by a team label on the
   entry list or a start list. The country alone is not enough, because a country can also enter individuals and reserves.
3. A Competition I start list has them on the apparatus, with or without an order number. If the book has no
   Competition I start lists, the team medallists page is enough, and every apparatus gets a row.

Then do the following:

1. Write one Competition I row for each of those apparatus. Give it the status `DNS` (`Status1` on
   vault) and the role `DROPPED`, and leave the rank and the scores blank.
2. Log each row in `CORRECTIONS.csv` as a `ROW` correction of the status, from blank to `DNS`. Name the pages that prove
   the membership and the start list in its `Source`. If there is no start list, say so in the `Note`.
3. Leave the team's totals and rank as printed, and add no row to a final.

In a parser, call `out.idle_members(prefix, {apparatus: bibs}, medallists)` after writing `PARTICIPANTS`. It adds the rows to
the Competition I files and the gymnasts to `out.team_roles`. It fails if the medallists pages do not name a gymnast, if a
gymnast has a result, or if a row is not logged.

In the other cases:

- **The gymnast has a result on another apparatus.** They are already on the team. A start list that has them without an
  order number only shows that they were not up there, so add no row.
- **The book has start lists, but none has them.** Ask the user, because the book then suggests that they were not entered on
  any apparatus.
- **Nothing names them on a team.** Add no row. Keep them in `PARTICIPANTS`, and list them in the report to the user.

For example, D'ANIELLO is one of the five members of Italy's silver-medal team at the 2026 European Championships (WAG JR),
is on all four start lists without an order number, and is in no results:

```csv
File,Key,Field,Printed,Corrected,Category,Source,Note
WAG-JR-SCORES-C1-UB,385,Status,,DNS,ROW,"The WAG book's Team Medallists page (p. 253) and qualification start lists (pp. 180-183)","…"
```

## 5. Store each format

1. Store each competition that had routines, as in [3.2](#32-formats).
2. For each title, store the rankings in this table:

   | Format | Rankings |
   |---|---|
   | `C1` | One `FINAL` ranking of `C1` |
   | `FINAL` | A `QUALIFYING` ranking of `C1`, when the book prints it, and a `FINAL` ranking of the title's own final |
   | `NONE` | None |

3. Store one ranking for each title and purpose. If a book prints a qualifying ranking and a final ranking of the same
   Competition I routines, keep the final one. Add the athletes or teams that it leaves out, without a rank.
4. Store apparatus placings in the `Rank` column of `SCORES`, not in a `RANKING` file. The exception is a
   competition held in parts, whose combined apparatus standings have a `RANKING-FINAL-<APP>` file.
5. Hold Competition I once for each apparatus when the team and all-around formats are both `NONE` and the apparatus
   format is `FINAL`, as at a World Cup.

Use `out.ranking`. It takes the purpose and the file name from the format, and works out each `Rank Status`.

For example, Competition I decided the team title at the Commonwealth Games, and qualified athletes for the
all-around and apparatus finals (format `C1`, `FINAL`, `FINAL`):

| File | Ranks | Purpose |
|---|---|---|
| `RANKING-FINAL-TEAM` | `C1` | `FINAL` |
| `RANKING-QUAL-AA` | `C1` | `QUALIFYING` |
| `RANKING-FINAL-AA` | `C2` | `FINAL` |
| `SCORES-C1-FX` | `C1` | `QUALIFYING`, from the apparatus format |
| `SCORES-C3-FX` | `C3` | `FINAL`, from the apparatus format |

## 6. Display

- **Names.** Name a competition after what its rankings decided, and never call it a final that it was not. The
  [Competition API](api/api-competition.md#names-and-slugs) defines the names.
- **Views.** Show a team, an all-around and an apparatus view for each competition that has them. Show vault twice in a
  qualification that ranks both the first vault and the two-vault result.
- **Ranks.** Show the stored rank. Where there is none, show a short code that explains why:

  | Status | Code |
  |---|---|
  | `HORS_CONCOURS` | HC |
  | `NOC_LIMIT` | NR |
  | `INCOMPLETE` | INC |
  | `DID_NOT_FINISH` | DNF |
  | `UNPLACED` | – |

- **Order.** List athletes and teams without a rank after the ranked ones, with the highest total first.
- **Medals.** Show the stored medal, and never work it out from the rank. Show the rank beside it: an athlete who was fourth
  and received the bronze shows "4" on a bronze disc. An athlete who was third without a medal shows a plain "3". An hors
  concours athlete never wins a medal.
- **Penalties.** Show a team penalty beside the team's total, because the apparatus totals do not include it.
- **Medal limit.** Where the medals do not go to the first three ranks, say under the table that medals were limited to two
  per country.
- **Notes.** Say that ranks are as printed only when they are. Calculated and adjusted rankings have their own notes, and a
  view without ranks says only that its scores are as printed. Take the note from the ranking on screen: the two vault
  lists of a qualification can differ.

## 7. Supported formats

| Format | Team | All-around | Apparatus | Competitions | Example |
|---|---|---|---|---|---|
| All titles in finals | `FINAL` | `FINAL` | `FINAL` | `C1`, `C4`, `C2`, `C3` | World Championships |
| Team and apparatus finals only | `FINAL` | `NONE` | `FINAL` | `C1`, `C4`, `C3` | None yet |
| All-around in Competition I | `FINAL` | `C1` | `FINAL` | `C1`, `C4`, `C3` | Asian Games |
| Team in Competition I | `C1` | `FINAL` | `FINAL` | `C1`, `C2`, `C3` | Commonwealth Games |
| Team and all-around in Competition I | `C1` | `C1` | `FINAL` | `C1`, `C3` | African Championships |
| Team and all-around, one competition | `C1` | `C1` | `NONE` | `C1` | Oceania Championships |
| Team only, one competition | `C1` | `NONE` | `NONE` | `C1` | Senior Team International MAG |
| All-around and apparatus, one competition | `NONE` | `C1` | `C1` | `C1` | West Asia Championships |
| All-around and apparatus, two days combined | `NONE` | `C1` | `C1` | `C1` parts 1 and 2 | US Championships |
| Team and all-around finals only | `FINAL` | `FINAL` | `NONE` | `C1`, `C4`, `C2` | Youth Olympic Games |
| Apparatus only | `NONE` | `NONE` | `FINAL` | `C1` and `C3` for each apparatus | World Cups |

If a meet fits none of these formats, discuss the change to the model with the user before you write the parser.

## 8. Gaps in the application

Remove a row from this table when the application meets the requirement.

| Requirement | Current behavior | Where to change it |
|---|---|---|
| [4](#4-team-membership) Count a `0.000` | If a `SCORES` file states no `Team Role`, as in the team finals, the importer counts the fewest scores that make the total, so it would mark a counting zero as dropped. No stored team final has a zero. | `ResultReconciler.countedScores` |
| [3.6](#36-totals-and-penalties) Record where a team penalty was taken | Only the team's total penalty is stored. | `TeamResult` |
| [4](#4-team-membership) Keep every member on the team | A member with no row in `SCORES` is on no team, because MAG and WAG entry lists give no `Team`. The `DNS` rows of [section 4.1](#41-members-who-did-not-compete) avoid this only where the book names the member. | `PARTICIPANTS` files |
| Rank age groups below junior | `AgeCategory` has no value for them, so their results are not imported. | `AgeCategory`, `EventDivision` |

## 9. Meets

The format column gives the team, all-around and apparatus formats in that order. "Limit" says what a limit of two athletes
per country restricts in a title that Competition I decided ([3.5](#35-limits-per-country)). "Medals" means that everyone is
ranked, and at most two per country receive a medal. "Places" means that the published ranking places at most two per
country. "No" means that no source states a limit. "Up / counting" gives how many of a team compete, and
how many of their scores count, on each apparatus in Competition I. A dash means that the question does not apply.

| 2026 meet | Divisions | Format | Up / counting | Limit |
|---|---|---|---|---|
| World Championships | MAG and WAG SR | `FINAL`, `FINAL`, `FINAL` | 4 / 3 | – |
| [European Championships](#94-european-championships-2026) | MAG and WAG SR | `FINAL`, `C1`, `FINAL` | 4 / 3 | Places |
| European Championships | MAG JR | `C1`, `FINAL`, `FINAL` | 4 / 3 | – |
| [European Championships](#94-european-championships-2026) | WAG JR | `C1`, `C1`, `FINAL` | 4 / 3 | Places |
| Asian Games | MAG and WAG SR | `FINAL`, `C1`, `FINAL` | 4 / 3 | Places |
| Pan American Championships | MAG and WAG SR | `C1`, `FINAL`, `FINAL` | 4 / 3 | – |
| Pan American Championships | MAG and WAG JR | `C1`, `C1`, `FINAL` | 4 / 3 | Medals |
| Commonwealth Games | MAG and WAG SR | `C1`, `FINAL`, `FINAL` | 4 / 3 | – |
| Mediterranean Games | MAG and WAG SR | `C1`, `FINAL`, `FINAL` | 4 / 3 | – |
| Central American and Caribbean Games | MAG and WAG SR | `C1`, `FINAL`, `FINAL` | 4 / 3 | – |
| African Championships | MAG and WAG, SR and JR | `C1`, `C1`, `FINAL` | 4 / 3 | Medals |
| Asian Championships | MAG and WAG, SR and JR | `C1`, `C1`, `FINAL` | 4 / 3 | Places |
| South American Games | MAG and WAG SR | `C1`, `C1`, `FINAL` | 5 / 4 | Places |
| South American Youth Games | MAG and WAG JR | `C1`, `C1`, `FINAL` | 5 / 4 | No |
| International Gymnix | WAG SR and JR | `C1`, `C1`, `FINAL` | 4 / 3 | Medals, also in the senior apparatus finals |
| Trofeo Città di Jesolo | WAG SR and JR | `C1`, `C1`, `FINAL` | 6 / 3 | No |
| Luxembourg Open | MAG and WAG, SR and JR | `C1`, `C1`, `FINAL` | 5 / 3 | Places |
| Oceania Championships | MAG and WAG, SR and JR | `C1`, `C1`, `NONE` | 4 / 3 | No |
| Senior Team International | MAG SR | `C1`, `NONE`, `NONE` | 6 / 4 | – |
| Senior Team International | WAG SR | `C1`, `C1`, `NONE` | 6 / 3 | No |
| [Youth Olympic Games](#91-youth-olympic-games-2026) | MAG and WAG JR | `FINAL`, `FINAL`, `NONE` | 3 / 2 | – |
| [US Championships](#92-us-championships-2026) | MAG SR, JR16 and JR17; WAG SR and JR | `NONE`, `C1`, `C1` | – | – |
| [West Asia Championships](#93-west-asia-championships-2026) | MAG and WAG JR | `NONE`, `C1`, `C1` | – | Medals |
| Apparatus World Cups: Antalya, Baku, Cairo, Cottbus, Osijek | MAG and WAG SR | `NONE`, `NONE`, `FINAL` | – | – |
| World Challenge Cups: Koper, Paris, Szombathely, Tashkent, Varna | MAG and WAG SR | `NONE`, `NONE`, `FINAL` | – | – |

### 9.1 Youth Olympic Games 2026

The [mixed team](mixed-teams.md#81-youth-olympic-games-2026) has its own sheet.

| Question | Answer |
|---|---|
| Sources | [Rules for the YOG 2026](https://www.gymnastics.sport/publicdir/rules/files/en_1.7%20-%20Rules%20for%20the%20Youth%20Olympic%20Games%202026.pdf); book pages 3–6 |
| Team | Three gymnasts, with no reserves |
| Competition I | Three compete and two count on each apparatus |
| Team final | Eight teams. Two compete and both count on each apparatus. |
| All-around final | 18 gymnasts |
| Apparatus titles | Not held |
| Ties | Broken by the TR rules, although the gymnasts are juniors |
| Vault | One vault in every competition |

### 9.2 US Championships 2026

| Question | Answer |
|---|---|
| Sources | The book |
| Parts | Two days, stored as `C1` parts 1 and 2 |
| All-around title | The combined total of both days (`RANKING-FINAL-AA`, with `Part` blank) |
| Apparatus titles | The combined total of both days (`RANKING-FINAL-<APP>`) |
| Daily standings | `INFORMATIONAL`. The book prints no places for the second day, so they are `UNPLACED`. |
| Team title | Not held |
| Limit per country | Does not apply, because the meet is national |
| Vault | Two vaults for the vault title, where a level holds one. The all-around counts the first. |

### 9.3 West Asia Championships 2026

| Question | Answer |
|---|---|
| Sources | The FIG directives; the podiums on FIG's results page |
| Format | One competition decides the all-around and apparatus titles |
| Team title | Not held for juniors |
| Limit per country | Two medals in every title. The book ranks everyone, and FIG's podiums leave out the third compatriot, so the ranks are as printed and the medals are stated. |
| Vault | The first vault counts for the all-around, and the average decides the vault title |
| Divisions left out | Youth and pre-junior age groups ([section 8](#8-gaps-in-the-application)) |

### 9.4 European Championships 2026

This sheet covers the all-around title that Competition I decided for MAG SR, WAG SR and WAG JR.

| Question | Answer |
|---|---|
| Sources | The directives; European Gymnastics' "All-Around Results - Top 24" lists, which the books leave out |
| All-around title | A separate final list of the best 24 gymnasts in Competition I. Everyone else keeps a total without a rank. |
| Limit per country | Two places on that list |
| Rank basis | `ADJUSTED`, because the ranks are the list's and not the book's |
