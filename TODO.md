# To do

This is the one list of open work on Gym Meet: meets to import, data rules to settle, gaps in the application and planned
features. Each item is short and links to its details.

- **Add an item** as soon as work is put off. Put the explanation in the document it concerns, and link to it here.
- **Remove an item** when it is done. The commit records it.
- **Meets** are tracked in [the meets list](data/2026/2026-ARTISTIC-GYMNASTICS-MEETS.csv). List one here only when it is
  next, or when something blocks it.

## Next

1. **Import the Nordic Championships 2026** (MAG and WAG, 23–25 July, Mariehamn; priority 3). The full results are on
   [Sportevent Systems](https://live.sporteventsystems.se/Score/WebScore/3688), with D and E scores, teams and finals, for
   seniors and juniors. They are web pages marked "Unofficial results", not a book, so save the pages first and write a
   parser for the format. Also:
   - Decide whether to import the juniors. The meets list names only the seniors.
   - Correct the meets list, which has the date as 21 July.
   - Check the format against the
     [regulations](https://gymdanmark.dk/wp-content/uploads/2026/02/Regulations-Nordic-Championships-2025_October.pdf).
2. **Settle the function of Superior Jury names printed without one.** Do this before parsing more meets, because the
   existing ones disagree. See [item 16 of the open items](backend/docs/instructions-results-parsing.md#6-open-items).
3. **Import the seven downloaded meets** (priority 5): Grizzly Classic, AGF Trophy, Singapore Open, Friendly Match:
   Dortmund, U18 MAG Team Competition, Pharaohs Cup and Tournoi International Combs-La-Ville. The last one has an Espoir
   division, which may need the age groups below junior.

## Blocked

- **Northern European Championships 2026** (MAG and WAG, 14–15 November, Aalborg; priority 3). The organizers published the
  results on [Elevien](https://results.elevien.com/tournaments), which needs an account. Sign in and save the results, or
  ask GymDanmark for them. The Gymternet has the
  [women's](https://thegymter.net/2026/11/16/2026-northern-european-championships-results/) and
  [men's](https://thegymter.net/2026/11/16/2026-northern-european-championships-mens-results/) results to check against. The
  meets list has the date as 12 November.

## Data and rules

- **Age groups below junior** need research and a model before they can be imported. The youth and pre-junior results of the
  2026 West Asia Championships are waiting for them. See item 13 of the
  [open items](backend/docs/instructions-results-parsing.md#6-open-items).
- **Superior Jury penalties on vault:** settle whether a penalty applies to one attempt or to the whole score (item 5 of the
  [open items](backend/docs/instructions-results-parsing.md#6-open-items)). Then show the penalty on a two-vault score, which
  the importer stores but the API and the site leave out.
- **Corrected results:** decide whether to store a corrected value with a marker that it differs from the book. Results are
  stored as published for now.
- **Event levels:** settle how `EventLevel` classifies events ([results-sourcing.md](backend/docs/results-sourcing.md)).
- **Review the parsing [open items](backend/docs/instructions-results-parsing.md#6-open-items).** The judge reference files
  may have settled items 6 and 10.

## Gaps in the application

- **MAG and WAG meets:** counting a `0.000` in a team final, where a team penalty was taken, and members who never competed.
  See [mag-wag-meets.md](backend/docs/mag-wag-meets.md#8-gaps-in-the-application).
- **Mixed teams:** two counting scores on one apparatus. See [mixed-teams.md](backend/docs/mixed-teams.md#7-gaps-in-the-application).
- **Fields that the import files do not fill:** rosters, start order, competition end dates and apparatus placings in mixed
  competitions. See [data-model.md](backend/docs/data-model.md#8-not-filled-yet).

## Front end

- **Statistics pages:** the highest D, E and total scores by apparatus, and the highest all-around scores. Choose a chart
  library first. See the [front-end plan](https://claude.ai/artifact/WgACdQ2DizExH7aYMkKwy5).
- **Country pages:** a country's athletes, team results and medals. See the same plan.
- **Best of the meet chart:** the box blends into its track, so it needs a color with more contrast.
- **Athlete results on a phone:** decide whether D, E, bonus and penalty fold under the name, as in the results tables.
- **Career grid:** a compact view of an athlete's results, once it is less busy than the
  [first mockup](https://claude.ai/artifact/LdSroeZpa2LzHwHyGCubxu).

## Before the site goes public

- Choose the hosting and the domain.
- Limit the request rate of the public API.
- Give visitors a way to report a mistake.
- Pre-render pages, so that a shared link shows a preview.

## Later

- **Links to an event's previous and next editions** wait until more seasons are imported.
- **Corrections in the application** need a sign-in and an editor role.
- **Comparisons** of athletes or teams, pages for clubs and judging panels, and a list of all years.
