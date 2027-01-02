# Competition API

Base path: `/api/competitions`

A competition's results, rebuilt as the official results print them: ranks, ties
and totals are copied as published, never recalculated. A competition's id comes
from its event's [EventDetailResponse](api-event.md#eventdetailresponse-object).

A competition is routines performed on a date ([data-model.md](../data-model.md) §3):
Competition I, which every entrant takes part in, the team final, the all-around final
or an apparatus final. Its standings are the rankings of its routines (§5). A title
decided in another competition's routines is shown with that competition, not as a
page of its own: the 2026 Asian Championships' and South American Games' team and
all-around titles, and the 2026 Asian Games' all-around title, are on Competition I.

Public, cached and revalidated like the [Event API](api-event.md)'s `GET`
endpoints. Responses are gzip-compressed when the client accepts it: a
championship qualification is about 280 KB of JSON, 28 KB compressed.

---

## Endpoints

### GET /api/competitions/{id}/results

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| id | Long | Competition ID |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Returns [CompetitionResultsResponse](#competitionresultsresponse-object) |
| 404 Not Found | No competition with the given ID |

---

## Data Objects

Fields marked nullable may be `null`; every field is always present.

### CompetitionResultsResponse Object

Which parts are filled depends on the competition:

| Competition | apparatus | allAround | teams |
|---|:-:|:-:|:-:|
| Competition I at a championship | every apparatus | ✓ | ✓ |
| Team final | every apparatus | | ✓ |
| All-Around final | every apparatus | ✓ | |
| Apparatus final, or apparatus-format Competition I (World Cup) | one apparatus | | |
| A split competition's part (US Championships' Day 1, Day 2) | every apparatus | ✓ | |

A split competition's combined standings, which rank all its parts, are a ranking page of their own
([api-ranking.md](api-ranking.md)).

Where a competition's routines are ranked more than once for one title, `allAround` and
`teams` show the ranking that decided the most: the final placings over the
qualifying standings, the qualifying standings over a ranking that decides nothing.
The competition's `purposes` say which it is.

| Field | Type | Description |
|-------|------|-------------|
| event | Object | `{slug, title}` of the competition's event |
| competition | [CompetitionSummaryResponse](#competitionsummaryresponse-object) | The competition itself |
| apparatus | List | `{discipline, apparatus, scores, rankBasis, qualificationRankBasis}` for each apparatus with scores, in Olympic order (MAG: FX, PH, SR, VT, PB, HB; WAG: VT, UB, BB, FX; a mixed competition: the men's, then the women's, since both have floor); `discipline` is the gymnasts'; `scores` is a list of [ScoreRow](#scorerow-object) ranked as published, unranked rows (e.g. did not start) last. `rankBasis` says how each score's `rank` was set, with the values of `teamRankBasis`, and is `null` where the scores have no ranking, as on a first vault whose list the book doesn't print. `qualificationRankBasis` says the same of `qualificationRank`, and is `null` where no ranking decides an apparatus final. The two can differ on vault, which a qualification ranks twice |
| allAround | List | [AllAroundRow](#allaroundrow-object) objects ranked as published |
| teams | List | [TeamRow](#teamrow-object) objects ranked as stored. A match lists only its own teams. Where one ranking places all of a round's matches, their ranks are the places there: the DTB Mixed Cup's Bronze Final lists AUS 3 and CAN 4. Where each match has a ranking of its own, they are the match's: the Swiss Cup's "Knockout Round 2 vs 5" lists FRA 1 and CHN 2 |
| teamRankBasis | String, nullable | How the ranks of `teams` were set: `PRINTED`, `ADJUSTED` (at least one rank comes from another official source or replaces a printed one, such as the final places at the DTB Mixed Cup's finals) or `CALCULATED` (the source prints no ranking); `null` where there are no teams |
| allAroundRankBasis | String, nullable | How the ranks of `allAround` were set, with the same values; `null` where there is no all-around |

### CompetitionSummaryResponse Object

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Competition ID |
| slug | String | Unique within the event, discipline and age category (see [Names](#names-and-slugs)): `qualification`, `team-final`, `all-around-final`, `<apparatus>-final` (e.g. `beam-final`), `<apparatus>-qualification` at an apparatus-format meet, or from the name for a Competition I that qualified no one (`team-and-all-around-final`); an elimination round adds `-round-<n>`, a split competition's parts `-part-<n>` |
| name | String | The competition's name: its stored name where it has one, otherwise from its rankings (see [Names](#names-and-slugs)), e.g. "Qualification", "Balance Beam Final", "Team and All-Around Final · Apparatus Qualification" |
| shortName | String | As briefly as a tile under an apparatus can put it: "Qualification" (a Competition I that qualified anyone), "Final", "AA Final", "Team Final"; with ", Part <n>" for a part |
| discipline | String | `MAG`, `WAG` or `MIX` |
| ageCategory | String | `SR`, `JR`, `JR16` or `JR17` |
| type | String | `C1` (Competition I, which every entrant takes part in), `C2` (all-around final), `C3` (an apparatus final) or `C4` (team final) |
| apparatus | String, nullable | The apparatus, for an apparatus final or apparatus-format Competition I |
| round | Integer, nullable | An elimination round within the competition, scores reset each round (Youth Olympic Games' mixed team final); `null` otherwise |
| part | Integer, nullable | The part of a split competition; `null` otherwise |
| match | Integer, nullable | One of a round's contests held side by side, each with its own teams; `null` otherwise |
| stage | String, nullable | The stored name of the stage the competition is ("Semi-finals"). For a match, the words that its round's matches' names have in common, at the start or else the end: "Knockout Round" for "Knockout Round 2 vs 5" and "Knockout Round 3 vs 4". `null` where no name is stored or the names share no words |
| matchName | String, nullable | The rest of a match's stored name ("2 vs 5", "Gold"), or all of it where the names share no words; `null` otherwise |
| purposes | Object | `{team, allAround, apparatus}`: what the competition's rankings of each type are for, `QUALIFYING` (picks who goes to a later competition; Q/R/NR marks), `FINAL` (the title's final placings and medals) or `INFORMATIONAL` (decides nothing, e.g. qualification's single-vault list, a part's daily standings); each nullable, `null` where the competition has no ranking of that type. Where its routines are ranked more than once for a title, the purpose deciding the most |
| startDate | LocalDate | The day the competition started |
| endDate | LocalDate, nullable | The day it ended, when that is after `startDate` (a competition held over two days); otherwise `null` |

#### Names and slugs

A competition is named from its rankings, so no competition is called a final it
wasn't, or a qualification it wasn't. A competition with a stored name (the 2026 DTB Mixed Cup's
"Gold Final" and "Bronze Final") takes that as its `name`; its `shortName` and `slug` are still
worked out as below.

| Competition | Name | Slug |
|---|---|---|
| Team, all-around or apparatus final | "Team Final", "All-Around Final", "Balance Beam Final" | `team-final`, `all-around-final`, `beam-final` |
| Competition I with no final ranking (Worlds) | "Qualification"; at an apparatus-format meet "Vault Qualification" | `qualification`, `vault-qualification` |
| Competition I with final and qualifying rankings | The titles it decided, then what it qualified for: "Team and All-Around Final · Apparatus Qualification" (South American Games), "All-Around Final · Team and Apparatus Qualification" (Asian Games), "Team Final · All-Around and Apparatus Qualification" (Commonwealth Games) | `qualification` |
| Competition I with final rankings only | "Team and All-Around Final" (Oceania), "All-Around and Apparatus Final" (US Championships) | from the name: `team-and-all-around-final` |
| A part | Its combined standings' name (named as a competition would be from the combined rankings, e.g. "All-Around and Apparatus Final"), then ", Part <n>" | theirs, then `-part-<n>` |
| A match (contests side by side) | As its competition, then ", Match <n>" (the short name too), unless it has a stored name: the DTB Mixed Cup's "Gold Final" (short name "Team Final, Match 1") | theirs, then `-match-<n>`: `team-final-match-1` |

### ScoreRow Object

One athlete's result on one apparatus.

| Field | Type | Description |
|-------|------|-------------|
| rank | Integer, nullable | Placement as published. In a championship qualification, vault is ranked on the first vault |
| rankStatus | String, nullable | Why `rank` is there or missing, from the same ranking, as on [AllAroundRow](#allaroundrow-object) (`NOC_LIMIT`: a third compatriot left out of the published ranking); `null` where the results don't say. `qualificationRank` has none: the limit per country leaves it, marking `qualification` `NR` |
| medal | String, nullable | As on [AllAroundRow](#allaroundrow-object), from the same ranking as `rank` |
| bib | String, nullable | Bib number |
| athlete | Object | `{id, surname, givenName}`; names in written form ("Blakely", "McDonald") |
| noc | String | The country the athlete competed for (IOC code) |
| club | String, nullable | The club the athlete entered for, where the entry list names one (national meets); `null` otherwise |
| routine | [Routine](#routine-object) | The routine; for vault, the first attempt |
| secondRoutine | [Routine](#routine-object), nullable | Vault's second attempt, when one was expected |
| combinedBonus | Double, nullable | A bonus on the combined two-vault result |
| total | Double, nullable | The result the apparatus is decided on: for two vaults, their published combination |
| qualificationRank | Integer, nullable | Placement in the ranking that decides the apparatus final |
| qualification | String, nullable | `Q`, `R1`–`R4` or `NR` |
| teamRole | String | What the score does for its team in the competition's team rankings: `COUNTING`, `DROPPED` (a team member's score left out of the team total) or `INDIVIDUAL` (no part of a ranked team: an athlete competing as an individual, a country with no team result, or a did-not-start with no role known). `COUNTING` where no team is ranked |
| doubledScore | Double, nullable | What the team's total counted for a score that counted twice, which is twice `total` (the 2026 Swiss Cup: 27.600 for 13.800); `null` otherwise |

### Routine Object

| Field | Type | Description |
|-------|------|-------------|
| status | String | `COMPLETED`, `DNS`, `INVALID_VAULT` or `UNKNOWN` |
| difficulty | Double, nullable | D score |
| difficultyInquiry | boolean | The D score was under inquiry (printed with a leading `!`) |
| execution | Double, nullable | E score |
| bonus | Double, nullable | Bonus |
| bonusDetail | List, nullable | Itemized bonus, `[{bonus, description}]` (US Championships) |
| penalty | Double, nullable | Neutral deductions |
| sjPenalty | Double, nullable | Superior Jury penalty |
| score | Double, nullable | The routine's score |

### AllAroundRow Object

| Field | Type | Description |
|-------|------|-------------|
| rank | Integer, nullable | Placement as published |
| rankStatus | String | Why the result has a rank, or why it has none: `RANKED`, `INCOMPLETE` (a partial all-around, or a team short of an apparatus total), `NOC_LIMIT` (left out of the published ranking under the limit per country), `HORS_CONCOURS`, `DID_NOT_FINISH` or `UNPLACED` (no place published) |
| medal | String, nullable | `GOLD`, `SILVER` or `BRONZE`, where the result won a medal in a `FINAL` ranking. It can differ from `rank`: where medals are limited per country, an athlete ranked third can have none and the athlete ranked fourth the bronze ([mag-wag-meets.md](../mag-wag-meets.md#35-limits-per-country) §3.5) |
| bib | String, nullable | Bib number |
| athlete | Object | `{id, surname, givenName}` |
| noc | String | IOC code |
| club | String, nullable | As on [ScoreRow](#scorerow-object) |
| total | Double, nullable | All-around total as published |
| sjPenalty | Double, nullable | Penalty on the result as a whole (negative), already deducted from `total` |
| qualification | String, nullable | Qualification to the all-around final, where the ranking qualifies to one |
| apparatusScores | Map | Score on each apparatus in this competition, keyed by apparatus code. In a split competition's combined standings ([api-ranking.md](api-ranking.md)), the sum of the parts' scores, over the parts the athlete competed the apparatus in (one part's score alone when they skipped it in the other): the combined apparatus standings can't stand in, since vault's is the two-vault title, not the all-around's one vault a day |
| parts | List | In a split competition's combined standings, the athlete's result in each part they took part in, as `{part, total, apparatusScores}`; otherwise empty |

### TeamRow Object

| Field | Type | Description |
|-------|------|-------------|
| rank | Integer, nullable | Placement as published |
| rankStatus | String | As on [AllAroundRow](#allaroundrow-object) |
| medal | String, nullable | As on [AllAroundRow](#allaroundrow-object) |
| noc | String | IOC code |
| team | String | The team's name: its NOC for a country's team, the organiser's for one of a NOC's several teams (`CAN 1`, `CAN 2` at the 2026 International Gymnix). Each is a row of its own |
| total | Double, nullable | Team total as published |
| sjPenalty | Double, nullable | Penalty on the team as a whole (negative), already deducted from `total`; the apparatus totals don't include it |
| qualification | String, nullable | Qualification to the team final, where the ranking qualifies to one |
| nextCompetition | Object, nullable | `{id, slug, name}` of the competition the team went on to. Teams of one ranking can go to different ones: the Swiss Cup's SUI goes to "Semi-finals" and FRA to "Knockout Round 2 vs 5". `null` where the team went no further or the import files don't say, which they do only for mixed teams |
| apparatusTotals | List | `{discipline, apparatus, total, doubled}` for each apparatus with counting scores, in the order of `apparatus` above: the sum of what the scores counting toward the team added (each score's `countedScore`, else its `score`); for a mixed team's qualification over the men's and women's Competition I (the Youth Olympic Games), which counts one score an apparatus, the best of them (two gymnasts tied for it both count). `doubled` is the result of the score among them that counted twice (13.800 of a 27.600 total), `null` where there is none |
| round | Integer, nullable | On a final elimination round's page, the earlier round that printed this place, for a team it eliminated: the 2026 Youth Olympic Games' mixed team round 3 lists its 4 teams, then round 2's places 5–8 (`round` 2), then round 1's 9–12 (`round` 1). A round whose matches are each ranked apart gives its losers no place, so they have a null `rank` and the `rankStatus` `UNPLACED`, highest total first: the 2026 Swiss Cup's final lists FRA 1 and GER 2, then SUI 3 (`round` 2, the semi-finals), then USA and CHN with no rank (`round` 1, the knockout). Every place is one a round printed; `null` otherwise |
| stage | String, nullable | The stored name of the stage that `round` is ("Semi-finals", "Knockout Round"); `null` where `round` is, or where the stage has no stored name |
| members | List | [TeamMember](#teammember-object) objects: the gymnasts with a score in the team's result, in bib order, then a mixed team's other members, who did not compete in it |

### TeamMember Object

The scores that made up a team's apparatus totals, and those left out of them, by gymnast.

| Field | Type | Description |
|-------|------|-------------|
| athlete | Object | `{id, surname, givenName}` |
| noc | String | The country the gymnast competed for (IOC code) |
| scores | List | `{discipline, apparatus, score, role, countedScore, doubled, rotation}` for each apparatus the gymnast has a score on in the team's result, in the order of `apparatus` above: `score` is the routine's score (for vault, the first vault; nullable, e.g. did not start), `role` is `COUNTING` or `DROPPED`, and `countedScore` what a counting score added to the apparatus total where that isn't `score` (the 2026 Swiss Cup: a score counted twice, 27.600 for 13.800; a two-vault result), `null` otherwise. `doubled` is the score's result where `countedScore` is twice it (13.800; for two vaults, their average), `null` otherwise. `rotation` is the rotation the routine was done in, where the competition had several and the source says. Empty for a member of a mixed team who did not compete |
