# Gym Meet Arena: design system

The design system for **Gym Meet**, an app for elite artistic gymnastics results: events, competitions, athletes and their scores across meets. Arena is meant to feel like competition day without getting in the way of the data. It uses a warm off-white floor, navy ink, and one berry accent taken from leotard colors.

## Principles

1. **Numbers first.** Scores are the content. They're always set in tabular figures and right-aligned, and the final score is the heaviest thing in its row. Everything else (D, E, country, rank past 3rd) steps back in `ink-muted` or `ink-subtle`.
2. **One accent, used on purpose.** `berry` marks what you can act on or what to look at: links, the current page, a selected filter, the best score, the highlighted athlete. If everything is berry, nothing is.
3. **Color is never the only signal.** Medal discs show the rank number, qualification badges show Q / R1 / NR, and apparatus tags show the code. Color makes each one faster to scan, but the text carries the meaning.
4. **Warm, not loud.** The personality comes from the type (Manrope headings), the navy header band and the warm neutrals. Avoid gradients, big shadows and emoji.
5. **Same system, both themes.** Every token has a light and a dark value. Text pairs meet 4.5:1 in both themes, and control borders (`line-strong`) meet 3:1.

## Content and voice

- Write titles the way a results book does: "Women's All-Around Final", "Balance Beam · Qualification".
- Use sentence case for UI ("See all competitions"). Reserve uppercase for the `eyebrow` style.
- Join meta with a middle dot: `29 May – 1 Jun 2026 · Koper, Slovenia`. Use an en dash for ranges and a true minus for deductions (−0.300).
- Print scores to 3 decimals (14.833). For an empty value, use an en dash (–) in `ink-subtle`.

## Color

| Role | Tokens | Rule |
| --- | --- | --- |
| Surfaces | `surface`, `surface-raised`, `surface-sunken`, `surface-hover` | The page is `surface`. Cards and tables are `surface-raised`. Table heads and expanded panels are `surface-sunken`. |
| Lines | `line`, `line-strong` | `line` for hairlines between rows and around cards. `line-strong` for inputs and hovered cards. |
| Text | `ink`, `ink-muted`, `ink-subtle` | Names and scores in `ink`; country, dates and D/E in `ink-muted`; eyebrows and ranks past 3rd in `ink-subtle`. |
| Brand | `navy`, `on-navy` | Only the header band (and the cover). |
| Accent | `berry`, `berry-strong`, `berry-soft`, `on-berry` | Links, the active nav item, selected chips, focus rings, the best score, the highlighted row. |
| Medals | `gold-*`, `silver-*`, `bronze-*` | The existing app.css values, unchanged. Only for medals actually awarded. |
| Qualification | `qualified-*`, `reserve-*` | Q and R1–R4 badges. NR uses `surface-sunken` with `ink-muted`. |
| Deductions | `penalty` | Penalty and Superior Jury deductions only. Never for a low score. |
| Apparatus | `app-fx` `app-vt` `app-ub` `app-bb` `app-ph` `app-sr` `app-pb` `app-hb` | Soft tints behind apparatus tags and column headers. Text on them is always `ink`. |

## Typography

There are two Google Fonts families. Load them once, in `root.tsx`'s `links()`:
`https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Manrope:wght@600;700;800&display=swap`

- **Manrope** (`--font-display`) for page titles, section titles and card headings. It's geometric and friendly, and it brings the personality.
- **Inter** (`--font-sans`) for everything else, including scores. Its tabular figures are excellent. Add `tabular-nums` (`font-variant-numeric: tabular-nums`) to every number that sits in a column or gets compared.
- Scale: `display` 32/38 · `title` 24/30 · `heading` 18/24 · `body` 15/22 · `body-sm` 13/18 · `eyebrow` 12/16 caps.
- Scores have three styles: `score-hero` 36/40 (one per page), `score` 15/22 at 600 (table cells), and `score-part` 13/18 (D, E, bonus, penalty).

If you'd rather not download fonts, the stacks fall back to the system font that the app uses today. Everything still works, it just looks less distinctive.

## Spacing, radius, elevation

- Spacing follows Tailwind's 4px grid: `space-1` 4 · `space-2` 8 · `space-3` 12 · `space-4` 16 · `space-6` 24 · `space-8` 32.
- Radius: `radius-sm` 4 for badges and tags, `radius-md` 8 for cards, tables and inputs, `radius-lg` 14 for hero panels, `radius-full` for chips and medal discs.
- Elevation: `shadow-card` is a barely-there shadow in light mode only. Dark mode separates layers with `surface-raised` against `surface`.

## Iconography

The app's own `ApparatusIcon` line drawings (24-unit grid, 1.5 stroke, round caps) are the icon set. Draw any new icon in the same way: stroked in `currentColor`, no fills. There is no logo mark yet. The wordmark is "Gym Meet" in Manrope 800, preceded by a 10px `berry` dot.

## Applying it to the app (Tailwind 4)

Replace the `@theme` block in `frontend/app/app.css` with these tokens. Each one becomes a utility (`bg-surface`, `text-ink-muted`, `border-line`, `bg-berry-soft`, `font-display`…), and the `html.dark` block swaps the values.

```css
@theme {
  --font-sans: Inter, ui-sans-serif, system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
  --font-display: Manrope, Inter, ui-sans-serif, system-ui, sans-serif;

  --color-surface: #fbf8f4;        --color-surface-raised: #ffffff;
  --color-surface-sunken: #f4efe8; --color-surface-hover: #f8f3ec;
  --color-line: #e7dfd4;           --color-line-strong: #968877;
  --color-ink: #1a2238;            --color-ink-muted: #4b5366;   --color-ink-subtle: #5f6677;
  --color-navy: #1e2a4a;           --color-on-navy: #f5f1ea;
  --color-berry: #be185d;          --color-berry-strong: #9d174d;
  --color-berry-soft: #fce8f1;     --color-on-berry: #ffffff;
  --color-qualified-fill: #dcf2e3; --color-qualified-text: #14532d;
  --color-reserve-fill: #fdf0c8;   --color-reserve-text: #6b4700;
  --color-penalty: #b42318;
  --color-app-fx: #fde4dc; --color-app-vt: #fdebc8; --color-app-ub: #d7f0ec; --color-app-bb: #e8e1fb;
  --color-app-ph: #dcebfb; --color-app-sr: #e6eed6; --color-app-pb: #f7e1ef; --color-app-hb: #e2e6ee;
  /* keep the existing --color-gold-*, --color-silver-*, --color-bronze-* */
}

html.dark {
  --color-surface: #11141c;        --color-surface-raised: #191e2a;
  --color-surface-sunken: #0c0f16; --color-surface-hover: #212736;
  --color-line: #2a3142;           --color-line-strong: #5f6985;
  --color-ink: #eef0f5;            --color-ink-muted: #a8afbf;   --color-ink-subtle: #8c94a7;
  --color-navy: #2c3b66;
  --color-berry: #f472b6;          --color-berry-strong: #f9a8d4;
  --color-berry-soft: #3a1428;     --color-on-berry: #11141c;
  --color-qualified-fill: #123a24; --color-qualified-text: #a7f0c3;
  --color-reserve-fill: #3d2e06;   --color-reserve-text: #fcdc85;
  --color-penalty: #ff8a80;
  --color-app-fx: #43211a; --color-app-vt: #3f2f0e; --color-app-ub: #123631; --color-app-bb: #2a2148;
  --color-app-ph: #132c48; --color-app-sr: #28331a; --color-app-pb: #3f1a32; --color-app-hb: #262d3c;
}

html, body { @apply bg-surface text-ink; }
```

Then swap utilities page by page. Most of the work is find-and-replace:

| Today | Arena |
| --- | --- |
| `bg-white dark:bg-gray-950` | `bg-surface` |
| `text-gray-900 dark:text-gray-100` | `text-ink` |
| `text-gray-600 dark:text-gray-400` | `text-ink-muted` |
| `text-gray-500` | `text-ink-subtle` |
| `border-gray-200 dark:border-gray-800` | `border-line` |
| `hover:border-gray-400 dark:hover:border-gray-600` | `hover:border-line-strong` |
| `hover:bg-gray-50 dark:hover:bg-gray-900` | `hover:bg-surface-hover` |
| `bg-gray-100 dark:bg-gray-800` | `bg-surface-sunken` |
| `text-blue-700 dark:text-blue-400` | `text-berry` |
| `bg-green-100 text-green-800 …` | `bg-qualified-fill text-qualified-text` |
| `bg-yellow-100 text-yellow-800 …` | `bg-reserve-fill text-reserve-text` |
| `text-2xl font-semibold` (h1) | `font-display text-2xl font-bold` |

Because each token already holds its dark value, the `dark:` variants go away for colors.


## Components

Reference designs live in the Gym Meet Arena design system artifact. Rules for each component:

### AppHeader

The app's top bar: a navy band with the wordmark on the left and the main nav on the right. It's the one big block of brand color on every page, so the content below can stay quiet.

- Background `navy`, text `on-navy`. The current page's link is fully opaque, weight 600, with a 2px `berry` underline. Other links sit at 78% opacity.
- The berry dot before "Gym Meet" is the only logo for now (there is no mark yet). It's a 10px `radius-full` circle in `berry`.
- The theme toggle sits at the far right with `on-navy` icons. Its pressed state uses a 15% white fill.
- Tailwind: `bg-navy text-on-navy`; active link `border-b-2 border-berry font-semibold`.


### EventCard

One event in the competitions list. It's a `surface-raised` card on the `surface` page, with an eyebrow for the level, a title in Manrope, and a meta line for dates, venue and city. Results chips sit at the bottom.

- Border `line`, which becomes `line-strong` on hover. Radius `radius-md`, padding `space-4`, gap between cards `space-3`.
- Title: Manrope 700, 17px, `ink`. The whole card is the link target. The chips sit above that stretched link (`relative z-10`).
- Eyebrow: `eyebrow` style in `ink-subtle`. Meta: `body-sm` in `ink-muted`, with parts joined by " · ".
- Month group headings in the list use the same `eyebrow` style.


### FilterChip

A pill for filters (discipline, year, level, country) and for result links on event cards. When selected, it says so with `aria-pressed="true"`.

- Rest: `surface-raised` fill, `line` border, `ink` text, 13px, height 28px, `radius-full`.
- Hover: border and text in `berry`.
- Selected: `berry-soft` fill, `berry` border and text, weight 600.
- Chips are spaced `space-2` apart. Don't use berry fills for anything else on the same row.


### QualificationBadge

The qualification result printed beside a qualification score. The code is always visible, and the full meaning is in `title`, so the color is never the only cue.

- Q: `qualified-fill` with `qualified-text`. R1–R4: `reserve-fill` with `reserve-text`. NR: `surface-sunken` with `ink-muted`.
- 12px, weight 700, `radius-sm`.
- Replaces the Tailwind `green-100` and `yellow-100` pairs in `parts.tsx` and `DivisionCard.tsx`.


### Placing

A rank on a 26px medal disc for 1st, 2nd and 3rd in a final. Other ranks use the same box with no fill, so the digits line up.

- Fills and numbers come from `gold-*`, `silver-*` and `bronze-*`. These are the exact values from the current `app.css`, kept as they are.
- Ranks past 3rd are `ink-subtle`, weight 700, with tabular figures.
- Use medal discs only where a medal was actually awarded (finals). In qualification, ranks are plain numbers.


### ApparatusTag

The apparatus code with its line drawing (the existing `ApparatusIcon` paths) on a soft tint. Use it for competition tabs, apparatus column headers and the athlete career grid.

- Tints: `app-fx`, `app-vt`, `app-ub`, `app-bb`, `app-ph`, `app-sr`, `app-pb`, `app-hb`. Text and icon are `ink`.
- The tint is a wayfinding aid, not the meaning. Always keep the code, and never color a score with its apparatus tint.
- Order follows `APPARATUS_ORDER`: WAG is VT UB BB FX, and MAG is FX PH SR VT PB HB.

#### As a chip

Where an apparatus is one of a competition's views or finals, its tag becomes a FilterChip on the apparatus's tint: the chip's shape and size (28px, `radius-full`, 13px), with the drawing and code inside. Views that aren't an apparatus (Team, AA) stay plain FilterChips in the same row.

- Rest: the tint, a transparent border, `ink` text.
- Hover: `berry` border.
- Selected (`aria-current="page"`): a 2px `berry` edge (border plus a 1px ring) and weight 600, keeping the tint. Text and icon stay `ink`, as on every tag, and the berry edge and weight say which one is selected.


### ScoreTable

The results table: the most-used surface in the app. Scores line up, the final score is the heaviest thing in each row, and everything else steps back.

- **Numbers**: every numeric cell is right-aligned with `tabular-nums`, so 14.833 and 13.500 align digit for digit. Always print 3 decimals for scores and E, and 1 decimal for D where the source does.
- **Hierarchy**: the final score is weight 600 in `ink`. D and E are `score-part` (13px) in `ink-muted`. Penalties are 13px in `penalty` and written with a true minus sign (−0.300, U+2212).
- **Best in column**: the top score of the table is `berry`. Use this once per column and only where it adds information (for example, when the table is sorted by something other than score).
- **Highlighted athlete** (`athleteId`): the row gets a `berry-soft` fill with a 3px inset `berry` bar on its left edge.
- **Chrome**: the header row is `surface-sunken`, uppercase, 12px, in `ink-subtle`. Rows are divided by `line` and highlight with `surface-hover` on hover. The table sits in a `radius-md` card.
- **Dropped scores** (team totals): 55% opacity on the score cell only, plus the existing text note.
- On phones the D, E and penalty columns collapse into the `gm-sub` line under the name, as `PhoneLine` does today.


### ScoreStat

The large numbers at the top of an athlete or event page: personal bests, meet counts, medal totals. There's one `score-hero` (36px) per row, and the rest use 24px.

- An `eyebrow` label in `ink-subtle`, the number in Inter 700 with `tabular-nums` in `ink`, and a source line in `body-sm` / `ink-muted`. The source line says which meet the number came from, so every best score can be traced to its meet.
- Laid out on a 4-column grid with `space-3` gaps. On phones, use 2 columns.



### SegmentedSwitch

A row of a few mutually exclusive options that switch what the page shows: an event's divisions, a competition's rounds or parts, the medal summary's views. It's a sunken track whose selected segment is raised, so it reads as one control and leaves berry to the FilterChips that often sit just below it.

- Track: `surface-sunken` fill, `radius-md`, `space-1` padding, `space-1` gap between segments. No border.
- Segment: 14px text, padding `space-1` × 10px, 6px radius inside the track. At rest `ink-muted`, `ink` on hover.
- Selected: `surface-raised` fill, `ink` text, weight 600, `shadow-card`. In dark, where the shadow is off, `surface-raised` against `surface-sunken` carries the difference.
- Links take `aria-current="page"` on the selected segment; buttons take `aria-pressed="true"`.
- Use it for 2–5 short options that swap the page's view. For filters that narrow a list, or for many options, use FilterChip instead. Never put berry on a segment.


## Reference CSS for the components

The plain-CSS versions used in the design system previews (`gm-` classes). When building in the app, translate them to Tailwind utilities using the tokens above, rather than copying the classes.

```css
@import url("https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Manrope:wght@600;700;800&display=swap");

/* Gym Meet Arena — component styles for the previews. In the app, these map to Tailwind utilities (see README). */
body { margin: 0; font-family: var(--font-sans); font-size: 15px; line-height: 22px; background: var(--surface); color: var(--ink); -webkit-font-smoothing: antialiased; }
.gm-pad { padding: var(--space-4); }
.gm-row { display: flex; flex-wrap: wrap; gap: var(--space-2); align-items: center; }
.gm-stack { display: grid; gap: var(--space-3); }
.gm-num { font-variant-numeric: tabular-nums; }

/* Eyebrow + titles */
.gm-eyebrow { font-size: 12px; line-height: 16px; font-weight: 600; letter-spacing: .08em; text-transform: uppercase; color: var(--ink-subtle); }
.gm-display { font-family: var(--font-display); font-size: 32px; line-height: 38px; font-weight: 800; letter-spacing: -.02em; margin: 0; }
.gm-title { font-family: var(--font-display); font-size: 24px; line-height: 30px; font-weight: 700; letter-spacing: -.01em; margin: 0; }
.gm-heading { font-family: var(--font-display); font-size: 18px; line-height: 24px; font-weight: 700; margin: 0; }
.gm-meta { font-size: 13px; line-height: 18px; color: var(--ink-muted); }
.gm-link { color: var(--berry); text-decoration: none; font-weight: 500; }
.gm-link:hover { color: var(--berry-strong); text-decoration: underline; }
:focus-visible { outline: 2px solid var(--berry); outline-offset: 2px; border-radius: 2px; }

/* Header */
.gm-header { background: var(--navy); color: var(--on-navy); }
.gm-header-in { display: flex; align-items: center; justify-content: space-between; gap: var(--space-4); padding: var(--space-3) var(--space-4); }
.gm-logo { font-family: var(--font-display); font-weight: 800; font-size: 18px; letter-spacing: -.01em; color: var(--on-navy); text-decoration: none; display: inline-flex; align-items: center; gap: var(--space-2); }
.gm-logo i { width: 10px; height: 10px; border-radius: 9999px; background: var(--berry); display: inline-block; }
.gm-nav { display: flex; gap: var(--space-6); font-size: 14px; }
.gm-nav a { color: var(--on-navy); opacity: .78; text-decoration: none; padding: var(--space-1) 0; border-bottom: 2px solid transparent; }
.gm-nav a:hover { opacity: 1; }
.gm-nav a[aria-current="page"] { opacity: 1; font-weight: 600; border-bottom-color: var(--berry); }

/* Card */
.gm-card { position: relative; background: var(--surface-raised); border: 1px solid var(--line); border-radius: var(--radius-md); padding: var(--space-4); box-shadow: var(--shadow-card); }
.gm-card:hover { border-color: var(--line-strong); }
.gm-card h3 { margin: var(--space-1) 0 0; font-family: var(--font-display); font-size: 17px; line-height: 24px; font-weight: 700; }

/* Chips */
.gm-chip { display: inline-flex; align-items: center; gap: var(--space-1); height: 28px; padding: 0 var(--space-3); border-radius: var(--radius-full); border: 1px solid var(--line); background: var(--surface-raised); color: var(--ink); font: inherit; font-size: 13px; cursor: pointer; text-decoration: none; }
.gm-chip:hover { border-color: var(--berry); color: var(--berry); }
.gm-chip[aria-pressed="true"] { background: var(--berry-soft); border-color: var(--berry); color: var(--berry); font-weight: 600; }

/* Badges */
.gm-badge { display: inline-block; text-decoration: none; cursor: help; border-radius: var(--radius-sm); padding: 1px 6px; font-size: 12px; line-height: 16px; font-weight: 700; letter-spacing: .02em; }
.gm-q { background: var(--qualified-fill); color: var(--qualified-text); }
.gm-r { background: var(--reserve-fill); color: var(--reserve-text); }
.gm-nr { background: var(--surface-sunken); color: var(--ink-muted); }

/* Placing: medal discs */
.gm-place { display: inline-flex; align-items: center; justify-content: center; width: 26px; height: 26px; border-radius: var(--radius-full); font-size: 13px; font-weight: 700; font-variant-numeric: tabular-nums; color: var(--ink-subtle); }
.gm-gold { background: var(--gold-fill); color: var(--gold-text); }
.gm-silver { background: var(--silver-fill); color: var(--silver-text); }
.gm-bronze { background: var(--bronze-fill); color: var(--bronze-text); }

/* Apparatus tag */
.gm-app { display: inline-flex; align-items: center; gap: 6px; padding: 3px 8px 3px 6px; border-radius: var(--radius-sm); font-size: 12px; line-height: 16px; font-weight: 700; letter-spacing: .03em; color: var(--ink); }
.gm-app svg { width: 16px; height: 16px; fill: none; stroke: currentColor; stroke-width: 1.5; stroke-linecap: round; stroke-linejoin: round; }
.gm-app-fx { background: var(--app-fx); } .gm-app-vt { background: var(--app-vt); } .gm-app-ub { background: var(--app-ub); } .gm-app-bb { background: var(--app-bb); }
.gm-app-ph { background: var(--app-ph); } .gm-app-sr { background: var(--app-sr); } .gm-app-pb { background: var(--app-pb); } .gm-app-hb { background: var(--app-hb); }

/* Results table */
.gm-table-wrap { background: var(--surface-raised); border: 1px solid var(--line); border-radius: var(--radius-md); overflow: hidden; box-shadow: var(--shadow-card); }
.gm-table { width: 100%; border-collapse: collapse; font-size: 15px; }
.gm-table th { background: var(--surface-sunken); color: var(--ink-subtle); font-size: 12px; line-height: 16px; font-weight: 600; letter-spacing: .06em; text-transform: uppercase; text-align: left; padding: var(--space-2) var(--space-3); border-bottom: 1px solid var(--line); }
.gm-table td { padding: var(--space-2) var(--space-3); border-bottom: 1px solid var(--line); vertical-align: middle; }
.gm-table tr:last-child td { border-bottom: 0; }
.gm-table tbody tr:hover td { background: var(--surface-hover); }
.gm-table .r { text-align: right; font-variant-numeric: tabular-nums; }
.gm-table .part { font-size: 13px; color: var(--ink-muted); }
.gm-table .score { font-weight: 600; }
.gm-table .best { color: var(--berry); }
.gm-table .pen { color: var(--penalty); font-size: 13px; }
.gm-table tr.me td { background: var(--berry-soft); }
.gm-table tr.me td:first-child { box-shadow: inset 3px 0 0 var(--berry); }
.gm-name { font-weight: 500; color: var(--ink); text-decoration: none; }
.gm-name:hover { color: var(--berry); text-decoration: underline; }
.gm-sub { display: block; font-size: 13px; line-height: 18px; color: var(--ink-muted); }
.gm-flag { display: inline-block; width: 16px; height: 11px; border-radius: 1px; margin-right: 6px; vertical-align: -1px; box-shadow: 0 0 0 1px rgba(0,0,0,.08); }

/* Score stat */
.gm-stats { display: grid; grid-template-columns: repeat(4, minmax(0,1fr)); gap: var(--space-3); }
.gm-stat { background: var(--surface-raised); border: 1px solid var(--line); border-radius: var(--radius-md); padding: var(--space-3) var(--space-4); }
.gm-stat-num { font-size: 36px; line-height: 40px; font-weight: 700; letter-spacing: -.02em; font-variant-numeric: tabular-nums; }
.gm-stat-num.sm { font-size: 24px; line-height: 32px; }
.gm-stat .gm-meta { margin-top: 2px; }

/* Segmented switch */
.gm-seg { display: inline-flex; flex-wrap: wrap; gap: var(--space-1); padding: var(--space-1); border-radius: var(--radius-md); background: var(--surface-sunken); }
.gm-seg-item { display: block; white-space: nowrap; padding: var(--space-1) 10px; border: 0; border-radius: 6px; background: none; font: inherit; font-size: 14px; line-height: 20px; color: var(--ink-muted); text-decoration: none; cursor: pointer; }
.gm-seg-item:hover { color: var(--ink); }
.gm-seg-item[aria-current="page"], .gm-seg-item[aria-pressed="true"] { background: var(--surface-raised); color: var(--ink); font-weight: 600; box-shadow: var(--shadow-card); }

/* Apparatus chip: a FilterChip on its apparatus's tint (add gm-app-<code>) */
.gm-app-chip { border-color: transparent; color: var(--ink); }
.gm-app-chip svg { width: 16px; height: 16px; fill: none; stroke: currentColor; stroke-width: 1.5; stroke-linecap: round; stroke-linejoin: round; }
.gm-app-chip:hover { border-color: var(--berry); color: var(--ink); }
.gm-app-chip[aria-current="page"] { border-color: var(--berry); box-shadow: 0 0 0 1px var(--berry); font-weight: 600; }
```
