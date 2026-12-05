"""Parse the 2026 American Cup results book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_american_cup.py data/2026/2026-AMERICAN-CUP/18480-ResultsbookMedia.pdf

Writes the MAG and WAG seniors' PARTICIPANTS (the meet has no individual competition, so that is all
they hold), the mixed team's JUDGES / SCORES-C4-* / RANKING-* CSVs, and an IMPORT.json per prefix,
next to the PDF, reading event metadata from the EVENT.csv already there. Exits non-zero if any
self-check fails (docs/instructions-results-parsing.md §3; this source format is §5.26).

A ProScore media book (§5.2's printout family, here with NOCs and FIG licences). The meet is a mixed
team final in three elimination rounds on 7 March (8 teams, then 6, then 4; scores reset each round),
each team putting up two men and two women a round, one routine each. The results print only each
routine's final score, its apparatus given by the column it sits in (icons, no text), so the results
pages are read from word coordinates (`pdftotext -bbox`). The apparatus selection pages (planned
apparatus per round) and rotation schedules (who was up) are cross-checked against them.
"""
import collections, html, os, re, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D, split_given_first

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
PAGES = common.pdf_pages(PDF)
checks = common.Checks()
err = checks.err
EVENT_PREFIX = '2026-AMERICAN-CUP'
AGE = 'SR'
PREFIX = {d: f'{EVENT_PREFIX}-{d}-{AGE}' for d in ('MAG', 'WAG', 'MIX')}
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'{d}-{AGE}' for d in ('MAG', 'WAG', 'MIX')], err)
out = common.Output(OUT, corrections)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
if len({EVENTS[p]['Title'] for p in PREFIX.values()}) != 1:
    raise SystemExit('EVENT.csv rows are expected to share a title')
# The Competition Schedule (page 2): one session, 7 March, 6:00-8:30pm, all three rounds
COMPETITION_DATE = '2026-03-07'
ROUNDS = 3
# Teams in each round, and how many each round qualifies to the next
FIELD = {1: 8, 2: 6, 3: 4}
ADVANCE = {1: 6, 2: 4, 3: 0}

def event(disc):
    return EVENTS[PREFIX[disc]]

def page_of(title, rnd=None):
    """Physical pages (0-based) whose report heading is `title`, for one round if given."""
    found = [i for i, p in enumerate(PAGES) if re.search(rf'^\s*{re.escape(title)}\s*$', p, re.M)
             and (rnd is None or re.search(rf'American Cup - Round {rnd}\b', p))]
    if not found:
        raise SystemExit(f'no {title!r} page' + (f' for round {rnd}' if rnd else ''))
    return found

# ---------------------------------------------------------------- word coordinates
def words(page):
    """The words of a page (0-based index): [(x_min, y_min, x_max, word), ...]."""
    xml = subprocess.run(['pdftotext', '-f', str(page + 1), '-l', str(page + 1), '-bbox', PDF, '-'],
                         check=True, capture_output=True, text=True).stdout
    return [(float(x0), float(y), float(x1), html.unescape(w)) for x0, y, x1, w in re.findall(
        r'<word xMin="([\d.]+)" yMin="([\d.]+)" xMax="([\d.]+)" yMax="[\d.]+">([^<]*)</word>', xml)]

def lines(ws, gap=4):
    """Words grouped into lines top to bottom, each sorted left to right."""
    result, top = [], None
    for x0, y, x1, w in sorted(ws, key=lambda v: (v[1], v[0])):
        if top is None or y - top > gap:
            result.append([]); top = y
        result[-1].append((x0, y, x1, w))
    return [sorted(l) for l in result]

# ---------------------------------------------------------------- entry list (Gym Roster)
ROSTER_ROW = re.compile(r'^(\d{3})\s+(\S.*?\S)\s+SR\s+(\d+)\s+Senior\s+(Men|Women)\s*$')
DISCIPLINE_OF = {'Men': 'MAG', 'Women': 'WAG'}
ENTRIES = {}  # bib -> {'NOC', 'Discipline', 'Printed' (the roster's Given SURNAME), 'Name', ...}

def participants():
    noc, per_noc = None, collections.Counter()
    for i in page_of('Gym Roster'):
        for line in PAGES[i].splitlines():
            s = line.strip()
            if re.fullmatch(r'[A-Z]{3}', s):
                noc = s; continue
            m = re.fullmatch(r'Total for this gym:\s+(\d+)', s)
            if m:
                if per_noc[noc] != int(m[1]):
                    err(f'roster {noc}: {per_noc[noc]} entries, the page counts {m[1]}')
                continue
            m = ROSTER_ROW.match(s)
            if m:
                bib, name, licence, events = m.groups()
                if bib in ENTRIES: err(f'roster: bib {bib} twice')
                per_noc[noc] += 1
                ENTRIES[bib] = {'NOC': noc, 'Discipline': DISCIPLINE_OF[events], 'Printed': name, 'Licence': licence}
            elif re.match(r'\d{3}\s', s):
                err(f'roster: unread row {s!r}')
    if len(ENTRIES) != 43: err(f'roster: {len(ENTRIES)} entries, expected 43')
    for disc in ('MAG', 'WAG'):
        ev = event(disc)
        rows = []
        # Roster order: by NOC, the women then the men; Order runs through each discipline's entries
        for bib, e in ENTRIES.items():
            if e['Discipline'] != disc:
                continue
            surname, given = split_given_first(e['Printed'])
            if not surname or not given: err(f'roster bib {bib}: name split {e["Printed"]!r}')
            rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE,
                         'Event Start Date': ev['Start Date'], 'Order': str(len(rows) + 1), 'NOC Code': e['NOC'],
                         'Bib Number': bib, 'FIG License': e['Licence'], 'Name': f'{surname} {given}',
                         'Surname': surname, 'Given Name': given, 'Birth Year': '', 'Birth Date': ''})
        out.csv(f'{PREFIX[disc]}-PARTICIPANTS.csv', common.PARTICIPANTS, rows)
        # The written name (after corrections) is every results row's name
        for r in rows:
            ENTRIES[r['Bib Number']]['Name'] = r['Name']
        out.manifest(PREFIX[disc], ev)

def check_entry(ctx, bib, printed, noc=None, disc=None):
    """A bib printed elsewhere in the book matches its roster entry: the name as the roster prints it
    (results and rotation schedules) and, where given, its NOC and discipline."""
    e = ENTRIES.get(bib)
    if e is None:
        err(f'{ctx}: bib {bib} is not on the roster'); return
    if printed is not None and printed != e['Printed'] and (ctx, bib, printed) not in NAME_VARIANTS:
        err(f'{ctx}: bib {bib} printed {printed!r}, the roster {e["Printed"]!r}')
    if noc and noc != e['NOC']: err(f'{ctx}: bib {bib} under {noc}, the roster {e["NOC"]}')
    if disc and disc != e['Discipline']: err(f'{ctx}: bib {bib} {disc}, the roster {e["Discipline"]}')

# Other spellings of a roster name, each where it's printed. The selection pages print full names
# (`Isaac NUNEZ FARFAN`) and are checked by surname's first word instead (`check_selection`).
NAME_VARIANTS = {
    # Bib 204 is LIMA in FIG's records; the roster and results print PIRES (a NAME correction)
    ('rotation 1', '204', 'Ana Luiza LIMA'),
}

# ---------------------------------------------------------------- apparatus selection
SELECTION_NOC = {'Brazil': 'BRA', 'China': 'CHN', 'Great Britain': 'GBR', 'Japan': 'JPN', 'Mexico': 'MEX',
                 'Philippines': 'PHI', 'Spain': 'ESP', 'United States': 'USA'}

def selection():
    """The Apparatus Selection Verification pages (printed the day before): each gymnast's planned
    apparatus in each round, {(round, bib): apparatus}, by the column the code sits in."""
    planned = {}
    for i in page_of('Apparatus Selection Verification'):
        ls = lines(words(i))
        heads = [l for l in ls if [w for *_, w in l][:2] == ['Athlete', 'Name']]
        if len(heads) != 1: err(f'selection p{i + 1}: no header'); continue
        rounds = [x0 for x0, _, _, w in heads[0] if w == 'Round']
        country = next((' '.join(w for *_, w in l) for l in ls if ' '.join(w for *_, w in l) in SELECTION_NOC), None)
        if country is None: err(f'selection p{i + 1}: no country'); continue
        noc = SELECTION_NOC[country]
        disc = None
        for l in ls:
            ws = [w for *_, w in l]
            if ws in (['MAG'], ['WAG']):
                disc = ws[0]; continue
            if not re.fullmatch(r'\d{3}', ws[0]):
                continue
            bib = ws[0]
            name = [w for x0, _, _, w in l[1:] if x0 < rounds[0] - 20]
            check_entry(f'selection {noc}', bib, None, noc, disc)
            e = ENTRIES.get(bib)
            # Full names here (`Mario Alberto ROJAS QUINTERO`): the roster's surname begins it
            if e and split_given_first(' '.join(name))[0].split(' ')[0] != split_given_first(e['Printed'])[0].split(' ')[0] \
                    and bib not in SELECTION_SURNAMES:
                err(f'selection {noc}: bib {bib} printed {" ".join(name)!r}, the roster {e["Printed"]!r}')
            for x0, _, _, w in l[1:]:
                if x0 < rounds[0] - 20:
                    continue
                rnd = min(range(3), key=lambda k: abs(rounds[k] - x0)) + 1
                if w not in common.APPARATUS[disc] or abs(rounds[rnd - 1] - x0) > 20:
                    err(f'selection {noc} bib {bib}: {w!r} at {x0} under no round'); continue
                planned[(rnd, bib)] = w
    return planned

# Selection pages misspelling a surname: MOLDUAER (bib 103)
SELECTION_SURNAMES = {'103'}

# ---------------------------------------------------------------- rotation schedules
def rotations():
    """Each round's gymnasts, from its Rotation Schedule: {round: {bib: printed name}}."""
    up = {}
    for rnd in range(1, ROUNDS + 1):
        up[rnd] = {}
        for i in page_of('Rotation Schedule', rnd):
            for line in PAGES[i].splitlines():
                for bib, name in re.findall(r'(?:^|\s)(\d{3}) ((?:[A-Z][a-z]+ )+[A-Z][A-Z\' -]*[A-Z])(?=\s{2,}|\s*$)', line):
                    if bib in up[rnd]: err(f'rotation {rnd}: bib {bib} twice')
                    up[rnd][bib] = name.strip()
        for bib, name in up[rnd].items():
            check_entry(f'rotation {rnd}', bib, name)
    return up

# ---------------------------------------------------------------- results (word coordinates)
# Each score cell's right edge on every Mixed Team Results page: the men's floor, parallel bars and
# high bar, the women's bars, beam and floor (columns headed by apparatus icons, no text)
COLUMNS = [(352.0, 'MAG', 'FX'), (399.2, 'MAG', 'PB'), (447.2, 'MAG', 'HB'),
           (673.0, 'WAG', 'UB'), (721.0, 'WAG', 'BB'), (769.0, 'WAG', 'FX')]
APPS = [f'{d} {a}' for _, d, a in COLUMNS]
RANK_X, NOC_X, TOTAL_X1 = (21, 30), (56, 58), 127.1
MAG_NAME_X, WAG_NAME_X = (143, 300), (464, 640)
SCORE = re.compile(r'\d{1,2}\.\d{3}')

def column(x1, ctx):
    hits = [(d, a) for edge, d, a in COLUMNS if abs(edge - x1) < 3]
    if len(hits) != 1:
        err(f'{ctx}: a score ending at {x1} is under no column'); return None
    return hits[0]

def results(rnd):
    """A round's Mixed Team Results: [{'Rank', 'Q', 'NOC', 'Total', 'members': [{'Bib', 'Printed',
    'Discipline', 'Apparatus', 'Total'}]}] in printed order."""
    teams = []
    for i in page_of('Mixed Team Results', rnd):
        for l in lines(words(i), gap=2):
            ws = [w for *_, w in l]
            # A team's first line: rank (`Q 1` or `7`), NOC, total, then its first man and woman
            first = [w for x0, _, _, w in l if x0 < NOC_X[0]]
            if first and re.fullmatch(r'\d', first[-1]) and l[0][0] < RANK_X[1]:
                noc = next((w for x0, _, _, w in l if NOC_X[0] <= x0 <= NOC_X[1]), '')
                total = next((w for _, _, x1, w in l if abs(x1 - TOTAL_X1) < 2), '')
                teams.append({'Rank': first[-1], 'Q': 'Q' if first[0] == 'Q' else '', 'NOC': noc,
                              'Total': total, 'members': []})
            elif not (teams and re.fullmatch(r'\d{3}', ws[0])):
                continue
            ctx = f'round {rnd} {teams[-1]["NOC"]}'
            for disc, (lo, hi) in (('MAG', MAG_NAME_X), ('WAG', WAG_NAME_X)):
                name = [(x0, w) for x0, _, _, w in l if lo <= x0 < hi and not SCORE.fullmatch(w)]
                if not name:
                    err(f'{ctx}: a line with no {disc} gymnast'); continue
                bib, printed = name[0][1], ' '.join(w for _, w in name[1:])
                cells = [(x1, w) for x0, _, x1, w in l if SCORE.fullmatch(w) and x0 > hi - 20
                         and (disc == 'WAG' or x1 < WAG_NAME_X[0])]
                if len(cells) != 1:
                    err(f'{ctx} bib {bib}: {len(cells)} scores'); continue
                place = column(cells[0][0], ctx)
                if place and place[0] != disc:
                    err(f'{ctx} bib {bib}: a {disc} gymnast scored under {place}'); continue
                teams[-1]['members'].append({'Bib': bib, 'Printed': printed, 'Discipline': disc,
                                             'Apparatus': place[1] if place else '', 'Total': cells[0][1]})
    return teams

def check_round(rnd, teams, field, planned, up):
    ctx0 = f'round {rnd}'
    printed_count = len(re.findall(r'^(?:Q\s*)?\d+\s+[A-Z]{3}\s+\d+\.\d{3}', PAGES[page_of('Mixed Team Results', rnd)[0]], re.M))
    if len(teams) != FIELD[rnd] or printed_count != FIELD[rnd]:
        err(f'{ctx0}: {len(teams)} teams read, {printed_count} printed, expected {FIELD[rnd]}')
    if field is not None and {t['NOC'] for t in teams} != field:
        err(f'{ctx0}: teams {sorted(t["NOC"] for t in teams)} != the qualifiers {sorted(field)}')
    checks.check_rank_order(ctx0, [{'Rank': t['Rank'], 'Total': t['Total'], 'Bib': t['NOC']} for t in teams])
    if [int(t['Rank']) for t in teams] != list(range(1, len(teams) + 1)):
        err(f'{ctx0}: ranks {[t["Rank"] for t in teams]}')
    if [t['NOC'] for t in teams if t['Q']] != [t['NOC'] for t in teams[:ADVANCE[rnd]]]:
        err(f'{ctx0}: Q on {[t["NOC"] for t in teams if t["Q"]]}, expected the top {ADVANCE[rnd]}')
    bibs = set()
    for t in teams:
        ctx = f'{ctx0} {t["NOC"]}'
        ms = t['members']
        if sorted(m['Discipline'] for m in ms) != ['MAG', 'MAG', 'WAG', 'WAG']:
            err(f'{ctx}: members {[(m["Bib"], m["Discipline"]) for m in ms]}')
        # One gymnast per discipline's apparatus: the importer links each apparatus total to one score
        places = [(m['Discipline'], m['Apparatus']) for m in ms]
        if len(set(places)) != len(places): err(f'{ctx}: two gymnasts on one apparatus {places}')
        checks.check_sum(ctx, t['Total'], *(m['Total'] for m in ms))
        for m in ms:
            check_entry(ctx, m['Bib'], m['Printed'], t['NOC'], m['Discipline'])
            if planned.get((rnd, m['Bib'])) != m['Apparatus']:
                err(f'{ctx} bib {m["Bib"]}: {m["Apparatus"]}, the selection page {planned.get((rnd, m["Bib"]))}')
            bibs.add(m['Bib'])
    if bibs != set(up[rnd]):
        err(f'{ctx0}: results bibs {sorted(bibs ^ set(up[rnd]))} differ from the rotation schedule')
    # Every planned routine of a team in this round was done
    nocs = {t['NOC'] for t in teams}
    missing = [bib for (r, bib) in planned if r == rnd and ENTRIES[bib]['NOC'] in nocs and bib not in bibs]
    if missing: err(f'{ctx0}: planned but not in the results: {missing}')

# ---------------------------------------------------------------- medallists
def check_medals(final, rounds):
    """The Medal Winners page (`SURNAME, Given`): the top three teams, each listing every gymnast who
    competed for it in any round (the members the importer derives from the score links)."""
    text = next(p for p in PAGES if re.search(r'^\s*Medal Winners\s*$', p, re.M))
    medals, noc = collections.defaultdict(set), None
    for line in text.splitlines():
        m = re.search(r"(?:^|\s{2,})([A-Z][A-Z'-]*(?: [A-Z][A-Z'-]*)*), ([A-Z][a-z]+)(?:\s+([A-Z]{3}))?\s*$", line)
        if not m: continue
        if m[3]: noc = m[3]
        medals[noc].add(m[1])
    expected = [t['NOC'] for t in final[:3]]
    if list(medals) != expected: err(f'medals: {list(medals)} != the final top three {expected}')
    for noc in expected:
        competed = {split_given_first(ENTRIES[m['Bib']]['Printed'])[0] for ts in rounds for t in ts
                    if t['NOC'] == noc for m in t['members']}
        if medals[noc] != competed:
            err(f'medals {noc}: {sorted(medals[noc])} != those who competed {sorted(competed)}')

# ---------------------------------------------------------------- judges
FUNCTIONS = {'D1', 'D2', 'E1', 'E2', 'E3', 'E4', 'T', 'T1', 'T2', 'L1', 'L2'}

def judge(panel, app, fn, surname, given, noc, rnd, ctx):
    surname = ' '.join(w.upper() for w in surname)
    given = ' '.join(given)
    if not surname or not given: err(f'{ctx} {app} {fn}: name {surname!r} {given!r}')
    return {'Event Name': event('MIX')['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
            'Event Start Date': event('MIX')['Start Date'], 'Competition': 'C4', 'Round': rnd, 'Panel': panel,
            'Apparatus': app, 'Function': fn, 'Name': f'{surname} {given}', 'Surname': surname,
            'Given Name': given, 'NOC Code': noc}

def unglue(ws, given_x):
    """A surname run into the given name in the text layer (`VILLALOBOSCarlos`, `FERREIRAEdgard`): split
    it, the capitalised part moved to the given name's column."""
    result = []
    for x0, y, x1, w in ws:
        m = re.fullmatch(r"([A-Z][A-Z'-]+)([A-Z][a-z].*)", w)
        if m and x0 < given_x < x1:
            result += [(x0, y, given_x - 1, m[1]), (given_x, y, x1, m[2])]
        else:
            result.append((x0, y, x1, w))
    return result

def panel_rows(ws, cols, panel, app, rnd, ctx):
    """One judges panel: a function label per row, its draw number, ID, surname, given name and
    nation in columns from x `cols` (function, surname, given, nation). The name and nation of a T or
    L row sit up to 3pt off the label's line, so each word goes to the nearest label."""
    fx, sx, gx, nx = cols
    ws = unglue(ws, gx)
    labels = [(y, w.replace('Е', 'E')) for x0, y, _, w in ws if abs(x0 - fx) < 6 and
              (w.replace('Е', 'E') in FUNCTIONS or w == 'Reserve')]
    rows = collections.defaultdict(lambda: {'s': [], 'g': [], 'n': []})
    if not labels:
        return []
    # Headings above the first function belong to no judge
    ws = [w for w in ws if w[0] >= sx - 3 and w[1] > min(y for y, _ in labels) - 6]
    def nearest(points, y):
        p = min(points, key=lambda q: abs(q[0] - y))
        if abs(p[0] - y) > 6:
            err(f'{ctx} {app}: a word at y {y} beside no function')
        return p
    # The surname goes to the nearest function, the given name and nation to the nearest surname
    surnames = {}
    for x0, y, x1, w in ws:
        if x0 < gx - 3:
            label = nearest(labels, y)
            rows[label]['s'].append(w)
            surnames.setdefault(label, y)
    anchors = [(y, label) for label, y in surnames.items()]
    for x0, y, x1, w in ws:
        if x0 >= gx - 3:
            rows[nearest(anchors, y)[1]]['g' if x0 < nx - 3 else 'n'].append(w)
    result = []
    for (y, fn) in labels:
        r = rows.get((y, fn))
        if r is None:
            if fn != 'Reserve': err(f'{ctx} {app} {fn}: no judge')
            continue
        if len(r['n']) != 1: err(f'{ctx} {app} {fn}: nation {r["n"]}')
        result.append(judge(panel, app, 'R' if fn == 'Reserve' else fn, r['s'], r['g'], r['n'][0] if r['n'] else '',
                            rnd, ctx))
    return result

def check_panel(ctx, rows, app):
    fns = sorted(r['Function'] for r in rows if r['Apparatus'] == app)
    if not {'D1', 'D2', 'E1', 'E2', 'E3', 'E4'} <= set(fns) or len(fns) != len(set(fns)):
        err(f'{ctx} {app}: functions {fns}')

def judges():
    rows = []
    # Women's panels: one sheet for rounds 1 and 3, one for round 2 (two judges swap between the beam
    # T1 and the floor E2). Bars top right, beam bottom left, floor bottom right; the Superior Jury above.
    sheets = [i for i, p in enumerate(PAGES) if 'American Cup - Mixed Team Final' in p]
    if len(sheets) != 2: err(f'judges: {len(sheets)} women\'s sheets')
    for i in sheets:
        heading = re.search(r'^\s*Round (1 & 3|2)\s*$', PAGES[i], re.M)
        rnds = ['1', '3'] if heading and heading[1] == '1 & 3' else ['2']
        ws = words(i)
        top = [w for w in ws if 150 < w[1] < 450]
        bottom = [w for w in ws if 450 < w[1] < 760]
        jury = [w for w in ws if 150 < w[1] < 170 and w[0] > 100]
        for rnd in rnds:
            ctx = f'WAG judges round {rnd}'
            got = []
            if [w for *_, w in jury] != ['SACCHI', 'Donatella']:
                err(f'{ctx}: Superior Jury {[w for *_, w in jury]}')
            # "SUPERIOR JURY", no function printed: the WAG Technical Delegate (as at the World Cups)
            got.append(judge('WAG', '', 'TD', ['SACCHI'], ['Donatella'], '', rnd, ctx))
            got += panel_rows([w for w in top if w[0] > 280 and w[1] > 200], (287.4, 383.9, 471.6, 533.4), 'WAG', 'UB', rnd, ctx)
            got += panel_rows([w for w in bottom if w[0] < 280], (23.6, 114.7, 186.4, 248.2), 'WAG', 'BB', rnd, ctx)
            got += panel_rows([w for w in bottom if w[0] > 280 and w[0] < 560], (287.4, 383.9, 471.6, 533.4), 'WAG', 'FX', rnd, ctx)
            for app in ('UB', 'BB', 'FX'):
                check_panel(ctx, got, app)
            rows += got
    if sorted(r['Round'] for r in rows if r['Function'] == 'TD') != ['1', '2', '3']:
        err('WAG judges: not one sheet for each round')
    # Men's panels (page "Judging Assignments"): floor top left, parallel bars top right, high bar below;
    # one sheet for every round. Names below the D and E judges print in title case.
    i = page_of('Judging Assignments')[0]
    ws = words(i)
    td = [w for x0, y, _, w in ws if 145 < y < 160]
    if td != ['Andrew', 'Tombs'] or 'MAG Technical Delegate' not in PAGES[i]:
        err(f'MAG judges: Technical Delegate {td}')
    got = [judge('MAG', '', 'TD', ['Tombs'], ['Andrew'], '', '', 'MAG judges')]
    got += panel_rows([w for w in ws if w[0] < 300 and 220 < w[1] < 330], (72.6, 123.6, 190.2, 236.9), 'MAG', 'FX', '', 'MAG judges')
    got += panel_rows([w for w in ws if w[0] >= 300 and 220 < w[1] < 330], (353.4, 401.9, 465.0, 501.0), 'MAG', 'PB', '', 'MAG judges')
    got += panel_rows([w for w in ws if w[0] < 300 and 360 < w[1] < 430], (72.6, 123.6, 189.2, 237.6), 'MAG', 'HB', '', 'MAG judges')
    for app in ('FX', 'PB', 'HB'):
        check_panel('MAG judges', got, app)
    rows = got + rows
    # Men: the TD and 9 + 7 + 7 on floor, parallel bars, high bar; women, each round: the TD and 7 + 9 + 9
    if len(rows) != 24 + 3 * 26: err(f'judges: {len(rows)} rows')
    out.csv(f'{PREFIX["MIX"]}-JUDGES.csv', common.mixed_judges_header(), rows)

# ---------------------------------------------------------------- files
def mixed_files(rounds):
    ev = event('MIX')
    head = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Round', 'Part']
    hdr = head + ['Rank', 'NOC Code'] + [f'{a} Total' for a in APPS] + ['SJ Penalty', 'Total', 'Qualification']
    def row(t, number):
        r = {'Event Name': ev['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
             'Event Start Date': ev['Start Date'], 'Competition': 'C4', 'Round': str(number), 'Part': '',
             'Rank': t['Rank'], 'NOC Code': t['NOC'], 'SJ Penalty': '', 'Total': t['Total'], 'Qualification': t['Q']}
        cells = {f'{m["Discipline"]} {m["Apparatus"]}': m['Total'] for m in t['members']}
        for a in APPS:
            r[f'{a} Total'] = cells.get(a, '')
        return r
    out.ranking(PREFIX['MIX'], 'TEAM', hdr, [row(t, n) for n, ts in enumerate(rounds[:-1], 1) for t in ts], ev,
                last_round=ROUNDS)
    out.ranking(PREFIX['MIX'], 'TEAM', hdr, [row(t, ROUNDS) for t in rounds[-1]], ev, last_round=ROUNDS)
    # Each round's routines, a file per discipline's apparatus; only the final score is printed
    for _, disc, app in COLUMNS:
        rows = [{'Event Name': ev['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
                 'Competition Start Date': COMPETITION_DATE, 'Competition': 'C4', 'Round': str(n), 'Part': '',
                 'Apparatus': app, 'Rank': '', 'Bib': m['Bib'], 'Name': ENTRIES[m['Bib']]['Name'],
                 'NOC Code': t['NOC'], 'Status': 'COMPLETED', 'D': '', 'E': '', 'B': '', 'Penalty': '',
                 'SJ Penalty': '', 'Total': m['Total']}
                for n, ts in enumerate(rounds, 1) for t in ts for m in t['members']
                if (m['Discipline'], m['Apparatus']) == (disc, app)]
        out.csv(f'{PREFIX["MIX"]}-SCORES-C4-{disc}-{app}.csv', common.score_header(False, False, rounds=True), rows)

# ---------------------------------------------------------------- run
participants()
planned = selection()
up = rotations()
rounds, field = [], None
for rnd in range(1, ROUNDS + 1):
    teams = results(rnd)
    check_round(rnd, teams, field, planned, up)
    rounds.append(teams)
    field = {t['NOC'] for t in teams if t['Q']}
check_medals(rounds[-1], rounds)
judges()
mixed_files(rounds)
out.manifest(PREFIX['MIX'], event('MIX'))

corrections.finish()
checks.finish()
