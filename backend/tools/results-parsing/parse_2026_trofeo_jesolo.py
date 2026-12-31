"""Parse the 2026 Trofeo Città di Jesolo media results book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_trofeo_jesolo.py data/2026/2026-TROFEO-JESOLO/18539-ResultsbookMedia.pdf

One book, FIG event 18539, holds both divisions (WAG seniors and juniors). Writes, for each of
2026-TROFEO-JESOLO-WAG-SR and -WAG-JR, PARTICIPANTS, JUDGES, SCORES-C1-*, SCORES-C3-*,
RANKING-FINAL-TEAM, RANKING-FINAL-AA and IMPORT.json next to the PDF, reading the event metadata from
the EVENT.csv already there. Exits non-zero if any check fails (docs/instructions-results-parsing.md §3;
this source format is §5.29).

The book is a GymResult print with a text layer on every page. Competition I (28 March: juniors in the
morning, seniors in the afternoon) decided the team and all-around titles; the apparatus finals were on
29 March (the Competition Schedule page). Sources:

- Entry list by NOC: name, licence, birth year and category; no bibs. Every bib comes from the results
  (the all-around report lists everyone who competed), matched to the entry list by name and NOC.
- Team results: who was up for each team on each apparatus, and the apparatus totals.
- All-around reports: the ranking, every vault 1 (the vault table lists only the two-vault gymnasts).
- Apparatus tables (qualification and finals): the routines, ranks and Q/R markers.
- Start lists, tie-break reports and medallists: cross-checks.
- Jury panels: read by word position (pdftotext -bbox), the panels' apparatus from the column icons.
"""
import collections, csv, html, os, re, subprocess, sys
from decimal import Decimal, ROUND_HALF_UP

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-TROFEO-JESOLO'
PAGES = common.pdf_pages(PDF)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
checks = common.Checks()
err = checks.err
corrections = common.Corrections(OUT, EVENT_PREFIX, ['WAG-SR', 'WAG-JR'], err)
out = common.Output(OUT, corrections)

AGES = {'JUNIOR': 'JR', 'SENIOR': 'SR'}
APPS = ['VT', 'UB', 'BB', 'FX']            # the book's order
APP_NAMES = {'VAULT': 'VT', 'BARS': 'UB', 'BEAM': 'BB', 'FLOOR': 'FX'}
SCORE = r'\d+,\d{3}'
NUMBER = r'\d+,\d+'


def num(s):
    """A printed number (decimal comma) as written: `13,733` -> `13.733`."""
    return s.replace(',', '.')


def penalty(p):
    """A penalty as printed (unsigned: `0,1`, `0,300`; `0,000` on every bars and beam row without one) ->
    written negative, blank where none."""
    return '' if not p or D(num(p)) == 0 else f'-{num(p)}'


def page_kind(i):
    """A page's report title: the first line that isn't the meet's name or place and date."""
    for line in PAGES[i].splitlines()[:8]:
        s = ' '.join(line.split())
        if s and not re.match(r'(XVI|Jesolo)', s):
            return s
    return ''


def is_finals(i):
    return 'APPARATUS FINALS' in PAGES[i].split('\n', 1)[0]


def pages(pattern, finals=None):
    return [i for i in range(len(PAGES)) if re.fullmatch(pattern, page_kind(i))
            and (finals is None or is_finals(i) == finals)]


def lines_of(indices):
    return [l for i in indices for l in PAGES[i].splitlines()]


# ---------------------------------------------------------------- schedule
def schedule():
    """Competition I's date per age, and each apparatus final's date and rotation (§4.4)."""
    text = PAGES[pages(r'COMPETITION SCHEDULE')[0]]
    dates, finals, day = {}, {}, None
    for l in text.splitlines():
        m = re.match(r'\s*(?:(\d{4})/(\d\d)/(\d\d))?\s+\d\d:\d\d\s+\d\d:\d\d\s+(.*\S)', l)
        if not m:
            continue
        if m[1]:
            day = f'{m[1]}-{m[2]}-{m[3]}'
        event = m[4]
        c1 = re.fullmatch(r'(Junior|Senior) Women’s Team / All Around Competition', event)
        if c1:
            dates[('C1', AGES[c1[1].upper()])] = day
            continue
        parts = re.findall(r'(Junior|Senior) Women’s (Vault|Bars|Beam|Floor) Final', event)
        if len(parts) != 2:
            err(f'schedule: {event!r}')
        rotation = 1 + len({k[2] for k in finals})
        for age, app in parts:
            finals[(AGES[age.upper()], APP_NAMES[app.upper()], rotation)] = day
    for (age, app, _), day in finals.items():
        dates[('C3', age, app)] = day
    rotations = {(age, app): rot for age, app, rot in finals}
    if len(dates) != 10:
        err(f'schedule: {dates}')
    return dates, rotations


DATES, FINAL_ROTATION = schedule()


def comp_date(comp, age, app):
    return DATES[('C1', age)] if comp == 'C1' else DATES[('C3', age, app)]


# ---------------------------------------------------------------- entries
def entry_list():
    """The entry list by NOC (every page): {country name: NOC}, and the entries in printed order. Checked
    against the Number of Entries by NOC page, which counts three more (below)."""
    countries, entries, noc = {}, [], None
    for l in lines_of(pages(r'ENTRY LIST BY NOC')):
        m = re.fullmatch(r'\s*([A-Z]{3})\s+([A-Z][A-Z\' ]*[A-Z])\s*', l)
        if m:
            noc = m[1]
            countries[m[2]] = noc
            continue
        m = re.fullmatch(r'\s+(\S.*?)\s{2,}WOMEN\s+(\d+)\s+(\d{4})\s+(SENIOR|JUNIOR)\s*', l)
        if m:
            entries.append({'noc': noc, 'name': m[1], 'licence': m[2], 'year': m[3], 'age': AGES[m[4]],
                            'order': len(entries) + 1})
        elif re.search(r'WOMEN', l) and 'Gender' not in l:
            err(f'entry list: {l.strip()!r}')
    counts = {}
    for l in PAGES[pages(r'NUMBER OF ENTRIES BY NOC')[0]].splitlines():
        m = re.fullmatch(r'\s*([A-Z]{3})\s*(\S.*?)\s{2,}(\d+)\s+(\d+)\s*', l)
        if m:
            counts[m[1]] = int(m[3])
    listed = collections.Counter(e['noc'] for e in entries)
    # The counts page has one more for each of BEL, FRA and ITA (103 against 100): three entries the
    # entry list doesn't name, none of whom competed (every bib in the results is on the entry list)
    expected = {noc: n - {'BEL': 1, 'FRA': 1, 'ITA': 1}.get(noc, 0) for noc, n in counts.items()}
    if expected != dict(listed):
        err(f'entries by NOC {counts} against the entry list {dict(listed)}')
    return countries, entries


COUNTRIES, ENTRIES = entry_list()


def noc_of(country, ctx):
    if country not in COUNTRIES:
        err(f'{ctx}: country {country!r}')
    return COUNTRIES.get(country)


# ---------------------------------------------------------------- all-around reports
def all_around(age):
    """`ALL AROUND <age>`: per gymnast, the bib and name, rank, NOC and total, then each apparatus done:
    score, its rank and D E [P] [B]; vault prints `No.1`/`No.2` lines (D and E to 2 decimals) for the
    two-vault gymnasts, whose first vault is the one that counts."""
    ids = pages(rf'ALL AROUND {"JUNIOR" if age == "JR" else "SENIOR"}')
    rows, cur, labels = [], None, {}
    for i in ids:
        for l in PAGES[i].splitlines():
            if re.match(r'\s*RK\s+GYMNAST/NOC', l):
                labels = {m[1]: m.end() for m in re.finditer(r'\b(D|E|P|B)\b', l)}
                continue
            m = re.fullmatch(r'\s*(\d+) ([^\d,]+?)\s*', l)
            if m and not re.search(r'\b(VAULT|BARS|BEAM|FLOOR)\b', l):
                cur = {'bib': m[1], 'name': m[2], 'apps': {}, 'v': {}}
                rows.append(cur)
                continue
            m = re.fullmatch(rf'\s*(\d+) (\S.*?)\s{{2,}}({SCORE})\s*', l)
            if m:
                cur.update(rank=m[1], noc=noc_of(m[2], f'AA {cur["name"]}'), total=num(m[3]))
                continue
            m = re.fullmatch(rf'(\s*(VAULT|BARS|BEAM|FLOOR)\s+(?:({SCORE})\s+)?\((\d+)\))(.*)', l)
            if m:
                app = APP_NAMES[m[2]]
                vals = positional(m[5], len(m[1]), labels, f'AA {cur["name"]} {app}')
                cur['apps'][app] = {'score': num(m[3]) if m[3] else '', 'rank': m[4], **vals}
                continue
            m = re.fullmatch(rf'(\s*No\.(1|2)\s+({SCORE}))(.*)', l)
            if m:
                cur['v'][m[2]] = {'score': num(m[3]), **positional(m[4], len(m[1]), labels,
                                                                     f'AA {cur["name"]} vault {m[2]}')}
                continue
            if l.strip() and not re.match(r'\s*(XVII|Jesolo|ALL AROUND|Powered by)', l):
                err(f'AA {age}: unread line {l.strip()!r}')
    for r in rows:
        ctx = f'AA {age} {r["name"]}'
        done = [a['score'] for a in r['apps'].values() if a['score']]
        checks.check_sum(ctx, r['total'], *done)
        vt = r['apps'].get('VT')
        if r['v']:
            if vt['score'] != r['v']['1']['score'] or set(r['v']) != {'1', '2'}:
                err(f'{ctx}: vault {vt["score"]}, vaults {r["v"]}')
    checks.check_rank_order(f'AA {age}', [{'Rank': r['rank'], 'Total': r['total'], 'Bib': r['bib']}
                                          for r in rows])
    if [int(r['rank']) for r in rows] != list(range(1, len(rows) + 1)):
        err(f'AA {age}: ranks {[r["rank"] for r in rows]}')
    return rows


def positional(text, offset, labels, ctx):
    """Numbers printed after a row's score, each assigned to the header label (D, E, P, B) whose right
    edge it ends nearest to (§2.6). `offset` is where `text` starts on the line."""
    vals = {}
    for m in re.finditer(rf'{NUMBER}|DNS', text):
        end = offset + m.end()
        label = min(labels, key=lambda k: abs(labels[k] - end))
        if abs(labels[label] - end) > 4 or label in vals:
            err(f'{ctx}: {m[0]} at {end} under no column ({labels})')
        vals[label] = num(m[0])
    return vals


# ---------------------------------------------------------------- apparatus tables
def apparatus_table(age, app, finals):
    """`<age> INDIVIDUAL APPARATUS <app>`: a line with the marker (Q, R1…), rank, bib, name and result,
    then the NOC and the routine (TOTAL D E [P] [B]); vault prints a second line for vault 2, with the
    combined bonus under B. Returns the rows as read, numbers as printed."""
    title = f'{"JUNIOR" if age == "JR" else "SENIOR"} INDIVIDUAL APPARATUS ' + \
        {'VT': 'VAULT', 'UB': 'BARS', 'BB': 'BEAM', 'FX': 'FLOOR'}[app]
    ids = pages(title, finals)
    rows, labels, expect = [], {}, 0
    for l in lines_of(ids):
        m = re.fullmatch(rf'(\s*(?:(Q|R\d)\s+)?((?:\d+\s+){{1,2}})(\S.*?)\s{{2,}}({SCORE}|DNF)\s+)TOTAL\b.*', l)
        if m:
            nums = m[3].split()
            labels = {k.group(0): k.end() for k in re.finditer(r'\b(TOTAL|D|E|P|B)\b', l[len(m[1]):])}
            labels = {k: v + len(m[1]) for k, v in labels.items()}
            rows.append({'marker': m[2] or '', 'rank': nums[0] if len(nums) == 2 else '', 'bib': nums[-1],
                         'name': m[4], 'result': m[5], 'routines': []})
            expect = 2 if app == 'VT' else 1
            continue
        if expect:
            # The first line starts with the country; vault 2's line has no name (`DNS` for one not done)
            m = re.fullmatch(r'(\s*([A-Z][A-Z\' ]*[A-Z](?<!DNS))?\s*)(.*)', l) if not rows[-1]['routines'] \
                else re.fullmatch(r'(\s*)()(.*)', l)
            if len(rows[-1]['routines']) == 0:
                rows[-1]['noc'] = noc_of(m[2], f'{title} {rows[-1]["name"]}')
            vals = positional(m[3], len(m[1]), labels, f'{title} {rows[-1]["name"]}')
            rows[-1]['routines'].append(vals)
            expect -= 1
            continue
        if re.search(r'\d,\d{3}', l):
            err(f'{title}: unread line {l.strip()!r}')
    return rows


def routine(ctx, vals, suffix=''):
    """A routine's columns from its printed TOTAL, D, E, P; checked D + E - P = total."""
    if vals.get('TOTAL') == 'DNS' or vals.get('D') == 'DNS':
        return dns(suffix)
    pen = penalty(vals.get('P'))
    total, d, e = num(vals['TOTAL']), num(vals['D']), num(vals['E'])
    checks.check_sum(ctx, total, d, e, pen)
    return {f'Status{suffix}': 'COMPLETED', f'D{suffix}': d, f'E{suffix}': e, f'B{suffix}': '',
            f'Penalty{suffix}': pen, f'SJ Penalty{suffix}': '', f'Total{suffix}': total}


def dns(suffix=''):
    return {f'Status{suffix}': 'DNS', f'D{suffix}': '', f'E{suffix}': '', f'B{suffix}': '',
            f'Penalty{suffix}': '', f'SJ Penalty{suffix}': '', f'Total{suffix}': ''}


def check_vault_result(ctx, first, second, bonus, published):
    """GymResult rounds the two-vault average half up to 3 decimals (not truncating, §3): VAN EIJKEN
    (14.333 + 13.300) / 2 + 0.2 = 14.0165, printed 14.017."""
    avg = ((D(first) + D(second)) / 2).quantize(Decimal('0.001'), rounding=ROUND_HALF_UP) + D(bonus)
    if avg != D(published):
        err(f'{ctx}: average {avg} != published {published}')


def score_row(p, comp, app, rank):
    ev = EVENTS[PREFIX[p['age']]]
    return {'Event Name': ev['Title'], 'Discipline': 'WAG', 'Age Category': p['age'],
            'Competition Start Date': comp_date(comp, p['age'], app), 'Competition': comp, 'Part': '',
            'Apparatus': app, 'Rank': rank, 'Bib': p['Bib Number'], 'Name': p['Name'], 'NOC Code': p['NOC Code']}


def entrant(age, bib, name, noc, ctx):
    p = BY_BIB.get(bib)
    if p is None or p['age'] != age or p['Name'] != name or p['NOC Code'] != noc:
        err(f'{ctx}: bib {bib} {name} {noc}, entered as {p and (p["age"], p["Name"], p["NOC Code"])}')
    return p


# ---------------------------------------------------------------- participants
PREFIX = {age: f'{EVENT_PREFIX}-WAG-{age}' for age in ('SR', 'JR')}
AA = {age: all_around(age) for age in ('SR', 'JR')}


def participants():
    """Entries with the bib the results give them, matched by name and NOC (the entry list prints no
    bibs). Every gymnast in the all-around reports must be on the entry list, in that category."""
    by_key = {(e['name'], e['noc']): e for e in ENTRIES}
    bibs = {}
    for age, rows in AA.items():
        for r in rows:
            e = by_key.get((r['name'], r['noc']))
            if e is None or e['age'] != age:
                err(f'AA {age}: {r["bib"]} {r["name"]} {r["noc"]} not entered as {age}: {e}')
                continue
            if r['bib'] in bibs.values() or (r['name'], r['noc']) in bibs:
                err(f'AA {age}: {r["bib"]} {r["name"]} twice')
            bibs[(r['name'], r['noc'])] = r['bib']
    rows = {'SR': [], 'JR': []}
    for e in ENTRIES:
        bib = bibs.get((e['name'], e['noc']))
        if bib is None:
            err(f'entry {e["name"]} ({e["noc"]}): no results')
            continue
        surname, given = common.split_surname_first(e['name'])
        ev = EVENTS[PREFIX[e['age']]]
        rows[e['age']].append({'Event Name': ev['Title'], 'Discipline': 'WAG', 'Age Category': e['age'],
                               'Event Start Date': ev['Start Date'], 'Order': str(e['order']),
                               'NOC Code': e['noc'], 'Bib Number': bib, 'FIG License': e['licence'],
                               'Name': e['name'], 'Surname': surname, 'Given Name': given,
                               'Birth Year': e['year'], 'Birth Date': '', 'age': e['age']})
    return rows


PARTICIPANTS = participants()
BY_BIB = {p['Bib Number']: p for rows in PARTICIPANTS.values() for p in rows}


# ---------------------------------------------------------------- start lists
def start_lists():
    """Qualification start lists, each rotation's four apparatus side by side. The headings don't sit over
    their columns (beam's names start under its heading, floor's well left of it), so a page's columns are
    found from its entries: their start positions fall in four groups, apart by more than eight
    characters. They list each team's whole squad on its apparatus, members not up there included, so
    they're a check that every routine was drawn there, not a list of who competed. Finals: each rotation
    names one senior and one junior final (the schedule); the bib says which."""
    entry = re.compile(r"(\d+) ([A-Z][A-Z'\- ]*[A-Z] [A-Z][a-zA-Z' \-]*?)(?=\s{2,}|\s*$)")
    qual, unentered = collections.defaultdict(set), []
    for i in pages(r'(JUNIOR|SENIOR) - SUBDIVISION \d - ROTATION \d'):
        found = [m for l in PAGES[i].splitlines() for m in entry.finditer(l)]
        starts = sorted({m.start() for m in found})
        groups = [[starts[0]]]
        for a in starts[1:]:
            if a - groups[-1][-1] > 8:
                groups.append([])
            groups[-1].append(a)
        if len(groups) != 4:
            err(f'start list p{i + 1}: columns at {groups}')
            continue
        for m in found:
            app = APPS[[k for k, g in enumerate(groups) if m.start() in g][0]]
            p = BY_BIB.get(m[1])
            if p is None:
                unentered.append((m[1], m[2], app))
                continue
            if p['Name'] != m[2]:
                err(f'start list p{i + 1}: {m[1]} {m[2]}')
            qual[(p['age'], app)].add(m[1])
    # Bib 90, CALACIURA Eleonora (ITA), is drawn on senior bars: not on the entry list, and in no results
    # (the entries by NOC page counts one more Italian than the entry list names)
    if unentered != [('90', 'CALACIURA Eleonora', 'UB')]:
        err(f'start lists: not entered {unentered}')
    finals = collections.defaultdict(list)
    for i in pages(r'ROTATION \d', True):
        rotation = int(page_kind(i).split()[1])
        for m in (m for l in PAGES[i].splitlines() for m in entry.finditer(l)):
            p = BY_BIB.get(m[1])
            if p is None or p['Name'] != m[2]:
                err(f'finals start list p{i + 1}: {m[1]} {m[2]}')
                continue
            app = [a for (age, a), rot in FINAL_ROTATION.items() if age == p['age'] and rot == rotation]
            finals[(p['age'], app[0])].append(m[1])
    return qual, finals


START, FINALS_START = start_lists()


# ---------------------------------------------------------------- team results
def team_results(age):
    """`TEAM RESULTS - <age>`: each team's line (rank, `COUNTRY - n`, total), then pairs of lines, the
    members' `bib NAME` and their D E [P] TOT, four apparatus side by side, and the apparatus totals. A
    column is told by position: the midpoints between the apparatus' `D` headings (§2.6)."""
    teams, cur, cols, names = [], None, None, None
    for l in lines_of(pages(rf'TEAM RESULTS - {"JUNIOR" if age == "JR" else "SENIOR"}')):
        m = re.fullmatch(rf'\s*(\d+)\s+(\S.*?) - (\d)\s+({SCORE})\s*', l)
        if m:
            cur = {'rank': m[1], 'noc': noc_of(m[2], f'team {m[2]}'), 'n': m[3], 'total': num(m[4]),
                   'routines': {a: {} for a in APPS}, 'totals': None}
            teams.append(cur)
            continue
        if re.fullmatch(r'\s*VAULT\s+UNEVEN BARS\s+BEAM\s+FLOOR\s*', l):
            continue
        if re.fullmatch(r'\s*(D\s+E\s+P\s+TOT\s*)+', l):
            # Between one apparatus' TOT and the next one's D (the values run to TOT's right edge)
            starts = [m.start() for m in re.finditer(r'\bD\b', l)]
            ends = [m.end() for m in re.finditer(r'\bTOT\b', l)]
            cols = [(a + b) / 2 for a, b in zip(ends, starts[1:])]
            # A member's `bib NAME` starts about ten characters left of the apparatus' D
            name_cols = [(a + b) / 2 - 10 for a, b in zip(starts, starts[1:])]
            continue
        col = (lambda pos: sum(1 for c in cols if pos >= c))
        found = list(re.finditer(r"(\d+) ([A-Z][^\d]*?)(?=\s{2,}|\s*$)", l))
        if found:
            names = {APPS[sum(1 for c in name_cols if m.start() >= c)]: m[1] for m in found}
            if len(names) != len(found):
                err(f'team {cur["noc"]}: names {l.strip()!r}')
            for m in found:
                p = BY_BIB.get(m[1])
                if p is None or p['Name'] != m[2] or p['NOC Code'] != cur['noc']:
                    err(f'team {cur["noc"]}: {m[1]} {m[2]}')
            for app, bib in names.items():
                cur['routines'][app][bib] = None
            continue
        values = [(m.start(), m[0]) for m in re.finditer(NUMBER, l)]
        if not values:
            continue
        by_col = collections.defaultdict(list)
        for pos, v in values:
            by_col[APPS[col(pos)]].append(v)
        if names is None:
            if cur['totals'] is not None or len(values) != 4:
                err(f'team {cur["noc"]}: line {l.strip()!r}')
            cur['totals'] = {a: num(v[0]) for a, v in by_col.items()}
            continue
        for app, vals in by_col.items():
            if app not in names or len(vals) not in (3, 4):
                err(f'team {cur["noc"]} {app}: {vals} under {names}')
                continue
            d, e, *p, total = vals
            cur['routines'][app][names[app]] = {'D': num(d), 'E': num(e), 'P': penalty(p[0] if p else ''),
                                                'TOTAL': num(total)}
        names = None
    for t in teams:
        if not t['totals'] or set(t['totals']) != set(APPS):
            err(f'team {t["noc"]}: totals {t["totals"]}')
            continue
        checks.check_sum(f'team {t["noc"]} {t["n"]}', t['total'], *t['totals'].values())
    per_noc = collections.Counter(t['noc'] for t in teams)
    for t in teams:
        # A NOC's second team is ranked apart: named `ITA 1`, `ITA 2` (§4.9)
        t['team'] = f'{t["noc"]} {t["n"]}' if per_noc[t['noc']] > 1 else t['noc']
        if per_noc[t['noc']] == 1 and t['n'] != '1':
            err(f'team {t["noc"]}: numbered {t["n"]}')
    checks.check_rank_order(f'team {age}', [{'Rank': t['rank'], 'Total': t['total'], 'Bib': t['team']}
                                           for t in teams])
    if [int(t['rank']) for t in teams] != list(range(1, len(teams) + 1)):
        err(f'team {age}: ranks {[t["rank"] for t in teams]}')
    return teams


# ---------------------------------------------------------------- Competition I scores
def qual_scores(age, aa, teams):
    """SCORES-C1-*: bars, beam and floor from their tables (every gymnast who did them); vault from the
    all-around report (every first vault) and the vault table (the two-vault gymnasts). The all-around
    report's vault rank isn't a ranking of first vaults: it ranks every vault done, both of the two-vault
    gymnasts' included (junior BES, who didn't vault, is 63rd: 42 vaulters and 21 second vaults), so vault
    `Rank` is blank (§4.5, no single-vault list)."""
    on_team = {(app, bib): v for t in teams for app in APPS for bib, v in t['routines'][app].items()}
    by_bib = {r['bib']: r for r in aa}
    files = {}
    for app in ('UB', 'BB', 'FX'):
        table = apparatus_table(age, app, False)
        rows = []
        for r in table:
            p = entrant(age, r['bib'], r['name'], r['noc'], f'C1 {age} {app}')
            ctx = f'C1 {age} {app} {r["name"]}'
            row = {**score_row(p, 'C1', app, r['rank']), **routine(ctx, r['routines'][0]),
                   'Qualification': r['marker'], 'Qualification Rank': r['rank']}
            if row['Total'] != num(r['result']):
                err(f'{ctx}: result {r["result"]}, routine {row["Total"]}')
            rows.append(row)
        files[app] = rows
    files['VT'] = qual_vault(age, aa)
    # Corrections first (two ties the tables print shared across a page break), so the checks below see
    # the ranks written; the files are then written without applying them again
    for app, rows in files.items():
        corrections.apply(f'{PREFIX[age]}-SCORES-C1-{app}.csv',
                          common.score_header(vault=app == 'VT', qual=True), rows)
    for app, rows in files.items():
        ctx = f'C1 {age} {app}'
        if app != 'VT':
            checks.check_rank_order(ctx, rows)
        check_markers(ctx, rows)
        # Against the all-around report and the team pages
        by = {r['Bib']: r for r in rows}
        for a in aa:
            x = a['apps'].get(app)
            s = by.get(a['bib'])
            if x is None:
                if s:
                    err(f'{ctx}: bib {a["bib"]} on the table, not on the all-around report')
                continue
            if not x['score']:
                if not s or s['Status' + ('1' if app == 'VT' else '')] != 'DNS':
                    err(f'{ctx}: bib {a["bib"]} without a score on the all-around report')
                continue
            score = s and s['Total1' if app == 'VT' else 'Total']
            if score != x['score']:
                err(f'{ctx}: bib {a["bib"]} {x["score"]} on the all-around report, {score} on the table')
                continue
            if app != 'VT' and x['rank'] != s['Rank']:
                err(f'{ctx}: bib {a["bib"]} ranked {x["rank"]} on the all-around report, {s["Rank"]}')
            if app != 'VT' and (D(x['D']) != D(s['D']) or D(x['E']) != D(s['E'])
                                or D(penalty(x.get('P'))) != D(s['Penalty'])):
                err(f'{ctx}: bib {a["bib"]} {x} on the all-around report, {s}')
        for r in rows:
            if r['Bib'] not in by_bib or app not in by_bib[r['Bib']]['apps']:
                err(f'{ctx}: bib {r["Bib"]} not on the all-around report')
            if r['Bib'] not in START[(age, app)]:
                err(f'{ctx}: bib {r["Bib"]} not on the {app} start list')
            t = on_team.get((app, r['Bib']), False)
            if t is False:
                continue
            suffix = '1' if app == 'VT' else ''
            if t is None:
                if r['Status' + suffix] != 'DNS':
                    err(f'{ctx}: bib {r["Bib"]} on the team page without a score')
            elif (D(t['D']), D(t['E']), D(t['P']), t['TOTAL']) != \
                    (D(r['D' + suffix]), D(r['E' + suffix]), D(r['Penalty' + suffix]), r['Total' + suffix]):
                err(f'{ctx}: bib {r["Bib"]} {t} on the team page, {r}')
        members = {bib for (a, bib) in on_team if a == app}
        if members - {r['Bib'] for r in rows}:
            err(f'{ctx}: team members {members - {r["Bib"] for r in rows}} without a row')
    return files


def qual_vault(age, aa):
    table = {r['bib']: r for r in apparatus_table(age, 'VT', False)}
    rows = []
    for a in aa:
        x = a['apps'].get('VT')
        if x is None:
            continue
        p = entrant(age, a['bib'], a['name'], a['noc'], f'C1 {age} VT')
        ctx = f'C1 {age} VT {a["name"]}'
        row = score_row(p, 'C1', 'VT', '')
        blank2 = {c: '' for c in common.VAULT[7:14]}
        if not x['score']:
            # Junior BES: a vault line with no score, and a blank vault cell under her team: entered, no vault
            rows.append({**row, **dns('1'), **blank2, 'Combined Bonus': '', 'Total': '',
                         'Qualification': '', 'Qualification Rank': ''})
            continue
        t = table.pop(a['bib'], None)
        if t is None:
            if a['v']:
                err(f'{ctx}: two vaults on the all-around report, not on the vault table')
            vals = {'TOTAL': x['score'].replace('.', ','), **{k: x[k] for k in ('D', 'E', 'P') if k in x}}
            if 'B' in x:
                err(f'{ctx}: a bonus on one vault')
            rows.append({**row, **routine(ctx, vals, '1'), **blank2, 'Combined Bonus': '', 'Total': x['score'],
                         'Qualification': '', 'Qualification Rank': ''})
            continue
        if t['name'] != a['name'] or t['noc'] != a['noc']:
            err(f'{ctx}: vault table {t["name"]} {t["noc"]}')
        v1, v2 = t['routines']
        bonus = v1.get('B') or v2.get('B') or ''
        if v1.get('B'):
            err(f'{ctx}: the bonus on vault 1')
        r = {**row, **routine(ctx + ' vault 1', v1, '1'), **routine(ctx + ' vault 2', v2, '2'),
             'Combined Bonus': num(bonus), 'Total': num(t['result']),
             'Qualification': t['marker'], 'Qualification Rank': t['rank']}
        check_vault_result(ctx, r['Total1'], r['Total2'], r['Combined Bonus'], r['Total'])
        # The all-around report prints both vaults, D and E to 2 decimals
        for n, suffix in (('1', '1'), ('2', '2')):
            y = a['v'].get(n, {})
            if y.get('score') != r[f'Total{suffix}'] or \
                    D(num(y.get('D', '0'))) != D(r[f'D{suffix}']).quantize(Decimal('0.01'), ROUND_HALF_UP) or \
                    D(num(y.get('E', '0'))) != D(r[f'E{suffix}']).quantize(Decimal('0.01'), ROUND_HALF_UP) or \
                    D(penalty(y.get('P'))) != D(r[f'Penalty{suffix}']) or \
                    D(num(y.get('B', '0'))) != (D(num(bonus)) if suffix == '2' else 0):
                err(f'{ctx}: vault {n} {y} on the all-around report, {r}')
        if x['score'] != r['Total1']:
            err(f'{ctx}: vault {x["score"]} on the all-around report, vault 1 {r["Total1"]}')
        rows.append(r)
    for bib in table:
        err(f'C1 {age} VT: bib {bib} on the vault table, not on the all-around report')
    two = sorted((r for r in rows if r['Qualification Rank']), key=lambda r: int(r['Qualification Rank']))
    checks.check_rank_order(f'C1 {age} VT (two vaults)', [{**r, 'Rank': r['Qualification Rank']} for r in two])
    return rows


def check_markers(ctx, rows):
    """Eight qualifiers then three reserves, by rank (vault: the two-vault result), at most two per NOC,
    reserves counting toward it: the markers the book prints follow this rule throughout (junior vault:
    SMITH, 4th, and HAINES, 8th, USA's third and fourth, unmarked). A tie at a place shares it."""
    key = 'Qualification Rank'
    ranked = sorted((r for r in rows if r[key]), key=lambda r: int(r[key]))
    per_noc, expected, q = collections.Counter(), {}, 0
    for r in ranked:
        if per_noc[r['NOC Code']] >= 2:
            continue
        if q < 8:
            expected[r['Bib']] = 'Q'
        elif q < 11:
            expected[r['Bib']] = f'R{q - 7}'
        else:
            break
        per_noc[r['NOC Code']] += 1
        q += 1
    got = {r['Bib']: r['Qualification'] for r in rows if r['Qualification']}
    if got != expected:
        err(f'{ctx}: markers {sorted(got.items())}, the rule gives {sorted(expected.items())}')


# ---------------------------------------------------------------- finals
def finals(age, app, qual):
    rows = []
    for r in apparatus_table(age, app, True):
        p = entrant(age, r['bib'], r['name'], r['noc'], f'C3 {age} {app}')
        ctx = f'C3 {age} {app} {r["name"]}'
        row = score_row(p, 'C3', app, r['rank'])
        if app != 'VT':
            row.update(routine(ctx, r['routines'][0]))
            if row['Total'] != num(r['result']):
                err(f'{ctx}: result {r["result"]}, routine {row["Total"]}')
        elif r['result'] == 'DNF':
            row.update(dnf_vault(ctx, r))
        else:
            v1, v2 = r['routines']
            if v1.get('B'):
                err(f'{ctx}: the bonus on vault 1')
            row.update({**routine(ctx + ' vault 1', v1, '1'), **routine(ctx + ' vault 2', v2, '2'),
                        'Combined Bonus': num(v2.get('B', '')), 'Total': num(r['result'])})
            check_vault_result(ctx, row['Total1'], row['Total2'], row['Combined Bonus'], row['Total'])
        rows.append(row)
    ctx = f'C3 {age} {app}'
    checks.check_rank_order(ctx, rows)
    qualified = {r['Bib'] for r in qual if r['Qualification'] == 'Q'}
    competed = [r['Bib'] for r in rows]
    # Senior vault: PASS Ruby (AUS, Q5) is on the finals start list but not in the results (the book
    # gives no reason; there were no vault reserves): no row, as at Koper (§4.6)
    absent = {'86'} if (age, app) == ('SR', 'VT') else set()
    if set(competed) != qualified - absent or sorted(FINALS_START[(age, app)]) != sorted(qualified):
        err(f'{ctx}: qualified {sorted(qualified)}, start list {FINALS_START[(age, app)]}, results {competed}')
    return rows


def dnf_vault(ctx, r):
    """A vault final row printed `DNF`, vault 1 `0,000 0,000 0,000` and vault 2 `DNS` (senior ESPONDA, who
    crashed her first vault and scratched the second): written as printed, vault 1 an invalid vault
    scoring 0.000, vault 2 DNS, no result and no rank (agreed with the user, §5.29)."""
    v1, v2 = r['routines']
    if r['rank'] or sorted(v1) != ['D', 'E', 'TOTAL'] or any(D(v) != 0 for v in v1.values()) \
            or v2 != {'TOTAL': 'DNS'}:
        err(f'{ctx}: DNF row {r}')
    return {'Status1': 'INVALID_VAULT', 'D1': v1['D'], 'E1': v1['E'], 'B1': '', 'Penalty1': '',
            'SJ Penalty1': '', 'Total1': v1['TOTAL'], **dns('2'), 'Combined Bonus': '', 'Total': ''}


# ---------------------------------------------------------------- tie breaks and medallists
def check_tie_breaks(age, qual, fin):
    """The tie-break reports: each tie's gymnasts, total and the values that broke it, against the tables
    (vault: the highest vault, then the highest E and a D of either vault; elsewhere E, then D)."""
    label = 'JUNIOR' if age == 'JR' else 'SENIOR'
    for comp, rows_by_app, word in (('C1', qual, 'QUALIFICATIONS'), ('C3', fin, 'FINALS')):
        for app in APPS:
            name = {'VT': 'VAULT', 'UB': 'BARS', 'BB': 'BEAM', 'FX': 'FLOOR'}[app]
            for i in pages(rf'{label} - {name} - {word}'):
                for m in re.finditer(rf'(?m)^\s*(\d+)\s+([A-Z]{{3}}) (\S.*?)\s{{2,}}({SCORE})((?:\s+{SCORE})+)\s*$',
                                     PAGES[i]):
                    rank, noc, gymnast, total, values = m[1], m[2], m[3], num(m[4]), [num(v) for v in m[5].split()]
                    hit = [r for r in rows_by_app[app] if r['Name'] == gymnast and r['NOC Code'] == noc]
                    ctx = f'tie break {comp} {age} {app} {gymnast}'
                    if len(hit) != 1:
                        err(f'{ctx}: no row'); continue
                    r = hit[0]
                    printed_rank = r['Qualification Rank'] if comp == 'C1' else r['Rank']
                    if r['Total'] != total or printed_rank != rank:
                        err(f'{ctx}: {rank} {total}, the table {printed_rank} {r["Total"]}')
                    if app == 'VT':
                        ok = values[0] == str(max(D(r['Total1']), D(r['Total2']))) and \
                            values[1] in (r['E1'], r['E2']) and values[2] in (r['D1'], r['D2'])
                    else:
                        ok = values == [r['E'], r['D']]
                    if not ok:
                        err(f'{ctx}: {values}, the table {r}')


def check_aa_tie_break(aa):
    """SENIOR ALL AROUND TIE BREAK: equal totals ranked on the sum of the best three scores. The page prints
    the first tie's sums on each other's rows (AJALLA 37.667, CRIVELLARO 38.133; their scores give 38.133
    and 37.667, and AJALLA is ranked ahead), so each tie's printed sums are checked as a set, its ranks
    against the sums worked out."""
    ties = collections.defaultdict(list)
    for i in pages(r'SENIOR ALL AROUND TIE BREAK'):
        for m in re.finditer(r'(?m)^\s*(\d+)\s+(\S.*?)\s{2,}([A-Z]{3})\s+(\d+[.,]\d{3})\s+(\d+[.,]\d{3})\s*$', PAGES[i]):
            r = [a for a in aa if a['name'] == m[2] and a['noc'] == m[3]]
            if not r or r[0]['rank'] != m[1] or r[0]['total'] != num(m[4]).replace(',', '.'):
                err(f'AA tie break {m[0].strip()}: {r and r[0]["rank"]}'); continue
            best3 = sum(sorted((D(x['score']) for x in r[0]['apps'].values()), reverse=True)[:3])
            ties[r[0]['total']].append((int(m[1]), best3, D(num(m[5]).replace(',', '.'))))
    for total, rows in ties.items():
        rows.sort()
        if sorted(b for _, b, _ in rows) != sorted(p for _, _, p in rows) or \
                [b for _, b, _ in rows] != sorted((b for _, b, _ in rows), reverse=True):
            err(f'AA tie break at {total}: {rows}')
    if len(ties) != 2:
        err(f'AA tie break: {len(ties)} ties')


def check_medallists(age, teams, aa, fin):
    """MEDALLISTS BY EVENTS (pages 4-5) and the medallists pages after each report, against the rankings:
    team and all-around dated 28 March (decided in Competition I), the finals 29 March."""
    label = 'Junior' if age == 'JR' else 'Senior'
    text = '\n'.join(PAGES[i] for i in pages(r'MEDALLISTS BY EVENTS'))
    medals, event = collections.defaultdict(list), None
    for l in text.splitlines():
        m = re.fullmatch(r'\s*(?:(\S.*?)\s{2,}(\d\d-\d\d-\d{4})\s+)?(GOLD|SILVER|BRONZE)\s+([A-Z]{3})\s+(\S.*?)\s*', l)
        if m:
            if m[1]:
                event = (m[1], m[2])
            medals[event].append((m[3], m[4], m[5]))
    places = {'GOLD': '1', 'SILVER': '2', 'BRONZE': '3'}
    want = {(f'{label} Team', DATES[('C1', age)][8:] + '-03-2026'):
            sorted((t['rank'], t['noc']) for t in teams if int(t['rank']) <= 3),
            (f'{label} Individual All-Around', DATES[('C1', age)][8:] + '-03-2026'):
            sorted((a['rank'], a['noc'], a['name']) for a in aa if int(a['rank']) <= 3)}
    for app, name in (('VT', 'VAULT'), ('UB', 'BARS'), ('BB', 'BEAM'), ('FX', 'FLOOR')):
        want[(f'{label} Individual - {name}', DATES[('C3', age, app)][8:] + '-03-2026')] = \
            sorted((r['Rank'], r['NOC Code'], r['Name']) for r in fin[app] if r['Rank'] in ('1', '2', '3'))
    for event, expected in want.items():
        got = sorted((places[m], noc) if 'Team' in event[0] else (places[m], noc, n) for m, noc, n in medals[event])
        if got != expected:
            err(f'medallists {event}: {got}, the results {expected}')
    # The medallists page after each report: names only
    title = f'MEDALLISTS - {label.upper()}'
    country = {v: k for k, v in COUNTRIES.items()}
    for i in pages(rf'{title}( - (VAULT|BARS|BEAM|FLOOR))?'):
        # `MEDAL  name`, the gymnast's NOC on a line of its own below; a team's line names the country
        found, lines = [], [l.strip() for l in PAGES[i].splitlines() if l.strip()]
        for k, l in enumerate(lines):
            m = re.fullmatch(r'(GOLD|SILVER|BRONZE)\s+(\S.*)', l)
            if m:
                noc = lines[k + 1] if re.fullmatch(r'[A-Z]{3}', lines[k + 1]) else ''
                found.append((places[m[1]], noc, m[2]))
        kind = page_kind(i).removeprefix(title)
        if kind:
            app = APP_NAMES[kind.removeprefix(' - ')]
            expected = [(r['Rank'], r['NOC Code'], r['Name']) for r in fin[app] if r['Rank'] in ('1', '2', '3')]
        elif found and found[0][1]:
            expected = [(a['rank'], a['noc'], a['name']) for a in aa if int(a['rank']) <= 3]
        else:
            expected = [(t['rank'], '', country[t['noc']]) for t in teams if int(t['rank']) <= 3]
        if sorted(found) != sorted(expected):
            err(f'{page_kind(i)}: {found}, the results {expected}')


# ---------------------------------------------------------------- judges
SHEETS = {'Jury Panels - JUNIOR': ('JR', 'C1'), 'Jury Panels - SENIOR': ('SR', 'C1'),
          'Jury Panels - FINALS Junior': ('JR', 'C3'), 'Jury Panels - FINALS Senior': ('SR', 'C3')}
FUNCTIONS = {'D1': 'D1', 'D2': 'D2', 'E1': 'E1', 'E2': 'E2', 'E3': 'E3', 'E4': 'E4', 'Line 1': 'L1',
             'Line 2': 'L2', 'Time 1': 'T1', 'Time 2': 'T2'}
# The table's columns, in points: the vault, bars, beam and floor icons head them on every sheet (the
# finals sheets add the rotation each was judged in)
COLUMNS = [142, 289, 436, 582, 729]
# The sheets print names in either order, in capitals: these are the ones printed given name first. Every
# surname is checked against FIG's judges (data/judges/FIG-JUDGES.csv) or NOT_FIG below
GIVEN_FIRST = {'LINDA BALUGANI', "PAOLA D'ALOIA", 'MARIA COCUZZA', 'ENRICA FERLONI', 'ALESSANDRA VIETTI',
               'MONICA VULLO', 'CINZIA DELISI', 'PAOLA DANI', 'MONICA CASTIGLIONE', 'VERONICA PUDDU',
               'ARIANNA ALBERTON', 'Donatella Sacchi'}
NOCS = {'ARG', 'AUS', 'BEL', 'CAN', 'CHN', 'ESP', 'FRA', 'GER', 'ITA', 'ROU', 'USA'}


def words(page):
    """The page's words with their boxes (pdftotext -bbox)."""
    xml = subprocess.run(['pdftotext', '-bbox', '-f', str(page + 1), '-l', str(page + 1), PDF, '-'],
                         check=True, capture_output=True, text=True).stdout
    return [(float(m[1]), float(m[2]), float(m[3]), float(m[4]), html.unescape(m[5])) for m in
            re.finditer(r'<word xMin="([\d.]+)" yMin="([\d.]+)" xMax="([\d.]+)" yMax="([\d.]+)">(.*?)</word>', xml)]


def sheet_cells(page):
    """{(function, apparatus): text} from one jury page: a word is in the row whose label (D1 … Time 2) is
    nearest in height, and the column its middle is in."""
    ws = [w for w in words(page)]
    labels = []
    for k, w in enumerate(ws):
        x0, y0, x1, y1, t = w
        if x1 < COLUMNS[0] and t in ('D1', 'D2', 'E1', 'E2', 'E3', 'E4'):
            labels.append((t, (y0 + y1) / 2))
        elif x1 < COLUMNS[0] and t in ('Line', 'Time'):
            labels.append((f'{t} {ws[k + 1][4]}', (y0 + y1) / 2))
    cells = collections.defaultdict(list)
    for x0, y0, x1, y1, t in ws:
        middle = (x0 + x1) / 2
        if not labels or middle < COLUMNS[0] or middle > COLUMNS[-1] or y0 < min(y for _, y in labels) - 25:
            continue
        label = min(labels, key=lambda l: abs(l[1] - (y0 + y1) / 2))[0]
        col = sum(1 for c in COLUMNS[1:] if middle >= c)
        cells[(FUNCTIONS[label], APPS[col])].append((round((y0 + y1) / 2), x0, t))
    return {k: ' '.join(t for _, _, t in sorted(v)) for k, v in cells.items()}


def split_judge(printed):
    """(surname, given) of a printed name: the surname in capitals, the given name capitalised (the
    sheets print both in capitals). `D' ALOIA` is one word."""
    name = printed.replace("D' ", "D'")
    w = name.split(' ')
    surname, given = (w[-1], w[:-1]) if printed in GIVEN_FIRST else (w[0], w[1:])
    return surname.upper(), ' '.join(g.capitalize() for g in given)


def judges(age):
    rows = []
    fig = collections.defaultdict(set)
    with open(os.path.join(OUT, '..', '..', 'judges', 'FIG-JUDGES.csv'), encoding='utf-8') as f:
        for r in csv.DictReader(f):
            fig[r['Surname'].upper().replace("'", '')].add(r['NOC Code'])
    ids = [i for i in range(len(PAGES)) if page_kind(i).startswith('Jury Panels')]
    for i in ids:
        sheet = ' '.join(page_kind(i).split())
        if sheet not in SHEETS:
            err(f'p{i + 1}: jury sheet {sheet!r}'); continue
        if SHEETS[sheet][0] != age:
            continue
        comp = SHEETS[sheet][1]
        cells = sheet_cells(i)
        # The table's last row runs onto the next page, which prints only its Time 2 (the finals' beam)
        nxt = PAGES[i + 1].split()
        if nxt[:2] == ['GARCIA', 'ZELTIA'] or 'Time' in nxt:
            for k, v in sheet_cells(i + 1).items():
                if k in cells:
                    err(f'p{i + 2}: {k} on both pages')
                cells[k] = v
        sj = re.findall(r'(?m)^Superior Jury:[ \t]*(\S.*?)?\s*$', PAGES[i])
        ev = EVENTS[PREFIX[age]]
        base = {'Event Name': ev['Title'], 'Discipline': 'WAG', 'Age Category': age,
                'Event Start Date': ev['Start Date'], 'Competition': comp}
        for printed in sj:
            # No function printed: a member of the Superior Jury (agreed with the user)
            if printed:
                surname, given = split_judge(printed)
                rows.append({**base, 'Apparatus': '', 'Function': 'Member', 'Name': printed, 'Surname': surname,
                             'Given Name': given, 'NOC Code': ''})
        for app in APPS:
            for function in FUNCTIONS.values():
                text = cells.get((function, app))
                if not text:
                    continue
                if text == 'NATIONAL JUDGE':
                    continue   # no name printed
                w = text.split()
                noc = w.pop() if w[-1] in NOCS else ''
                printed = ' '.join(w)
                surname, given = split_judge(printed)
                if surname.replace("'", '') not in fig or noc and noc not in fig[surname.replace("'", '')]:
                    if (surname, noc) not in NOT_FIG:
                        err(f'judges {sheet} {app} {function}: {printed} ({noc}) not a FIG judge')
                rows.append({**base, 'Apparatus': app, 'Function': function, 'Name': printed, 'Surname': surname,
                             'Given Name': given, 'NOC Code': noc})
        for app in APPS:
            if not {'D1', 'D2', 'E1', 'E2', 'E3'} <= {r['Function'] for r in rows
                                                     if r['Apparatus'] == app and r['Competition'] == comp}:
                err(f'judges {sheet} {app}: panel incomplete')
    return rows


# Officials FIG's judges list doesn't have under the printed surname
NOT_FIG = {('SCHLIPP', 'GER')}


# ---------------------------------------------------------------- files
for age in ('SR', 'JR'):
    prefix, ev = PREFIX[age], EVENTS[PREFIX[age]]
    out.csv(f'{prefix}-PARTICIPANTS.csv', common.PARTICIPANTS, PARTICIPANTS[age])
    if len(PARTICIPANTS[age]) != len(AA[age]):
        err(f'{age}: {len(PARTICIPANTS[age])} entries, {len(AA[age])} in the all-around report')
    teams = team_results(age)
    qual = qual_scores(age, AA[age], teams)
    for app in APPS:
        out.csv(f'{prefix}-SCORES-C1-{app}.csv', common.score_header(vault=app == 'VT', qual=True), qual[app],
                correct=False)
    fin = {app: finals(age, app, qual[app]) for app in APPS}
    for app in APPS:
        out.csv(f'{prefix}-SCORES-C3-{app}.csv', common.score_header(vault=app == 'VT', qual=False), fin[app])
    aa_header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
                 'Bib', 'Name', 'NOC Code'] + [f'{a} Total' for a in common.APPARATUS['WAG']] + ['SJ Penalty', 'Total']
    out.ranking(prefix, 'AA', aa_header, [
        {'Event Name': ev['Title'], 'Discipline': 'WAG', 'Age Category': age, 'Event Start Date': ev['Start Date'],
         'Competition': 'C1', 'Part': '', 'Rank': a['rank'], 'Bib': a['bib'], 'Name': a['name'],
         'NOC Code': a['noc'], 'SJ Penalty': '', 'Total': a['total'],
         **{f'{x} Total': a['apps'].get(x, {}).get('score', '') for x in APPS}} for a in AA[age]], ev)
    named = any(t['team'] != t['noc'] for t in teams)
    team_header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
                   'NOC Code'] + (['Team'] if named else []) + \
        [f'{a} Total' for a in common.APPARATUS['WAG']] + ['SJ Penalty', 'Total']
    out.ranking(prefix, 'TEAM', team_header, [
        {'Event Name': ev['Title'], 'Discipline': 'WAG', 'Age Category': age, 'Event Start Date': ev['Start Date'],
         'Competition': 'C1', 'Part': '', 'Rank': t['rank'], 'NOC Code': t['noc'],
         **({'Team': '' if t['team'] == t['noc'] else t['team']} if named else {}),
         'SJ Penalty': '', 'Total': t['total'], **{f'{a} Total': num(t['totals'][a]) for a in APPS}}
        for t in teams], ev)
    out.team_roles(prefix, {t['team']: sorted({b for a in APPS for b in t['routines'][a]}) for t in teams}, up=6, count=3)
    check_tie_breaks(age, qual, fin)
    if age == 'SR':
        check_aa_tie_break(AA[age])
    check_medallists(age, teams, AA[age], fin)
    out.csv(f'{prefix}-JUDGES.csv', common.JUDGES, judges(age))
    out.manifest(prefix, ev)
corrections.finish()
checks.finish()
