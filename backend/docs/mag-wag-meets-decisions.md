# MAG and WAG meets: decisions

This document records why the rules in [mag-wag-meets.md](mag-wag-meets.md) are what they are. Each decision gives its
date, its reason, its evidence and the meets it came from. When a rule changes, update the rules document and add the
decision here.

"Decided" is the day the user agreed, when it is known. "Recorded" is the day the decision first appears in the
repository. All meets are from 2026. "TR" is FIG's Technical Regulations 2026, Section 2 unless Section 1 is named, and
"CoP" is the Code of Points 2025–2028.

## 1. Which rules apply

### 1.1 The book wins over the rule

- **Decided:** 29 December 2026, for the full list of exceptions.
- **Decision:** Store what the book prints. A rule alone is not a reason to change a value. The exceptions are listed in
  [rules 3.1](mag-wag-meets.md#31-which-rules-apply).
- **Reason:** The documents said that ranks and totals are always as published, but several meets already had agreed
  exceptions. Listing them keeps the general rule honest.
- **Evidence:** The European Championships' all-around ranks come from a list published apart from the books. The
  Luxembourg Open's Australian men's total is corrected. Re-ranking for the limit per country was also an exception until
  1 January 2027 ([4.2](#42-a-limit-on-medals-moves-the-medal-not-the-rank)).

### 1.2 Investigate a book that does not add up

- **Decided:** 30 December 2026.
- **Decision:** The book is the primary source of truth. When its scores, ranks, bibs or names do not match, look for
  outside evidence, decide which value to use, and log it. The log must survive a new parse.
- **Reason:** Every book so far has had flaws, most of them minor. Changes that live only in the import files would be
  lost when a meet is parsed again.
- **Evidence:** On 30 December 2026 all 32 parsed meets were parsed again. Every file that a parser writes came out the
  same, with every logged correction applied. `check_rescrape.py` repeats this check. The European Championships' files
  had been built by hand. When their parser was completed that day, it showed 85 changed ranks that were never logged,
  two missing teams and two vaults with a wrong status.

### 1.3 FIG is the source of truth

- **Decided:** 29 December 2026.
- **Decision:** When FIG and The Gymternet both support a value, cite FIG alone. The Gymternet can be cited, and is
  recommended for double-checking.
- **Reason:** FIG is the sport's world governing body. The Gymternet is highly regarded, but a fan runs it.
- **Meets:** Luxembourg Open, where two athletes' names cited both.

## 2. Formats and rankings

### 2.1 Competition I can decide a title

- **Recorded:** 26 November 2026.
- **Decision:** A title that Competition I decided has a `FINAL` ranking of `C1`. No final is stored for it. A meet's
  only competition is `C1`, even if its book calls it a final.
- **Reason:** The first model stored the same kind of meet in several ways, and could not say where a title was decided.
- **Evidence:** The Asian Championships and the South American Games print "finals" that rank Competition I's routines.
  The African Championships label the deciding report a qualification. The Oceania Championships call their only
  competition a final.

### 2.2 One ranking for each title and purpose

- **Recorded:** 26 November 2026.
- **Decision:** When a book prints a qualifying and a final ranking of the same routines, only the final one is stored.
  It keeps the whole field. Athletes marked `NR` get `NOC_LIMIT`, and other markers are dropped because they qualified
  nobody.
- **Meets:** Asian Championships.

### 2.3 Places below a printed top

- **Recorded:** 26 November 2026.
- **Decision:** An unranked athlete is `NOC_LIMIT` if two compatriots are ranked and the athlete's total beats the last
  ranked total. Everyone else is `UNPLACED`. An entry that started no apparatus is `INCOMPLETE`.
- **Meets:** Asian Games and South American Games, whose finals rank 24 with two per country. Entries that started
  nothing are at the World Championships, Commonwealth Games, Junior Pan American Championships and Asian Championships.

### 2.4 A title with medallists but no ranking

- **Recorded:** 26 November 2026. Changed on 30 December 2026.
- **Decision:** Use the ranking that the organizer publishes apart from the book. Only if there is none, calculate it from
  the scores, check it against the medallists, and break ties in the TR's order.
- **Evidence:** The European Championships' senior men's book prints only the medallists, dated on qualification day. The
  81 all-arounders' totals put them first to third (82.833, 82.832 and 81.899).
- **Why it changed:** The ranking was first calculated, and its one tie, at 77.798, was broken on the total E score, which
  put CASSAM CHENAI 28th and SPONEVIK 29th. European Gymnastics' own ranking has them the other way round, as TR Art. 7
  does: SPONEVIK's best five apparatus scores add up to 65.732, and CASSAM CHENAI's to 65.298. Neither is on the final
  list of 24, so neither has a rank now ([4.6](#46-the-european-championships-final-list)).

### 2.5 Athletes who missed an apparatus

- **Decided:** 29 December 2026 as a general rule. It was agreed earlier for the Trofeo Città di Jesolo.
- **Decision:** Keep a printed rank. Use `INCOMPLETE` where the book gives none.
- **Reason:** The CoP Appendix gives these athletes `DNF` and no rank, but the book is the published result.
- **Evidence:** The International Gymnix, Luxembourg Open, Oceania Championships (WAG seniors), Junior Pan American
  Championships, Senior Team International (WAG), Trofeo Città di Jesolo and West Asia Championships rank some of them.
  Other meets do not.

### 2.6 When a team is incomplete

- **Decided:** 29 December 2026.
- **Decision:** A team is `INCOMPLETE` only when it has no score at all on an apparatus.
- **Reason:** The documents said "short of counting scores". The CoP Appendix ranks a team that has one score on every
  apparatus, and `common.rank_status` already works that way. Many meets rank teams with one or two scores on an
  apparatus.

### 2.7 Rank basis

- **Decided:** 29 December 2026.
- **Decision:** MAG and WAG rankings state `ADJUSTED` or `CALCULATED` when their ranks are not all the book's.
- **Reason:** Only mixed teams stated it, so re-ranked MAG and WAG meets were stored as `PRINTED`.
- **Added on 30 December 2026:** `SCORES` files state the basis too, and a vault qualification states it for each of its two
  rankings. A single value would be wrong for one of them wherever only one list has corrected ranks: the first-vault list
  at the Mediterranean Games (WAG SR) and the European Championships (WAG JR), and the two-vault list at the Trofeo Città
  di Jesolo (WAG JR).

## 3. Ties

### 3.1 Junior ties stay as printed, unless the official results break them

- **Decided:** 29 December 2026. The exception was added on 30 December 2026.
- **Decision:** Keep junior ranks as printed, shared or split. If the meet's official results published elsewhere break
  a tie, use their ranks. Never break a junior tie from the scores.
- **Reason:** TR Art. 7 says that junior ties "may not be broken", but a rule does not show what the meet did. Published
  results do.
- **Evidence:** Most junior finals share ranks, and the International Gymnix book says so "in accordance with the new
  recommendations". Many books still split ties in qualification, including those of the European, Asian and Junior Pan
  American Championships. The Luxembourg Open's junior tables follow no single rule. The Youth Olympic Games' own rules
  break ties.
- **Evidence for the exception:** The Junior Pan American Championships' book shares 50 ranks that the scoring provider's
  export and USA Gymnastics' copies of the results break in the same way. FIG's men's results break one of these ties
  and share another. The files keep the broken ranks, and `CORRECTIONS.csv` logs all 50. See
  [the evidence](#71-evidence-checked).

### 3.2 A tie-break report wins over its table

- **Recorded:** 23 November 2026 for the Asian Championships, and 8 December 2026 for the Trofeo Città di Jesolo.
- **Decision:** Write the rank from the book's own tie-break report when the results table differs.
- **Evidence:** The Asian Championships' senior men's tables split two ties that are equal on E and D, and the report
  shares them. Jesolo's tables repeat the previous page's rank at the top of a page, and the report breaks the tie. One
  of those is a junior rank. The rule still holds there, because the tie-break is the book's own. The European
  Championships' junior women's first-vault table leaves out PILIAROVA (SVK). The later report lists them 22nd, and 84
  other ranks move by one.

### 3.3 Shared senior ranks on secondary lists

- **Decided:** 29 December 2026.
- **Decision:** Keep them as printed.
- **Reason:** They are first-vault lists and apparatus placings inside an all-around final, so no title depends on them.
- **Meets:** Central American and Caribbean Games, Asian Games.

## 4. Limits per country

### 4.1 When Competition I decides the title

- **Decided:** 29 December 2026 as a general rule.
- **Decision:** Follow the directives, then the published podium, then the printed ranking. Never apply the limit by
  default.
- **Reason:** The TR limits the all-around and apparatus *finals* (Art. 5.1.4, 5.1.5 and 5.3.3). It does not cover a title
  that Competition I decides, and meets differ.
- **Evidence:** The Asian and European Championships, Asian Games, South American Games and Luxembourg Open publish
  rankings that place two per country. The African and Junior Pan American Championships, the West Asia Championships and
  the International Gymnix rank everyone and limit the medals. The sources of the Oceania Championships, the South American
  Youth Games, the Trofeo Città di Jesolo and the Senior Team International state no limit.
- **Why there is no default:** In six all-around rankings a third compatriot is 3rd. Three of them won the bronze: MALIK,
  NEUMANN and MEANEY (AUS), on the Oceania medallists pages. The other three did not: the African junior men and women,
  and the Junior Pan American women.

### 4.2 A limit on medals moves the medal, not the rank

- **Decided:** 1 January 2027.
- **Decision:** Keep every rank that the book prints, and store the medal apart from it. Where medals are limited per
  country, they go to the first three athletes within the limit. The CSV files state them in the optional `Medal` column,
  and the results store them as `medal`.
- **What it replaces:** Since December 2026, the West Asia Championships and the International Gymnix senior finals had
  been re-ranked: a third compatriot lost the rank, and everyone below moved up. That lost the real placing. The 45 `RANK`
  corrections that did it are removed, and the printed ranks are back.
- **Reason:** The sources limit who is awarded. None of them takes a rank away. The TR limits who takes part in a final
  (Art. 5.1.4, 5.1.5 and 5.3.3), and does not cover a title that Competition I decides.

| Meet | What the sources say | Medals that differ from the first three ranks |
|---|---|---|
| African Championships | The directives of both age categories, [18377](https://www.gymnastics.sport/asset.php?id=fidb_21764) and [18378](https://www.gymnastics.sport/asset.php?id=fidb_21765) (p. 3): "For the All-Around ranking only 2 gymnasts per federation will be awarded." [Gymnastics South Africa](https://gymnasticssa.co.za/news-article/south-africa-shined-at-the-19th-african-artistic-gymnastics-championships/) reports the bronze of both its juniors. | All-around bronze: DAVIES VANEETVELDE (RSA, MAG JR) and DU PLESSIS (RSA, WAG JR), both 4th |
| Junior Pan American Championships | The book's medallists page (p. 88) gives the women's bronze to MACEY. [USA Gymnastics](https://usagym.org/juniors-win-four-medals-three-gold-on-day-2-of-artistic-pan-ams/) says that its gymnasts in 3rd and 4th "were not medal-eligible due to the two-per-country limitation", and still counts them as 3rd and 4th. | All-around bronze: MACEY (CAN, WAG JR), 5th |
| International Gymnix | [Directives](https://www.gymnastics.sport/asset.php?id=fidb_21128) (p. 4): "Maximum 2 per country for awards (TBC by February 13)". The book ranks three Canadians first to third on senior floor, and its medallists page gives the bronze to BAUMGARTL. | Senior floor bronze: BAUMGARTL (GER), 4th |
| West Asia Championships | [Directives](https://www.gymnastics.sport/asset.php?id=fidb_23257): "Maximum of 2 gymnasts per federation may qualify to each apparatus final". FIG's podiums leave out the third compatriot. | Five of the seven junior men's titles: all-around, floor, rings, vault and high bar. Rings and high bar have no bronze. |

### 4.3 The limit never changes a qualifying rank

- **Decided:** 29 December 2026.
- **Decision:** In qualification the limit shows only as `NR`.
- **Changed on 1 January 2027:** The decision also said that the limit could change the ranks of a final ranking. It no
  longer does ([4.2](#42-a-limit-on-medals-moves-the-medal-not-the-rank)).

### 4.4 Ranks printed by mistake for a third compatriot

- **Recorded:** 25 November 2026.
- **Decision:** Leave the rank blank and log it.
- **Evidence:** The South American Games' women's all-around final ranks two per country. Three athletes who were third for
  their country still print their rank in the whole field, and two of those ranks are also held by other finalists.
- **Still holds after [4.2](#42-a-limit-on-medals-moves-the-medal-not-the-rank):** This list places two per country, so the
  printed number is not a place in it.

### 4.5 Gymnix senior qualification

- **Decided:** 29 December 2026.
- **Decision:** Keep the printed `Q` markers, although more than two Canadians have one on bars, beam and floor.
- **Reason:** The markers show who competed in the finals. The limit was applied only to the finals' medals.

### 4.6 The European Championships' final list

- **Decided:** 30 December 2026.
- **Decision:** The all-around title of MAG SR, WAG SR and WAG JR has the ranks of European Gymnastics' "All-Around Results -
  Top 24". Every other gymnast keeps a total without a rank.
- **Reason:** The directives say that "a separate All-Around Final result list" has 24 gymnasts, with "a maximum of 2
  gymnasts per Federation". The books leave the list out.
- **Evidence:** The three lists agree with the qualification's ranking once two gymnasts per federation are applied. Nine
  gymnasts lose a place in the first 24 to the limit. The medallists do not change.
- **Also corrected:** The files left out two gymnasts whom the reports list without a rank, because they missed an
  apparatus: COTIRLAN (MAG SR) and LEIZEROVICH (WAG SR). They are now `INCOMPLETE`.

## 5. Totals, penalties and vault

### 5.1 Team penalties

- **Recorded:** 23 November 2026. Confirmed on 29 December 2026.
- **Decision:** Store the whole penalty in the team's `SJ Penalty`, and each apparatus total as the sum of its counting
  scores.
- **Reason:** The CoP takes some penalties off an apparatus total, and books print them in different places. One rule keeps
  the counting scores checkable.
- **Evidence:** The Asian Championships take 0.3 off Lebanon's junior beam total and 0.3 off its team total. The
  Luxembourg Open, the Central American and Caribbean Games, the Mediterranean Games and the Senior Pan American
  Championships print the penalty beside the team's total.

### 5.2 Individual attire penalties

- **Recorded:** 1 December 2026. Confirmed on 29 December 2026.
- **Decision:** Store the penalty wherever the book took it, and accept the importer's warning.
- **Evidence:** The CoP takes it once per session or phase. The West Asia Championships took 0.3 off every apparatus
  result, but only once off the all-around total.

### 5.3 A bonus with no column

- **Recorded:** 8 December 2026.
- **Decision:** Write the bonus as `B` 0.1 when the arithmetic proves it.
- **Evidence:** Eleven men's routines at the Senior Team International print a total 0.1 above their parts. British
  Gymnastics' own results agree, and none is on pommel horse, which has no stick bonus.

### 5.4 The two-vault average

- **Decided:** 29 December 2026.
- **Decision:** Expect truncation, and accept a book's rounding.
- **Reason:** The CoP states truncation only for the average of the E scores. Most books also truncate the vault average.
- **Evidence:** The Trofeo Città di Jesolo rounds. The South American Games, the South American Youth Games and the
  International Gymnix print some averages rounded up.

### 5.5 A blank second vault that counted as zero

- **Recorded:** 25 November 2026. Confirmed on 29 December 2026.
- **Decision:** Write `INVALID_VAULT` when the printed result is half of the first vault.
- **Evidence:** The South American Games' men's vault final ranks ROSTAGNO 8th with 6.037, half of 12.075. The CoP Appendix
  would give `DNF` and no rank if the vault was not started.

### 5.6 A judged vault that did not count

- **Recorded:** 8 December 2026.
- **Decision:** Store the printed zero as `INVALID_VAULT`.
- **Evidence:** In the Trofeo Città di Jesolo's senior final, ESPONDA crashed the first vault and then withdrew. The vault
  was judged at 11.750, but the book prints zeros and `DNF`.

### 5.7 No vault bonus for juniors

- **Decided:** 29 December 2026.
- **Decision:** The 0.2 bonus for two vaults applies to senior women only.
- **Evidence:** The CoP's junior modifications (10.4) remove it. No junior file of 2026 has a `Combined Bonus`.

## 6. Teams, qualifiers and hors concours

### 6.1 A gymnast from the country's other team

- **Recorded:** 29 December 2026.
- **Decision:** Correct the team's total after showing the evidence to the user.
- **Evidence:** The Luxembourg Open's senior men's team page counts BACUETI for Australia. The entry list and start lists
  have the gymnast in `AUS 2`, in another group than `AUS 1`. The total goes from 209.816 to 207.316, and the rank
  stays 8. The Gymternet has the same total.

### 6.2 Members who did not compete

- **Recorded:** 6 December 2026 for the International Gymnix, and 29 December 2026 for the Luxembourg Open. The conditions
  were added on 30 December 2026, for the European Championships.
- **Decision:** Keep them on the team through `DNS` rows, under the conditions of
  [rules 4.1](mag-wag-meets.md#41-members-who-did-not-compete).
- **Reason:** A team at a bigger meet usually has five gymnasts. One of them may not compete at all, because the others
  are expected to score higher or because of a slight injury. They are still a member and a medallist.
- **Evidence:** KAWAKAMI and PACH were entered with their teams and then withdrew from the Gymnix. DESMET is on every
  start list and on the Luxembourg medallists page, but in no results report. D'ANIELLO is on every start list and on the
  medallists page of the European Championships (WAG JR, silver), but in no results report.
- **Also added:** 20 team medallists of four other meets, who are on the medallists pages and in no results. The start lists
  of the Mediterranean Games have six of them. The books of the World Championships (6), the Asian Championships (4) and
  the Junior Pan American Championships (4) have no Competition I start lists, so these 14 have a row on every apparatus.
  The sporttech.io export of the Junior Pan American Championships has no routine for its four either.
- **Not added:** Five other entrants of the European Championships are in no results either. The start lists have them, but
  nothing in the book names them on a team.

### 6.3 Team roles wherever members are listed

- **Decided:** 29 December 2026.
- **Decision:** State the roles at every meet whose book lists team members.
- **Reason:** The Asian Games and South American Games were exempt because their totals identify every member whose score
  counted. A member whose scores were all dropped would still be missed.

### 6.4 The number of counting scores

- **Decided:** 29 December 2026.
- **Decision:** Record it in the format sheet. The missing check was a gap until 30 December 2026
  ([6.8](#68-a-zero-that-counts)).
- **Evidence:** Four count at the Senior Team International (MAG), the South American Games and the South American Youth
  Games, and two at the Youth Olympic Games. Three count elsewhere.

### 6.5 The host's wild card

- **Decided:** 29 December 2026.
- **Decision:** Cite the World Challenge Cup rules, Art. 5, as the likely reason for a ninth finalist.
- **Evidence:** STOIMENOVA (BUL) was first reserve on beam in Varna, started first and was ranked with the eight
  qualifiers. The book gives no reason, but the host's wild card fits every fact.

### 6.6 Hors concours scores

- **Decided:** 29 December 2026.
- **Decision:** Missing hors concours scores are expected at a World Challenge Cup.
- **Evidence:** WCC rules, Art. 5, keep these gymnasts off the official results lists. Koper, Szombathely, Tashkent and
  Varna print no results for them.

### 6.7 Replacements

- **Decided:** 29 December 2026.
- **Decision:** Leave the marker of a replacement as printed or blank.
- **Evidence:** TR Art. 6 lets a compatriot who ranked above the first reserve take the place. The African Championships
  and South American Games print no `NR` for such athletes.

### 6.8 A zero that counts

- **Decided:** 30 December 2026.
- **Decision:** Work out a team's counting scores from the numbers up and counting in the meet's format. A `0.000` counts
  when the team has no more scores than count.
- **Reason:** `common.Output.team_roles` marked the fewest scores that made the printed total. A zero adds nothing, so it
  was marked `DROPPED` even when the team had no other score to count.
- **Evidence:** The South American Games' book shades discarded scores, and does not shade ORTIZ's zero on bars (BOL). The
  African Championships' books print counting scores in bold, including the zeros of SOW Abdoulaye and SAMB (SEN) on
  high bar and MGBAKOBO (CMR) on pommel horse. SODEA's zero beside MGBAKOBO's is not bold, so it was dropped.
- **Meets:** Those two, the Commonwealth Games (NG Chun Chen, MAS, vault) and the Pan American Championships (CERNA, ECU,
  junior rings; ARANCIBIA, BOL, senior vault). Seven scores changed, and no total or rank.
- **Numbers up:** The largest line-ups in the results give five for the Luxembourg Open, and six for the Trofeo Città di
  Jesolo and the Senior Team International. Their directives were not read for this.

### 6.9 Tied scores for the last counting place

- **Decided:** 30 December 2026.
- **Decision:** When two teammates tie for the last counting place, the score that the book marks as counting is
  `COUNTING`. If the book marks neither, the first row of the scores file is.
- **Reason:** The parsers took the first row at most meets, although most books show which score was discarded.
- **Evidence:** Of the 41 ties in the 2026 books, 30 already agreed with the book and eight did not. The books discard the
  higher E score in some ties and the lower in others, so a rule cannot replace the mark.
- **Meets corrected:** Central American and Caribbean Games (MEX pommel horse; PAN bars), European Championships (ISR
  junior vault), Pan American Championships (BRA junior floor; BRA senior pommel horse), World Championships (ESP pommel
  horse; CAN rings) and Youth Olympic Games (RSA floor). No total or rank changed.
- **Not known:** The Trofeo Città di Jesolo's book marks no scores. Its three ties are CHN senior floor (LI or CHU), ITA
  junior beam (RINALDI or PICCARI) and FRA junior vault (CHAYANI or N'DIAYE).

## 7. Follow-ups

These imported results or files do not follow the current rules yet. Remove a row when it is done.

| # | Meet | What to do | Rule |
|---|---|---|---|
| 8 | Code comments | Six files cite the archived `competition-models.md`: `ResultReconciler`, `CompetitionResultsService`, `MixedTeamImportTest`, `SwissCupImportTest`, `parse_2026_asian_championships.py` and `parse_2026_swiss_cup.py`. | – |
| 9 | `parse_2026_youth_olympic_games.py` | Correct the comment that says three compete and two count in the team final. Two compete, and both count. | [9.1](mag-wag-meets.md#91-youth-olympic-games-2026) |

### 7.1 Evidence checked

These sources were compared with the files on 29 December 2026, and those on medals and the limit per country on 1 January
2027.

- **European Championships, MAG SR.** European Gymnastics' [results page](https://www.europeangymnastics.com/event/2026-european-championships-mens-artistic-gymnastics-zagreb-cro/results)
  has the "All-Around Results" that the book leaves out. It matches the calculated ranking except for one tie: SPONEVIK is
  28th and CASSAM CHENAI is 29th.
- **European Championships, limit per country.** The men's and women's directives say that "a separate All-Around Final
  result list" has 24 gymnasts, with "a maximum of 2 gymnasts per Federation". European Gymnastics publishes that list for
  MAG SR, WAG SR and WAG JR. The files now follow it ([4.6](#46-the-european-championships-final-list)).
- **Junior Pan American Championships, ties.** The book shares 50 ranks that sporttech.io's export breaks. The copies that
  USA Gymnastics publishes for the
  [men](https://static.usagym.org/PDFs/Results/2026/m_26jrpanamchamps_eventqual.pdf) and
  [women](https://static.usagym.org/PDFs/Results/2026/w_26jrpanamchamps_eventqual.pdf) break all 50 in the same way. FIG's
  men's results give only the leading places. They break the tie for 6th on floor, but share 4th on the high bar.
- **Third compatriots.** FIG's results rank a third compatriot in the all-around of the Junior Pan American Championships
  (MAG) and the South American Youth Games (MAG). This shows that they kept their ranks. It does not show whether medals
  were limited.
- **West Asia Championships, MAG JR.** FIG's podiums match the stored medals in every title.
- **African Championships, seniors.** [Radio Algérie](https://news.radioalgerie.dz/en/node/84673) reports the bronzes of
  COGAT and LAROUI (ALG). The senior podiums are the same with and without the limit. No document of the Union Africaine de
  Gymnastique could be read, and FIG's results page has no all-around podium.
- **Junior Pan American Championships, limit per country.** The [directives](https://www.gymnastics.sport/asset.php?id=fidb_21451)
  (p. 3) state no limit, and adopt "the FIG rules for Junior category". The men's medals are the same either way.
- **International Gymnix, all-around.** The limit on awards covers it, and the medals are the same either way.
- **Meets that state no limit.** These directives or books state none for the all-around, so the printed ranking gives the
  medals: Oceania Championships ([18530](https://www.gymnastics.sport/asset.php?id=fidb_22255) and
  [18531](https://www.gymnastics.sport/asset.php?id=fidb_21327)), South American Youth Games
  ([pp. 10-11](https://www.gymnastics.sport/asset.php?id=fidb_22019)), Trofeo Città di Jesolo
  ([p. 2](https://www.gymnastics.sport/asset.php?id=fidb_21382)) and Senior Team International, WAG
  ([p. 2](https://www.gymnastics.sport/asset.php?id=fidb_23147)).
