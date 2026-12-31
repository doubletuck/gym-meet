"""Parse the 2026 West Asia Championships media book (juniors) into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_west_asia_championships.py \\
        data/2026/2026-WEST-ASIA-CHAMPIONSHIPS/18693-ResultsbookMedia.pdf

Writes PARTICIPANTS, SCORES-C1-*, RANKING-FINAL-AA and an IMPORT.json for MAG and WAG juniors next to
the PDF, reading event metadata from the EVENT.csv already there. Exits non-zero if any check fails
(docs/instructions-results-parsing.md §3; this source format is §5.25).

The West Asia Gymnastics Union's media book (Amman), typed text, two six-page reports per
discipline: all-around results, then apparatus results, each a run of small tables headed
`<Group> • <APPARATUS>`. It prints totals only (two decimals; the vault result three), with no entry
list, bibs, licences, birth years, judges or schedule. The apparatus results rank the all-around's
routines (each all-around total is their sum), so the meet is one competition, Competition I, deciding
the all-around and apparatus titles; the vault title on the average of two vaults, the junior
all-around counting the first. Its date is the FIG directives' provisional schedule (qualification
6 November); the book has none.

- Only the juniors are written. The book also ranks WAG Youth 12 and 13 (with a youth team ranking
  over both) and MAG Pre-Junior 12, 13 and 14, which the model has no age categories for yet (§6).
- Bibs are assigned in book order (MAG 101…, WAG 201…, in all-around ranking order), agreed with
  the user.
- A wrong-attire deduction (`*`, explained in a note under each table) is taken off each apparatus
  score, off the vault average (each vault prints without it), and once off the all-around total.
  Written as `SJ Penalty` -0.3, `Combined SJ Penalty` -0.3 and the all-around ranking's
  `SJ Penalty` -0.3 (agreed with the user).
- Lebanon and Palestine print as `LEB` and `PAL`; written as their IOC codes `LBN` and `PLE`, and each
  junior's FIG licence added (the book prints none), as `NOC` and `LICENCE` corrections.
- The book ranks every athlete; the titles are ranked with at most two athletes per federation
  (agreed with the user): the directives' "Maximum of 2 gymnasts per federation may qualify to each
  apparatus final" for both junior categories, and FIG Technical Regulations 2026 Section 2 Art. 5.3.3
  (all-around and apparatus finals, max. two per NF), which the directives adopt. FIG's results for the
  event (`/api/sportevents/18693/results/`) give the podiums so (FIG_PODIUMS). Applied all the way down
  as `RANK` corrections: a third compatriot unranked with Rank Status `NOC_LIMIT`, the others ranked on.
  Only MAG juniors are affected (two countries, more than two athletes each); the parser checks every
  ranking against the rule and the podiums against FIG's.
- A tie broken on E is explained in a note naming each athlete's E score; those E scores are written.
"""
import collections, os, re, sys
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-WEST-ASIA-CHAMPIONSHIPS'
PAGES = common.pdf_pages(PDF)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
checks = common.Checks()
err = checks.err
corrections = common.Corrections(OUT, EVENT_PREFIX, ['MAG-JR', 'WAG-JR'], err)
out = common.Output(OUT, corrections)

# From the FIG directives' provisional schedule (fidb_23257): qualification competitions 6 November,
# apparatus finals 7 November. The book holds one competition, with no schedule of its own.
COMPETITION_DATE = '2026-11-06'
# The discipline whose all-around ranks have logged corrections; the other's are as printed (mag-wag-meets.md §3.3)
AA_RANK_BASIS = {'MAG': 'ADJUSTED'}
ATTIRE = Decimal('-0.3')
DISCIPLINE = {"Women's Artistic Gymnastics (WAG)": 'WAG', "Men's Artistic Gymnastics (MAG)": 'MAG'}
APPARATUS = {'FIG VAULT': 'VT', 'BARS': 'UB', 'BEAM': 'BB', 'FLOOR': 'FX', 'POMMEL HORSE': 'PH',
             'RINGS': 'SR', 'PARALLEL BARS': 'PB', 'HIGH BARS': 'HB', 'ALL-AROUND': 'AA',
             'ALL-AROUND TEAM': 'TEAM'}
JUNIOR = {'WAG': 'Juniors', 'MAG': 'Junior'}
# Every group the book ranks, and what's left out until the model has age groups below junior
OTHER_GROUPS = {('WAG', 'Youth 12'), ('WAG', 'Youth 13'), ('WAG', 'Youth (12 & 13 Years)'),
                ('MAG', 'Pre-Junior')}
FIRST_BIB = {'MAG': 101, 'WAG': 201}
# FIG's results for the event, top three per title, as (rank, NOC, total): the data behind
# https://www.gymnastics.sport/site/events/results.php?idEvent=18693, fetched 2026-12-01 from
# /api/sportevents/18693/results/?ageCategory=<3 MAG, 5 WAG>&category=<title>. Only two on rings and high
# bar: all three on each were Lebanese.
FIG_PODIUMS = {
    ('MAG', 'AA'): [(1, 'LBN', '62.33'), (2, 'LBN', '57.2'), (3, 'JOR', '43.63')],
    ('MAG', 'FX'): [(1, 'JOR', '12.33'), (2, 'JOR', '12.13'), (3, 'LBN', '10.6')],
    ('MAG', 'PH'): [(1, 'LBN', '10.17'), (2, 'JOR', '9.43'), (3, 'LBN', '7.4')],
    ('MAG', 'SR'): [(1, 'LBN', '9.97'), (2, 'LBN', '9.7')],
    ('MAG', 'VT'): [(1, 'JOR', '11.715'), (2, 'JOR', '11.585'), (3, 'LBN', '11.135')],
    ('MAG', 'PB'): [(1, 'JOR', '11.4'), (2, 'LBN', '10.83'), (3, 'JOR', '9.87')],
    ('MAG', 'HB'): [(1, 'LBN', '10.23'), (2, 'LBN', '9.03')],
    ('WAG', 'AA'): [(1, 'JOR', '44.4'), (2, 'LBN', '43.59'), (3, 'LBN', '37.53')],
    ('WAG', 'VT'): [(1, 'JOR', '12.4'), (2, 'LBN', '11.415'), (3, 'LBN', '11')],
    ('WAG', 'UB'): [(1, 'LBN', '11.13'), (2, 'JOR', '8.8'), (3, 'LBN', '6.7')],
    ('WAG', 'BB'): [(1, 'JOR', '11.1'), (2, 'LBN', '9.9'), (3, 'PLE', '8.63')],
    ('WAG', 'FX'): [(1, 'JOR', '12.03'), (2, 'LBN', '11.03'), (3, 'LBN', '9.77')],
}

SECTION = re.compile(r'^\s+(.+?) • (.+?)\s*$')
ROW = re.compile(r'^\s+(\d+)\s{2,}(.+?)( \*)?\s{2,}([A-Z]{3}) \(([A-Z]{3})\)\s{2,}(.+?)\s*$')
SCORE = re.compile(r'\d+\.\d{2}')
VAULT_RESULT = re.compile(r'\d+\.\d{3}')

def sections():
    """Every table in the book: (discipline, group, apparatus, age line, rows, notes)."""
    found = []
    for page in PAGES:
        disc = next((d for title, d in DISCIPLINE.items() if title in page), None)
        if disc is None:
            if page.strip():
                err(f'page with no discipline heading: {page.strip()[:60]!r}')
            continue
        current = None
        for line in page.splitlines():
            m = SECTION.match(line)
            if m and m.group(2) in APPARATUS:
                current = {'disc': disc, 'group': m.group(1), 'app': APPARATUS[m.group(2)], 'age': '',
                           'rows': [], 'notes': [], 'rank_lines': 0}
                found.append(current)
                continue
            if current is None:
                continue
            if line.strip().startswith('Age Group:'):
                current['age'] = line.strip()
            elif re.match(r'^\s+\d+\s{2,}', line):
                current['rank_lines'] += 1
                m = ROW.match(line)
                if not m:
                    if current['app'] != 'TEAM':
                        err(f'{disc} {current["group"]} {current["app"]}: unparsed row {line.strip()!r}')
                    continue
                current['rows'].append({'rank': m.group(1), 'name': m.group(2), 'star': bool(m.group(3)),
                                        'noc': m.group(5), 'values': m.group(6).split()})
            elif line.strip().startswith('*') or line.strip().startswith('Team score'):
                current['notes'].append(line.strip())
            elif line.strip().startswith('West Asian Artistic Gymnastics Championship 2026 |'):
                current = None
    return found

def check_noc_limit(ctx, key, expected, rows):
    """After the corrections: the ranks are the printed order's with two per federation, and the podium is
    FIG's."""
    for r in rows:
        want = expected[r['Bib']]
        got = (r['Rank'], r['Rank Status'])
        if got != ((want, '') if want else ('', 'NOC_LIMIT')):
            err(f'{ctx} bib {r["Bib"]}: rank {got}, two per federation gives {want or "NOC_LIMIT"}; '
                'check CORRECTIONS.csv')
    podium = sorted((int(r['Rank']), r['NOC Code'], D(r['Total'])) for r in rows if r['Rank'] and int(r['Rank']) <= 3)
    fig = [(rank, noc, D(total)) for rank, noc, total in FIG_PODIUMS[key]]
    if podium != fig:
        err(f'{ctx}: podium {podium}, FIG has {fig}')
    checks.check_rank_order(f'{ctx} (two per federation)', rows)

def note_names(sec, text):
    """Names a note lists: 'for A.' or 'for A and B.'"""
    m = re.search(r'for (.+?)\.', text)
    return set(re.split(r' and |, ', m.group(1))) if m else set()

def check_notes(sec):
    """Starred athletes = those the attire note names; returns the tie note's E scores by name."""
    ctx = f'{sec["disc"]} {sec["group"]} {sec["app"]}'
    starred = {r['name'] for r in sec['rows'] if r['star']}
    notes = ' '.join(sec['notes'])
    named = note_names(sec, notes) if 'Wrong attire deduction 0.3' in notes else set()
    if starred != named:
        err(f'{ctx}: starred {sorted(starred)} but the note names {sorted(named)}')
    e_scores = {}
    tie = re.search(r'Tie at (\d+\.\d+) broken by E score: (.+?)\.(\s|$)', notes)
    if tie:
        for part in tie.group(2).split(', '):
            name, e = part.rsplit(' ', 1)
            e_scores[name] = e
            row = next((r for r in sec['rows'] if r['name'] == name), None)
            if row is None or row['values'][-1] != tie.group(1):
                err(f'{ctx}: tie note names {name} at {tie.group(1)}, not in the table at that score')
        tied = [r for r in sec['rows'] if r['name'] in e_scores]
        if [r['name'] for r in tied] != sorted(e_scores, key=lambda n: -D(e_scores[n])):
            err(f'{ctx}: tie note E scores {e_scores} don\'t order the ranks printed')
    elif 'Tie' in notes:
        err(f'{ctx}: unread tie note {notes!r}')
    return e_scores

ALL = sections()

# Every section is either a junior table or one of the known groups left out
for sec in ALL:
    if sec['group'] != JUNIOR[sec['disc']] and (sec['disc'], sec['group']) not in OTHER_GROUPS:
        err(f'{sec["disc"]}: unknown group {sec["group"]!r}')
    if sec['rank_lines'] != len(sec['rows']) and sec['app'] != 'TEAM':
        err(f'{sec["disc"]} {sec["group"]} {sec["app"]}: {sec["rank_lines"]} ranked lines, {len(sec["rows"])} parsed')

for disc in ('MAG', 'WAG'):
    prefix = f'{EVENT_PREFIX}-{disc}-JR'
    ev = EVENTS[prefix]
    secs = [s for s in ALL if s['disc'] == disc and s['group'] == JUNIOR[disc]]
    by_app = {}
    for s in secs:
        if s['app'] in by_app:
            err(f'{disc} JR {s["app"]}: printed twice')
        by_app[s['app']] = s
    apps = common.APPARATUS[disc]
    if set(by_app) != {'AA', *apps}:
        err(f'{disc} JR: tables {sorted(by_app)}')
    aa = by_app['AA']
    # The junior all-around counts the first vault
    if 'uses Vault 1' not in aa['age']:
        err(f'{disc} JR all-around: {aa["age"]!r}; expected it to count vault 1')
    check_notes(aa)

    # PARTICIPANTS: the all-around ranking lists every junior; bibs in its order
    people, bib_of = [], {}
    for i, r in enumerate(aa['rows']):
        bib = str(FIRST_BIB[disc] + i)
        if r['name'] in bib_of:
            err(f'{disc} JR: {r["name"]} twice in the all-around')
        bib_of[r['name']] = bib
        words = r['name'].split(' ')
        if len(words) != 2:
            err(f'{disc} JR {r["name"]}: split surname and given name by hand')
        people.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'JR',
                       'Event Start Date': ev['Start Date'], 'Order': str(i + 1), 'NOC Code': r['noc'],
                       'Bib Number': bib, 'FIG License': '', 'Name': r['name'], 'Surname': words[-1],
                       'Given Name': ' '.join(words[:-1]), 'Birth Year': '', 'Birth Date': ''})
    noc_of = {p['Name']: p['NOC Code'] for p in people}
    out.csv(f'{prefix}-PARTICIPANTS.csv', common.PARTICIPANTS, people)

    meta = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'JR',
            'Competition Start Date': COMPETITION_DATE, 'Competition': 'C1', 'Part': ''}
    # Each athlete's apparatus scores before the attire deduction, and the attire athletes
    raw = collections.defaultdict(dict)
    attire = {r['name'] for r in aa['rows'] if r['star']}
    for app in apps:
        sec = by_app[app]
        ctx = f'{disc} JR {app}'
        e_scores = check_notes(sec)
        rows = []
        for r in sec['rows']:
            name = r['name']
            if name not in bib_of:
                err(f'{ctx}: {name} is not in the all-around ranking')
                continue
            if r['noc'] != noc_of[name]:
                err(f'{ctx}: {name} {r["noc"]}, the all-around has {noc_of[name]}')
            if r['star'] != (name in attire):
                err(f'{ctx}: {name} starred here but not in the all-around, or the other way round')
            sj = str(ATTIRE) if r['star'] else ''
            row = {**meta, 'Apparatus': app, 'Rank': r['rank'], 'Rank Status': '', 'Bib': bib_of[name],
                   'Name': name, 'NOC Code': r['noc']}
            if app == 'VT':
                if len(r['values']) != 3 or not all(SCORE.fullmatch(v) for v in r['values'][:2]) \
                        or not VAULT_RESULT.fullmatch(r['values'][2]):
                    err(f'{ctx} {name}: vault values {r["values"]}')
                    continue
                v1, v2, total = r['values']
                checks.check_vault_average(f'{ctx} {name}', v1, v2, sj, total)
                status2 = 'INVALID_VAULT' if D(v2) == 0 else 'COMPLETED'
                row.update({'Status1': 'INVALID_VAULT' if D(v1) == 0 else 'COMPLETED', 'Total1': v1,
                            'Status2': status2, 'Total2': v2, 'Combined Bonus': '',
                            'Combined SJ Penalty': sj, 'Total': total})
                for n in (1, 2):
                    row.update({f'D{n}': '', f'E{n}': '', f'B{n}': '', f'Penalty{n}': '', f'SJ Penalty{n}': ''})
                raw[name][app] = D(v1)
            else:
                if len(r['values']) != 1 or not SCORE.fullmatch(r['values'][0]):
                    err(f'{ctx} {name}: values {r["values"]}')
                    continue
                total = r['values'][0]
                row.update({'Status': 'COMPLETED', 'D': '', 'E': e_scores.pop(name, ''), 'B': '', 'Penalty': '',
                            'SJ Penalty': sj, 'Total': total})
                raw[name][app] = D(total) - D(sj)
            rows.append(row)
        if e_scores:
            err(f'{ctx}: tie note names {sorted(e_scores)}, not in the table')
        checks.check_rank_order(ctx, rows)
        expected = common.noc_limited_ranks(rows)
        out.csv(f'{prefix}-SCORES-C1-{app}.csv', common.score_header(vault=app == 'VT', qual=False,
                                                                       combined_sj_penalty=app == 'VT',
                                                                       rank_status=True), rows)
        check_noc_limit(ctx, (disc, app), expected, rows)

    # All-around: the sum of the apparatus scores before the deduction (vault 1), less it once
    aa_rows = []
    for p, r in zip(people, aa['rows']):
        name = r['name']
        sj = ATTIRE if r['star'] else Decimal(0)
        expected = sum(raw[name].values(), Decimal(0)) + sj
        if len(r['values']) != 1 or D(r['values'][0]) != expected:
            err(f'{disc} JR all-around {name}: {r["values"]} != {expected} (apparatus {raw[name]})')
        aa_rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': 'JR',
                        'Event Start Date': ev['Start Date'], 'Competition': 'C1', 'Part': '',
                        'Rank': r['rank'], 'Bib': p['Bib Number'], 'Name': name, 'NOC Code': r['noc'],
                        # The book prints no apparatus columns in the all-around
                        **{f'{app} Total': '' for app in apps},
                        'SJ Penalty': str(ATTIRE) if r['star'] else '', 'Total': r['values'][0]})
    checks.check_rank_order(f'{disc} JR all-around', aa_rows)
    expected = common.noc_limited_ranks(aa_rows)
    out.ranking(prefix, 'AA',
                ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank',
                 'Bib', 'Name', 'NOC Code'] + [f'{app} Total' for app in apps] + ['SJ Penalty', 'Total'],
                aa_rows, ev, rank_basis=AA_RANK_BASIS.get(disc))
    check_noc_limit(f'{disc} JR all-around', (disc, 'AA'), expected, aa_rows)
    out.manifest(prefix, ev)

corrections.finish()
checks.finish()
