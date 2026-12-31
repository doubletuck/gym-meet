"""Parse the 2026 Senior Team International (Stoke-on-Trent) media book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_senior_team_international.py \\
        data/2026/2026-SENIOR-TEAM-INTERNATIONAL/18677-ResultsbookMedia.pdf

Writes PARTICIPANTS, JUDGES, SCORES-C1-*, RANKING-FINAL-TEAM (both disciplines), RANKING-FINAL-AA
(WAG) and an IMPORT.json for MAG and WAG seniors, next to the PDF, reading event metadata from the
EVENT.csv already there. Exits non-zero if any check fails (docs/instructions-results-parsing.md §3;
this source format is §5.30).

British Gymnastics' media book (`18677-ResultsbookMedia.pdf`, 34 pages, typed in Word): the cover,
schedule, entries by NOC, medallists, medal standings, entry list and judges' assignments have text;
the start lists and the results (bgscore JasperReports prints) are pictures, transcribed by eye into
`transcriptions/2026-SENIOR-TEAM-INTERNATIONAL/` (format in the README there). British Gymnastics
publishes the same results prints with a text layer (`Mens_Artistic_Senior_Team_-_*.pdf`,
`Womens_Artistic_Senior_Team_-_*.pdf` in the event folder); every transcription is compared with them
value by value.

One competition per discipline (MAG 12 September, WAG 13 September), Competition I, decided the team
titles and the WAG all-around title; no apparatus finals, no MAG all-around ranking. Formats: MAG `C1`,
`NONE`, `NONE`; WAG `C1`, `C1`, `NONE` (agreed with the user). Each NOC entered one team, every entrant
on it: MAG best four scores per apparatus count, WAG best three.
"""
import collections, csv, os, re, sys, unicodedata
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-SENIOR-TEAM-INTERNATIONAL'
TRANSCRIPTIONS = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'transcriptions', EVENT_PREFIX)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
checks = common.Checks()
err = checks.err
PAGES = common.pdf_pages(PDF)

DISCIPLINES = ['MAG', 'WAG']
PREFIX = {disc: f'{EVENT_PREFIX}-{disc}-SR' for disc in DISCIPLINES}
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'{d}-SR' for d in DISCIPLINES], err)
out = common.Output(OUT, corrections)

# The competition days, from the Competition Schedule (p. 2); checked below
DATE = {'MAG': '2026-09-12', 'WAG': '2026-09-13'}
DAY = r'((?:Satur|Sun)day\d+(?:st|nd|rd|th)[A-Z][a-z]+\d{4})'
SCHEDULE_DAY = {'Saturday12thSeptember2026': '2026-09-12', 'Sunday13thSeptember2026': '2026-09-13'}
# Scores counting for the team on each apparatus (the team totals are the sums of these)
COUNTING = {'MAG': 4, 'WAG': 3}
# The all-around report's column order (icons, p. 30)
AA_APPS = ['VT', 'UB', 'BB', 'FX']
COUNTRY = {'France': 'FRA', 'Germany': 'GER', 'Great Britain': 'GBR', 'Italy': 'ITA', 'Switzerland': 'SUI'}
# Eleven MAG routines print a total 0.1 above D + E - Pen, as do British Gymnastics' own prints, and the
# totals make the team scores. All are on floor, rings, parallel bars or high bar (a landed dismount),
# none on pommel horse, vault or WAG: taken to be a stick bonus the tables print no column for, written
# as B 0.1 by SCORE corrections (agreed with the user). The arithmetic is checked with it.
UNPRINTED_BONUS = {('FX', '32'), ('FX', '9'), ('SR', '43'), ('SR', '22'), ('PB', '33'), ('PB', '48'),
                   ('PB', '23'), ('PB', '12'), ('HB', '7'), ('HB', '9'), ('HB', '51')}
# Start-listed on an apparatus with no score in the results (the start lists were printed on 16
# November, after the meet). No rows are written (agreed with the user).
START_LIST_ONLY = {('MAG', 'PB', '50'), ('MAG', 'HB', '50'), ('MAG', 'FX', '50'), ('MAG', 'SR', '50'),
                   ('MAG', 'VT', '50'), ('MAG', 'PH', '9'), ('MAG', 'PH', '7'), ('MAG', 'SR', '45'),
                   ('WAG', 'VT', '58'), ('WAG', 'BB', '58'), ('WAG', 'FX', '58'), ('WAG', 'UB', '60'),
                   ('WAG', 'VT', '27')}
# The Medallists by Event page lists line-ups that differ from the entry list: WAG France names Ming
# GHERARDI, not HAVARD Lilly; Germany Lara BAUMGARTL, not GOTTHARDT Marlene. Neither is an entrant.
MEDALLIST_NOT_ENTERED = {('WAG', 'FRA', 'Ming Gherardi'), ('WAG', 'GER', 'Lara Baumgartl')}
MEDALLIST_LEFT_OFF = {('WAG', 'FRA', '27'), ('WAG', 'GER', '56')}
# Judges' functions as printed (§4.7): the one Superior Jury per discipline, `SJ`, is the TD
FUNCTION = {'SJ': 'TD'}
for f in ('D1', 'D2', 'E1', 'E2', 'L', 'L1', 'L2', 'T', 'T1', 'T2'):
    FUNCTION[f] = f
SCORE = r'\d+\.\d{3}'
# The judges print `Given Surname`; the surname is the last word, but for these (FIG's judges list)
SURNAME_WORDS = {'Tanguy Le Roch': 2}

def fold(s):
    """A name compared without case or accents (the entry list prints `PAGES Noemie`, the results
    `PAGES Noémie`)."""
    return ''.join(c for c in unicodedata.normalize('NFD', s) if not unicodedata.combining(c)).casefold()

def page(title):
    hits = [i for i, p in enumerate(PAGES) if p.lstrip().startswith(title)]
    if len(hits) != 1:
        raise SystemExit(f'{len(hits)} pages titled {title!r}')
    return PAGES[hits[0]]

def read(name):
    """A transcription's lines, without comments and blank lines, as (line number, fields)."""
    rows = []
    for n, l in enumerate(open(os.path.join(TRANSCRIPTIONS, name), encoding='utf-8'), 1):
        l = l.rstrip('\n')
        if not l.strip() or l.startswith('#'):
            continue
        if l.startswith('!'):
            err(f'{name}:{n}: unreviewed line {l[:80]!r}')
            l = l[1:]
        rows.append((n, l.split('|')))
    return rows

def columns(header, labels):
    """The end position of each label in a header line, in order."""
    ends, at = [], 0
    for label in labels:
        i = header.index(label, at)
        ends.append(i + len(label))
        at = i + len(label)
    return ends

def nearest(ends, end):
    return min(range(len(ends)), key=lambda i: abs(ends[i] - end))

# ---------------------------------------------------------------- the text pages
def schedule():
    """Competition Schedule (p. 2): each discipline's team competition is on its day."""
    text = re.sub(r'\s+', '', page('Competition Schedule'))
    found = {}
    for m in re.finditer(DAY + r'(.*?)(?=' + DAY + r'|$)', text):
        for disc, word in (('MAG', 'Men’sArtisticGymnasticsTeamCompetition'),
                           ('WAG', 'Women’sArtisticGymnasticsTeamCompetition')):
            if word in m[2]:
                found[disc] = SCHEDULE_DAY.get(m[1])
    if found != DATE:
        err(f'schedule: team competitions on {found}, expected {DATE}')

def entry_counts():
    """Number of Entries by NOC (p. 3): {NOC: {'MAG': n, 'WAG': n}}, placed under the header columns."""
    lines = page('Number of Entries by NOC').split('\n')
    header = next(l for l in lines if 'Men' in l and 'Women' in l)
    ends = columns(header, ['Men', 'Women', 'Total'])
    counts, total = {}, None
    for l in lines:
        m = re.match(r'\s*(\w{3}) [–-] (.+?)\s{2,}', l)
        t = re.match(r'\s*Total:\s*(\d+)', l)
        if not m and not t:
            continue
        values = [0, 0, 0]
        for v in re.finditer(r'\d+', l[m.end() if m else t.end():]):
            values[nearest(ends, (m.end() if m else t.end()) + v.end())] = int(v[0])
        if values[0] + values[1] != values[2]:
            err(f'entries by NOC: {l.strip()!r} doesn\'t add up')
        if m:
            if COUNTRY[m[2].strip()] != m[1]:
                err(f'entries by NOC: {m[1]} is {m[2]}')
            counts[m[1]] = {'MAG': values[0], 'WAG': values[1]}
        else:
            total = values, int(t[1])
    if total is None or total[1] != len(counts) or [sum(c[d] for c in counts.values()) for d in DISCIPLINES] \
            != total[0][:2]:
        err(f'entries by NOC: totals {total} don\'t match the rows')
    return counts

def entry_list():
    """Entry list by bib numbers (p. 6), MAG's table then WAG's: {disc: [(NOC, name, licence, bib)]}."""
    lists, disc, noc = {'MAG': [], 'WAG': []}, None, None
    for l in page('Entry list by bib numbers').split('\n'):
        if re.match(r'\s*Federation\s+Name\s+FIG Licence Number\s+Bib', l):
            disc = 'MAG' if disc is None else 'WAG'
            continue
        m = re.fullmatch(r'(\w{3})\s+(\S.*?)\s*', l)
        if m:
            noc = m[1]
            if COUNTRY[m[2]] != noc:
                err(f'entry list: {m[1]} is {m[2]}')
            continue
        m = re.fullmatch(r'\s+(\S.*?)\s{2,}(\d{5})\s+(\d+)\s*', l)
        if m:
            # The text layer splits `Noemie` and spaces out `Shanna-Kae`; the page prints them whole
            name = re.sub(r'\s+-', '-', m[1]).replace('No emie', 'Noemie')
            lists[disc].append((noc, ' '.join(name.split()), m[2], m[3]))
        elif l.strip() and not l.startswith('Entry list'):
            err(f'entry list: unread line {l!r}')
    return lists

def participants(disc, entries, counts):
    ev = EVENTS[PREFIX[disc]]
    rows, bibs = [], set()
    for noc, n in counts.items():
        if sum(1 for e in entries if e[0] == noc) != n[disc]:
            err(f'{disc} {noc}: {n[disc]} entries on the entries by NOC page')
    for order, (noc, name, licence, bib) in enumerate(entries, 1):
        surname, given = common.split_surname_first(name)
        if not surname or not given:
            err(f'{disc} entry {name!r}: no SURNAME Given split')
        if bib in bibs:
            err(f'{disc} entry list: bib {bib} twice')
        bibs.add(bib)
        rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'SR',
                     'Event Start Date': ev['Start Date'], 'Order': order, 'NOC Code': noc, 'Bib Number': bib,
                     'FIG License': licence, 'Name': name, 'Surname': surname, 'Given Name': given,
                     'Birth Year': '', 'Birth Date': ''})
    return rows

def medallists():
    """Medallists by Event (p. 4), one table per event: {(disc, 'TEAM'|'AA'): ([(medal, NOC)], [names])},
    the names given first, in printed order (a team's names print around its medal line)."""
    result = {}
    for block in re.split(r'\n\s*Event\s+Date\s+Medal\s+Name\s+Federation\s*\n', page('Medallists by Event'))[1:]:
        event, medals, names = None, [], []
        for l in block.split('\n'):
            if not l.strip():
                continue
            l = re.sub(r'(Men’s|Women’s)\s+(Team|All-Around)', r'\1 \2', re.sub(r'\s+-\s+', '-', l.strip()))
            f = re.split(r'\s{2,}', l)
            m = re.fullmatch(r'(Men’s|Women’s)\s+(Team|All-Around)', f[0])
            if m:
                event = ('MAG' if m[1] == 'Men’s' else 'WAG', 'TEAM' if m[2] == 'Team' else 'AA')
                date = re.sub(r'\s', '', f[1])
                if date != '/'.join(reversed(DATE[event[0]].split('-'))):
                    err(f'medallists: {event} dated {date}')
                f = f[2:]
            if f[0] in ('Gold', 'Silver', 'Bronze') and re.fullmatch(r'[A-Z]{3}', f[-1]):
                medals.append((f[0], f[-1]))
                names += f[1:-1]
            elif len(f) == 1:
                names.append(f[0])
            else:
                err(f'medallists: unread line {l!r}')
        if event is None or event in result:
            err(f'medallists: a table for {event}')
        result[event] = medals, names
    return result

def medal_standings():
    """Medal Standings (p. 5): {NOC: [G, S, B, tot] * (men, women, total)}, placed under the header."""
    lines = page('Medal Standings').split('\n')
    header = next(l for l in lines if re.search(r'\bG\s+S\s+B\s+tot\b', l))
    ends = [m.end() for m in re.finditer(r'\b(G|S|B|tot)\b', header)]
    table = {}
    for l in lines:
        m = re.match(r'\s*(\d+)\s+(\w{3}) [–-] .+?(?=\s{2,}\d|$)', l)
        if not m:
            continue
        values = [0] * len(ends)
        for v in re.finditer(r'\d+', l[m.end():]):
            values[nearest(ends, m.end() + v.end())] = int(v[0])
        table[m[2]] = values
    return table

def judges(disc):
    """Judge's Assignments (p. 17): `Given Surname` and federation per function, each panel's apparatus
    printed on one of its lines. A panel starts at D1; the SJ line before MAG floor's and WAG vault's is
    the discipline's Superior Jury."""
    text = page('Judge’s Assignments')
    part = text.split('Women’s Artistic Gymnastics')[0 if disc == 'MAG' else 1]
    ev = EVENTS[PREFIX[disc]]
    panels, rows = [], []
    for l in part.split('\n'):
        m = re.fullmatch(r'\s*(FX|PH|SR|VT|PB|HB|UB|BB)?\s+(SJ|D\d|E\d|[LT]\d?)\s+(\S.*?)\s{2,}(\w{3})\s*', l)
        if m:
            if m[2] == 'D1':
                panels.append({'app': None, 'judges': []})
            if m[2] != 'SJ':
                if not panels:
                    err(f'{disc} judges: {l.strip()!r} before any D1'); continue
                panels[-1]['judges'].append((m[2], m[3], m[4]))
            else:
                rows.append(('', 'SJ', m[3], m[4]))
            if m[1]:
                if panels[-1]['app']:
                    err(f'{disc} judges: two apparatus on one panel')
                panels[-1]['app'] = m[1]
            continue
        m = re.fullmatch(r'\s*(FX|PH|SR|VT|PB|HB|UB|BB)\s*', l)
        if m:
            panels[-1]['app'] = m[1]
        elif l.strip() and not re.match(r'\s*(Apparatus|Men’s|Judge)', l):
            err(f'{disc} judges: unread line {l!r}')
    if [p['app'] for p in panels] != (common.APPARATUS['MAG'] if disc == 'MAG' else AA_APPS):
        err(f'{disc} judges: panels {[p["app"] for p in panels]}')
    rows += [(p['app'], f, name, noc) for p in panels for f, name, noc in p['judges']]
    out_rows, seen = [], set()
    for app, function, printed, noc in rows:
        if (app, function) in seen:
            err(f'{disc} judges: {app} {function} twice')
        seen.add((app, function))
        printed = ' '.join(re.sub(r'\s+-', '-', printed).split())
        words = printed.split(' ')
        n = SURNAME_WORDS.get(printed, 1)
        given, surname = ' '.join(words[:-n]), ' '.join(words[-n:])
        out_rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'SR',
                         'Event Start Date': ev['Start Date'], 'Competition': 'C1', 'Apparatus': app,
                         'Function': FUNCTION[function], 'Name': printed, 'Surname': surname.upper(),
                         'Given Name': given, 'NOC Code': noc})
    for p in panels:
        missing = {'D1', 'D2', 'E1', 'E2'} - {f for f, _, _ in p['judges']}
        if missing:
            err(f'{disc} {p["app"]} panel: no {sorted(missing)}')
    return out_rows

# ---------------------------------------------------------------- the transcriptions
def apparatus_table(disc, app, people):
    """<DISC>-<APP>.txt -> [{rank, bib, D, E, P, total}], checked: identity, arithmetic, rank order and
    the tie-break rule (equal totals ranked on E, then D; equal on both, the rank is shared)."""
    name = f'{disc}-{app}.txt'
    vault = app == 'VT'
    rows, starred = [], set()
    for n, f in read(name):
        ctx = f'{name}:{n}'
        if f[0] == 'V2':
            # MAG vault MOULLEC's second line (`* indicates 2 Vaults`): 4.80 + 4.800 doesn't make its
            # 13.850, and his result is vault 1's. Not written (agreed with the user).
            starred.add(rows[-1]['bib'])
            continue
        if vault:
            rank, bib, printed, noc, d, e, score, p, total = f
            checks.check_sum(ctx, score, d, e, f'-{p}')
            if score != total:
                err(f'{ctx}: score {score} != total {total}')
        else:
            rank, bib, printed, noc, d, e, p, total = f
            bonus = '0.1' if disc == 'MAG' and (app, bib) in UNPRINTED_BONUS else ''
            checks.check_sum(ctx, total, d, e, bonus, f'-{p}')
        if not (re.fullmatch(r'\d+\.\d\d', d) and re.fullmatch(SCORE, e) and re.fullmatch(r'\d\.\d', p)
                and re.fullmatch(SCORE, total)):
            err(f'{ctx}: unread values {f}')
        person = people.get(bib)
        if not person or fold(person['Name']) != fold(printed) or person['NOC Code'] != noc:
            err(f'{ctx}: {bib} {printed} {noc} is not on the entry list')
        rows.append({'rank': rank, 'bib': bib, 'name': printed, 'noc': noc, 'D': d, 'E': e, 'P': p,
                     'total': total, 'ctx': ctx})
    checks.check_rank_order(name, [{'Rank': r['rank'], 'Total': r['total'], 'Bib': r['bib']} for r in rows])
    if [int(r['rank']) for r in rows] != sorted(int(r['rank']) for r in rows) or \
            any(int(r['rank']) != 1 + sum(1 for q in rows if D(q['total']) > D(r['total'])
                                          or D(q['total']) == D(r['total']) and (D(q['E']), D(q['D'])) > (D(r['E']), D(r['D'])))
                for r in rows):
        err(f'{name}: ranks don\'t follow total, then E, then D')
    if len({r['bib'] for r in rows}) != len(rows):
        err(f'{name}: a bib twice')
    if starred != ({'24'} if (disc, app) == ('MAG', 'VT') else set()):
        err(f'{name}: second vault lines for {sorted(starred)}')
    return rows

def start_lists(disc, people, tables):
    """<DISC>-START.txt: each team's line-up per apparatus, against the results (START_LIST_ONLY)."""
    name = f'{disc}-START.txt'
    on, starred, rotations = collections.defaultdict(set), set(), collections.defaultdict(set)
    for n, (rot, app, noc, bibs) in read(name):
        rotations[noc].add((rot, app))
        for b in bibs.split():
            if b.endswith('*'):
                b = b[:-1]
                starred.add((app, b))
            if people.get(b, {}).get('NOC Code') != noc:
                err(f'{name}:{n}: {b} is not a {noc} entrant')
            on[app].add(b)
    for noc, seen in rotations.items():
        if sorted(app for _, app in seen) != sorted(common.APPARATUS[disc]):
            err(f'{name}: {noc} not on every apparatus once')
    for app, rows in tables.items():
        scored = {r['bib'] for r in rows}
        listed_only = {(disc, app, b) for b in on[app] - scored}
        if scored - on[app] or listed_only != {k for k in START_LIST_ONLY if k[:2] == (disc, app)}:
            err(f'{disc} {app}: scored {sorted(scored - on[app])} off the start list, start-listed '
                f'{sorted(listed_only)} with no score')
    if starred != ({('VT', '24')} if disc == 'MAG' else set()):
        err(f'{name}: starred {starred}')

def tie_break(disc, app, rows):
    """The Results - Tie Break Report (every step printed `null`) prints the table's ranks and totals."""
    printed = [(r, re.fullmatch(r'(.+) \((\d+)\)', who)[2], t)
               for _, (r, who, t) in read(f'{disc}-{app}-TIE-BREAK.txt')]
    if printed != [(r['rank'], r['bib'], r['total']) for r in rows]:
        err(f'{disc} {app} tie-break report differs from the table')

def all_around(people, tables):
    """WAG-AA.txt -> [{rank, bib, total, apps}], each apparatus value the table's (0.000 where none)."""
    name = 'WAG-AA.txt'
    by_app = {app: {r['bib']: r['total'] for r in rows} for app, rows in tables.items()}
    rows = []
    for n, f in read(name):
        ctx = f'{name}:{n}'
        bib, printed, noc, *values, total, rank = f
        person = people.get(bib)
        if not person or fold(person['Name']) != fold(printed) or person['NOC Code'] != noc:
            err(f'{ctx}: {bib} {printed} is not on the entry list')
        apps = {}
        for app, v in zip(AA_APPS, values):
            table = by_app[app].get(bib)
            if (table or '0.000') != v:
                err(f'{ctx}: {app} {v}, the table {table}')
            if table:
                apps[app] = v
        checks.check_sum(ctx, total, *values)
        rows.append({'rank': rank, 'bib': bib, 'total': total, 'apps': apps})
    checks.check_rank_order(name, [{'Rank': r['rank'], 'Total': r['total'], 'Bib': r['bib']} for r in rows])
    if [r['rank'] for r in rows] != [str(i) for i in range(1, len(rows) + 1)]:
        err(f'{name}: ranks are not 1, 2, 3, …')
    if sorted(r['bib'] for r in rows) != sorted(people):
        err(f'{name}: the athletes are not the entry list')
    return rows

def teams(disc, tables):
    """<DISC>-TEAM.txt -> [(rank, NOC, total, {APP: total})]: the printed totals are each team's best
    COUNTING[disc] scores per apparatus, summed."""
    name = f'{disc}-TEAM.txt'
    rows = []
    for n, (team, total, rank) in read(name):
        noc = COUNTRY[team]
        app_totals = {app: sum(sorted((D(r['total']) for r in rows_ if r['noc'] == noc), reverse=True)
                               [:COUNTING[disc]], Decimal(0)) for app, rows_ in tables.items()}
        if sum(app_totals.values()) != D(total):
            err(f'{name}:{n}: {noc} best scores add up to {sum(app_totals.values())}, not {total}')
        rows.append((rank, noc, total, app_totals))
    checks.check_rank_order(name, [{'Rank': r, 'Total': t, 'Bib': noc} for r, noc, t, _ in rows])
    return rows

# ---------------------------------------------------------------- British Gymnastics' text copy
BG_FILE = {('MAG', 'FX'): 'Mens_Artistic_Senior_Team_-_Mens_Floor', ('MAG', 'PH'): 'Mens_Artistic_Senior_Team_-_Pommel_Horse',
           ('MAG', 'SR'): 'Mens_Artistic_Senior_Team_-_Rings', ('MAG', 'VT'): 'Mens_Artistic_Senior_Team_-_Mens_Vault',
           ('MAG', 'PB'): 'Mens_Artistic_Senior_Team_-_Parallel_Bars', ('MAG', 'HB'): 'Mens_Artistic_Senior_Team_-_Horizontal_Bar',
           ('WAG', 'VT'): 'Womens_Artistic_Senior_Team_-_Womens_Vault', ('WAG', 'UB'): 'Womens_Artistic_Senior_Team_-_Uneven_Bars',
           ('WAG', 'BB'): 'Womens_Artistic_Senior_Team_-_Beam', ('WAG', 'FX'): 'Womens_Artistic_Senior_Team_-_Womens_Floor'}

def bg_text(base):
    path = os.path.join(OUT, base + '.pdf')
    if not os.path.exists(path):
        err(f'{base}.pdf: British Gymnastics\' copy missing from the event folder')
        return None
    return '\f'.join(common.pdf_pages(path))

def bg_table(disc, app, rows):
    """An apparatus table of British Gymnastics' copy must print every transcribed row as transcribed
    (vault: with MOULLEC's second line)."""
    text = bg_text(BG_FILE[(disc, app)])
    if text is None:
        return
    printed = []
    for l in text.split('\n'):
        f = l.split()
        if len(f) >= 7 and f[0].isdigit() and f[1].isdigit():
            printed.append(('row', f[0], f[1], ' '.join(f[2:-(6 if app == 'VT' else 5)]), *f[-(6 if app == 'VT' else 5):]))
        elif app == 'VT' and len(f) == 4 and all(re.fullmatch(r'\d+\.\d+', v) for v in f):
            printed.append(('V2', *f))
    expected = []
    for _, f in read(f'{disc}-{app}.txt'):
        expected.append(('V2', *f[1:]) if f[0] == 'V2' else ('row', *f))
    if printed != expected:
        diff = [(a, b) for a, b in zip(printed, expected) if a != b] or (len(printed), len(expected))
        err(f'{disc} {app}: British Gymnastics\' copy differs: {diff}')

def bg_all_around(aa):
    text = bg_text('Womens_Artistic_Senior_Team_-_All-Around')
    if text is None:
        return
    printed = []
    for l in text.split('\n'):
        m = re.fullmatch(r'\s*(\d+)\s+(\S.*?)\s{2,}(\w{3})\s+((?:\d+\.\d{3}\s+){5})(\d+)\s*', l)
        if m:
            printed.append((m[1], ' '.join(m[2].split()), m[3], *m[4].split(), m[5]))
    expected = [tuple(f) for _, f in read('WAG-AA.txt')]
    if printed != expected:
        err(f'WAG all-around: British Gymnastics\' copy differs: '
            f'{[(a, b) for a, b in zip(printed, expected) if a != b] or (len(printed), len(expected))}')

def bg_teams(disc, team_rows):
    """Team_Rankings: the printed team totals; Team_Scores: each team's apparatus totals."""
    prefix = 'Mens' if disc == 'MAG' else 'Womens'
    text = bg_text(f'{prefix}_Artistic_Senior_Team_-_Team_Rankings')
    if text is not None:
        printed = [(m[3], COUNTRY.get(m[1].strip(), m[1]), m[2]) for m in
                   re.finditer(r'^[ \t]*(\S[^\n]*?)[ \t]+(\d+\.\d{3})[ \t]+(\d+)[ \t]*$', text, re.M)]
        if printed != [(r, noc, t) for r, noc, t, _ in team_rows]:
            err(f'{disc} team rankings: British Gymnastics\' copy {printed}')
    text = bg_text(f'{prefix}_Artistic_Senior_Team_-_Team_Scores')
    if text is not None:
        BG_TEAM_SCORES[disc] = text

BG_TEAM_SCORES = {}

def bg_team_scores(disc, prefix, people, team_rows):
    """British Gymnastics' Team Scores: each team, then its members' scores in the book's apparatus order,
    a counting score starred. Every member's scores must be the SCORES files', the starred ones the
    `COUNTING` team roles written."""

    written = {}
    for app in common.APPARATUS[disc]:
        with open(os.path.join(OUT, f'{prefix}-SCORES-C1-{app}.csv'), encoding='utf-8') as f:
            for r in csv.DictReader(f):
                written[(r['Bib'], app)] = (r['Total'], r['Team Role'] == 'COUNTING')
    order = common.APPARATUS['MAG'] if disc == 'MAG' else AA_APPS
    lines = BG_TEAM_SCORES[disc].split('\n')
    # Column ends from a member line with every apparatus
    full = next(l for l in lines if len(re.findall(SCORE, l)) == len(order))
    ends = [m.end() for m in re.finditer(SCORE, full)]
    by_name = {fold(p['Name']): b for b, p in people.items()}
    printed, team_order = {}, []
    for l in lines:
        m = re.fullmatch(r'(\S.*?)\s{2,}(\d+\.\d{3})\s+(\d+\.\d{3})\s+(\d+)\s*', l)
        if m:
            team_order.append((m[4], COUNTRY[m[1]], m[3], m[2]))
            continue
        m = re.match(r'\s+(\S.*?)\s{2,}(?=\d)', l)
        if not m or fold(m[1]) not in by_name:
            if m:
                err(f'{disc} Team Scores: {m[1]} is not an entrant')
            continue
        bib = by_name[fold(m[1])]
        for v in re.finditer(r'(\d+\.\d{3})( +\*)?', l):
            app = order[nearest(ends, v.start(1) + len(v[1]))]
            printed[(bib, app)] = (v[1], bool(v[2]))
    # Where tied scores share the last counting place, which one counts is BG's star (WAG GER floor: MAYR
    # starred, GOTTHARDT not, both 11.450); the team's counting scores must be the same either way
    retag = {k for k in printed if k in written and printed[k][0] == written[k][0] and printed[k] != written[k]}
    for app in {a for _, a in retag}:
        keys = [k for k in retag if k[1] == app]
        if sorted(printed[k] for k in keys) != sorted(written[k] for k in keys):
            err(f'{disc} {app} Team Scores: counting scores {[(k, printed[k]) for k in keys]} differ')
            continue
        name = f'{prefix}-SCORES-C1-{app}.csv'
        with open(os.path.join(OUT, name), encoding='utf-8') as f:
            reader = csv.DictReader(f)
            header, rows = reader.fieldnames, list(reader)
        for r in rows:
            if (r['Bib'], app) in keys:
                r['Team Role'] = 'COUNTING' if printed[(r['Bib'], app)][1] else 'DROPPED'
                written[(r['Bib'], app)] = printed[(r['Bib'], app)]
        out.csv(name, header, rows, correct=False)
    if printed != written:
        err(f'{disc} Team Scores differ from the files: '
            f'{sorted(set(printed.items()) ^ set(written.items()))}')
    if [(r, noc, t) for r, noc, t, _ in team_order] != [(r, noc, t) for r, noc, t, _ in team_rows] or \
            any(pen != '0.000' for *_, pen in team_order):
        err(f'{disc} Team Scores: teams {team_order}')

# ---------------------------------------------------------------- files
schedule()
counts = entry_counts()
entries = entry_list()
medals = medallists()
standings = medal_standings()
medal_count = collections.defaultdict(lambda: [0] * 12)

for disc in DISCIPLINES:
    prefix, ev = PREFIX[disc], EVENTS[PREFIX[disc]]
    people_rows = participants(disc, entries[disc], counts)
    out.csv(f'{prefix}-PARTICIPANTS.csv', common.PARTICIPANTS, people_rows)
    people = {r['Bib Number']: r for r in people_rows}

    tables = {app: apparatus_table(disc, app, people) for app in common.APPARATUS[disc]}
    for app, rows in tables.items():
        bg_table(disc, app, rows)
    start_lists(disc, people, tables)
    tie_break(disc, 'FX' if disc == 'MAG' else 'VT', tables['FX' if disc == 'MAG' else 'VT'])
    scored = set().union(*({r['bib'] for r in rows} for rows in tables.values()))
    if scored != set(people):
        err(f'{disc}: entrants with no score {sorted(set(people) - scored)}')
    team_rows = teams(disc, tables)
    bg_teams(disc, team_rows)

    for app in common.APPARATUS[disc]:
        rows = [{'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'SR',
                 'Competition Start Date': DATE[disc], 'Competition': 'C1', 'Part': '', 'Apparatus': app,
                 'Rank': r['rank'], 'Bib': r['bib'], 'Name': people[r['bib']]['Name'], 'NOC Code': r['noc'],
                 'Status': 'COMPLETED', 'D': r['D'], 'E': r['E'], 'B': '',
                 'Penalty': f'-{r["P"]}' if D(r['P']) else '', 'SJ Penalty': '', 'Total': r['total']}
                for r in tables[app]]
        out.csv(f'{prefix}-SCORES-C1-{app}.csv', common.score_header(vault=False, qual=False), rows)
        # The corrections give exactly the unprinted bonuses
        given = {r['Bib'] for r in rows if r['B']}
        if given != {b for a, b in UNPRINTED_BONUS if a == app and disc == 'MAG'} or \
                any(r['B'] not in ('', '0.1') for r in rows):
            err(f'{disc} {app}: bonus written for {sorted(given)}')

    meta = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'SR',
            'Event Start Date': ev['Start Date'], 'Competition': 'C1', 'Part': ''}
    totals = [f'{app} Total' for app in common.APPARATUS[disc]]
    out.ranking(prefix, 'TEAM',
                ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
                 'NOC Code'] + totals + ['SJ Penalty', 'Total'],
                [{**meta, 'Rank': rank, 'NOC Code': noc,
                  **{f'{app} Total': f'{t:.3f}' for app, t in app_totals.items()}, 'SJ Penalty': '', 'Total': total}
                 for rank, noc, total, app_totals in team_rows], ev)
    aa = None
    if disc == 'WAG':
        aa = all_around(people, tables)
        bg_all_around(aa)
        out.ranking(prefix, 'AA',
                    ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
                     'Bib', 'Name', 'NOC Code'] + totals + ['SJ Penalty', 'Total'],
                    [{**meta, 'Rank': a['rank'], 'Bib': a['bib'], 'Name': people[a['bib']]['Name'],
                      'NOC Code': people[a['bib']]['NOC Code'],
                      **{f'{app} Total': a['apps'].get(app, '') for app in common.APPARATUS[disc]},
                      'SJ Penalty': '', 'Total': a['total']} for a in aa], ev)

    out.team_roles(prefix, {noc: [r['Bib Number'] for r in people_rows if r['NOC Code'] == noc]
                            for _, noc, _, _ in team_rows}, up=6, count=COUNTING[disc])
    if disc in BG_TEAM_SCORES:
        bg_team_scores(disc, prefix, people, team_rows)
    out.csv(f'{prefix}-JUDGES.csv', common.JUDGES, judges(disc))
    out.manifest(prefix, ev)

    # Medallists by Event: the team podium and its line-ups, and the all-around podium
    team_medals, names = medals[(disc, 'TEAM')]
    if [noc for _, noc in team_medals] != [noc for _, noc, _, _ in team_rows[:3]] or \
            [m for m, _ in team_medals] != ['Gold', 'Silver', 'Bronze']:
        err(f'{disc} team medallists {team_medals}')
    given_first = {f'{r["Given Name"]} {r["Surname"].title()}': r for r in people_rows}
    for medal, noc in team_medals:
        line_up = {r['Bib Number'] for r in people_rows if r['NOC Code'] == noc} - \
            {b for d, n, b in MEDALLIST_LEFT_OFF if (d, n) == (disc, noc)}
        listed = {given_first[n]['Bib Number'] for n in names if n in given_first
                  and given_first[n]['NOC Code'] == noc}
        if listed != line_up:
            err(f'{disc} {noc} medallists: {sorted(listed)} != {sorted(line_up)}')
    unknown = {n for n in names if n not in given_first}
    if unknown != {n for d, _, n in MEDALLIST_NOT_ENTERED if d == disc}:
        err(f'{disc} medallists not on the entry list: {sorted(unknown)}')
    for i, (_, noc) in enumerate(team_medals):
        medal_count[noc][(0 if disc == 'MAG' else 4) + i] += 1
    if aa:
        aa_medals, aa_names = medals[(disc, 'AA')]
        top = [(people[a['bib']]['NOC Code'], f'{people[a["bib"]]["Given Name"]} {people[a["bib"]]["Surname"].title()}')
               for a in aa[:3]]
        if [noc for _, noc in aa_medals] != [n for n, _ in top] or aa_names != [n for _, n in top]:
            err(f'{disc} all-around medallists {aa_medals} {aa_names} != {top}')
        for i, (_, noc) in enumerate(aa_medals):
            medal_count[noc][4 + i] += 1
    elif (disc, 'AA') in medals:
        err(f'{disc}: all-around medallists, but no all-around ranking')

# Medal Standings: men's, women's and total G S B tot
expected = {}
for noc, c in medal_count.items():
    men, women = c[0:3], c[4:7]
    total = [a + b for a, b in zip(men, women)]
    expected[noc] = men + [sum(men)] + women + [sum(women)] + total + [sum(total)]
if standings != expected:
    err(f'medal standings {standings} != {expected}')

corrections.finish()
checks.finish()
