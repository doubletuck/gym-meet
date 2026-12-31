"""Parse the 2026 International Gymnix (Montreal) results books into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_international_gymnix.py data/2026/2026-INTERNATIONAL-GYMNIX/18386-ResultsbookMedia.pdf
    python3 -I parse_2026_international_gymnix.py data/2026/2026-INTERNATIONAL-GYMNIX/18479-ResultsbookMedia.pdf

Two meets, two books, one folder: FIG event 18386 is the Senior Cup (WAG SR), 18479 the Junior Cup (WAG JR);
the book is chosen by the FIG number its file name starts with. Each writes its prefix's PARTICIPANTS,
JUDGES, SCORES-C1-*, SCORES-C3-*, RANKING-FINAL-TEAM, RANKING-FINAL-AA and IMPORT.json, reading the event
metadata from the EVENT.csv already there. Exits non-zero if any check fails
(docs/instructions-results-parsing.md §3; this source format is §5.27).

The books were typed in Google Docs: the schedule, entry counts, medallists, entry lists and tie-break
reports are text, read from the PDF; every results table, start list and judges sheet is an image of a
gym art (gymart.org) print or a photo, transcribed by eye into
transcriptions/2026-INTERNATIONAL-GYMNIX/<SR|JR>/ (format: the README there) and checked number by
number against an OCR reading. Competition I ("Qualification", day 1) decided the team and all-around
titles; the apparatus finals were on day 2. No bibs were assigned: they are given here in entry-list
order, seniors 101…, juniors 201….
"""
import collections, os, re, sys, unicodedata
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-INTERNATIONAL-GYMNIX'
BOOKS = {'18386': 'SR', '18479': 'JR'}
FIG = os.path.basename(PDF).split('-')[0]
if FIG not in BOOKS:
    raise SystemExit(f'{PDF}: not a Gymnix book ({", ".join(BOOKS)})')
AGE = BOOKS[FIG]
PREFIX = f'{EVENT_PREFIX}-WAG-{AGE}'
TR = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'transcriptions', EVENT_PREFIX, AGE)
PAGES = common.pdf_pages(PDF)
EVENT = common.read_events(OUT, EVENT_PREFIX)[PREFIX]
checks = common.Checks()
err = checks.err
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'WAG-{AGE}'], err)
out = common.Output(OUT, corrections)

APPS = ['VT', 'UB', 'BB', 'FX']           # the books' order
FIRST_BIB = {'SR': 101, 'JR': 201}[AGE]
# gym art adds and averages the unrounded scores (E is the mean of the E judges), so a printed total can
# differ by 0.001 from the sum or average of the printed scores (SR MEX Alvarez Padilla: 9.667 + 10.467,
# 20.133; JR JPN vault: 12.800 + 12.733 + 12.833, 38.367)
TOLERANCE = Decimal('0.001')
# The results print each gymnast's team, not a NOC: {team as printed: (NOC, team name)}. The team name is
# blank where it is the NOC; Canada entered two senior teams, ranked apart
TEAMS = {'ALLEMAGNE': ('GER', ''), 'CANADA 1': ('CAN', 'CAN 1'), 'CANADA 2': ('CAN', 'CAN 2'),
         'JAPON': ('JPN', ''), 'MEXIQUE': ('MEX', ''), 'BELGIQUE': ('BEL', ''), 'ITALIE': ('ITA', ''),
         'ÉTATS-UNIS': ('USA', ''), 'CANADA': ('CAN', ''), 'CANADA INDIV.': ('CAN', ''),
         'BELGIQUE INDIV.': ('BEL', '')}
# Entry list by team headings
TEAM_HEADINGS = {'ÉQUIPE ALLEMAGNE / TEAM GERMANY': 'GER', 'ÉQUIPE CANADA 1 / TEAM CANADA 1': 'CAN 1',
                 'ÉQUIPE CANADA 2 / TEAM CANADA 2': 'CAN 2', 'ÉQUIPE JAPON / TEAM JAPAN': 'JPN',
                 'ÉQUIPE MEXIQUE / TEAM MEXICO': 'MEX', 'ÉQUIPE BELGIQUE / TEAM BELGIUM': 'BEL',
                 'ÉQUIPE ITALIE / TEAM ITALY': 'ITA', 'ÉQUIPE CANADA / TEAM CANADA': 'CAN',
                 'ÉQUIPE ÉTATS-UNIS / TEAM UNITED STATES': 'USA', 'INDIVIDUELLES / INDIVIDUALS': None}


def key(name):
    """A gymnast's name for matching the reports: the entry list prints `Lia Monica FONTAINE`, the
    results `Lia-Monica Fontaine`."""
    return ' '.join(unicodedata.normalize('NFC', name).replace('-', ' ').casefold().split())


def transcription(name):
    """A transcription's lines, split on `|`; a `!` line is an unreviewed draft."""
    rows = []
    for line in open(os.path.join(TR, name), encoding='utf-8'):
        line = line.rstrip('\n')
        if not line or line.startswith('#'):
            continue
        if line.startswith('!'):
            err(f'{name}: unreviewed draft line {line!r}')
            continue
        rows.append(line.split('|'))
    return rows


def page_text(start, end):
    """The text between two headings, across pages."""
    text = '\n'.join(PAGES)
    i = text.index(start)
    return text[i:text.index(end, i)]


def penalty(nd):
    """A neutral deduction as printed (`0.30`, unsigned) -> the Penalty written (`-0.30`); `0.00` -> blank."""
    return '' if D(nd) == 0 else f'-{nd}'


def tie_free(rank):
    return common.rank_number(rank)


# ---------------------------------------------------------------- schedule
def competition_dates():
    """Competition I on 'Competition Day 1', the finals on 'Apparatus Finals (Day 2)' (§4.4): each label
    follows its date on the schedule page."""
    lines = [l.strip() for l in page_text('1.​ COMPETITION SCHEDULE', '2.​').splitlines() if l.strip()]
    dates, last = {}, None
    for l in lines:
        m = re.fullmatch(r'\w+day,? March (\d+), 2026', l)
        if m:
            last = f'2026-03-{int(m[1]):02d}'
        elif l == 'Competition Day 1':
            dates['C1'] = last
        elif l == 'Apparatus Finals (Day 2)':
            dates['C3'] = last
    if set(dates) != {'C1', 'C3'}:
        err(f'schedule: found {dates}')
    if dates.get('C1') != EVENT['Start Date'] or dates.get('C3') != EVENT['End Date']:
        err(f'schedule {dates} differs from EVENT.csv {EVENT["Start Date"]}..{EVENT["End Date"]}')
    return dates


DATES = competition_dates()


# ---------------------------------------------------------------- entries
def participants():
    """`5. ENTRY LIST BY NF` (NOC, Given SURNAME, FIG-ID) and the entry list by team (birth years, and
    who is on which team), checked against `2. NUMBERS OF ENTRIES BY NOC`."""
    entries = []
    for l in page_text('ENTRY LIST BY NF', '6.​ QUALIFICATIONS').splitlines():
        m = re.fullmatch(r'\s*([A-Z]{3})\s{2,}(\S.*?)\s{2,}(\d{5})\s*', l)
        if m:
            entries.append({'noc': m[1], 'name': m[2], 'licence': m[3]})
    counts = {}
    for l in page_text('NUMBERS OF ENTRIES BY NOC', '3.​ MEDALISTS').splitlines():
        m = re.fullmatch(r'\s*([A-Z]{3})\s{2,}(\d+)\s*', l)
        if m:
            counts[m[1]] = int(m[2])
    if counts != dict(collections.Counter(e['noc'] for e in entries)):
        err(f'entries by NOC {counts} != entry list {collections.Counter(e["noc"] for e in entries)}')

    years, teams, team = {}, collections.defaultdict(list), None
    section = page_text('ENTRY LIST BY TEAM', 'START LIST PER ROTATION')
    for l in section.splitlines():
        s = l.strip()
        if s in TEAM_HEADINGS:
            team = TEAM_HEADINGS[s]
            continue
        m = re.fullmatch(r'(\S.*?)\s{2,}(\d{4})\s{2,}\S.*', s)
        if m:
            years[key(m[1])] = m[2]
            if team:
                teams[team].append(key(m[1]))
    rows = []
    for i, e in enumerate(entries):
        surname, given = common.split_given_first(e['name'])
        if key(e['name']) not in years:
            err(f'entry {e["name"]}: not on the entry list by team')
        rows.append({'Event Name': EVENT['Title'], 'Discipline': 'WAG', 'Age Category': AGE,
                     'Event Start Date': EVENT['Start Date'], 'Order': str(i + 1), 'NOC Code': e['noc'],
                     'Bib Number': str(FIRST_BIB + i), 'FIG License': e['licence'], 'Name': e['name'],
                     'Surname': surname, 'Given Name': given, 'Birth Year': years.get(key(e['name']), ''),
                     'Birth Date': ''})
    if len(years) != len(entries):
        err(f'entry list by team has {len(years)} gymnasts, the entry list {len(entries)}')
    return rows, teams


PARTICIPANTS, TEAM_LISTS = participants()
BY_NAME = {key(p['Name']): p for p in PARTICIPANTS}


def entrant(name, team, ctx):
    """The participant a results row names, checked against the team it prints."""
    p = BY_NAME.get(key(name))
    if p is None:
        err(f'{ctx}: {name} is not on the entry list')
        return None
    if team not in TEAMS or TEAMS[team][0] != p['NOC Code']:
        err(f'{ctx}: {name} printed with team {team}, entered for {p["NOC Code"]}')
    return p


# ---------------------------------------------------------------- start lists
def start_lists(name):
    lists = collections.defaultdict(list)
    for app, gymnast, team in transcription(name):
        p = entrant(gymnast, team, name)
        if p:
            lists[app].append(p['Bib Number'])
    return lists


START = start_lists('START-QUAL.txt')
FINALS_START = start_lists('START-FINAL.txt')
ON_START_LIST = set().union(*START.values())


def no_routine(p, app, ctx):
    """A `---` row: a DNS where the gymnast was drawn on the apparatus, or was on no start list at all
    (entered, then withdrawn before the start lists: SR JPN Kawakami and GER Pach, kept as their teams'
    DNS members, agreed with the user); otherwise not entered there, and no row (JR Galand, drawn on beam
    only)."""
    bib = p['Bib Number']
    return bib in START[app] or bib not in ON_START_LIST


# ---------------------------------------------------------------- C1 scores
def score_row(p, comp, app, rank):
    return {'Event Name': EVENT['Title'], 'Discipline': 'WAG', 'Age Category': AGE,
            'Competition Start Date': DATES[comp], 'Competition': comp, 'Part': '', 'Apparatus': app,
            'Rank': rank, 'Bib': p['Bib Number'], 'Name': p['Name'], 'NOC Code': p['NOC Code']}


def logged_penalty(file, bib, field):
    """A penalty the book leaves out, logged in CORRECTIONS.csv (the junior tables print no ND column)."""
    hits = [c for c in corrections.rows if c['File'] == f'WAG-{AGE}-{file}' and c['Key'] == bib
            and c['Field'] == field]
    return hits[0]['Corrected'] if hits else ''


def routine(ctx, file, bib, suffix, nf, d, e, nd):
    """A routine's columns. Seniors print ND; juniors print none in qualification, so a routine whose
    D + E isn't its NF needs its penalty logged as a correction."""
    pen = penalty(nd) if nd is not None else ''
    logged = logged_penalty(file, bib, f'Penalty{suffix}') if nd is None else ''
    checks.check_sum(ctx, nf, d, e, pen or logged)
    return {f'Status{suffix}': 'COMPLETED', f'D{suffix}': d, f'E{suffix}': e, f'B{suffix}': '',
            f'Penalty{suffix}': pen, f'SJ Penalty{suffix}': '', f'Total{suffix}': nf}


def dns(suffix=''):
    return {f'Status{suffix}': 'DNS', f'D{suffix}': '', f'E{suffix}': '', f'B{suffix}': '',
            f'Penalty{suffix}': '', f'SJ Penalty{suffix}': '', f'Total{suffix}': ''}


def qualification_marker(q):
    """`Q1`…`Q8` (numbered in the final's draw order, not by rank) are written `Q`; `R1`, `R2` as printed."""
    return 'Q' if re.fullmatch(r'Q\d', q) else q


def qual_apparatus(app):
    name = f'QUAL-{app}.txt'
    rows = []
    for r in transcription(name):
        rank, q, gymnast, team, nf, d, e = r[:7]
        nd = r[7] if AGE == 'SR' else None
        p = entrant(gymnast, team, name)
        if not p:
            continue
        ctx = f'{name} {gymnast}'
        if nf == '---':
            if rank or q:
                err(f'{ctx}: ranked without a score')
            if no_routine(p, app, ctx):
                rows.append({**score_row(p, 'C1', app, ''), **dns(), 'Qualification': '', 'Qualification Rank': ''})
            continue
        if p['Bib Number'] not in START[app]:
            err(f'{ctx}: a routine, but not on the {app} start list')
        rows.append({**score_row(p, 'C1', app, rank), **routine(ctx, f'SCORES-C1-{app}', p['Bib Number'], '',
                                                                nf, d, e, nd),
                     'Qualification': qualification_marker(q), 'Qualification Rank': rank})
    checks.check_rank_order(name, rows)
    check_markers(name, rows)
    return rows


def check_markers(name, rows):
    """The markers follow a rule the book doesn't print, worked out from them: seniors, every federation's
    best gymnast on the apparatus goes through, the other places by rank (SR beam Q4 Melendez Valdez, 14th,
    MEX's best; Canada's third and fourth gymnasts are through on floor, with no per-country limit); juniors,
    by rank, two per NOC at most, reserves included (a third compatriot's marker left blank: JR vault Saber,
    CAN). Eight
    qualifiers, where as many have the routines (vault: two vaults), then two reserves by the same rule."""
    ranked = sorted((r for r in rows if r['Rank']), key=lambda r: int(r['Rank']))
    picked, per_noc = [], collections.Counter()
    def eligible(r):
        return AGE == 'SR' or per_noc[r['NOC Code']] < 2
    if AGE == 'SR':
        for r in ranked:
            if r['NOC Code'] not in {p['NOC Code'] for p in picked}:
                picked.append(r)
    for r in ranked:
        if len(picked) >= 8:
            break
        if r not in picked and eligible(r):
            picked.append(r)
            per_noc[r['NOC Code']] += 1
    # Reserves count toward the limit too (JR beam R2 Sneesens, 19th: Di Pietro, 14th, would be ITA's
    # third, after Frenna, Q, and Tapia, R1)
    reserves = []
    for r in ranked:
        if len(reserves) < 2 and r not in picked and eligible(r):
            reserves.append(r)
            per_noc[r['NOC Code']] += 1
    expected = {r['Bib']: 'Q' for r in picked}
    # A field of fewer than ten two-vault gymnasts prints no reserves
    if any(r['Qualification'].startswith('R') for r in ranked):
        expected.update({r['Bib']: f'R{i}' for i, r in enumerate(reserves, 1)})
    got = {r['Bib']: r['Qualification'] for r in ranked if r['Qualification']}
    if got != expected:
        err(f'{name}: markers {sorted(got.items())}, the rule gives {sorted(expected.items())}')


def qual_vault(aa):
    """Every first vault from the all-around report (its vault `R`, ranking the field on vault 1, is
    `Rank`); the vault table adds the two-vault gymnasts' second vault, result, Q and rank. Seniors print
    no D or E on the all-around report; juniors print the start value (SV), D + 10, so D is SV - 10."""
    name = 'QUAL-VT.txt'
    two = {}
    lines = transcription(name)
    i = 0
    while i < len(lines):
        head, v1, v2 = lines[i], lines[i + 1], lines[i + 2]
        i += 3
        if AGE == 'SR':
            rank, q, gymnast, team, bonus, total = head
        else:
            rank, q, gymnast, team, total = head
            bonus = ''
        p = entrant(gymnast, team, name)
        if not p or v1[:2] != ['V', '1'] or v2[:2] != ['V', '2']:
            err(f'{name}: {head} not followed by its two vaults'); continue
        bib = p['Bib Number']
        ctx = f'{name} {gymnast}'
        nd1, nd2 = (v1[5], v2[5]) if AGE == 'SR' else (None, None)
        r = {**routine(ctx + ' vault 1', 'SCORES-C1-VT', bib, '1', v1[2], v1[3], v1[4], nd1),
             **routine(ctx + ' vault 2', 'SCORES-C1-VT', bib, '2', v2[2], v2[3], v2[4], nd2),
             'Combined Bonus': '' if not bonus or D(bonus) == 0 else bonus, 'Total': total,
             'Qualification': qualification_marker(q), 'Qualification Rank': rank}
        checks.check_vault_average(ctx, v1[2], v2[2], r['Combined Bonus'], total, tolerance=TOLERANCE)
        two[bib] = r
    rows = []
    for a in aa:
        p, vt = a['p'], a['VT']
        ctx = f'QUAL-AA.txt {p["Name"]} vault'
        if vt['FS'] == '---':
            if p['Bib Number'] in two:
                err(f'{ctx}: no vault, but on the vault table')
            if no_routine(p, 'VT', ctx):
                rows.append({**score_row(p, 'C1', 'VT', ''), **dns('1'), **dns('2'), 'Combined Bonus': '',
                             'Total': '', 'Qualification': '', 'Qualification Rank': ''})
            continue
        if p['Bib Number'] not in START['VT']:
            err(f'{ctx}: a routine, but not on the vault start list')
        row = score_row(p, 'C1', 'VT', tie_free(vt['R']))
        if p['Bib Number'] in two:
            r = two.pop(p['Bib Number'])
            if r['Total1'] != vt['FS']:
                err(f'{ctx}: vault 1 {r["Total1"]} on the vault table, {vt["FS"]} on the all-around report')
            if AGE == 'JR' and D(vt['SV']) - 10 != D(r['D1']):
                err(f'{ctx}: SV {vt["SV"]}, D {r["D1"]} on the vault table')
            rows.append({**row, **r})
        else:
            d1 = f'{D(vt["SV"]) - 10:.2f}' if AGE == 'JR' else ''
            rows.append({**row, 'Status1': 'COMPLETED', 'D1': d1, 'E1': '', 'B1': '', 'Penalty1': '',
                         'SJ Penalty1': '', 'Total1': vt['FS'], **{c: '' for c in common.VAULT[7:14]},
                         'Combined Bonus': '', 'Total': vt['FS'], 'Qualification': '', 'Qualification Rank': ''})
    for bib in two:
        err(f'{name}: bib {bib} on the vault table, not on the all-around report')
    ranked = sorted((r for r in rows if r['Qualification Rank']), key=lambda r: int(r['Qualification Rank']))
    checks.check_rank_order(name, [{**r, 'Rank': r['Qualification Rank']} for r in ranked])
    check_markers(name, [{**r, 'Rank': r['Qualification Rank']} for r in ranked])
    check_shared_ranks('QUAL-AA.txt vault', [{'Rank': a['VT']['R'], 'Total': a['VT']['FS'], 'Bib': a['p']['Bib Number']}
                                             for a in aa if a['VT']['R']])
    return rows


def check_shared_ranks(ctx, rows):
    """Ranks printed with `T` (shared on an equal score): in order, a T rank shared, and shared only on an
    equal total."""
    ordered = sorted(rows, key=lambda r: int(tie_free(r['Rank'])))
    checks.check_rank_order(ctx, [{**r, 'Rank': tie_free(r['Rank'])} for r in ordered])
    counts = collections.Counter(tie_free(r['Rank']) for r in rows)
    for r in rows:
        if r['Rank'].endswith('T') != (counts[tie_free(r['Rank'])] > 1):
            err(f'{ctx}: rank {r["Rank"]} for bib {r["Bib"]}')
    # a rank after a tie skips the places the tie took
    seen = sorted(set(int(k) for k in counts))
    for a, b in zip(seen, seen[1:]):
        if b != a + counts[str(a)]:
            err(f'{ctx}: rank {b} follows {counts[str(a)]} at {a}')


# ---------------------------------------------------------------- all-around
def all_around():
    name = 'QUAL-AA.txt'
    rows = []
    for r in transcription(name):
        gymnast, team = r[0], r[1]
        p = entrant(gymnast, team, name)
        if not p:
            continue
        if AGE == 'SR':
            total, rank, cells = r[2], r[3], r[4:]
            apps = {a: {'SV': '', 'FS': cells[2 * i], 'R': cells[2 * i + 1]} for i, a in enumerate(APPS)}
        else:
            total, rank, cells = r[3], r[4], r[5:]
            apps = {a: {'SV': cells[3 * i], 'FS': cells[3 * i + 1], 'R': cells[3 * i + 2]} for i, a in enumerate(APPS)}
            done = [x for x in apps.values() if x['SV'] != '---']
            if r[2] != '---' and sum(D(x['SV']) for x in done) != D(r[2]):
                err(f'{name} {gymnast}: SV total {r[2]}')
        rows.append({'p': p, 'Total': '' if total == '---' else total, 'Rank': rank, **apps})
        scores = [D(x['FS']) for x in apps.values() if x['FS'] != '---']
        if total != '---' and abs(sum(scores) - D(total)) > TOLERANCE:
            err(f'{name} {gymnast}: {total} != {sum(scores)}')
    if len(rows) != len(PARTICIPANTS):
        err(f'{name}: {len(rows)} gymnasts, {len(PARTICIPANTS)} entered')
    check_shared_ranks(name, [{'Rank': r['Rank'], 'Total': r['Total'], 'Bib': r['p']['Bib Number']}
                              for r in rows if r['Rank']])
    return rows


def check_aa_against(aa, app, scores):
    """The all-around report's apparatus scores and ranks against the apparatus table. Seniors' ranks are
    the table's; juniors' are untied (a shared `T` rank, \"no tie-breaks … in accordance with the new
    recommendations\") where the table breaks the tie, so a T rank covers the table's ranks of the tie."""
    by_bib = {r['Bib']: r for r in scores}
    shared = collections.Counter(a[app]['R'] for a in aa)
    for a in aa:
        bib, x = a['p']['Bib Number'], a[app]
        s = by_bib.get(bib)
        ctx = f'QUAL-AA.txt {a["p"]["Name"]} {app}'
        if x['FS'] == '---':
            if s and s['Status'] != 'DNS':
                err(f'{ctx}: --- on the all-around report, a score on the table')
            continue
        if not s or s['Total'] != x['FS']:
            err(f'{ctx}: {x["FS"]} on the all-around report, {s and s["Total"]} on the table'); continue
        if AGE == 'JR' and D(x['SV']) - 10 != D(s['D']):
            err(f'{ctx}: SV {x["SV"]}, D {s["D"]} on the table')
        n = int(tie_free(x['R']))
        if not n <= int(s['Rank']) < n + shared[x['R']]:
            err(f'{ctx}: rank {x["R"]} on the all-around report, {s["Rank"]} on the table')


def aa_ranking(aa):
    header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
              'Bib', 'Name', 'NOC Code'] + [f'{a} Total' for a in common.APPARATUS['WAG']] + ['SJ Penalty', 'Total']
    rows = []
    for a in aa:
        p = a['p']
        rows.append({'Event Name': EVENT['Title'], 'Discipline': 'WAG', 'Age Category': AGE,
                     'Event Start Date': EVENT['Start Date'], 'Competition': 'C1', 'Part': '',
                     'Rank': tie_free(a['Rank']), 'Bib': p['Bib Number'], 'Name': p['Name'],
                     'NOC Code': p['NOC Code'], 'SJ Penalty': '', 'Total': a['Total'],
                     **{f'{x} Total': '' if a[x]['FS'] == '---' else a[x]['FS'] for x in APPS}})
    out.ranking(PREFIX, 'AA', header, rows, EVENT)


# ---------------------------------------------------------------- team
def team(scores):
    """The team report: each team's apparatus totals (the best three, printed in bold) and total. Returns
    {team: bibs} from the entry list by team, and the bold scores, to check the team roles against."""
    name = 'QUAL-TEAM.txt'
    header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
              'NOC Code'] + (['Team'] if AGE == 'SR' else []) + \
             [f'{a} Total' for a in common.APPARATUS['WAG']] + ['SJ Penalty', 'Total']
    rows, bold, current, members = [], set(), None, {}
    by_bib = {(r['Apparatus'], r['Bib']): r for app in APPS for r in scores[app]}
    for r in transcription(name):
        if r[0] == 'T':
            _, rank, printed, *totals, total = r
            noc, team_name = TEAMS[printed]
            current = {'rank': rank, 'noc': noc, 'team': team_name or noc, 'totals': dict(zip(APPS, totals)),
                       'total': total, 'members': []}
            rows.append(current)
            if abs(sum(D(t) for t in totals) - D(total)) > TOLERANCE:
                err(f'{name} {printed}: apparatus totals {totals} != {total}')
            continue
        _, gymnast, *cells = r
        p = entrant(gymnast, printed, name)
        if not p:
            continue
        current['members'].append(p['Bib Number'])
        for app, cell in zip(APPS, cells):
            value = cell.lstrip('*')
            s = by_bib.get((app, p['Bib Number']))
            got = s and (s['Total1'] if app == 'VT' else s['Total'])
            if (value or None) != (got or None):
                err(f'{name} {gymnast} {app}: {value!r} on the team report, {got!r} on the table')
            if cell.startswith('*'):
                bold.add((app, p['Bib Number']))
    for t in rows:
        for app in APPS:
            counted = [D(by_bib[(app, b)]['Total1' if app == 'VT' else 'Total']) for b in t['members']
                       if (app, b) in bold]
            if len(counted) > 3 or abs(sum(counted) - D(t['totals'][app])) > TOLERANCE:
                err(f'{name} {t["team"]} {app}: bold scores {counted} for {t["totals"][app]}')
        listed = sorted(BY_NAME[k]['Bib Number'] for k in TEAM_LISTS[t['team']])
        if sorted(t['members']) != listed:
            err(f'{name} {t["team"]}: members {t["members"]}, the entry list by team {listed}')
    if [int(t['rank']) for t in rows] != list(range(1, len(rows) + 1)):
        err(f'{name}: ranks {[t["rank"] for t in rows]}')
    checks.check_rank_order(name, [{'Rank': t['rank'], 'Total': t['total'], 'Bib': t['team']} for t in rows])
    ranking = [{'Event Name': EVENT['Title'], 'Discipline': 'WAG', 'Age Category': AGE,
                'Event Start Date': EVENT['Start Date'], 'Competition': 'C1', 'Part': '', 'Rank': t['rank'],
                'NOC Code': t['noc'], **({'Team': '' if t['team'] == t['noc'] else t['team']} if AGE == 'SR' else {}),
                'SJ Penalty': '', 'Total': t['total'],
                **{f'{a} Total': t['totals'][a] for a in APPS}} for t in rows]
    out.ranking(PREFIX, 'TEAM', header, ranking, EVENT)
    return {t['team']: t['members'] for t in rows}, bold


def check_team_roles(bold):
    """The roles team_roles worked out from the totals are the scores the book prints in bold."""
    import csv
    for app in APPS:
        with open(os.path.join(OUT, f'{PREFIX}-SCORES-C1-{app}.csv'), encoding='utf-8') as f:
            counting = {(app, r['Bib']) for r in csv.DictReader(f) if r['Team Role'] == 'COUNTING'}
        want = {b for b in bold if b[0] == app}
        if counting != want:
            err(f'team roles {app}: counting {sorted(counting - want)} not bold, bold {sorted(want - counting)} not counting')


# ---------------------------------------------------------------- finals
PRINTED_FINAL_RANKS = {}   # {app: {bib: rank as printed}}, before the two-per-country corrections


def final(app):
    name = f'FINAL-{app}.txt'
    lines = transcription(name)
    rows = []
    i = 0
    while i < len(lines):
        r = lines[i]
        if app == 'VT':
            if AGE == 'SR':
                rank, gymnast, team, bonus, total = r
            else:
                (rank, gymnast, team, total), bonus = r, ''
            v1, v2 = lines[i + 1], lines[i + 2]
            i += 3
            p = entrant(gymnast, team, name)
            ctx = f'{name} {gymnast}'
            row = {**score_row(p, 'C3', app, tie_free(rank)),
                   **routine(ctx + ' vault 1', 'SCORES-C3-VT', p['Bib Number'], '1', *v1[2:6]),
                   **routine(ctx + ' vault 2', 'SCORES-C3-VT', p['Bib Number'], '2', *v2[2:6]),
                   'Combined Bonus': '' if not bonus or D(bonus) == 0 else bonus, 'Total': total}
            checks.check_vault_average(ctx, v1[2], v2[2], row['Combined Bonus'], total, tolerance=TOLERANCE)
        else:
            rank, gymnast, team, nf, d, e, dn = r
            i += 1
            p = entrant(gymnast, team, name)
            ctx = f'{name} {gymnast}'
            if nf == '---':
                row = {**score_row(p, 'C3', app, ''), **dns()}
            else:
                row = {**score_row(p, 'C3', app, tie_free(rank)),
                       **routine(ctx, f'SCORES-C3-{app}', p['Bib Number'], '', nf, d, e, dn)}
        row['printed rank'] = rank
        rows.append(row)
    check_shared_ranks(name, [{'Rank': r['printed rank'], 'Total': r['Total'], 'Bib': r['Bib']} for r in rows
                              if r['printed rank']] if AGE == 'JR' else [])
    if AGE == 'SR':
        checks.check_rank_order(name, rows)
        if len({r['Rank'] for r in rows if r['Rank']}) != len([r for r in rows if r['Rank']]):
            err(f'{name}: a shared rank in a senior final')
    PRINTED_FINAL_RANKS[app] = {r['Bib']: r['Rank'] for r in rows}
    for r in rows:
        del r['printed rank']
        if AGE == 'SR':
            r['Rank Status'] = ''
    return rows


def check_noc_limit(app, expected, rows):
    """Senior finals, after the corrections: the ranks are the printed order's with at most two per country
    placed (the directives: "Maximum 2 per country for awards"; the medallists page gives the floor bronze
    to Baumgartl, 4th in the table), a third or later compatriot unranked with `NOC_LIMIT` (agreed with
    the user, the 2026 West Asia Championships' way, §4.2). The book ranks everyone."""
    for r in rows:
        want = expected.get(r['Bib'])
        got = (r['Rank'], r['Rank Status'])
        need = ('', '') if want is None else (want, '') if want else ('', 'NOC_LIMIT')
        if got != need:
            err(f'FINAL-{app} bib {r["Bib"]}: rank {got}, two per country gives {need}; check CORRECTIONS.csv')
    checks.check_rank_order(f'FINAL-{app} (two per country)', rows)


def check_finalists(app, qual, fin):
    qualified = {r['Bib'] for r in qual if r['Qualification'] == 'Q'}
    started = set(FINALS_START[app])
    competed = {r['Bib'] for r in fin}
    if not qualified == started == competed:
        err(f'{app} final: qualified {sorted(qualified)}, start list {sorted(started)}, results {sorted(competed)}')


# ---------------------------------------------------------------- tie breaks and medallists
def check_tie_breaks(qual, finals):
    """The tie-break report names each tie's order and the E score (vault: the best vault) that broke it."""
    for comp, app, gymnast, value, placed in transcription('TIE-BREAKS.txt'):
        p = BY_NAME[key(gymnast)]
        rows = (qual if comp == 'QUAL' else finals)[app]
        r = next((r for r in rows if r['Bib'] == p['Bib Number']), None)
        if r is None:
            err(f'tie break {app} {gymnast}: no row'); continue
        decided = max(D(r['Total1']), D(r['Total2'])) if app == 'VT' else D(r['E'])
        # The finals report gives the places the table prints, before the two-per-country ranks
        rank = r['Qualification Rank'] if comp == 'QUAL' else PRINTED_FINAL_RANKS[app][r['Bib']]
        marker = r.get('Qualification', '')
        m = re.fullmatch(r'(Q|R)\d|(\d+)(th)?', placed)
        if D(value) != decided:
            err(f'tie break {app} {gymnast}: {value}, the table {decided}')
        if m[2] and m[2] != rank or m[1] and marker != ('Q' if m[1] == 'Q' else placed):
            err(f'tie break {app} {gymnast}: {placed}, the table ranks {rank} {marker}')


def check_medallists(finals, aa, teams):
    """The medallists page (text) against the rankings written, the senior finals' after the two-per-country
    corrections (`check_noc_limit`: without them the floor bronze would be Guerrier-Calixte's, 3rd in the
    table; the page gives it to Baumgartl, 4th)."""
    text = page_text('3.​ MEDALISTS BY EVENT', '4.​ MEDAL STANDINGS')
    medals, event = collections.defaultdict(list), None
    for l in text.splitlines():
        m = re.fullmatch(r'\s*(Team final|All-Around final|Vault final|Bars final|Beam final|Floor final)?\s*'
                         r'(Gold|Silver|Bronze)\s{2,}(\S.*?)\s{2,}([A-Z]{3})\s*', l)
        if m:
            event = m[1] or event
            medals[event].append((m[2], m[3], m[4]))
    places = {'Gold': '1', 'Silver': '2', 'Bronze': '3'}
    for event, apparatus in (('Vault final', 'VT'), ('Bars final', 'UB'), ('Beam final', 'BB'),
                             ('Floor final', 'FX'), ('All-Around final', 'AA')):
        rows = aa if apparatus == 'AA' else finals[apparatus]
        got = sorted((r['Rank'], key(r['Name'])) for r in rows if r['Rank'] in ('1', '2', '3'))
        want = sorted((places[medal], key(BY_NAME[key(n)]['Name'])) for medal, n, _ in medals[event])
        if got != want:
            err(f'{event}: medallists page {want}, results {got}')
    want = [(places[medal], n.removeprefix('Team ')) for medal, n, _ in medals['Team final']]
    names = {'CAN 1': 'Canada 1', 'CAN 2': 'Canada 2', 'GER': 'Germany', 'JPN': 'Japan', 'MEX': 'Mexico',
             'BEL': 'Belgium', 'ITA': 'Italy', 'USA': 'USA', 'CAN': 'Canada'}
    got = [(t['Rank'], names[t['team']]) for t in teams if t['Rank'] in ('1', '2', '3')]
    if sorted(got) != sorted(want):
        err(f'Team final: medallists page {want}, results {got}')


# ---------------------------------------------------------------- judges
def judges():
    """The judges sheets (photos, transcribed): `CJP` (Chair of the Judges' Panel, over every panel) is
    written `President` with no apparatus; a function printed twice on a panel is numbered (`T T` ->
    `T1 T2`). National officials print `national` for a federation and their names `Surname Given` in
    mixed case; CORRECTIONS.csv gives them `CAN` (agreed with the user)."""
    rows = []
    for comp, name in (('C1', 'JUDGES-QUAL.txt'), ('C3', 'JUDGES-FINAL.txt')):
        lines = transcription(name)
        per_panel = collections.Counter((a, f) for a, f, *_ in lines)
        seen = collections.Counter()
        for app, function, printed, noc in lines:
            if (app, function) in seen or per_panel[(app, function)] > 1:
                seen[(app, function)] += 1
                function = f'{function}{seen[(app, function)]}'
            if function == 'CJP':
                function = 'President'
            if function not in ('President', 'D1', 'D2', 'E1', 'E2', 'E3', 'E4', 'E5', 'T', 'T1', 'T2', 'L', 'L1', 'L2'):
                err(f'{name}: function {function}')
            words = printed.split(' ')
            if common.surname_word(words[0]):
                surname, given = common.split_surname_first(printed)
            else:
                surname, given = words[0], ' '.join(words[1:])
            rows.append({'Event Name': EVENT['Title'], 'Discipline': 'WAG', 'Age Category': AGE,
                         'Event Start Date': EVENT['Start Date'], 'Competition': comp,
                         'Apparatus': '' if app == '-' else app, 'Function': function, 'Name': printed,
                         'Surname': surname, 'Given Name': given, 'NOC Code': noc})
        for app in APPS:
            panel = [f for a, f, *_ in lines if a == app]
            if not {'D1', 'D2', 'E1', 'E2', 'E3'} <= set(panel):
                err(f'{name} {app}: panel {panel}')
    out.csv(f'{PREFIX}-JUDGES.csv', common.JUDGES, rows)


# ---------------------------------------------------------------- files
out.csv(f'{PREFIX}-PARTICIPANTS.csv', common.PARTICIPANTS, PARTICIPANTS)
AA = all_around()
QUAL = {app: qual_apparatus(app) for app in ('UB', 'BB', 'FX')}
QUAL['VT'] = qual_vault(AA)
for app in ('UB', 'BB', 'FX'):
    check_aa_against(AA, app, QUAL[app])
for app in APPS:
    out.csv(f'{PREFIX}-SCORES-C1-{app}.csv', common.score_header(vault=app == 'VT', qual=True), QUAL[app])
FINALS = {app: final(app) for app in APPS}
for app in APPS:
    check_finalists(app, QUAL[app], FINALS[app])
    expected = common.noc_limited_ranks(FINALS[app])
    out.csv(f'{PREFIX}-SCORES-C3-{app}.csv', common.score_header(vault=app == 'VT', qual=False,
                                                                   rank_status=AGE == 'SR'), FINALS[app])
    if AGE == 'SR':
        check_noc_limit(app, expected, FINALS[app])
aa_ranking(AA)
members, bold = team(QUAL)
out.team_roles(PREFIX, members, tolerance=TOLERANCE, up=4, count=3)
check_team_roles(bold)
check_tie_breaks(QUAL, FINALS)
AA_ROWS = [{'Rank': tie_free(a['Rank']), 'Name': a['p']['Name']} for a in AA]
TEAM_ROWS = []
for t in transcription('QUAL-TEAM.txt'):
    if t[0] == 'T':
        noc, name = TEAMS[t[2]]
        TEAM_ROWS.append({'Rank': t[1], 'team': name or noc})
check_medallists(FINALS, AA_ROWS, TEAM_ROWS)
judges()
out.manifest(PREFIX, EVENT)
corrections.finish()
checks.finish()
