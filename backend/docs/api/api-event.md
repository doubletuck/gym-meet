# Event API

Base path: `/api/events`

Gymnastics meets, where `Event` is the named meet (e.g. "2026 European
Championships"). An event is made up of divisions, one per discipline and age
category, each with its own title, dates, entrants, competitions and rankings
([data-model.md](../data-model.md)). Its results are read through the
[Competition API](api-competition.md) and the [Ranking API](api-ranking.md).

The `GET` endpoints are public. Their responses may be cached for 5 minutes
(`Cache-Control: max-age=300, public`) and carry an `ETag`, so a client
revalidating a cached response gets `304 Not Modified` when nothing has
changed. The `POST`, `PUT` and `DELETE` endpoints require a login; without one
they return `401 Unauthorized`.

The live OpenAPI description is served at `/v3/api-docs` (browsable at
`/swagger-ui.html`).

---

## Endpoints

### GET /api/events

Lists events, newest first, each with the disciplines and age categories it has
results for.

**Query Parameters**

| Parameter | Type | Required | Description |
|-----------|------|----------|-------------|
| year | int | No | Only events starting or ending in this year |
| level | String | No | Only events of this `EventLevel` code (e.g. `WORLD_CHAMPIONSHIPS`) |
| discipline | String | No | Only events with results in this discipline (`MAG`, `WAG` or `MIX`) |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | A list of [EventSummaryResponse](#eventsummaryresponse-object) objects |

---

### GET /api/events/years

Lists the years that have events, newest first: each year an event starts or
ends in, the values `GET /api/events?year=` has events for.

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | A list of years, e.g. `[2026, 2025]` |

---

### GET /api/events/{slug}

Returns an event and its competitions, grouped by discipline and age category,
with who competed in each and what each decided: its medallists, or who led
qualification.

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| slug | String | The event's slug, e.g. `2026-world-championships` |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Event found; returns [EventDetailResponse](#eventdetailresponse-object) |
| 404 Not Found | No event with the given slug |

---

### GET /api/events/{slug}/highlights

Returns an event's medal table and its best routines on each apparatus, by
discipline and age category. Kept apart from the event itself because it reads
every routine of the event; the event page loads it after the event.

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| slug | String | The event's slug, e.g. `2026-world-championships` |

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Event found; returns [EventHighlightsResponse](#eventhighlightsresponse-object) |
| 404 Not Found | No event with the given slug |

---

### POST /api/events

Creates a new event. Requires a login.

**Request Body** — [EventRequest](#eventrequest-object) (JSON)

**Validation**

- The `slug` must be unique across events.
- The pair `title` + `startDate` must be unique.

**Responses**

| Status | Description |
|--------|-------------|
| 201 Created | Event created; returns the new [EventResponse](#eventresponse-object) |
| 401 Unauthorized | Not logged in |
| 409 Conflict | An event with the same `slug`, or `title` + `startDate`, already exists |

---

### PUT /api/events/{id}

Updates an existing event. Requires a login. Replaces `slug`, `title`, `shortName`, `startDate`, `endDate`, `city`, `countryCode`, `venue`,
`apparatusSuppliers`, and `level`.

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| id | Long | Event ID |

**Request Body** — [EventRequest](#eventrequest-object) (JSON)

**Validation**

- Same duplicate checks as create: the update is rejected if it would make this
  event's `slug`, or `title` + `startDate`, match a
  *different* existing event.

**Responses**

| Status | Description |
|--------|-------------|
| 200 OK | Event updated; returns the updated [EventResponse](#eventresponse-object) |
| 401 Unauthorized | Not logged in |
| 404 Not Found | No event with the given ID |
| 409 Conflict | The update would duplicate another existing event's `slug`, or `title` + `startDate` |

---

### DELETE /api/events/{id}

Deletes an event by ID. Requires a login.

**Path Parameters**

| Parameter | Type | Description |
|-----------|------|-------------|
| id | Long | Event ID |

**Responses**

| Status | Description |
|--------|-------------|
| 204 No Content | Event deleted |
| 401 Unauthorized | Not logged in |
| 404 Not Found | No event with the given ID |
| 409 Conflict | The event still has divisions (`EventDivision` records, created by importing) and cannot be deleted |

---

## Data Objects

### EventSummaryResponse Object

Returned by `GET /api/events`.

| Field | Type | Description |
|-------|------|-------------|
| slug | String | The event's name in addresses, e.g. `2026-world-championships` |
| title | String | Event name |
| shortName | String | A few words for where the title won't fit, e.g. `Worlds 2026` |
| startDate | LocalDate | First day of competition (ISO 8601) |
| endDate | LocalDate | Last day of competition (ISO 8601) |
| city | String | Host city |
| countryCode | String | Host country as a 3-character IOC code (e.g. `NED`) |
| level | String | Competitive tier code (e.g. `WORLD_CHAMPIONSHIPS`) |
| divisions | List | `{discipline, ageCategory}` for each discipline and age category with results, e.g. `{"discipline": "WAG", "ageCategory": "SR"}` |

### EventDetailResponse Object

Returned by `GET /api/events/{slug}`. The fields of
[EventSummaryResponse](#eventsummaryresponse-object), plus:

| Field | Type | Description |
|-------|------|-------------|
| venue | String | Venue or arena name, or `null` |
| apparatusSuppliers | String | Equipment manufacturer(s), or `null` |
| divisions | List | `{discipline, ageCategory, title, figEventNumber, rules, rankings, competitions, participation, outcomes, rankingOutcomes}`, where `title` is the division's title as published (the men's and women's divisions of one meet can differ: "37th Senior European Championships" and "36th Senior European Championships"), `figEventNumber` is FIG's event number for the division, or `null` for one FIG didn't sanction, `rules` is a plain-language summary of how the division was run, ending with "Source: " and a link, or `null` where none is recorded (only mixed divisions have one), `participation` is the division's [Participation](#participation-object) across its competitions, `outcomes` holds one [CompetitionOutcome](#competitionoutcome-object) per competition, in the same order as `competitions`, `rankingOutcomes` one [RankingOutcome](#rankingoutcome-object) per ranking page, in the same order as `rankings`, and `rankings` lists [RankingSummaryResponse](api-ranking.md#rankingsummaryresponse-object) objects for the division's ranking pages, by date: a mixed team's qualification, which ranks the men's and women's Competition I, and a split competition's combined standings (the US Championships' two-day all-around), which rank all its parts. `competitions` lists [CompetitionSummaryResponse](api-competition.md#competitionsummaryresponse-object) objects in the order they're held: Competition I, team final, all-around final, apparatus finals, apparatus in Olympic order, then elimination rounds and parts |

**Example** (abridged)

```json
{
  "slug": "2026-world-championships",
  "title": "54th Artistic Gymnastics World Championships",
  "startDate": "2026-10-17",
  "endDate": "2026-10-25",
  "city": "Rotterdam",
  "countryCode": "NED",
  "venue": "Rotterdam Ahoy",
  "level": "WORLD_CHAMPIONSHIPS",
  "apparatusSuppliers": "Spieth",
  "divisions": [
    {
      "discipline": "WAG",
      "ageCategory": "SR",
      "title": "54th Artistic Gymnastics World Championships",
      "figEventNumber": "17247",
      "rules": null,
      "rankings": [],
      "competitions": [
        {
          "id": 15, "slug": "qualification", "name": "Qualification", "shortName": "Qualification",
          "discipline": "WAG", "ageCategory": "SR", "type": "C1", "apparatus": null, "round": null, "part": null,
          "match": null, "stage": null, "matchName": null,
          "purposes": { "team": "QUALIFYING", "allAround": "QUALIFYING", "apparatus": "QUALIFYING" },
          "startDate": "2026-10-18", "endDate": null
        },
        {
          "id": 11, "slug": "beam-final", "name": "Balance Beam Final", "shortName": "Final",
          "discipline": "WAG", "ageCategory": "SR", "type": "C3", "apparatus": "BB", "round": null, "part": null,
          "match": null, "stage": null, "matchName": null,
          "purposes": { "team": null, "allAround": null, "apparatus": "FINAL" },
          "startDate": "2026-10-25", "endDate": null
        }
      ]
    }
  ]
}
```

### Participation Object

Who competed. Athletes and nations count those with a completed routine. A mixed division whose qualification
ranks the men's and women's Competition I also counts the gymnasts whose scores counted there: the 2026 Youth
Olympic Games' has 78 athletes from 29 nations, although 24 athletes competed in its final. Its `routines` are
only its own competitions'.

| Field | Type | Description |
|-------|------|-------------|
| athletes | int | Athletes with a completed routine |
| nations | int | Their NOCs |
| teams | int | Teams ranked: in a division, every team in its team rankings; in a competition, those in its team ranking deciding the most; in a match, its own teams |
| routines | int | Completed routines, each vault attempt counted |

### CompetitionOutcome Object

| Field | Type | Description |
|-------|------|-------------|
| competitionId | Long | The competition, as listed in `competitions` |
| participation | [Participation](#participation-object) | Who competed in it |
| standings | List | [Standing](#standing-object)s: first the medallists of each title it decided (its `FINAL` rankings: team, all-around, then apparatus in Olympic order); then, where it qualified to later competitions, the leaders of its qualifying team and all-around rankings. Only an apparatus-format meet's qualification (one competition per apparatus) also lists its apparatus leader: a championship's qualification ranks every apparatus at once. A match placed by the ranking of its round's matches lists only its own teams: the DTB Mixed Cup's Bronze Final its bronze medallist (AUS 3), a Swiss Cup knockout match its best team as leader (GER). Empty for a competition that decided nothing (a split competition's parts), or where no result was ranked high enough |

### RankingOutcome Object

| Field | Type | Description |
|-------|------|-------------|
| rankingId | Long | The ranking page, as listed in `rankings` |
| participation | [Participation](#participation-object), nullable | Combined standings: who competed in the split competition's parts. `null` for a mixed team's qualification, whose gymnasts competed in the men's and women's Competition I |
| standings | List | As on [CompetitionOutcome](#competitionoutcome-object), from all the combined rankings of a split competition (the US Championships' all-around and apparatus champions); a mixed team's qualification lists its leader |

### Standing Object

| Field | Type | Description |
|-------|------|-------------|
| type | String | `TEAM`, `AA` or `APPARATUS` |
| apparatus | String | The apparatus of an `APPARATUS` ranking, otherwise `null` |
| purpose | String | `FINAL` (`placings` are its medallists) or `QUALIFYING` (its rank 1) |
| placings | List | [Placing](#placing-object)s by rank, then score. Ties are all listed: two gold medallists, or a published tie-break between equal scores. Hors concours results are left out |

### Placing Object

| Field | Type | Description |
|-------|------|-------------|
| rank | int | The published rank. A medallist's can be 4 or lower where medals are limited per country ([mag-wag-meets.md](../mag-wag-meets.md#35-limits-per-country) §3.5) |
| medal | String, nullable | `GOLD`, `SILVER` or `BRONZE` in a `FINAL` standing, `null` in a `QUALIFYING` one |
| athlete | Object | `{id, surname, givenName}`; `null` for a team |
| team | String | The team's name; `null` for an athlete |
| noc | String | The athlete's NOC, or the NOC the team represents (`null` if it represents none) |
| score | Double | The published total, or `null` |

### EventHighlightsResponse Object

Returned by `GET /api/events/{slug}/highlights`.

| Field | Type | Description |
|-------|------|-------------|
| divisions | List | `{discipline, ageCategory, medals, apparatus}` per discipline and age category, ordered as the event's divisions |

`medals` lists `{noc, gold, silver, bronze}` for each NOC that won a medal,
most golds first, then silvers, then bronzes. Medals are those stored with
the results of `FINAL` rankings, whatever the rank; a team's medal counts once for its NOC (a team representing no
NOC is listed by its name), and hors concours results win nothing.

`apparatus` lists [ApparatusHighlights](#apparatushighlights-object) in Olympic
order. A mixed competition's routines count toward their gymnasts' own
discipline, so a mixed division's list is empty.

### ApparatusHighlights Object

| Field | Type | Description |
|-------|------|-------------|
| apparatus | String | Apparatus code |
| score | Peak | The highest routine score, in any competition |
| difficulty | Peak | The highest D score |
| execution | Peak | The highest E score |
| difficultySpread | Spread | The spread of D scores in Competition I |
| executionSpread | Spread | The spread of E scores in Competition I |

Peaks count every completed routine, each vault attempt on its own. A peak is
`{value, athletes}`, where `athletes` lists `{athlete: {id, surname, givenName},
noc}` for everyone reaching the value, by surname; `null` when no routine has
the value.

Spreads count only Competition I, where the whole field competes once (each
gymnast's first vault), so the finalists' later routines don't weigh it towards
the best. A spread is `{count, min, q1, median, q3, max, values}`: quartiles are
interpolated between the routines either side, and `values` lists every value
in order only when there are fewer than 20 routines, too few for quartiles to
describe well (otherwise `null`). `null` when Competition I has no such score.

### EventResponse Object

Returned by the `POST` and `PUT` endpoints.

| Field | Type | Description |
|-------|------|-------------|
| id | Long | Unique identifier. |
| slug | String | The event's name in addresses |
| title | String | Event name |
| shortName | String | A few words for where the title won't fit, e.g. `Euros 2026` |
| startDate | LocalDate | First day of competition (ISO 8601, e.g. `2026-04-20`) |
| endDate | LocalDate | Last day of competition (ISO 8601, e.g. `2026-04-26`) |
| city | String | Host city |
| countryCode | String | Host country as a 3-character IOC code, as used by World Gymnastics (e.g. `GER`, not ISO-3166 `DEU`) |
| venue | String | Venue or arena name where the event is hosted and `null` if not known |
| apparatusSuppliers | String | Equipment manufacturer(s) supplying the apparatus, or `null` if not known |
| level | String | Competitive tier code of the event (e.g. `CONTINENTAL_CHAMPIONSHIPS`, `WORLD_CUP`) or `UNKNOWN` if not known |
| creationTimestamp | Instant | ISO 8601 UTC timestamp of record creation |
| lastUpdateTimestamp | Instant | ISO 8601 UTC timestamp of last update |

### EventRequest Object

Request body for `POST /api/events` and `PUT /api/events/{id}`.

| Field | Type | Required | Constraints | Description |
|-------|------|----------|-------------|-------------|
| slug | String | Yes | Max 100 characters; lowercase words separated by hyphens | The event's name in addresses |
| title | String | Yes | Max 200 characters | Event name |
| shortName | String | Yes | Max 40 characters | For where the title won't fit: the name readers use, then the year, e.g. `Euros 2026`, `Worlds 2026`, `Baku WC 2026`. The events of one competition share it |
| startDate | LocalDate | Yes | ISO 8601 | First day of competition |
| endDate | LocalDate | Yes | ISO 8601 | Last day of competition |
| city | String | Yes | Max 100 characters | Host city |
| countryCode | String | Yes | 3-character IOC code (e.g. `GER`, not ISO-3166 `DEU`) | Host country |
| venue | String | No | Max 150 characters | Venue/arena name |
| apparatusSuppliers | String | No | Max 100 characters | Equipment manufacturer(s) supplying the apparatus |
| level | String | Yes | `EventLevel` enum code | Competitive tier code of the event (e.g. `CONTINENTAL_CHAMPIONSHIPS`, `WORLD_CUP`) or `UNKNOWN` if not known |

**Example**

```json
{
  "slug": "2026-european-championships",
  "title": "2026 European Championships",
  "shortName": "Euros 2026",
  "startDate": "2026-04-20",
  "endDate": "2026-04-26",
  "city": "Stuttgart",
  "countryCode": "GER",
  "venue": "Schleyerhalle",
  "apparatusSuppliers": "Spieth",
  "level": "CONTINENTAL_CHAMPIONSHIPS"
}
```
