# Ranking API

Base path: `/api/rankings`

The results of a ranking shown as a page of its own. There are two kinds:

- **A mixed team's qualification** (the 2026 Youth Olympic Games): a ranking with no competition of
  its own in its division. It has no routines of its own, and ranks each NOC's best men's and women's
  Competition I scores.
- **A split competition's combined standings** (the US Championships' two-day all-around): the
  rankings of all its parts together, which decided the titles. Its combined all-around, team and
  apparatus rankings share one page, listed by and read through its all-around ranking (else its team
  ranking, else its first apparatus ranking in Olympic order).

A ranking's id comes from its event's [EventDetailResponse](api-event.md#eventdetailresponse-object)
(a division's `rankings`). A competition's own rankings are read with its results
([Competition API](api-competition.md)).

Public, cached and revalidated like the [Event API](api-event.md)'s `GET` endpoints.

---

## Endpoints

### GET /api/rankings/{id}/results

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| id | Long | Ranking ID |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Returns [RankingResultsResponse](#rankingresultsresponse-object) |
| 404 Not Found | No such ranking, or one that isn't a page of its own: a competition's own (read it with the competition's results), a split competition's combined ranking other than the one listing its page, or a ranking of a round's matches (the DTB Mixed Cup's final placings), shown on each match's page |

---

## Data Objects

Fields marked nullable may be `null`; every field is always present.

### RankingResultsResponse Object

| Field | Type | Description |
|-------|------|-------------|
| event | Object | `{slug, title}` of the ranking's event |
| ranking | [RankingSummaryResponse](#rankingsummaryresponse-object) | The ranking itself |
| teams | List | [TeamRow](api-competition.md#teamrow-object) objects ranked as published; a mixed team's apparatus totals are its best score on each discipline's apparatus. Combined standings: the combined team ranking's, where there is one |
| teamRankBasis | String, nullable | How the ranks of `teams` were set, as on a [competition's results](api-competition.md#competitionresultsresponse-object); `null` where there are none |
| apparatus | List | A mixed team's qualification: `{discipline, apparatus, scores, rankBasis, qualificationRankBasis}`, as on a competition's results but with both bases `null`, since the scores have no ranks here: the scores counting toward the teams, from the competitions ranked, each discipline's apparatus in Olympic order (the men's, then the women's). Each [ScoreRow](api-competition.md#scorerow-object) has no `rank` (its placing belongs to its own competition) and `teamRole` `COUNTING`. Empty for combined standings: the scores are on each part's page |
| allAround | List | Combined standings: [AllAroundRow](api-competition.md#allaroundrow-object) objects of the combined all-around ranked as published, each with the athlete's result in each part (`parts`); otherwise empty |
| allAroundRankBasis | String, nullable | How the ranks of `allAround` were set, with the values of `teamRankBasis`; `null` where there is none |
| apparatusStandings | List | Combined standings: `{apparatus, rows, rankBasis}`, the combined standings on each apparatus in Olympic order; each row is `{rank, rankStatus, medal, bib, athlete, noc, club, total, parts}`, with `rank`, `rankStatus`, `medal` (as on [ScoreRow](api-competition.md#scorerow-object)), `bib`, `club` and `total` nullable, and `parts` the athlete's result on the apparatus in each part as `{part, score}` (for two vaults, their combination). `rankBasis` says how the apparatus's ranks were set. Otherwise empty |

### RankingSummaryResponse Object

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Ranking ID |
| slug | String | Unique within the event, discipline and age category, with its competitions' slugs. A mixed team's: `qualification` for a qualifying ranking, `final` otherwise. Combined standings': named as a competition is from the combined rankings ([Names](api-competition.md#names-and-slugs)), e.g. `all-around-and-apparatus-final`; their parts' slugs add `-part-<n>` |
| name | String | A mixed team's: "Qualification" or "Final". Combined standings': as a competition's, e.g. "All-Around and Apparatus Final" |
| discipline | String | `MAG`, `WAG` or `MIX` |
| ageCategory | String | `SR`, `JR`, `JR16` or `JR17` |
| type | String | The listed ranking's: `TEAM` for a mixed team's qualification; `AA` for combined standings with an all-around |
| purpose | String | The listed ranking's: `QUALIFYING`, `FINAL` or `INFORMATIONAL` |
| startDate | LocalDate | The first day of the competitions it ranks (the men's Competition I, 7 November) |
| endDate | LocalDate, nullable | Their last day, when later (the women's, 8 November; the US Championships' second day); otherwise `null` |
