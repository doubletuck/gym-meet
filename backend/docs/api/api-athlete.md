# Athlete API

Base path: `/api/athletes`

Athlete search, and an athlete's career: their best results, then every meet
they entered. Public, cached and revalidated like the [Event API](api-event.md)'s
`GET` endpoints.

---

## Endpoints

### GET /api/athletes?q=&noc=&discipline=

Athletes matching every filter given. A name or a country is needed: with
neither, or with only a discipline, the list is empty.

- `q`: athletes whose name, or another spelling of it a source printed, contains
  every word of `q`, ignoring case and word order: `nemour`, `Kaylia NEMOUR` and
  `nem kay` all find Kaylia Nemour. Accents are matched as written.
- `noc`: athletes who have entered a meet for the country, at any meet, so an
  athlete who changed federation, or competed as a neutral athlete, is found
  under each country they have entered for. Neutral athletes' codes (`AIN`,
  `AIN1`, `AIN2`) are one country, `AIN`.
- `discipline`: athletes of the discipline.

By surname then given name. Without `noc`, at most 50; a country's athletes
are all listed.

**Query Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| q | String | Optional. Words to match; a blank `q` matches no name |
| noc | String | Optional. A country's IOC code, any case |
| discipline | String | Optional. `MAG` or `WAG` |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Returns a list of [AthleteSummaryResponse](#athletesummaryresponse-object) |
| 400 Bad Request | `discipline` isn't a discipline |

### GET /api/athletes/countries

Every country athletes have entered a meet for, by code, with how many athletes
in each discipline have entered for it. An athlete who entered for two
countries counts under both; neutral athletes' codes are one country, `AIN`.

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Returns a list of [AthleteCountryResponse](#athletecountryresponse-object) |

### GET /api/athletes/{id}

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| id | Long | Athlete ID |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Returns [AthleteResponse](#athleteresponse-object) |
| 404 Not Found | No athlete with the given ID |

---

## Data Objects

Fields marked nullable may be `null`; every field is always present.

### AthleteSummaryResponse Object

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Athlete ID |
| surname | String | |
| givenName | String | |
| discipline | String | `MAG` or `WAG` |
| birthYear | Integer, nullable | |
| noc | String, nullable | The country of their most recent entry (IOC code) |
| otherNocs | List | The other countries they have entered for, most recent first: a change of federation, or competing as a neutral athlete. Empty when none |
| latestEvent | Object, nullable | The meet of their most recent entry, `{slug, title, shortName, startDate, endDate}` as on [PersonalBest](#personalbest-object) |

### AthleteCountryResponse Object

| Field | Type | Description |
|-------|------|-------------|
| noc | String | The country (IOC code); `AIN` for every neutral athletes' code |
| mag | Integer | How many MAG athletes have entered for it |
| wag | Integer | How many WAG athletes have entered for it |

### AthleteResponse Object

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Athlete ID |
| surname | String | |
| givenName | String | |
| discipline | String | `MAG` or `WAG` |
| birthYear | Integer, nullable | |
| birthDate | Date, nullable | Their full date of birth (`2006-12-30`), where known; many athletes have only a `birthYear` |
| otherNames | List | Other spellings sources have printed, as `Given Surname` |
| personalBests | List | [PersonalBest](#personalbest-object) objects: their best routine score on each apparatus they have one on, in Olympic order |
| allAroundBest | Object, nullable | `{total, event, competition}`: their best all-around total from a whole all-around in one competition — a score on every apparatus. A split competition's combined total (e.g. two days added together) and a partial total some national results print don't count. `event` and `competition` as on [PersonalBest](#personalbest-object) |
| entries | List | [Entry](#entry-object) objects, one per meet entered, newest first |

### PersonalBest Object

The best routine on one apparatus. Each vault attempt is a routine of its own;
a routine that wasn't completed, or has no score, doesn't count. On a tie, the
earlier.

| Field | Type | Description |
|-------|------|-------------|
| apparatus | String | Apparatus code |
| score | Double | The routine's score |
| routine | [Routine](api-competition.md#routine-object) | Its breakdown: D, E, bonus and penalties, as on the competition's results |
| vault | Integer, nullable | Which of the competition's two vaults it was, `1` or `2`; `null` on other apparatus, or where only one vault was expected |
| event | Object | `{slug, title, shortName, startDate, endDate}` of the meet; `shortName` is a few words for it, e.g. `Euros 2026` |
| competition | [CompetitionSummaryResponse](api-competition.md#competitionsummaryresponse-object) | Where it was scored, for a link to its results page |

### Entry Object

| Field | Type | Description |
|-------|------|-------------|
| event | Object | `{slug, title, shortName, startDate, endDate}`, as on [PersonalBest](#personalbest-object) |
| noc | String | The country they competed for (IOC code) |
| club | String, nullable | The club they entered for, where the entry list names one (national meets) |
| entryStatus | String | `COMPETITOR`, `RESERVE`, `WITHDRAWN` or `HORS_CONCOURS`, as the entry list shows them; a reserve, withdrawn or hors concours athlete usually has no competitions |
| competitions | List | The competitions they have results in, in the order they're held, across their divisions of the meet (a Youth Olympic Games gymnast's men's or women's and the mixed team's: one entry per meet), each `{competition, allAround, team, scores}`: `competition` a [CompetitionSummaryResponse](api-competition.md#competitionsummaryresponse-object); `allAround` their `{rank, rankStatus, medal, total, qualification, purpose}` in it, nullable; `team` the `{noc, rank, rankStatus, medal, total, qualification, purpose}` of the team they competed for, where the competition ranks teams (a team being their country's entry, as teams aren't rostered), nullable; `scores` their scores in Olympic order, each a [ScoreRow](api-competition.md#scorerow-object) without `bib`, `athlete`, `noc`, `club` and `teamRole` but with `apparatus`. A split competition's part shows that day's all-around. `rankStatus` is as on [AllAroundRow](api-competition.md#allaroundrow-object), and `purpose` is what the ranking the result comes from is for (`QUALIFYING`, `FINAL` or `INFORMATIONAL`): `medal` is the medal won in a `FINAL` ranking, including where Competition I decided the title, as on [AllAroundRow](api-competition.md#allaroundrow-object): read it instead of working it out from `rank`. A mixed team's final rounds list the athlete's routines with `team` null: the team's results are in `mixedTeam` |
| rankings | List | The split competitions' combined standings they placed in, each `{ranking, allAround, apparatusStandings}`: `ranking` a [RankingSummaryResponse](api-ranking.md#rankingsummaryresponse-object), for a link to its page; `allAround` their combined all-around `{rank, rankStatus, medal, total, qualification, purpose}`, nullable; `apparatusStandings` their `{apparatus, rank, rankStatus, medal, total}` on each apparatus. Empty at a meet with no split competition |
| mixedTeam | Object, nullable | The mixed team the athlete was a member of, whether or not they competed ([mixed-teams.md](../mixed-teams.md#43-members-and-medallists)), `{noc, results}`: its qualification, then each final round, each `{slug, name, discipline, ageCategory, rank, rankStatus, medal, total, qualification, purpose}`, `slug` and `name` being the results page's in the mixed division. Every member shares its `medal`, won in its `FINAL` round. `null` when none |
