"""Parse the 2026 Swiss Cup Zürich results book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_swiss_cup.py data/2026/2026-SWISS-CUP/18601-ResultsbookMedia.pdf

Writes the mixed team's PARTICIPANTS (the meet has no individual competition, so its gymnasts are entered
in the mixed division only, each row with the gymnast's own discipline), JUDGES, SCORES-C1-* and SCORES-C4-*
(one file per discipline's apparatus), RANKING-QUAL-TEAM, RANKING-FINAL-TEAM and IMPORT.json, next to the
PDF, reading event metadata from the EVENT.csv already there. Exits non-zero if any self-check fails
(docs/instructions-results-parsing.md §3; this source format is §5.31).

The organizer's (GymScore by Faxe) media book, every page with text. Five NOCs' mixed teams of two men and
two women (competition-models.md §8.8; the meet's competition rules, FIG event 18601):

- Preliminary rounds 1-3 (C1, one competition: its rounds are rotations, summed, in one session). One or
  two gymnasts a team per round, each on an apparatus of their choice; one score a team counts twice
  (the buzzer, starred on the start list).
- Knockout round (C4 round 1): match 1, 2nd v 5th, and match 2, 3rd v 4th; one man and one woman a team.
- Semi-finals (C4 round 2): the preliminary winner and the two match winners; one man and one woman.
- Final (C4 round 3): the top two of the semi-finals, all four gymnasts. Scores reset every round.

Every vault is two vaults averaged (WAG adds the 0.2 bonus for two vaults, printed under "Global"), and the
team counts the average: written as each two-vault row's `Counted Score`, as is a doubled score (twice its
total). Every score counts for its team (`Team Role` COUNTING).

- Dates: the schedule (p. 2) gives every competition on 7 November 2026.
- Bibs, licences, birth years: none printed. Bibs are assigned in the book's order (Choice of Apparatus:
  team 1-5, each team's women then men): MAG 101-110, WAG 201-210; licences are LICENCE corrections from
  FIG's list.
- Apparatus placings: each details page ranks its gymnasts; a mixed team's SCORES leave `Rank` blank. They
  are checked, not written.
- Q markers: the preliminary ranking prints Q (to the semi-finals) for the winner and * (to the knockout)
  for the rest; every team went on, so all five are `Q` (agreed with the user), and `Next Round` and
  `Next Match` say to which.
- The knockout's two matches are a ranking each, 1-2 as printed (mixed-teams.md §4.1).
- The Choice of Apparatus page is the plan printed that morning, in icons only; it isn't read.
"""
import collections, os, re, sys
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
PAGES = common.pdf_pages(PDF)
checks = common.Checks()
err = checks.err
EVENT_PREFIX = '2026-SWISS-CUP'
AGE = 'SR'
PREFIX = f'{EVENT_PREFIX}-MIX-{AGE}'
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'MIX-{AGE}'], err)
out = common.Output(OUT, corrections)
EVENT = common.read_events(OUT, EVENT_PREFIX)[PREFIX]
# The schedule (p. 2): one day
COMPETITION_DATE = '2026-11-07'

NOC_OF = {'China': 'CHN', 'France': 'FRA', 'Switzerland': 'SUI', 'Germany': 'GER', 'USA': 'USA'}
APP_CODE = {'Floor': 'FX', 'Pommel Horse': 'PH', 'Still Rings': 'SR', 'Vault': 'VT', 'Parallel Bars': 'PB',
            'Horizontal Bar': 'HB', 'Uneven Bars': 'UB', 'Balance Beam': 'BB'}
APPS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['VT', 'UB', 'BB', 'FX']}
TEAM_COLUMNS = [f'MAG {a}' for a in APPS['MAG']] + [f'WAG {a}' for a in APPS['WAG']]
SEX = {'♂': 'MAG', '♀': 'WAG'}
# The stages: the team page's heading and the details pages' -> (competition, round)
STAGES = {'PRELIMINARY ROUNDS': ('C1', None), 'KNOCKOUT ROUND': ('C4', 1), 'SEMI-FINALS': ('C4', 2),
          'FINAL': ('C4', 3)}
# The knockout's matches, by their team pages' and start lists' heading: number and printed name
MATCHES = {'2 VS 5': 1, '3 VS 4': 2}
# Each competition's name as the book prints it (C4 round 1: each match's)
NAMES = {('C1', None, None): 'Preliminary Rounds', ('C4', 1, 1): 'Knockout Round 2 vs 5',
         ('C4', 1, 2): 'Knockout Round 3 vs 4', ('C4', 2, None): 'Semi-finals', ('C4', 3, None): 'Final'}
LAST_ROUND = 3
# The round 3 start list (printed 10:12, before the competition) puts up China's Chenyi Xie, starred; Yangyu
# Zhang did round 3 (high bar) instead, his score doubled, and Xie competed no more
SUBSTITUTES = {(3, 'Chenyi Xie'): 'Yangyu Zhang'}

def body(page):
    """A page's lines below the meet header (title, venue, date)."""
    lines = page.splitlines()
    starts = [i for i, l in enumerate(lines) if re.search(r'\d+\. November 2026', l)]
    return lines[starts[0] + 1:] if starts else []

def heading(page):
    return next((l.strip() for l in body(page) if l.strip()), '')

# ---------------------------------------------------------------- entries (Choice of Apparatus)
ENTRIES = {}  # name -> {'Bib', 'Discipline', 'NOC'}

def participants():
    pages = [p for p in PAGES if heading(p) == 'Choice of Apparatus']
    if len(pages) != 1:
        err(f'Choice of Apparatus: {len(pages)} pages'); return
    gymnasts, team_lines = [], []
    for line in body(pages[0]):
        m = re.search(r'([♂♀])\s+(\S.*?)\s*$', line)
        if m:
            gymnasts.append((SEX[m[1]], m[2], line))
        t = re.match(r'^\s*(\d)?\s*([A-Z][a-z]+|USA)\s+[♂♀]', line)
        if t:
            team_lines.append(t[2])
    # Each team's name is printed on its third gymnast's line, the number on the line above it
    if [t for t in team_lines] != list(NOC_OF) or len(gymnasts) != 4 * len(NOC_OF):
        err(f'Choice of Apparatus: teams {team_lines}, {len(gymnasts)} gymnasts'); return
    rows, next_bib = [], {'MAG': 101, 'WAG': 201}
    for order, (disc, name, _) in enumerate(gymnasts, 1):
        team = list(NOC_OF)[(order - 1) // 4]
        if [g[0] for g in gymnasts[(order - 1) // 4 * 4:(order - 1) // 4 * 4 + 4]] != ['WAG', 'WAG', 'MAG', 'MAG']:
            err(f'{team}: not two women then two men')
        bib = str(next_bib[disc]); next_bib[disc] += 1
        if name in ENTRIES:
            err(f'{name}: entered twice')
        ENTRIES[name] = {'Bib': bib, 'Discipline': disc, 'NOC': NOC_OF[team]}
        given, surname = name.rsplit(' ', 1)
        rows.append({'Event Name': EVENT['Title'], 'Discipline': disc, 'Age Category': AGE,
                     'Event Start Date': EVENT['Start Date'], 'Order': str(order), 'NOC Code': NOC_OF[team],
                     'Team': NOC_OF[team], 'Bib Number': bib, 'FIG License': '', 'Name': name, 'Surname': surname, 'Given Name': given,
                     'Birth Year': '', 'Birth Date': ''})
    out.csv(f'{PREFIX}-PARTICIPANTS.csv', common.with_team(common.PARTICIPANTS), rows)

def entry(ctx, name, disc=None, noc=None):
    e = ENTRIES.get(name)
    if e is None:
        err(f'{ctx}: {name} is not on the Choice of Apparatus page'); return None
    if disc and e['Discipline'] != disc or noc and e['NOC'] != noc:
        err(f'{ctx}: {name} {disc} {noc} != entry {e["Discipline"]} {e["NOC"]}')
    return e

# ---------------------------------------------------------------- judges
# The sheet's line and time rows (German): label -> [(panel, apparatus, function)]
OFFICIALS = {
    'Linie 1 Boden F+M': [('MAG', 'FX', 'L1'), ('WAG', 'FX', 'L1')],
    'Linie 2 Boden F+M': [('MAG', 'FX', 'L2'), ('WAG', 'FX', 'L2')],
    'Linie Sprung F+M': [('MAG', 'VT', 'L'), ('WAG', 'VT', 'L')],
    'Zeit BB, UB, FX, Sekr. F': [('WAG', 'BB', 'T'), ('WAG', 'UB', 'T'), ('WAG', 'FX', 'T')],
    'Zeit Boden M, Sekr. M': [('MAG', 'FX', 'T')],
}
PERSON = re.compile(r'^(\S.*?)\s+([A-Z]{3})$')

def judges(apparatus_used):
    """The one Judges Assignments sheet, for every competition: each discipline's Superior Jury (one name,
    `TD`), its D1, D2, E1 and E2 on "All Apparatus" (a row per apparatus of the discipline the competition
    held), and the line and time judges."""
    pages = [p for p in PAGES if heading(p) == 'Judges Assignments']
    if len(pages) != 1:
        err(f'Judges Assignments: {len(pages)} pages'); return
    lines = body(pages[0])
    seats = []  # (panel, apparatus or None for every apparatus, function, name, noc)
    sj = next(i for i, l in enumerate(lines) if 'Superior Jury MAG' in l)
    halves = re.split(r'\s{3,}', lines[sj + 1].strip())
    for panel, text in zip(('MAG', 'WAG'), halves):
        m = PERSON.match(text)
        seats.append((panel, '', 'TD', m[1], m[2]))
    panel_lines = [l for l in lines if re.match(r'^\s*[DE]\d\s', l)]
    for line in panel_lines:
        # Two columns at character 74; the text layer runs the women's "E" of E1 onto the men's half
        left, right = line[:74].rstrip(), line[74:].strip()
        stray = re.search(r'\s([DE])$', left)
        if stray:
            left, right = left[:stray.start()], stray[1] + right
        for panel, text in (('MAG', left.strip()), ('WAG', right)):
            m = re.match(r'^([DE]\d)\s+(\S.*?)\s+([A-Z]{3})$', text)
            if not m:
                err(f'judges: {panel} {text!r}'); continue
            seats.append((panel, None, m[1], m[2], m[3]))
    for label, places in OFFICIALS.items():
        line = next((l for l in lines if l.strip().startswith(label)), None)
        if line is None:
            err(f'judges: no {label!r} row'); continue
        m = PERSON.match(line.strip()[len(label):].strip())
        for panel, app, function in places:
            seats.append((panel, app, function, m[1], m[2]))
    if len([s for s in seats if s[1] is None]) != 8:
        err(f'judges: {len([s for s in seats if s[1] is None])} panel judges, not 2 x 4')
    header = common.mixed_judges_header()
    rows = []
    for comp in ('C1', 'C4'):
        for panel, app, function, name, noc in seats:
            given, surname = name.rsplit(' ', 1)
            for a in ([a for a in APPS[panel] if (comp, panel, a) in apparatus_used] if app is None else [app]):
                if a and (comp, panel, a) not in apparatus_used:
                    continue  # a line or time judge of an apparatus the competition didn't hold
                rows.append({'Event Name': EVENT['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
                             'Event Start Date': EVENT['Start Date'], 'Competition': comp, 'Round': '',
                             'Panel': panel, 'Apparatus': a, 'Function': function, 'Name': name,
                             'Surname': surname.upper(), 'Given Name': given, 'NOC Code': noc})
    out.csv(f'{PREFIX}-JUDGES.csv', header, rows)

# ---------------------------------------------------------------- start lists
SL_ENTRY = re.compile(r'(\d+)\s+([♂♀])\s+(\S.*?)(\s+★)?(?=\s{2,}\d+\s+[♂♀]|\s*$)')

def start_lists():
    """Every start list -> {(competition, round, match): [(team NOC, name, starred)]}. In the preliminary
    rounds the key's round is the preliminary round (1-3) and the competition C1."""
    lists = {}
    for i, page in enumerate(PAGES):
        m = re.match(r'Start list \| (.*)$', heading(page))
        if not m:
            continue
        title = m[1]
        p = re.fullmatch(r'Preliminary Rounds - Rotation (\d)', title)
        k = re.fullmatch(r'Knockout Round (\d vs \d)', title)
        key = (('C1', int(p[1]), None) if p else ('C4', 1, MATCHES[k[1].upper()]) if k else
               ('C4', 2, None) if title == 'Semi-finals' else ('C4', 3, None) if title == 'Final' else None)
        if key is None or key in lists:
            err(f'p{i + 1}: start list {title!r}'); continue
        team, rows = None, []
        for line in body(page)[1:]:
            if line.strip() in NOC_OF:
                team = NOC_OF[line.strip()]; continue
            for e in SL_ENTRY.finditer(line):
                entry(f'p{i + 1} start list', e[3], SEX[e[2]], team)
                rows.append((team, e[3], bool(e[4])))
        lists[key] = rows
    return lists

# ---------------------------------------------------------------- team pages
def bins(line, edges):
    """The numbers on a line, each put in the column whose span holds its first character."""
    found = collections.defaultdict(list)
    for m in re.finditer(r'\d+\.\d+', line):
        for name, lo, hi in edges:
            if lo <= m.start() < hi:
                found[name].append(m.group()); break
        else:
            found['?'].append(m.group())
    return found

# The preliminary page's columns by character position: each round's D and score, the gymnast's total
PRELIM_COLUMNS = [(1, 60, 86), (2, 86, 113), (3, 113, 136), ('total', 136, 160)]
TEAM_LINE = re.compile(r'^\s{2,}(\d)\s{2,}(China|France|Switzerland|Germany|USA)\s')
MEMBER_LINE = re.compile(r'^\s+([♂♀])\s+(\S.*?)(?=\s{2,}|\s*$)')

def team_blocks(lines):
    """A team page's lines -> [(team line, [member or D-only lines])]."""
    blocks = []
    for line in lines:
        if TEAM_LINE.match(line):
            blocks.append((line, []))
        elif blocks and line.strip() and not line.lstrip().startswith(('Rank', '0')) and \
                (MEMBER_LINE.match(line) or re.fullmatch(r'\s*\d\.\d\s*', line)):
            blocks[-1][1].append(line)
    return blocks

def member_routines(ctx, lines, columns):
    """A block's member lines -> [(name, column, D, score, vault 1 D)], with the gymnast totals
    {name: total}. A D printed alone on the line above a gymnast's is their first vault's (the line's own
    D is the second's)."""
    routines, totals, pending = [], {}, {}
    for line in lines:
        m = MEMBER_LINE.match(line)
        found = bins(line, columns)
        if found.get('?'):
            err(f'{ctx}: numbers outside the columns: {line.strip()}')
        if not m:
            for col, values in found.items():
                pending[col] = values[0]
            continue
        name = m[2]
        entry(ctx, name, SEX[m[1]])
        for col, values in found.items():
            if col == 'total':
                totals[name] = values[0]
            elif len(values) == 2:
                routines.append((name, col, values[0], values[1], pending.pop(col, None)))
            else:
                err(f'{ctx}: {name} column {col}: {values}')
        if pending:
            err(f'{ctx}: a D alone above {name} with no vault: {pending}')
            pending = {}
    return routines, totals

def team_pages():
    """-> {(competition, round, match): [team: {'Rank', 'NOC', 'Total', 'Marker', 'Rounds', 'routines',
    'totals'}]}; routines (name, column, D, score, vault 1 D), the column the preliminary round (1-3) or
    'Total'."""
    found = {}
    for i, page in enumerate(PAGES):
        head = heading(page)
        k = re.fullmatch(r'KNOCKOUT ROUND (\d VS \d)', head)
        if head not in STAGES and not k:
            continue
        comp, rnd = STAGES['KNOCKOUT ROUND'] if k else STAGES[head]
        key = (comp, rnd, MATCHES[k[1]] if k else None)
        if key in found:
            err(f'p{i + 1}: a second {head} page'); continue
        prelim = comp == 'C1'
        teams = []
        for line, members in team_blocks(body(page)):
            t = TEAM_LINE.match(line)
            values = re.findall(r'\d+\.\d{3}', line)
            marker = re.search(r'\s(Q|\*|W)\s*$', line)
            if prelim:
                if len(values) != 4:
                    err(f'p{i + 1} {t[2]}: {values}')
                rounds, total = values[:3], values[3]
                routines, totals = member_routines(f'p{i + 1} {t[2]}', members, PRELIM_COLUMNS)
            else:
                rounds, total = None, values[-1]
                # One column: D then score, right of the names
                routines, totals = member_routines(f'p{i + 1} {t[2]}', members, [('Total', 60, 160)])
            teams.append({'Rank': t[1], 'NOC': NOC_OF[t[2]], 'Total': total, 'Marker': marker[1] if marker else '',
                          'Rounds': rounds, 'routines': routines, 'totals': totals})
        counted = len(re.findall(r'^\s{2,}\d\s{2,}\S', '\n'.join(body(page)), re.M))
        if counted != len(teams) or not teams:
            err(f'p{i + 1}: {len(teams)} teams parsed, {counted} ranked lines')
        found[key] = teams
    if set(found) != set(NAMES):
        err(f'team pages: {sorted(found, key=str)}')
    return found

# ---------------------------------------------------------------- details pages
DETAIL_ROW = re.compile(r'^\s+(\d+)\s+(\S.*?)\s{2,}(\d\.\d)\s+(\d+\.\d{3})((?:\s+-?\d\.\d+)*)\s+(\d+\.\d{3})\s*$')
VAULT_LINE = re.compile(r'^\s+(\d\.\d)\s+(\d+\.\d{3})((?:\s+-?\d\.\d+)*)\s+(\d+\.\d{3})\s*$')
VAULT_RANK = re.compile(r'^\s+(\d+)\s+(\S.*?)((?:\s{2,}\d\.\d+)?)\s{2,}(\d+\.\d{3})\s*$')

def extras(ctx, disc, text):
    """The cells between E and the score: a penalty printed negative, a bonus positive (MAG only)."""
    penalty, bonus = '', ''
    for v in text.split():
        if v.startswith('-'):
            if penalty: err(f'{ctx}: two penalties')
            penalty = v
        else:
            if bonus: err(f'{ctx}: two bonuses')
            bonus = v
    if bonus and disc == 'WAG':
        err(f'{ctx}: a WAG bonus {bonus}')
    return penalty, bonus

def details():
    """Every details page -> routines {'Stage', 'Discipline', 'Apparatus', 'Rank', 'Name', and the routine
    or two vaults}."""
    routines = []
    for i, page in enumerate(PAGES):
        m = re.fullmatch(r'(.*) - DETAILS (MAG|WAG)', heading(page))
        if not m:
            continue
        stage, disc = m[1], m[2]
        if stage not in STAGES:
            err(f'p{i + 1}: details of {stage!r}'); continue
        lines = body(page)
        app, rows = None, []

        def flush():
            if app is None:
                return
            ctx = f'p{i + 1} {stage} {disc} {app}'
            checks.check_rank_order(ctx, rows)
            if [int(r['Rank']) for r in rows] != list(range(1, len(rows) + 1)):
                err(f'{ctx}: ranks {[r["Rank"] for r in rows]}')
            routines.extend(rows)

        for n, line in enumerate(lines):
            h = re.fullmatch(r'\s*(\S.*?) (MAG|WAG)\s*', line)
            if h and h[1] in APP_CODE:
                flush()
                app, rows = APP_CODE[h[1]], []
                if h[2] != disc or app not in APPS[disc]:
                    err(f'p{i + 1}: {line.strip()} on a {disc} page')
                continue
            if app is None:
                continue
            ctx = f'p{i + 1} {stage} {disc} {app}'
            if app == 'VT':
                v = VAULT_RANK.match(line)
                if not v:
                    continue
                first, second = VAULT_LINE.match(lines[n - 1]), VAULT_LINE.match(lines[n + 1])
                if not first or not second:
                    err(f'{ctx}: {v[2]} without two vault lines'); continue
                routine = {'Rank': v[1], 'Name': v[2], 'Total': v[4], 'Combined Bonus': v[3].strip()}
                if routine['Combined Bonus'] and disc != 'WAG':
                    err(f'{ctx}: a MAG two-vault bonus')
                for k, line_match in ((1, first), (2, second)):
                    d, e, rest, total = line_match.groups()
                    penalty, bonus = extras(f'{ctx} {v[2]} vault {k}', disc, rest)
                    invalid = D(d) == 0 and D(total) == 0
                    if not invalid:
                        checks.check_sum(f'{ctx} {v[2]} vault {k}', total, d, e, bonus, penalty)
                    routine.update({f'Status{k}': 'INVALID_VAULT' if invalid else 'COMPLETED', f'D{k}': d, f'E{k}': e,
                                    f'B{k}': bonus, f'Penalty{k}': penalty, f'SJ Penalty{k}': '', f'Total{k}': total})
                if routine['Status1'] != 'COMPLETED':
                    err(f'{ctx}: {v[2]} first vault {routine["Status1"]}')
                checks.check_vault_average(ctx + ' ' + v[2], routine['Total1'], routine['Total2'],
                                           routine['Combined Bonus'], routine['Total'])
            else:
                r = DETAIL_ROW.match(line)
                if not r:
                    if re.match(r'^\s+\d+\s+\S', line):
                        err(f'{ctx}: unread row {line.strip()}')
                    continue
                rank, name, d, e, rest, total = r.groups()
                penalty, bonus = extras(f'{ctx} {name}', disc, rest)
                checks.check_sum(f'{ctx} {name}', total, d, e, bonus, penalty)
                routine = {'Rank': rank, 'Name': name, 'Status': 'COMPLETED', 'D': d, 'E': e, 'B': bonus,
                           'Penalty': penalty, 'SJ Penalty': '', 'Total': total}
            entry(ctx, routine['Name'], disc)
            routine.update({'Stage': STAGES[stage], 'Discipline': disc, 'Apparatus': app, 'Page': i + 1})
            rows.append(routine)
        flush()
        counted = len(re.findall(r'^\s+\d+\s{2,}[A-Z]\S* \S', '\n'.join(lines), re.M))
        if counted != len([r for r in routines if r['Page'] == i + 1]):
            err(f'p{i + 1}: {counted} ranked lines, {len([r for r in routines if r["Page"] == i + 1])} routines')
    return routines

# ---------------------------------------------------------------- joining and checks
def join(team_data, detail_routines):
    """Each team page's routine -> its details row, by stage, name, score and D; every details row used
    once. Sets each details row's 'NOC', 'Key' (competition, round, match), 'PrelimRound' and 'Doubled'."""
    for key, teams in team_data.items():
        comp, rnd, match = key
        for t in teams:
            ctx = f'{NAMES[key]} {t["NOC"]}'
            for name, col, d, score, d1 in t['routines']:
                e = ENTRIES.get(name)
                if e and e['NOC'] != t['NOC']:
                    err(f'{ctx}: {name} is {e["NOC"]}')
                hits = [r for r in detail_routines if r['Stage'] == (comp, rnd) and r['Name'] == name
                        and r['Total'] == score and 'Key' not in r
                        and (r['D2'] == d and r['D1'] == d1 if r['Apparatus'] == 'VT' else r['D'] == d and not d1)]
                if len(hits) != 1:
                    err(f'{ctx}: {name} {d} {score}: {len(hits)} details rows'); continue
                r = hits[0]
                r.update({'NOC': t['NOC'], 'Key': key, 'PrelimRound': col if comp == 'C1' else None, 'Doubled': False})
    for r in detail_routines:
        if 'Key' not in r:
            err(f'details {r["Stage"]} {r["Discipline"]} {r["Apparatus"]} {r["Name"]}: on no team page')

def counted(r):
    """What the routine added to its team's total: the two-vault result, twice over for the buzzer."""
    return D(r['Total']) * (2 if r['Doubled'] else 1)

def check_preliminary(teams, routines, lists):
    """Each round's total is its routines', one of them counted twice (the buzzer) once per team; each
    gymnast's total theirs; the team total the rounds'. The start lists name the round's gymnasts, and star
    the buzzer's."""
    for t in teams:
        ctx = f'preliminary {t["NOC"]}'
        mine = [r for r in routines if r['Key'][0] == 'C1' and r['NOC'] == t['NOC']]
        for rnd, printed in zip((1, 2, 3), t['Rounds']):
            in_round = [r for r in mine if r['PrelimRound'] == rnd]
            extra = D(printed) - sum(D(r['Total']) for r in in_round)
            if extra:
                doubled = [r for r in in_round if D(r['Total']) == extra]
                if len(doubled) > 1:
                    # Two of the round's scores are equal (GER round 2, CHN round 3): the doubled one is the
                    # one whose gymnast's printed total holds it twice
                    doubled = [r for r in doubled if r['Name'] in t['totals'] and D(t['totals'][r['Name']]) ==
                               sum(D(o['Total']) for o in mine if o['Name'] == r['Name']) + extra]
                if len(doubled) != 1:
                    err(f'{ctx} round {rnd}: {printed} leaves {extra}, no single score'); continue
                doubled[0]['Doubled'] = True
            on_list = [(noc, name) for noc, name, _ in lists.get(('C1', rnd, None), []) if noc == t['NOC']]
            performed = sorted(r['Name'] for r in in_round)
            planned = sorted(SUBSTITUTES.get((rnd, name), name) for _, name in on_list)
            if performed != planned:
                err(f'{ctx} round {rnd}: {performed} performed, the start list has {planned}')
            starred = [SUBSTITUTES.get((rnd, name), name) for noc, name, star in lists.get(('C1', rnd, None), [])
                       if noc == t['NOC'] and star]
            if starred != [r['Name'] for r in in_round if r['Doubled']]:
                err(f'{ctx} round {rnd}: starred {starred}, doubled {[r["Name"] for r in in_round if r["Doubled"]]}')
        if sum(r['Doubled'] for r in mine) != 1:
            err(f'{ctx}: {sum(r["Doubled"] for r in mine)} scores counted twice')
        for name, total in t['totals'].items():
            checks.check_sum(f'{ctx} {name} total', total, *(f"{counted(r):.3f}" for r in mine if r['Name'] == name))
        checks.check_sum(f'{ctx} total', t['Total'], *t['Rounds'])
        checks.check_sum(f'{ctx} total from routines', t['Total'], *(f"{counted(r):.3f}" for r in mine))
        # Rules: in round 1 only women may vault, in round 2 only men
        for r in mine:
            if r['Apparatus'] == 'VT' and r['PrelimRound'] in (1, 2) and \
                    r['Discipline'] != {1: 'WAG', 2: 'MAG'}[r['PrelimRound']]:
                err(f'{ctx}: {r["Name"]} vaulted in round {r["PrelimRound"]}')

def check_round(key, teams, routines, lists):
    """A knockout, semi-final or final team page: the team total its routines', one man and one woman a
    team (all four in the final); the start list names the same gymnasts."""
    performed = []
    for t in teams:
        mine = [r for r in routines if r['Key'] == key and r['NOC'] == t['NOC']]
        checks.check_sum(f'{NAMES[key]} {t["NOC"]} total', t['Total'], *(f"{counted(r):.3f}" for r in mine))
        want = {'MAG': 2, 'WAG': 2} if key[1] == LAST_ROUND else {'MAG': 1, 'WAG': 1}
        if collections.Counter(r['Discipline'] for r in mine) != want:
            err(f'{NAMES[key]} {t["NOC"]}: {[r["Name"] for r in mine]}')
        performed += [(t['NOC'], r['Name']) for r in mine]
    if sorted(performed) != sorted((noc, name) for noc, name, _ in lists.get(key, [])):
        err(f'{NAMES[key]}: performed {sorted(performed)}, start list {sorted(lists.get(key, []))}')
    if [D(t['Total']) for t in teams] != sorted((D(t['Total']) for t in teams), reverse=True) or \
            [t['Rank'] for t in teams] != [str(n) for n in range(1, len(teams) + 1)]:
        err(f'{NAMES[key]}: ranks or totals out of order')

def check_progression(team_data):
    """Who went where: the preliminary winner to the semi-finals, 2nd v 5th and 3rd v 4th in the knockout,
    its two winners to the semi-finals, its top two to the final; Q marks those going on."""
    prelim = [t['NOC'] for t in team_data.get(('C1', None, None), [])]
    nocs = lambda key: [t['NOC'] for t in team_data.get(key, [])]
    if len(prelim) != 5 or sorted(nocs(('C4', 1, 1))) != sorted([prelim[1], prelim[4]]) or \
            sorted(nocs(('C4', 1, 2))) != sorted([prelim[2], prelim[3]]):
        err(f'knockout pairs {nocs(("C4", 1, 1))} {nocs(("C4", 1, 2))} against {prelim}')
    winners = [nocs(('C4', 1, m))[0] for m in (1, 2) if nocs(('C4', 1, m))]
    if sorted(nocs(('C4', 2, None))) != sorted(prelim[:1] + winners):
        err(f'semi-finals {nocs(("C4", 2, None))}')
    if sorted(nocs(('C4', 3, None))) != sorted(nocs(('C4', 2, None))[:2]):
        err(f'final {nocs(("C4", 3, None))}')
    for key, teams in team_data.items():
        for n, t in enumerate(teams):
            comp, rnd, _ = key
            if comp == 'C1':
                want = 'Q' if n == 0 else '*'  # to the semi-finals, to the knockout
            elif rnd == 1:
                want = 'Q' if n == 0 else ''  # each match's winner
            elif rnd == 2:
                want = 'Q' if n < 2 else ''
            else:
                want = 'W' if n == 0 else ''
            if t['Marker'] != want:
                err(f'{NAMES[key]} {t["NOC"]}: marker {t["Marker"]!r}, expected {want!r}')

def check_apparatus_choice(routines):
    """Rules: until the final, a gymnast chooses a new apparatus for each routine."""
    seen = collections.defaultdict(list)
    for r in routines:
        if r['Key'][1] != LAST_ROUND:
            seen[r['Name']].append(r['Apparatus'])
    for name, apps in seen.items():
        if len(apps) != len(set(apps)):
            err(f'{name}: an apparatus twice before the final: {apps}')

# ---------------------------------------------------------------- files
def score_row(r):
    comp, rnd, match = r['Key']
    e = ENTRIES[r['Name']]
    own = r['Total1'] if r['Apparatus'] == 'VT' else r['Total']
    value = counted(r)
    row = {'Event Name': EVENT['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
           'Competition Start Date': COMPETITION_DATE, 'Competition': comp, 'Round': str(rnd or ''), 'Part': '',
           'Match': str(match or ''), 'Competition Name': NAMES[r['Key']], 'Apparatus': r['Apparatus'],
           'Rotation': str(r['PrelimRound'] or ''),
           # The book's apparatus placings aren't written: see the module docstring
           'Rank': '', 'Bib': e['Bib'], 'Name': r['Name'], 'NOC Code': e['NOC'], 'Team Role': 'COUNTING',
           # Blank where the team counted the routine's own score
           'Counted Score': '' if value == D(own) else f'{value:.3f}'}
    keys = common.VAULT if r['Apparatus'] == 'VT' else common.ROUTINE
    row.update({k: r[k] for k in keys})
    return row

def write_scores(routines):
    for comp in ('C1', 'C4'):
        for disc in APPS:
            for app in APPS[disc]:
                got = [r for r in routines if r['Key'][0] == comp and r['Discipline'] == disc and r['Apparatus'] == app]
                if not got:
                    continue
                got.sort(key=lambda r: (str(r['Key']), int(ENTRIES[r['Name']]['Bib'])))
                header = common.with_match(common.score_header(app == 'VT', False, team_role=True, rounds=True,
                                                               counted_score=True), name=True)
                if comp == 'C1':
                    header = common.with_rotation(header)
                out.csv(f'{PREFIX}-SCORES-{comp}-{disc}-{app}.csv', header, [score_row(r) for r in got])

def next_stage(key, noc, team_data):
    """The (round, match) of C4 the team marked Q or * goes on to: the first later stage whose page has it."""
    later = list(NAMES)[list(NAMES).index(key) + 1:]
    found = next((k for k in later if k[1] != key[1] and any(t['NOC'] == noc for t in team_data.get(k, []))), None)
    if found is None:
        err(f'{NAMES[key]} {noc}: goes on, but is on no later page'); return '', ''
    return str(found[1]), str(found[2] or '')

def ranking_rows(key, team_data, routines):
    comp, rnd, match = key
    rows = []
    for t in team_data.get(key, []):
        goes_on = t['Marker'] in ('Q', '*')
        next_round, next_match = next_stage(key, t['NOC'], team_data) if goes_on else ('', '')
        totals = {c: Decimal(0) for c in TEAM_COLUMNS}
        for r in routines:
            if r['Key'] == key and r['NOC'] == t['NOC']:
                totals[f'{r["Discipline"]} {r["Apparatus"]}'] += counted(r)
        rows.append({'Event Name': EVENT['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
                     'Event Start Date': EVENT['Start Date'], 'Competition': comp, 'Round': str(rnd or ''), 'Part': '',
                     'Match': str(match or ''), 'Rank': t['Rank'], 'NOC Code': t['NOC'],
                     **{f'{c} Total': f'{v:.3f}' if v else '' for c, v in totals.items()},
                     'SJ Penalty': '', 'Total': t['Total'],
                     # The preliminary ranking's Q and * both go on (to the semi-finals, the knockout)
                     'Qualification': 'Q' if goes_on else '', 'Next Round': next_round, 'Next Match': next_match})
    return rows

# ---------------------------------------------------------------- run
participants()
lists = start_lists()
team_data = team_pages()
routines = details()
join(team_data, routines)
for r in routines:
    r.setdefault('Key', (None, None, None))
    r.setdefault('Doubled', False)
routines = [r for r in routines if r['Key'][0]]
check_preliminary(team_data.get(('C1', None, None), []), routines, lists)
for key in NAMES:
    if key[0] == 'C4':
        check_round(key, team_data.get(key, []), routines, lists)
check_progression(team_data)
check_apparatus_choice(routines)

judges({(r['Key'][0], r['Discipline'], r['Apparatus']) for r in routines})
write_scores(routines)

header = common.with_match(common.with_round(
    ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank', 'NOC Code']
    + [f'{c} Total' for c in TEAM_COLUMNS] + ['SJ Penalty', 'Total', 'Qualification'] + common.NEXT))
qualifying = []
for key in [k for k in NAMES if k[1] != LAST_ROUND]:
    qualifying += ranking_rows(key, team_data, routines)
out.ranking(PREFIX, 'TEAM', header, qualifying, EVENT, last_round=LAST_ROUND)
final_key = ('C4', LAST_ROUND, None)
out.ranking(PREFIX, 'TEAM', header, ranking_rows(final_key, team_data, routines), EVENT,
            last_round=LAST_ROUND)

out.manifest(PREFIX, EVENT)
corrections.finish()
checks.finish()
