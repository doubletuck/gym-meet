"""Parse the 2026 Luxembourg Open media results book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_luxembourg_open.py data/2026/2026-LUXEMBOURG-OPEN/18434-ResultsbookMedia.pdf

One book, FIG event 18434, holds all four divisions. Writes, for each of 2026-LUXEMBOURG-OPEN-MAG-SR,
-MAG-JR, -WAG-SR and -WAG-JR, PARTICIPANTS, JUDGES, SCORES-C1-*, SCORES-C3-*, RANKING-FINAL-TEAM,
RANKING-FINAL-AA and IMPORT.json next to the PDF, reading the event metadata from the EVENT.csv already
there. Exits non-zero if any check fails (docs/instructions-results-parsing.md §3; this source format is
§5.32).

Every page has a text layer. Competition I (2 April, juniors and seniors in the same two subdivisions)
decided the team and all-around titles; the apparatus finals were on 3 April (the Competition Schedule
page). Sources:

- Entry list by NOC: name, licence, bib, birth date. Its counts are checked against the entries by NOC page.
- Apparatus tables (qualification and finals; vault has a one-vault and a two-vault table): the scores.
- All-around "Qualifications" (everyone) and "Finals" (the same routines, two per country) reports: the
  all-around ranking, and a cross-check of every routine.
- Team results: apparatus totals and the counting scores. A member none of whose scores counted isn't
  printed: the start lists' team labels and the medallists page give those (MEMBERS_NOT_PRINTED).
- Start lists: who was entered on each apparatus (a DNS where the results have nothing).
- Lists of qualifiers, finals start lists, tie-break reports, medallists and medal standings: cross-checks.
- Judges sheets: one each for the qualification and each finals session, per discipline.
"""
import collections, csv, os, re, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-LUXEMBOURG-OPEN'
PAGES = common.pdf_pages(PDF)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
checks = common.Checks()
err = checks.err
DIVISIONS = [('MAG', 'SR'), ('MAG', 'JR'), ('WAG', 'SR'), ('WAG', 'JR')]
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'{d}-{a}' for d, a in DIVISIONS], err)
out = common.Output(OUT, corrections)

APPS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['VT', 'UB', 'BB', 'FX']}  # the book's order
NAMES = {'Floor': 'FX', 'Pommel Horse': 'PH', 'Still Rings': 'SR', 'Vault': 'VT', 'Parallel Bars': 'PB',
         'High Bar': 'HB', 'Uneven Bars': 'UB', 'Balance Beam': 'BB'}
AGES = {'Juniors': 'JR', 'Seniors': 'SR', 'Junior': 'JR', 'Senior': 'SR', 'JUN': 'JR', 'SEN': 'SR'}
SEXES = {'Men': 'MAG', 'Women': 'WAG'}
DATES = {'C1': '2026-04-02', 'C3': '2026-04-03'}
SCORE = r'\d+[.,]\d{3}'

# Names the reports print in another form than the entry list: {bib: printed names}
ALIASES = {'73': {'Timmermans Jaylie'}, '191': {'Horanksa Valeriia'}, '216': {'Tournicourt Oscar'},
           '323': {'SOLEBANI Sami'}, '325': {'Holland Leui'}, '152': {'MCGUINESS Maeve'}}

# Team members the team page doesn't print, none of their scores counting: {(discipline, age): {team: bibs}}
MEMBERS_NOT_PRINTED = {
    # A team medallist (p. 4), whose scores were all dropped
    ('WAG', 'JR'): {'NED': {'73'}},
    # A team medallist (p. 5), on every BEL 1 start list, who did no routine
    ('MAG', 'JR'): {'BEL': {'210'}},
    # HARTMANN: entered with the team (`SUI`), did no routine (agreed with the user)
    ('WAG', 'SR'): {'SUI': {'180'}},
    # STEWART: `AUS 1` on the entry and start lists; his one score was dropped (agreed with the user, §5.32)
    ('MAG', 'SR'): {'AUS': {'403'}},
}
# Gymnasts the team page counts who weren't on the team: BACUETI is `AUS 2`, and started in another group than
# `AUS 1`, but the page counts his pommel horse and vault. CORRECTIONS.csv has AUS's totals without him
COUNTED_BY_MISTAKE = {'404'}
# Gymnasts labelled with their country's plain code who weren't on its team: the entry list by bib has them
# as `ARG 2`, the start lists as `ARG`
INDIVIDUALS = {'105', '106'}

# Bibs missing from the numbering, for the gymnasts counted in the entries by NOC but not entered
WITHDRAWN = {'72': 'NED', '415': 'BEL', '418': 'BEL', '420': 'BEL', '430': 'CAN', '434': 'CAN'}
# Counting scores the team page (p. 92) leaves out: RAMOS's vault, though its total includes it, and the two
# that count without BACUETI's, HOOLE's pommel horse and DAVIES's vault
NOT_ON_TEAM_PAGE = {'523': '13.600', '402': '10.200', '400': '12.350'}

# Finals that changed after the qualification: {(discipline, age, app): (out, in)}. The finals start lists
# already name the replacements, but for WAG floor's
CHANGES = {('MAG', 'SR', 'FX'): ({'416', '411'}, {'413', '412'}),
           ('MAG', 'SR', 'SR'): ({'410', '411'}, {'412', '432'}),
           ('MAG', 'SR', 'HB'): ({'411'}, {'423'}),
           ('WAG', 'SR', 'FX'): ({'151'}, {'150'})}
NOT_ON_START_LIST = {('WAG', 'SR', 'FX')}


def prefix_of(disc, age):
    return f'{EVENT_PREFIX}-{disc}-{age}'


def num(s):
    """A printed number as written: some tables have decimal commas."""
    return s.replace(',', '.')


def optional(v, sign=''):
    """A deduction or bonus: blank where none (`0.0`), a deduction written negative."""
    return '' if D(num(v)) == 0 else sign + num(v)


def key(name):
    """A name for comparison: no accents, case, apostrophes or hyphens."""
    s = unicodedata.normalize('NFKD', name)
    return re.sub(r"[^a-z ]", '', ''.join(c for c in s if not unicodedata.combining(c)).lower().replace('-', ' '))


def lines(page):
    return [l for l in PAGES[page].splitlines() if l.strip()]


# ---------------------------------------------------------------- entries
def entry_list():
    """Entry List by NOC (seven pages; the last is headed `by Bib Number`): the entries in printed order.
    The NOC is printed once per country, centred on its rows, so it comes from the results and start lists'
    bibs, checked against the entries by NOC page."""
    rows = []
    for i in range(10, 18):
        for l in lines(i):
            m = re.search(r"(\S(?:[^\d]*\S)?)\s+(\d{5})\s+(\d+)\s+(\d\d)\.(\d\d)\.(\d{4})\s*$", l)
            if m:
                rows.append({'Bib': m[3], 'Name': re.split(r'\s{2,}', m[1])[-1], 'Licence': m[2],
                             'Birth Date': f'{m[6]}-{m[5]}-{m[4]}'})
            elif re.search(r'\d\d\.\d\d\.\d{4}', l):
                err(f'entry list p{i + 1}: unread {l.strip()!r}')
    if len({r['Bib'] for r in rows}) != len(rows):
        err('entry list: a bib twice')
    # The entry list by bib number gives the same bibs, names and licences (its last block of birth dates
    # is shifted a row for Canada's men, so the dates aren't compared)
    by_bib = {}
    for i in range(18, 26):
        for l in lines(i):
            m = re.match(r"\s*(\d+)\s{2,}(\S.*\S)\s+\d\d\.\d\d\.\d{4}\s*$", l)
            if m:
                licence = re.search(r'\b\d{5}\b', m[2])
                names = [c for c in re.split(r'\s{2,}', m[2]) if re.match(r"[^\W\d].* ", c) and '’s' not in c
                         and not re.fullmatch(r'[A-Z]{3} \d', c)]
                by_bib[m[1]] = (names[0] if len(names) == 1 else m[2], licence and licence[0])
    by_bib['405'] = (by_bib['405'][0], '61341')   # HAGENS: the list by bib has no licence
    mine = {r['Bib']: (r['Name'], r['Licence']) for r in rows}
    if by_bib != mine:
        err(f'entry lists differ: {sorted(set(by_bib.items()) ^ set(mine.items()))}')
    return rows


def division(bib):
    """Bibs run juniors then seniors, women then men (checked against every table's division)."""
    b = int(bib)
    return ('WAG', 'JR') if b < 100 else ('WAG', 'SR') if b < 200 else ('MAG', 'JR') if b < 400 else ('MAG', 'SR')


def start_lists():
    """Qualification start lists: {(discipline, app): {bib: label}} (`BEL 1`), the panels in the icons'
    order, two side by side."""
    lists = collections.defaultdict(dict)
    for i in range(26, 46):
        disc = SEXES[re.search(r'(Men|Women) - Subdivision', PAGES[i])[1]]
        block, middle = -2, 0
        for l in lines(i):
            heads = [m.start() for m in re.finditer(r'Order', l)]
            if heads:
                block, middle = block + 2, heads[1] - 5
                continue
            for m in re.finditer(r'(\d+)\s+(\d+)\s{2,}(\S.*?)\s{2,}([A-Z]{3}(?: \d)?)\s+(JUN|SEN)', l):
                app = APPS[disc][block + (m.start() > middle)]
                if m[2] in lists[(disc, app)]:
                    err(f'start list p{i + 1}: {m[2]} twice on {app}')
                if division(m[2]) != (disc, AGES[m[5]]):
                    err(f'start list p{i + 1}: {m[2]} is {m[5]}')
                same_name(m[2], m[3], f'start list p{i + 1}')
                lists[(disc, app)][m[2]] = m[4]
    return lists


def same_name(bib, printed, ctx, noc=None):
    e = ENTRY.get(bib)
    if e is None:
        err(f'{ctx}: bib {bib} {printed} not entered')
    elif key(printed) != key(e['Name']) and key(printed) not in {key(a) for a in ALIASES.get(bib, ())}:
        err(f'{ctx}: bib {bib} {printed!r}, entered as {e["Name"]!r}')
    if noc and NOC_OF.setdefault(bib, noc) != noc:
        err(f'{ctx}: bib {bib} {noc}, elsewhere {NOC_OF[bib]}')


ENTRIES = entry_list()
ENTRY = {e['Bib']: e for e in ENTRIES}
NOC_OF = {'240': 'GEO'}   # KELEKSASHVILI, entered, on no start list or report
START = start_lists()
LABEL = {}
for listed in START.values():
    for bib, label in listed.items():
        if LABEL.setdefault(bib, label) != label:
            err(f'start lists: {bib} {label} and {LABEL[bib]}')
        if NOC_OF.setdefault(bib, label[:3]) != label[:3]:
            err(f'start lists: {bib} {label}')


def check_entry_counts():
    """Number of Entries by NOC (as of 1 April): each country's total, and the four columns' totals. Six
    gymnasts it counts are on neither entry list, their bibs left out of the numbering (WITHDRAWN)."""
    if WITHDRAWN.keys() & ENTRY.keys():
        err(f'withdrawn, but entered: {sorted(WITHDRAWN.keys() & ENTRY.keys())}')
    counted = collections.Counter([NOC_OF[b] for b in ENTRY] + list(WITHDRAWN.values()))
    printed = {m[1]: int(m[2]) for l in lines(2) for m in [re.match(r'\s*([A-Z]{3}) – .*?(\d+)\s*$', l)] if m}
    if printed != dict(counted):
        err(f'entries by NOC: {printed}, the entry list {dict(counted)}')
    totals = [int(n) for n in re.search(r'Total: 22\s+(.*)', PAGES[2])[1].split()]
    by_division = collections.Counter(division(b) for b in [*ENTRY, *WITHDRAWN])
    want = [by_division[k] for k in (('MAG', 'JR'), ('MAG', 'SR'), ('WAG', 'JR'), ('WAG', 'SR'))] + [len(ENTRY) + len(WITHDRAWN)]
    if totals != want:
        err(f'entries: printed {totals}, the entry list {want}')


# ---------------------------------------------------------------- apparatus tables
def tables():
    """Every apparatus table: {(discipline, age, app, 'Qualification'|'Final', two-vault): lines}. Page 97
    continues page 96, untitled."""
    found, current = collections.defaultdict(list), None
    for i in range(51, 143):
        m = re.search(r'(MAG|WAG) (Juniors|Seniors) [-–] (\S.*?)(2)? (Qualification|Final)\b', PAGES[i])
        if m:
            final = m[5] == 'Final'
            current = (m[1], AGES[m[2]], NAMES[m[3]], m[5], bool(m[4]) or final and m[3] == 'Vault')
            if current in found:
                err(f'p{i + 1}: {current} twice')
        elif not (i == 96 and re.match(r'\s*45 ', PAGES[i])):
            current = None
        if current:
            found[current] += lines(i)
    return found


TABLES = tables()


def routine(ctx, d, e, nd, bonus, total, suffix=''):
    nd, bonus = optional(nd, '-'), optional(bonus)
    d, e, total = num(d), num(e), num(total)
    checks.check_sum(ctx, total, d, e, nd, bonus)
    # Zero in every column is a vault attempt scored 0.000 (§4.3)
    status = 'INVALID_VAULT' if suffix and D(total) == 0 and D(d) == 0 else 'COMPLETED'
    if D(total) == 0 and status == 'COMPLETED':
        err(f'{ctx}: zero score')
    return {f'Status{suffix}': status, f'D{suffix}': d, f'E{suffix}': e, f'B{suffix}': bonus,
            f'Penalty{suffix}': nd, f'SJ Penalty{suffix}': '', f'Total{suffix}': total}


def dns(suffix=''):
    return {f'Status{suffix}': 'DNS', **{f'{c}{suffix}': '' for c in ('D', 'E', 'B', 'Penalty', 'SJ Penalty', 'Total')}}


NO_SECOND = {f'{c}2': '' for c in common.ROUTINE}


def score_row(disc, age, comp, app, rank, bib):
    p = PEOPLE[bib]
    if division(bib) != (disc, age):
        err(f'{comp} {disc} {age} {app}: bib {bib} is in {division(bib)}')
    return {'Event Name': EVENTS[prefix_of(disc, age)]['Title'], 'Discipline': disc, 'Age Category': age,
            'Competition Start Date': DATES[comp], 'Competition': comp, 'Part': '', 'Apparatus': app,
            'Rank': rank, 'Bib': bib, 'Name': p['Name'], 'NOC Code': p['NOC Code']}


def single_table(disc, age, app, phase):
    """`Rank Name (bib) NOC D E ND [Bonus] Final [Q|R1]`: [(row, marker)]. Bonus is printed on the men's
    apparatus but pommel horse."""
    ctx = f'{phase} {disc} {age} {app}'
    bonus = disc == 'MAG' and app != 'PH'
    rows, comp = [], 'C1' if phase == 'Qualification' else 'C3'
    table = TABLES[(disc, age, app, phase, False)]
    head = next(l for l in table if re.match(r'\s*Rank\s', l)).split()
    if head != ['Rank', 'Name', '(bib)', 'NOC', 'D', 'E', 'ND'] + (['Bonus'] if bonus else []) + ['Final']:
        err(f'{ctx}: header {head}')
    for l in table:
        m = re.match(r'\s*(\d+)\s*(\S.*?)\s*\((\d+)\)\s*([A-Z]{3})\s+(\d.*)$', l)
        if not m:
            if re.search(SCORE, l):
                err(f'{ctx}: unread {l.strip()!r}')
            continue
        same_name(m[3], m[2], ctx, m[4])
        values = m[5].split()
        marker = values.pop() if values[-1][0] in 'QR' else ''
        if len(values) != (5 if bonus else 4):
            err(f'{ctx}: {l.strip()!r}'); continue
        d, e, nd = values[:3]
        rows.append(({**score_row(disc, age, comp, app, m[1], m[3]),
                      **routine(f'{ctx} {m[2]}', d, e, nd, values[3] if bonus else '0', values[-1])}, marker))
    if len(rows) != sum(1 for l in table if re.search(r'\(\d+\)', l)):
        err(f'{ctx}: {len(rows)} rows read')
    checks.check_rank_order(ctx, [r for r, _ in rows])
    return rows


def vault_table(disc, age, phase):
    """The two-vault table: vault 1's line ends with the result (and Q/R1), the name line is below it, then
    vault 2's. The men's prints each vault's bonus before its score; the women's `Bonus` is the +0.2 on
    the combined result. {bib: (rank, columns, marker)} in printed order."""
    ctx = f'{phase} {disc} {age} VT'
    rows, before = {}, []
    table = TABLES[(disc, age, 'VT', phase, True)]
    head = next(l for l in table if re.match(r'\s*Rank\s', l)).split()
    if head[4:] != (['D', 'E', 'ND', 'Bonus', 'F', 'Final'] if disc == 'MAG' else ['D', 'E', 'ND', 'F', 'Bonus', 'Final']):
        err(f'{ctx}: header {head}')
    current = None
    for l in table[table.index(next(l for l in table if re.match(r'\s*Rank\s', l))) + 1:]:
        m = re.match(r'\s*(\d+)\s+(\S.*?)\s*\((\d+)\)\s*([A-Z]{3})\s*$', l)
        if m:
            same_name(m[3], m[2], ctx, m[4])
            current = (m[1], m[3])
            continue
        values = l.split()
        if not re.match(r'\d', values[0]) or 'printed' in l:
            err(f'{ctx}: unread {l.strip()!r}') if re.search(SCORE, l) else None
            continue
        if not before:
            before = values
            continue
        first, second, (rank, bib) = before, values, current
        before = []
        marker = first.pop() if first[-1][0] in 'QR' else ''
        if len(first) != 6 or len(second) != (5 if disc == 'MAG' else 4):
            err(f'{ctx}: bib {bib}: {first} {second}'); continue
        if disc == 'MAG':
            v1, v2, combined = (*first[:4], first[4]), (*second[:4], second[4]), ''
        else:
            v1, v2, combined = (*first[:3], '0', first[3]), (*second[:3], '0', second[3]), optional(first[4])
        columns = {**routine(f'{ctx} {bib} vault 1', *v1, '1'), **routine(f'{ctx} {bib} vault 2', *v2, '2'),
                   'Combined Bonus': combined, 'Total': num(first[5])}
        checks.check_vault_average(f'{ctx} {bib}', columns['Total1'], columns['Total2'], combined, columns['Total'])
        rows[bib] = (rank, columns, marker)
    if before or len(rows) != sum(1 for l in table if re.search(r'\(\d+\)', l)):
        err(f'{ctx}: {len(rows)} rows read')
    checks.check_rank_order(ctx, [{'Rank': r, 'Total': c['Total'], 'Bib': b} for b, (r, c, _) in rows.items()])
    return rows


def qualification(disc, age, app):
    """C1 scores: the table's, then a DNS row for each gymnast on the apparatus's start list with no score.
    An all-around report prints `0.000` for them, as for an apparatus not entered."""
    rows = []
    if app == 'VT':
        two = vault_table(disc, age, 'Qualification')
        for row, marker in single_table(disc, age, app, 'Qualification'):
            if marker:
                err(f'C1 {disc} {age} VT: a marker on the one-vault table')
            first = {f'{c}1': row.pop(c) for c in common.ROUTINE}
            rank, columns, marker = two.pop(row['Bib'], (None, None, ''))
            if columns is None:
                columns = {**first, **NO_SECOND, 'Combined Bonus': '', 'Total': first['Total1']}
            elif {k: columns[k] for k in first} != first:
                err(f'C1 {disc} {age} VT: bib {row["Bib"]}: vault 1 {first}, the two-vault table {columns}')
            rows.append({**row, **columns, 'Qualification': marker, 'Qualification Rank': rank or ''})
        if two:
            err(f'C1 {disc} {age} VT: {sorted(two)} only on the two-vault table')
        blank = {**dns('1'), **NO_SECOND, 'Combined Bonus': '', 'Total': ''}
    else:
        rows = [{**row, 'Qualification': marker, 'Qualification Rank': row['Rank']}
                for row, marker in single_table(disc, age, app, 'Qualification')]
        blank = dns()
    done = {r['Bib'] for r in rows}
    for bib in sorted((b for b in START[(disc, app)] if division(b) == (disc, age) and b not in done), key=int):
        row = {**score_row(disc, age, 'C1', app, '', bib), **blank, 'Qualification': '', 'Qualification Rank': ''}
        if bib not in REPORTED:
            # In no results report at all: the row is logged as a correction, which sets the status
            row['Status1' if app == 'VT' else 'Status'] = ''
        rows.append(row)
    check_markers(f'C1 {disc} {age} {app}', rows)
    return rows


def check_markers(ctx, rows):
    """Eight qualifiers then three reserves by rank, at most two per country, reserves counting toward it; a
    tie shares its place (junior floor's two 8ths are both in, the junior rings' reserves are R1, R1, R3)."""
    ranked = sorted((r for r in rows if r['Qualification Rank']), key=lambda r: int(r['Qualification Rank']))
    per_noc, placed, want = collections.Counter(), [], {}
    for r in ranked:
        if per_noc[r['NOC Code']] == 2:
            continue
        per_noc[r['NOC Code']] += 1
        placed.append(r)
        place = 1 + sum(1 for p in placed if int(p['Qualification Rank']) < int(r['Qualification Rank']))
        if place <= 8:
            want[r['Bib']] = 'Q'
        else:
            reserve = place - sum(1 for m in want.values() if m == 'Q')
            if reserve > 3:
                break
            want[r['Bib']] = f'R{reserve}'
    got = {r['Bib']: r['Qualification'] for r in rows if r['Qualification']}
    if got != want:
        err(f'{ctx}: markers {got}, the rule gives {want}')


def final(disc, age, app, qualified):
    if app == 'VT':
        rows = [{**score_row(disc, age, 'C3', app, rank, bib), **columns}
                for bib, (rank, columns, _) in vault_table(disc, age, 'Final').items()]
    else:
        rows = [row for row, _ in single_table(disc, age, app, 'Final')]
    out_, in_ = CHANGES.get((disc, age, app), (set(), set()))
    q = {r['Bib'] for r in qualified if r['Qualification'] == 'Q'}
    if {r['Bib'] for r in rows} != q - out_ | in_ or not out_ <= q:
        err(f'C3 {disc} {age} {app}: finalists {sorted(r["Bib"] for r in rows)}, qualified {sorted(q)}')
    return rows


# ---------------------------------------------------------------- all-around reports
def all_around(disc, age, which):
    """`All Around Results: <div> Qualifications|Finals`: a line of D and E per apparatus, the `rank name (bib)
    NOC total` line, and a line of ND, bonus and score per apparatus. Read as one stream of numbers between
    name lines, since lines wrap and an entry can run over a page (`printed on` lands inside one)."""
    title = f'All Around Results: {disc} {"Juniors" if age == "JR" else "Seniors"} {which}'
    first = next(i for i in range(len(PAGES)) if title in PAGES[i])
    text = []
    for i in range(first, len(PAGES)):
        if i > first and 'Luxembourg Open 2026' in PAGES[i]:
            break
        body = PAGES[i]
        if i == first:
            body = body[re.search(r'\n\s*Rank .*Total\s*\n', body).end():]
        text.append(re.sub(r'printed on [\d.]+', '', body))
    n, records, previous = len(APPS[disc]), [], []
    stream = []
    for l in '\n'.join(text).splitlines():
        m = re.match(rf'\s*(\d+)\s*([^\d\s].*?)\s*\((\d+)\)\s*([A-Z]{{3}})\s+({SCORE})\s*$', l)
        if m and records and not stream and records[-1]['bib'] == m[3]:
            continue   # an entry split by a page break has its name line on both pages
        if m:
            same_name(m[3], m[2], title, m[4])
            records.append({'rank': m[1], 'bib': m[3], 'total': num(m[5])})
            previous.append(stream)
            stream = []
        elif l.strip():
            stream += [num(v) for v in l.split()]
    previous.append(stream)
    for k, r in enumerate(records):
        pairs, triples = previous[k][-2 * n:], previous[k + 1][:3 * n]
        want = 5 * n if k + 1 < len(records) else 3 * n
        if len(previous[k + 1]) != want or len(pairs) != 2 * n:
            err(f'{title}: bib {r["bib"]}: {len(previous[k + 1])} numbers, not {want}'); continue
        r['apps'] = {}
        for a, app in enumerate(APPS[disc]):
            d, e = pairs[2 * a:2 * a + 2]
            nd, bonus, total = triples[3 * a:3 * a + 3]
            if D(total) or D(d):
                r['apps'][app] = (D(d), D(e), D(nd), D(bonus), D(total))
        if sum(v[4] for v in r['apps'].values()) != D(r['total']):
            err(f'{title}: bib {r["bib"]}: scores {r["apps"]} against {r["total"]}')
    checks.check_rank_order(title, [{'Rank': r['rank'], 'Total': r['total'], 'Bib': r['bib']} for r in records])
    return records


def aa_ranking(disc, age, qual, scores):
    """The Finals report's places (two per country), the others added unranked from the Qualifications."""
    fin = all_around(disc, age, 'Finals')
    by_bib = {r['bib']: r for r in qual}
    for r in fin:
        if r['apps'] != by_bib[r['bib']]['apps'] or r['total'] != by_bib[r['bib']]['total']:
            err(f'AA {disc} {age}: bib {r["bib"]} differs between the reports')
    limited = common.noc_limited_ranks([{'Rank': r['rank'], 'Bib': r['bib'], 'NOC Code': NOC_OF[r['bib']]}
                                        for r in qual if r['apps']])
    if {b: k for b, k in limited.items() if k} != {r['bib']: r['rank'] for r in fin}:
        err(f'AA {disc} {age}: the finals ranking isn\'t the qualification\'s with two per country')
    # Every routine agrees with the apparatus tables, and none is missing from either
    for app, rows in scores.items():
        s = '1' if app == 'VT' else ''
        table = {r['Bib']: (D(r['D' + s]), D(r['E' + s]), -D(r['Penalty' + s]), D(r['B' + s]), D(r['Total' + s]))
                 for r in rows if r['Total' + s]}
        report = {r['bib']: r['apps'][app] for r in qual if app in r['apps']}
        if table != report:
            err(f'AA {disc} {age} {app}: differs from the table for '
                f'{sorted(b for b in table.keys() | report.keys() if table.get(b) != report.get(b))}')
    printed = {(r['Bib'], app): r['Total1' if app == 'VT' else 'Total'] for app, rows in scores.items() for r in rows}

    def row(r, rank):
        p = PEOPLE[r['bib']]
        totals = {f'{a} Total': printed.get((r['bib'], a), '') for a in APPS[disc]}
        return {**ranking_meta(disc, age), 'Rank': rank, 'Bib': r['bib'], 'Name': p['Name'], 'NOC Code': p['NOC Code'],
                **totals, 'SJ Penalty': '', 'Total': r['total'] if D(r['total']) else ''}
    return [row(r, r['rank']) for r in fin], [row(r, '') for r in qual]


def ranking_meta(disc, age):
    ev = EVENTS[prefix_of(disc, age)]
    return {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age, 'Event Start Date': ev['Start Date'],
            'Competition': 'C1', 'Part': ''}


# ---------------------------------------------------------------- team reports
def team_results(disc, age):
    """`Team Results for: <div>`: per team its rank, NOC, apparatus totals and total, then each member with a
    counting score: their name between a line of D and E and a line of ND, bonus and score, for the counting
    scores only. A `-1 Team deduction VT / Wrong starting order` note runs down the right side."""
    title = f'Team Results for: {disc} {"Juniors" if age == "JR" else "Seniors"}'
    first = next(i for i in range(len(PAGES)) if title in PAGES[i])
    n, teams, want = len(APPS[disc]), [], False
    for i in range(first, len(PAGES)):
        if i > first and 'Luxembourg Open 2026' in PAGES[i]:
            break
        for l in lines(i):
            m = re.match(rf'\s*(\d+)\s+([A-Z]{{3}})((?:\s+{SCORE}){{{n + 1}}})\s*$', l)
            if m:
                values = [num(v) for v in m[3].split()]
                teams.append({'rank': m[1], 'noc': m[2], 'totals': dict(zip(APPS[disc], values)), 'total': values[-1],
                              'members': {}, 'note': ''})
                continue
            note = re.search(r'-1 Team|deduction (VT|UB)', l)
            if note:
                teams[-1]['note'] += ' ' + note[0]
            m = re.match(r"\s*([^\d\s][^\d]*?)\s*\((\d+)\)", l)
            if m and teams:
                same_name(m[2], m[1], title, teams[-1]['noc'])
                current = teams[-1]['members'][m[2]] = []
                want = True
            elif want and re.search(SCORE, l):
                current += [num(v) for v in re.findall(SCORE, l)]
                want = False
    rows = [{**ranking_meta(disc, age), 'Rank': t['rank'], 'NOC Code': t['noc'], 'Bib': t['noc'], 'Total': t['total']}
            for t in teams]
    checks.check_rank_order(title, rows)
    for t in teams:
        if sum(D(v) for v in t['totals'].values()) != D(t['total']):
            err(f'{title}: {t["noc"]} totals {t["totals"]} against {t["total"]}')
    # A NOC's second team is told apart by its members' start-list label
    nocs = collections.Counter(t['noc'] for t in teams)
    for t in teams:
        t['team'] = t['noc'] if nocs[t['noc']] == 1 else LABEL[next(iter(t['members']))]
    return teams


def team_members(disc, age, teams):
    """Each team's members: those the page prints and MEMBERS_NOT_PRINTED, checked against the start lists'
    labels: a team is all the gymnasts with its label (`X 1`, or a plain `X`)."""
    for t in teams:
        t['members'] = {b: v for b, v in t['members'].items() if b not in COUNTED_BY_MISTAKE}
    members = {t['team']: set(t['members']) | MEMBERS_NOT_PRINTED[(disc, age)].get(t['team'], set()) for t in teams}
    for team, bibs in members.items():
        labels = {LABEL[b] for b in bibs}
        labelled = {b for b, l in LABEL.items() if division(b) == (disc, age) and l in labels} - INDIVIDUALS
        if len(labels) != 1 or labelled != bibs or len(bibs) > 5:
            err(f'team {disc} {age} {team}: members {sorted(bibs)}, labelled {sorted(labelled)}')
    return members


def write_teams(disc, age, teams, members):
    prefix, named = prefix_of(disc, age), any(t['team'] != t['noc'] for t in teams)
    header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
              'NOC Code'] + (['Team'] if named else []) + [f'{a} Total' for a in common.APPARATUS[disc]] + \
        ['SJ Penalty', 'Total']
    rows = []
    for t in teams:
        deducted = re.fullmatch(r' -1 Team deduction (VT|UB)', t['note'])
        if t['note'] and not deducted:
            err(f'team {disc} {age} {t["team"]}: note {t["note"]!r}')
        rows.append({**ranking_meta(disc, age), 'Rank': t['rank'], 'NOC Code': t['noc'],
                     'Team': '' if t['team'] == t['noc'] else t['team'],
                     **{f'{a} Total': v for a, v in t['totals'].items()},
                     'SJ Penalty': '-1' if deducted else '', 'Total': t['total']})
    out.ranking(prefix, 'TEAM', header, rows, EVENTS[prefix])
    # The deduction is off the printed apparatus total: a correction writes it without (§4.3)
    for r in rows:
        if sum(D(r[f'{a} Total']) for a in APPS[disc]) + D(r['SJ Penalty']) != D(r['Total']):
            err(f'team {disc} {age} {r["NOC Code"]}: apparatus totals and penalty against {r["Total"]}')
    out.team_roles(prefix, members, up=5, count=3)
    # The scores marked COUNTING are the ones the page prints (but for COUNTED_BY_MISTAKE and
    # NOT_ON_TEAM_PAGE), gymnast by gymnast. Where two members tie for
    # the last counting place, team_roles takes either: the page says which (WAG JR beam, NED)
    printed = {b: v for t in teams for b, v in t['members'].items()}
    for b, v in NOT_ON_TEAM_PAGE.items():
        if b in printed:
            printed[b] = printed[b] + [v]
    counting = collections.defaultdict(list)
    for app in APPS[disc]:
        name = f'{prefix}-SCORES-C1-{app}.csv'
        total = 'Total1' if app == 'VT' else 'Total'
        with open(os.path.join(OUT, name), encoding='utf-8') as f:
            reader = csv.DictReader(f)
            header, rows = reader.fieldnames, list(reader)
        swapped = False
        for r in [r for r in rows if r['Team Role'] == 'COUNTING' and r[total] not in printed.get(r['Bib'], [])]:
            tied = [q for q in rows if q['NOC Code'] == r['NOC Code'] and q['Team Role'] == 'DROPPED'
                    and q[total] == r[total] and q[total] in printed.get(q['Bib'], [])]
            if len(tied) == 1:
                r['Team Role'], tied[0]['Team Role'], swapped = 'DROPPED', 'COUNTING', True
        if swapped:
            out.csv(name, header, rows, correct=False)
        for r in rows:
            if r['Team Role'] == 'COUNTING':
                counting[r['Bib']].append(r[total])
    differ = {b: (printed.get(b), counting.get(b)) for b in printed.keys() | counting.keys()
              if sorted(printed.get(b, [])) != sorted(counting.get(b, []))}
    if differ:
        err(f'team {disc} {age}: counting scores differ (printed, counted): {differ}')


# ---------------------------------------------------------------- cross-checks
def panels(page, disc, pattern):
    """A finals page's panels (qualifiers, start lists) in the book's apparatus order, side by side in twos,
    or one alone (page 110's beam and floor): {app: [match]}."""
    found, block, across, middle = collections.defaultdict(list), 0, 0, 0
    for l in lines(page):
        heads = [m.start() for m in re.finditer(r'\bBib\b', l)]
        if heads:
            block, across = block + across, len(heads)
            middle = heads[1] - 12 if across > 1 else 999
            continue
        for m in re.finditer(pattern, l):
            found[APPS[disc][block + (m.start() > middle)]].append(m)
    if block + across != len(APPS[disc]):
        err(f'p{page + 1}: {block + across} panels')
    return found


def check_qualifiers(disc, age, page, qual):
    """List of Qualifiers: the Q and reserves with their qualification scores."""
    found = panels(page, disc, rf"(\d+)\s+([^\d\s][^\d]*?)\s{{2,}}([A-Z]{{3}})\s+({SCORE})")
    for app in APPS[disc]:
        listed = set()
        for m in found[app]:
            same_name(m[1], m[2], f'qualifiers {disc} {age} {app}')
            if m[3] != NOC_OF[m[1]] and m[1] != '62':   # PETRY, printed NED on this page only
                err(f'qualifiers {disc} {age} {app}: {m[0]}')
            listed.add((m[1], num(m[4])))
        want = {(r['Bib'], r['Total']) for r in qual[app] if r['Qualification']}
        if listed != want:
            err(f'qualifiers {disc} {age} {app}: {sorted(listed ^ want)}')


def check_finals_start(disc, age, page, fin):
    found = panels(page, disc, r'(R?\d+)\s+(\d+)\s{2,}(\S.*?)\s{2,}([A-Z]{3})\s+(?:JUN|SEN)')
    for app in APPS[disc]:
        for m in found[app]:
            same_name(m[2], m[3], f'finals start list {disc} {age} {app}', m[4])
        listed = {m[2] for m in found[app] if m[1][0] != 'R'}
        competed = {r['Bib'] for r in fin[app]}
        if (disc, age, app) in NOT_ON_START_LIST:
            gone, came = CHANGES[(disc, age, app)]
            competed = competed - came | gone
        if listed != competed:
            err(f'finals start list {disc} {age} {app}: {sorted(listed)}, the results {sorted(competed)}')


def check_senior_ties(scores_by_comp, aa):
    """The seniors' ties are broken on E, then share the rank on equal E and D (vault, two vaults: the
    higher vault), and the tie-break reports say so (pages 67-72, 103-108, 132-134, 144-145)."""
    titles = {'Uneven Bars': 'UB', 'Balance Beam': 'BB', 'Floor': 'FX', 'Vault': 'VT', 'Pommelhorse': 'PH',
              'Rings': 'SR', 'Parallel Bars': 'PB', 'High Bar': 'HB'}
    read = 0
    for i in range(len(PAGES)):
        if 'Tie Break Report' not in PAGES[i]:
            continue
        m = re.search(r'(Men|Women)’s Senior (.*?) (Qualification|Final)\s*\n', PAGES[i])
        disc, comp = SEXES[m[1]], 'C1' if m[3] == 'Qualification' else 'C3'
        if m[2] == 'All-Around':
            for k in re.finditer(r"(?m)^\s*(\d+)\s+(\d{3})\s+\S", PAGES[i]):
                read += 1
                if aa[(disc, comp)].get(k[2]) != k[1]:
                    err(f'tie break AA p{i + 1}: {k[2]} {k[1]}, the report {aa[(disc, comp)].get(k[2])}')
            continue
        rows = {r['Bib']: r for r in scores_by_comp[(disc, comp)][titles[m[2]]]}
        for k in re.finditer(rf"(?m)^\s*=?(\d+)\s+(\d{{3}})\s+(\S.*?)\s{{2,}}([A-Z]{{3}})\s+({SCORE})\s+({SCORE})", PAGES[i]):
            read += 1
            r = rows[k[2]]
            vault = m[2] == 'Vault'
            rank = r['Qualification Rank'] if comp == 'C1' else r['Rank']
            value = max(D(r['Total1']), D(r['Total2'])) if vault else D(r['E'])
            if (rank, D(r['Total']), value) != (k[1], D(num(k[5])), D(num(k[6]))):
                err(f'tie break p{i + 1}: {k[0].strip()}, the table {rank} {r["Total"]} {value}')
    if read < 80:
        err(f'tie breaks: only {read} rows read')
    for (disc, comp), by_app in scores_by_comp.items():
        for app, rows in by_app.items():
            s = '1' if app == 'VT' and comp == 'C1' else ''
            if app == 'VT' and comp == 'C3':
                continue
            groups = collections.defaultdict(list)
            for r in rows:
                if r['Rank']:
                    groups[r['Total' + s]].append(r)
            for total, tied in groups.items():
                for a, b in zip(tied, tied[1:]):
                    same = (D(a['E' + s]), D(a['D' + s])) == (D(b['E' + s]), D(b['D' + s]))
                    if D(a['E' + s]) < D(b['E' + s]) or same != (a['Rank'] == b['Rank']):
                        err(f'ties {comp} {disc} SR {app} at {total}: {a["Bib"]} {a["Rank"]}, {b["Bib"]} {b["Rank"]}')


def report_junior_ties(disc, rows_by_app):
    """The juniors have no tie-break report, and their qualification tables aren't consistent: some ties are
    broken on E, others share the rank though E differs. Written as printed; listed here."""
    for app, rows in rows_by_app.items():
        s = '1' if app == 'VT' else ''
        groups = collections.defaultdict(list)
        for r in rows:
            if r['Rank']:
                groups[r['Total' + s]].append(r)
        for total, tied in groups.items():
            if len(tied) > 1:
                shown = ', '.join(f'{r["Rank"]} {r["Name"]} (E {r["E" + s]}, D {r["D" + s]})' for r in tied)
                odd = any(a['Rank'] == b['Rank'] and D(a['E' + s]) != D(b['E' + s]) for a, b in zip(tied, tied[1:]))
                print(f'  junior tie {disc} {app} {total}: {shown}{"  <- shared though E differs" if odd else ""}')


def check_medals(teams, members, podiums):
    """Medallists by Event: every medal in the page's order, the team medallists' names, and the medal
    standings' total per country."""
    text = [l for i in range(3, 9) for l in lines(i)]
    got, event = [], None
    for l in text:
        m = re.search(r"(GOLD|SILVER|BRONZE)\s+(?:(\S.*?)\s{2,})?([A-Z]{3})(?: \d)?\s*$", l)
        if m:
            got.append((m[1], m[2] or '', m[3]))
    # The team medal's line shows its middle member, or none: compare the NOC only
    order = [('WAG', 'JR'), ('MAG', 'JR'), ('WAG', 'SR'), ('MAG', 'SR')]
    want = []
    for d in order:
        want += [podiums[(d, 'AA')], podiums[(d, 'TEAM')]]
    for d in order:
        want += [podiums[(d, a)] for a in APPS[d[0]]]
    want = [w for p in want for w in p]
    if len(got) != len(want):
        err(f'medallists: {len(got)} medals, the results give {len(want)}')
    for g, (rank, bib, noc) in zip(got, want):
        medal = {'1': 'GOLD', '2': 'SILVER', '3': 'BRONZE'}[rank]
        if g[0] != medal or g[2] != noc:
            err(f'medallists: {g}, the results {medal} {bib} {noc}')
        elif bib:
            same_name(bib, g[1], 'medallists')
    names = {key(part) for l in text for part in re.split(r'\s{2,}', l.strip())}
    for d in order:
        for t in teams[d]:
            if int(t['rank']) <= 3:
                missing = [b for b in members[d][t['team']] if not {key(x) for x in {ENTRY[b]['Name']} | ALIASES.get(b, set())} & names]
                if missing:
                    err(f'medallists: {d} {t["team"]} members {missing} not on the pages')
    standings = {m[1]: int(m[2]) for l in lines(9) for m in [re.match(r'\s*=?\d+\s+([A-Z]{3})\s.*?(\d+)\s*$', l)] if m}
    if standings != dict(collections.Counter(noc for _, _, noc in want)):
        err(f'medal standings {standings}, the results {dict(collections.Counter(n for _, _, n in want))}')


# ---------------------------------------------------------------- judges
SHEETS = {('WAG', 'C1', 'JR'): 46, ('WAG', 'C1', 'SR'): 46, ('MAG', 'C1', 'JR'): 72, ('MAG', 'C1', 'SR'): 72,
          ('WAG', 'C3', 'JR'): 110, ('MAG', 'C3', 'JR'): 117, ('WAG', 'C3', 'SR'): 126, ('MAG', 'C3', 'SR'): 136}


def judges(disc, age):
    """The judges sheets: panels two side by side in the book's order, `function given surname NOC`. One sheet
    covers both ages in the qualification. The Superior Jury's one name has no function: `TD` (§4.7)."""
    rows, ev = [], EVENTS[prefix_of(disc, age)]
    for comp in ('C1', 'C3'):
        page = SHEETS[(disc, comp, age)]
        base = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age,
                'Event Start Date': ev['Start Date'], 'Competition': comp}
        text = PAGES[page]
        if 'Judges assignment' not in text or (comp == 'C1') != ('Qualification' in text):
            err(f'p{page + 1}: not the judges sheet of {comp}')
        sj = re.search(r'Superior jury:\s*(\S.*?)\s*$', text, re.M)[1]
        m = re.fullmatch(r'([A-Z]+) (\w+) \(([A-Z]{3})\)|(\w+) (\w+)', sj)
        surname, given, noc = (m[1], m[2], m[3]) if m[1] else (m[5].upper(), m[4], '')
        rows.append({**base, 'Apparatus': '', 'Function': 'TD', 'Name': f'{surname} {given}', 'Surname': surname,
                     'Given Name': given, 'NOC Code': noc})
        block, middle, seen, panel = -2, 0, 0, collections.defaultdict(list)
        for l in lines(page):
            heads = [m.start() for m in re.finditer(r'Num\.', l)]
            if heads:
                block, middle = block + 2, heads[1] - 12
                continue
            for m in re.finditer(r"\b([DETL]\d?)\s+(?:\d+ +)?((?:[A-ZÀ-Ý][\w-]+ ?)+?)\s{2,}([A-ZÀ-Ý][\w' -]*?)\s+([A-Z]{3})(?=\s|$)", l):
                app = APPS[disc][block + (m.start() > middle)]
                panel[app].append((m[1], m[3].upper(), m[2].strip(), m[4]))
                seen += 1
        printed = len(re.findall(r'[a-zé]\s+[A-Z]{3}(?=\s|$)', text))
        if seen != printed:
            err(f'p{page + 1}: {seen} judges read of {printed}')
        for app in APPS[disc]:
            functions = [j[0] for j in panel[app]]
            if functions[:4] != ['D1', 'D2', 'E1', 'E2'] or len(set(functions)) != len(functions):
                err(f'p{page + 1} {app}: functions {functions}')
            for function, surname, given, noc in panel[app]:
                rows.append({**base, 'Apparatus': app, 'Function': function, 'Name': f'{surname} {given}',
                             'Surname': surname, 'Given Name': given, 'NOC Code': noc})
    return rows


# ---------------------------------------------------------------- files
AA_QUAL = {d: all_around(*d, 'Qualifications') for d in DIVISIONS}
REPORTED = {r['bib'] for records in AA_QUAL.values() for r in records}
check_entry_counts()
PEOPLE = {}
for disc, age in DIVISIONS:
    ev, rows = EVENTS[prefix_of(disc, age)], []
    for order, e in enumerate(ENTRIES, 1):
        if division(e['Bib']) != (disc, age):
            continue
        surname, given = common.split_surname_first(e['Name'])
        rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age,
                     'Event Start Date': ev['Start Date'], 'Order': str(order), 'NOC Code': NOC_OF[e['Bib']],
                     'Bib Number': e['Bib'], 'FIG License': e['Licence'], 'Name': e['Name'], 'Surname': surname,
                     'Given Name': given, 'Birth Year': e['Birth Date'][:4], 'Birth Date': e['Birth Date']})
    out.csv(f'{prefix_of(disc, age)}-PARTICIPANTS.csv', common.PARTICIPANTS, rows)
    for r in rows:
        if r['Birth Year'] != r['Birth Date'][:4] or r['Name'] != f'{r["Surname"]} {r["Given Name"]}':
            err(f'participant {r["Bib Number"]}: {r}')
    PEOPLE.update({r['Bib Number']: r for r in rows})

ALL_TEAMS, ALL_MEMBERS, PODIUMS, SENIOR, AA_RANKS = {}, {}, {}, {}, {}
QUALIFIERS = {('WAG', 'JR'): 108, ('MAG', 'JR'): 115, ('WAG', 'SR'): 124, ('MAG', 'SR'): 134}
for disc, age in DIVISIONS:
    prefix, ev, d = prefix_of(disc, age), EVENTS[prefix_of(disc, age)], (disc, age)
    qual = {app: qualification(disc, age, app) for app in APPS[disc]}
    for app in APPS[disc]:
        out.csv(f'{prefix}-SCORES-C1-{app}.csv', common.score_header(vault=app == 'VT', qual=True), qual[app])
    fin = {app: final(disc, age, app, qual[app]) for app in APPS[disc]}
    for app in APPS[disc]:
        out.csv(f'{prefix}-SCORES-C3-{app}.csv', common.score_header(vault=app == 'VT', qual=False), fin[app])
    ranked, everyone = aa_ranking(disc, age, AA_QUAL[d], qual)
    podium = [(r['Rank'], r['Bib'], r['NOC Code']) for r in ranked if int(r['Rank']) <= 3]
    AA_RANKS[(disc, 'C1')] = {**AA_RANKS.get((disc, 'C1'), {}), **{r['bib']: r['rank'] for r in AA_QUAL[d]}}
    AA_RANKS[(disc, 'C3')] = {**AA_RANKS.get((disc, 'C3'), {}), **{r['Bib']: r['Rank'] for r in ranked}}
    out.ranking(prefix, 'AA', ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part',
                               'Rank', 'Bib', 'Name', 'NOC Code'] + [f'{a} Total' for a in common.APPARATUS[disc]] +
                ['SJ Penalty', 'Total'], ranked, ev, left_out_from=everyone)
    teams = team_results(disc, age)
    members = team_members(disc, age, teams)
    write_teams(disc, age, teams, members)
    ALL_TEAMS[d], ALL_MEMBERS[d] = teams, members
    PODIUMS[(d, 'AA')] = podium
    PODIUMS[(d, 'TEAM')] = [(t['rank'], '', t['noc']) for t in teams if int(t['rank']) <= 3]
    for app in APPS[disc]:
        PODIUMS[(d, app)] = [(r['Rank'], r['Bib'], r['NOC Code']) for r in fin[app] if int(r['Rank']) <= 3]
    check_qualifiers(disc, age, QUALIFIERS[d], qual)
    check_finals_start(disc, age, QUALIFIERS[d] + 1, fin)
    if age == 'SR':
        SENIOR[(disc, 'C1')], SENIOR[(disc, 'C3')] = qual, fin
    else:
        report_junior_ties(disc, qual)
    out.csv(f'{prefix}-JUDGES.csv', common.JUDGES, judges(disc, age))
    out.manifest(prefix, ev)
check_senior_ties(SENIOR, AA_RANKS)
check_medals(ALL_TEAMS, ALL_MEMBERS, PODIUMS)
corrections.finish()
checks.finish()
