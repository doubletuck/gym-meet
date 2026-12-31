"""Parse the 2026 DTB Pokal Stuttgart Mixed Cup results book into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_dtb_pokal_mixed_cup.py data/2026/2026-DTB-POKAL-MIXED-CUP/18390-ResultsbookMedia.pdf

Writes the mixed team's PARTICIPANTS (the meet has no individual competition, so its gymnasts are
entered in the mixed division only, each row with the gymnast's own discipline), SCORES-C1-* and
SCORES-C4-* (one file per discipline's apparatus), RANKING-QUAL-TEAM, RANKING-FINAL-TEAM and IMPORT.json,
next to the PDF, reading event metadata from the EVENT.csv already there. Exits non-zero if any self-check
fails (docs/instructions-results-parsing.md §3; this source format is §5.28).

The organizer's (CABI-Berlin) media book, every results page with text. Four NOCs' mixed teams of three
men and three women. Qualification ("Round 1 - 3", three rotations): each team chooses three men's and
three women's apparatus and puts up two gymnasts on each, both scores counting (C1). Then two matches
side by side (C4): the Gold Final (the top two: match 1) and the Bronze Final (third and fourth: match 2),
each team on one men's and one women's apparatus, two gymnasts each, both counting. The final placings
are one ranking over both matches, 1-4.

- Dates: no schedule; every page, and FIG's record of the event, give 21 March 2026 only.
- Apparatus placings: the book ranks each apparatus, but a mixed team's SCORES leave `Rank` blank (the
  men's and women's floor of one competition can't be ranked apart; agreed with the user). They are
  checked, not written.
- Q markers: the qualification prints none; every team went on to a final, so all four are `Q`, from
  the finals' start lists (agreed with the user).
- The book's WAG rotation 1 start list is missing (the qualification has only rotations 2 and 3 for
  WAG); the eight routines it would list are checked to be the only ones on no start list.
"""
import collections, os, re, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D, split_given_first

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
PAGES = common.pdf_pages(PDF)
checks = common.Checks()
err = checks.err
EVENT_PREFIX = '2026-DTB-POKAL-MIXED-CUP'
AGE = 'SR'
PREFIX = f'{EVENT_PREFIX}-MIX-{AGE}'
corrections = common.Corrections(OUT, EVENT_PREFIX, [f'MIX-{AGE}'], err)
out = common.Output(OUT, corrections)
EVENT = common.read_events(OUT, EVENT_PREFIX)[PREFIX]
# No Competition Schedule: every page's header and FIG's record give one day (confirmed with the user)
COMPETITION_DATE = '2026-03-21'

APP_CODE = {'Floor': 'FX', 'Pommel Horse': 'PH', 'Still Rings': 'SR', 'Vault': 'VT', 'Parallel Bars': 'PB',
            'Horizontal Bar': 'HB', 'Uneven Bars': 'UB', 'Balance Beam': 'BB'}
APPS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['VT', 'UB', 'BB', 'FX']}
# The team pages' columns, men's then women's, in print order
TEAM_COLUMNS = [f'MAG {a}' for a in APPS['MAG']] + [f'WAG {a}' for a in APPS['WAG']]
NOC_OF = {'Australia': 'AUS', 'Canada': 'CAN', 'Germany': 'GER', 'Switzerland': 'SUI'}
# The matches of the final (C4), by the team page's heading: number and published name. The book prints
# "Gold FInal"; the name is written in its plain case.
MATCHES = {'Gold Final': (1, 'Gold Final'), 'Bronze Final': (2, 'Bronze Final')}
TEAM_SIZE = 3  # per discipline

def heading(page):
    """A page's report lines below the meet header, stripped and non-blank."""
    return [l.strip() for l in page.splitlines() if l.strip()][3:6]

# ---------------------------------------------------------------- entry lists
ENTRY = re.compile(r'^\s*(\d{3})\s+(\d{4})\s+(\d+)\s+(\S.*?)(?:\s{2,}(\S.*?)\s{2,}([A-Z]{3}))?\s*$')
ENTRIES = {}  # bib -> {'Discipline', 'NOC', 'Year', 'Licence', 'Name'}

def participants():
    rows = []
    for disc in ('WAG', 'MAG'):
        pages = [p for p in PAGES if re.search(rf'^\s*Entry List {disc}\s*$', p, re.M)]
        if len(pages) != 1:
            err(f'{disc} entry list: {len(pages)} pages'); continue
        page = pages[0]
        count = int(re.search(r'(\d+) Participants', page)[1])
        noc, order = None, 0
        for line in page.splitlines():
            m = ENTRY.match(line)
            if not m:
                continue
            bib, year, licence, name, nation, code = m.groups()
            if code:
                if NOC_OF.get(nation) != code:
                    err(f'{disc} entry {bib}: nation {nation} {code}')
                noc = code
            order += 1
            surname, given = split_given_first(name)
            if not surname:
                # "Samira Raffin": no upper-case surname printed; the last word is the surname
                given, surname = name.rsplit(' ', 1)
            ENTRIES[bib] = {'Discipline': disc, 'NOC': noc, 'Year': year, 'Licence': licence, 'Name': name}
            rows.append({'Event Name': EVENT['Title'], 'Discipline': disc, 'Age Category': AGE,
                         'Event Start Date': EVENT['Start Date'], 'Order': str(order), 'NOC Code': noc,
                         'Team': noc, 'Bib Number': bib, 'FIG License': licence, 'Name': name, 'Surname': surname,
                         'Given Name': given, 'Birth Year': year, 'Birth Date': ''})
        if order != count:
            err(f'{disc} entry list: {order} rows, the page says {count} Participants')
    per_team = collections.Counter((e['NOC'], e['Discipline']) for e in ENTRIES.values())
    if set(per_team.values()) != {TEAM_SIZE} or len(per_team) != 2 * len(NOC_OF):
        err(f'entries per team: {dict(per_team)}')
    out.csv(f'{PREFIX}-PARTICIPANTS.csv', common.with_team(common.PARTICIPANTS), rows)

def check_identity(ctx, bib, name, noc, year=None):
    e = ENTRIES.get(bib)
    if e is None:
        err(f'{ctx}: bib {bib} not on the entry lists'); return
    if (name, noc) != (e['Name'], e['NOC']) or year and year != e['Year']:
        err(f'{ctx}: bib {bib} {name} {noc} {year or ""} != entry {e["Name"]} {e["NOC"]} {e["Year"]}')

# ---------------------------------------------------------------- results
ROW = re.compile(r'^\s*(\d+)\.\s+(\d{3})\s+(\d{4})\s+(\S.*?)\s{2,}(\d+\.\d)\s+(\d+\.\d{3})((?:\s+[-+]?\d+\.\d+)*)'
                 r'\s+(\d+\.\d{3})\s+([A-Z]{3})\s*$')
VAULT_ROW = re.compile(r'^\s*(\d+)\.\s+(\d{3})\s+(\d{4})\s+(\S.*?)\s{2,}(\d+\.\d{3})\s+([A-Z]{3})\s*$')
VAULT_LINE = re.compile(r'^\s*1st Vault\s+(\d+\.\d)\s+(\d+\.\d{3})((?:\s+[-+]?\d+\.\d+)*)\s+(\d+\.\d{3})\s*$')

def extras(ctx, disc, text):
    """The Pen and Bonus cells: a penalty printed negative, a bonus positive (`+0.1`; unsigned on vault)."""
    penalty, bonus = '', ''
    for v in text.split():
        if v.startswith('-'):
            if penalty: err(f'{ctx}: two penalties')
            penalty = v
        else:
            if bonus: err(f'{ctx}: two bonuses')
            bonus = v.lstrip('+')
    if bonus and disc == 'WAG':
        err(f'{ctx}: a WAG bonus {bonus}')
    return penalty, bonus

def results():
    """Every apparatus results page -> routines: {'Competition', 'Discipline', 'Apparatus', 'Rank', 'Bib',
    'NOC', 'D', 'E', 'B', 'Penalty', 'Total'}, the final's without their match yet."""
    routines = []
    for i, page in enumerate(PAGES):
        head = heading(page)
        if len(head) < 2 or not head[1].startswith('Result'):
            continue
        m = re.fullmatch(r'(MIXED-CUP|Final) (MAG|WAG)', head[0])
        if not m:
            continue  # a team page
        comp, disc = 'C1' if m[1] == 'MIXED-CUP' else 'C4', m[2]
        app = APP_CODE[re.match(r'Result\s+(\S.*?)\s{2,}Print', head[1])[1]]
        if app not in APPS[disc]:
            err(f'p{i + 1}: {app} is not a {disc} apparatus')
        ctx = f'p{i + 1} {comp} {disc} {app}'
        lines = page.splitlines()
        rows = []
        for n, line in enumerate(lines):
            if app == 'VT':
                m = VAULT_ROW.match(line)
                if not m:
                    continue
                rank, bib, year, name, total, noc = m.groups()
                v = VAULT_LINE.match(next(l for l in lines[n + 1:] if l.strip()))
                if not v:
                    err(f'{ctx}: bib {bib} has no 1st Vault line'); continue
                d, e, rest, vtotal = v.groups()
                if vtotal != total:
                    err(f'{ctx}: bib {bib} vault {vtotal} != total {total}')
            else:
                m = ROW.match(line)
                if not m:
                    continue
                rank, bib, year, name, d, e, rest, total, noc = m.groups()
            penalty, bonus = extras(f'{ctx} {bib}', disc, rest)
            checks.check_sum(f'{ctx} {bib}', total, d, e, bonus, penalty)
            check_identity(f'{ctx}', bib, name, noc, year)
            if ENTRIES.get(bib, {}).get('Discipline') != disc:
                err(f'{ctx}: bib {bib} is not a {disc} gymnast')
            rows.append({'Page': i + 1, 'Competition': comp, 'Discipline': disc, 'Apparatus': app, 'Rank': rank, 'Bib': bib,
                         'NOC': noc, 'D': d, 'E': e, 'B': bonus, 'Penalty': penalty, 'Total': total})
        # Independent count: every ranked line
        counted = len(re.findall(r'^\s*\d+\.\s+\d{3}\s', page, re.M))
        if counted != len(rows) or not rows:
            err(f'{ctx}: {len(rows)} rows parsed, {counted} ranked lines')
        if re.search(r'2nd Vault', page):
            err(f'{ctx}: a second vault')
        checks.check_rank_order(ctx, rows)
        if [int(r['Rank']) for r in rows] != list(range(1, len(rows) + 1)):
            err(f'{ctx}: ranks {[r["Rank"] for r in rows]}')
        routines += rows
    return routines

# ---------------------------------------------------------------- team pages
TEAM_ROW = re.compile(r'^\s*(\d+)\.\s+(\S.*?)\s{2,}((?:\d+\.\d{3}\s+){10})(\d+\.\d{3})\s*$')

def teams():
    """The team pages: {None: qualification rows, match number: that match's rows}, each row
    {'Rank', 'NOC', 'totals': {column: total or ''}, 'Total'} in print order."""
    found = {}
    for i, page in enumerate(PAGES):
        head = heading(page)
        if len(head) < 2 or head[0] != 'MIXED-CUP':
            continue
        title = re.match(r'(Result.*?)\s{2,}Print', head[1])[1]
        if title == 'Result after Rotation 3':
            key = None
        else:
            name = re.fullmatch(r'Result (Gold|Bronze) Final', title, re.I)
            if not name:
                err(f'p{i + 1}: team page {title!r}'); continue
            key = MATCHES[f'{name[1]} Final'][0]
        if key in found:
            err(f'p{i + 1}: a second {title} page')
        rows = []
        for line in page.splitlines():
            m = TEAM_ROW.match(line)
            if not m:
                continue
            values = m[3].split()
            rows.append({'Rank': m[1], 'NOC': NOC_OF[m[2]], 'Total': m[4],
                         'totals': {c: '' if v == '0.000' else v for c, v in zip(TEAM_COLUMNS, values)}})
        if len(rows) != len(re.findall(r'^\s*\d+\.\s+\S', page, re.M)):
            err(f'p{i + 1}: team rows not all parsed')
        found[key] = rows
    if set(found) != {None, 1, 2}:
        err(f'team pages: {sorted(found, key=str)}')
    return found

# ---------------------------------------------------------------- start lists
SL_HEAD = re.compile(r'^\s*(MIXED-CUP|Final) (MAG|WAG)\s+Sub (\d) / Rotation (\d)\s*$', re.M)
SL_ENTRY = re.compile(r'(\d+) (\d{3}) (\S.*?)\s{2,}([A-Z]{3})\b')

def start_lists():
    """Every start list -> [(competition, sub, rotation, discipline, apparatus, bib)]. Two apparatus side by side,
    named on the line above their entries."""
    entries = []
    for i, page in enumerate(PAGES):
        m = SL_HEAD.search(page)
        if not m:
            continue
        comp, disc, sub, rotation = 'C1' if m[1] == 'MIXED-CUP' else 'C4', m[2], int(m[3]), int(m[4])
        pair = None
        for line in page.splitlines():
            names = [n for n in re.split(r'\s{2,}', line.strip()) if n]
            if names and all(n in APP_CODE for n in names):
                if len(names) != 2:
                    err(f'p{i + 1}: apparatus line {names}')
                pair = [APP_CODE[n] for n in names]
                continue
            for e in SL_ENTRY.finditer(line):
                app = pair[0] if e.start() < 60 else pair[1]
                check_identity(f'p{i + 1} start list', e[2], e[3], e[4])
                entries.append((comp, sub, rotation, disc, app, e[2]))
    return entries

# ---------------------------------------------------------------- checks across reports
def check_teams(comp, routines, rows, match=None):
    """Each team: two gymnasts on each apparatus it chose, three of each discipline's in qualification and
    one in a final; each apparatus total the sum of the two, the team total the sum of those."""
    for t in rows:
        ctx = f'{comp}{f" match {match}" if match else ""} {t["NOC"]}'
        mine = [r for r in routines if r['NOC'] == t['NOC']]
        by_column = collections.defaultdict(list)
        for r in mine:
            by_column[f'{r["Discipline"]} {r["Apparatus"]}'].append(r)
        for column in TEAM_COLUMNS:
            got = by_column.get(column, [])
            if not t['totals'][column]:
                if got: err(f'{ctx} {column}: routines but no total')
                continue
            if len(got) != 2:
                err(f'{ctx} {column}: {len(got)} routines')
            checks.check_sum(f'{ctx} {column} total', t['totals'][column], *(r['Total'] for r in got))
        per_disc = collections.Counter(c.split()[0] for c in by_column)
        want = 3 if comp == 'C1' else 1
        if per_disc != {'MAG': want, 'WAG': want}:
            err(f'{ctx}: apparatus per discipline {dict(per_disc)}')
        checks.check_sum(f'{ctx} total', t['Total'], *(v for v in t['totals'].values() if v))
    order = [D(t['Total']) for t in rows]
    if order != sorted(order, reverse=True) or [t['Rank'] for t in rows] != [str(n) for n in range(1, len(rows) + 1)]:
        err(f'{comp} {match or ""}: team ranks or totals out of order')

def check_start_lists(entries, routines):
    """Every start-list entry has its routine, and every routine is on a start list, except the eight of the
    women's rotation 1 of qualification, whose page the book doesn't have. Sets each qualification routine's
    `Rotation`, those eight's included; returns the final's subdivisions {(discipline, apparatus, bib): sub}."""
    listed = {(comp, disc, app, bib) for comp, _, _, disc, app, bib in entries}
    done = {(r['Competition'], r['Discipline'], r['Apparatus'], r['Bib']) for r in routines}
    for e in sorted(listed - done):
        err(f'start list {e}: no routine')
    unlisted = done - listed
    if any(comp != 'C1' or disc != 'WAG' for comp, disc, _, _ in unlisted) or len(unlisted) != 8:
        err(f'routines on no start list: {sorted(unlisted)}')
    if any(sub != 1 for comp, sub, *_ in entries if comp == 'C1'):
        err('qualification start lists: a subdivision other than 1')
    rotation_of = {(disc, app, bib): rotation for comp, _, rotation, disc, app, bib in entries if comp == 'C1'}
    for r in routines:
        # The finals are one rotation each, so theirs says nothing and isn't written
        r['Rotation'] = str(rotation_of.get((r['Discipline'], r['Apparatus'], r['Bib']), 1)) \
            if r['Competition'] == 'C1' else ''
    if {r for comp, _, r, *_ in entries if comp == 'C4'} != {1}:
        err('the finals: a rotation other than 1')
    return {(disc, app, bib): sub for comp, sub, _, disc, app, bib in entries if comp == 'C4'}

# ---------------------------------------------------------------- files
def score_rows(routines, match=None):
    rows = []
    for r in routines:
        number, name = match(r) if match else ('', '')
        rows.append({'Event Name': EVENT['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
                     'Competition Start Date': COMPETITION_DATE, 'Competition': r['Competition'], 'Part': '',
                     'Match': number, 'Competition Name': name, 'Apparatus': r['Apparatus'], 'Rotation': r['Rotation'],
                     # The book's apparatus placings aren't written: see the module docstring
                     'Rank': '', 'Bib': r['Bib'], 'Name': ENTRIES[r['Bib']]['Name'], 'NOC Code': r['NOC'],
                     'Status': 'COMPLETED', 'D': r['D'], 'E': r['E'], 'B': r['B'], 'Penalty': r['Penalty'],
                     'SJ Penalty': '', 'Total': r['Total'], 'Team Role': 'COUNTING'})
    return rows

def write_scores(comp, rows, team_role):
    header = common.with_match(common.score_header(False, False, team_role=team_role), name=True)
    if comp == 'C1':
        header = common.with_rotation(header)
    for disc in APPS:
        for app in APPS[disc]:
            got = [r for r in rows if ENTRIES[r['Bib']]['Discipline'] == disc and r['Apparatus'] == app]
            if got:
                out.csv(f'{PREFIX}-SCORES-{comp}-{disc}-{app}.csv', header, got)

def ranking_rows(comp, rows, qualification):
    return [{'Event Name': EVENT['Title'], 'Discipline': 'MIX', 'Age Category': AGE,
             'Event Start Date': EVENT['Start Date'], 'Competition': comp, 'Part': '', 'Match': '',
             'Rank': t['Rank'], 'NOC Code': t['NOC'], **{f'{c} Total': v for c, v in t['totals'].items()},
             'SJ Penalty': '', 'Total': t['Total'], 'Qualification': qualification,
             # The finals have no round: each is a match
             'Next Round': '', 'Next Match': str(match_of_noc[t['NOC']]) if qualification else ''} for t in rows]

# ---------------------------------------------------------------- run
participants()
routines = results()
team_pages = teams()
final_subs = check_start_lists(start_lists(), routines)

qual = [r for r in routines if r['Competition'] == 'C1']
final = [r for r in routines if r['Competition'] == 'C4']
match_of_noc = {t['NOC']: number for number in (1, 2) for t in team_pages.get(number, [])}
if sorted(match_of_noc) != sorted(NOC_OF.values()):
    err(f'matches: {match_of_noc}')
# The Gold Final's teams are the qualification's top two, the Bronze Final's its third and fourth
qual_order = [t['NOC'] for t in team_pages.get(None, [])]
if [match_of_noc.get(noc) for noc in qual_order] != [1, 1, 2, 2]:
    err(f'qualification order {qual_order} against the matches {match_of_noc}')
# The finals' start lists: the Bronze Final is subdivision 1, the Gold Final subdivision 2
for r in final:
    sub = final_subs.get((r['Discipline'], r['Apparatus'], r['Bib']))
    if sub != {1: 2, 2: 1}[match_of_noc[r['NOC']]]:
        err(f'final {r["Bib"]}: start list subdivision {sub}, match {match_of_noc[r["NOC"]]}')

check_teams('C1', qual, team_pages.get(None, []))
name_of = {number: name for number, name in MATCHES.values()}
def match(r):
    return str(match_of_noc[r['NOC']]), name_of[match_of_noc[r['NOC']]]
# Each final apparatus page holds one match
for page in {r['Page'] for r in final}:
    if len({match_of_noc[r['NOC']] for r in final if r['Page'] == page}) != 1:
        err(f'p{page}: a final page with both matches')

write_scores('C1', score_rows(qual), team_role=False)
write_scores('C4', score_rows(final, match), team_role=True)

header = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Match', 'Rank',
          'NOC Code'] + [f'{c} Total' for c in TEAM_COLUMNS] + ['SJ Penalty', 'Total', 'Qualification'] + common.NEXT
qual_rows = ranking_rows('C1', team_pages.get(None, []), 'Q')
out.ranking(PREFIX, 'TEAM', header, qual_rows, EVENT)
# The final placings: the Gold Final's places 1-2, then the Bronze Final's (printed 1-2, written 3-4 as
# RANK corrections); its SUI parallel bars total is a SCORE correction
final_rows = ranking_rows('C4', team_pages.get(1, []) + team_pages.get(2, []), '')
out.ranking(PREFIX, 'TEAM', header, final_rows, EVENT, rank_basis='ADJUSTED')
# Checked as written, after the corrections
for number in (1, 2):
    teams_in = [{'Rank': str(int(r['Rank']) - 2 * (number - 1)), 'NOC': r['NOC Code'], 'Total': r['Total'],
                 'totals': {c: r[f'{c} Total'] for c in TEAM_COLUMNS}}
                for r in final_rows if match_of_noc[r['NOC Code']] == number]
    check_teams('C4', [r for r in final if match_of_noc[r['NOC']] == number], teams_in, number)
if [r['Rank'] for r in final_rows] != ['1', '2', '3', '4']:
    err(f'final placings {[r["Rank"] for r in final_rows]}')

# Every gymnast on the entry list is on their NOC's team
out.team_roles(PREFIX, {noc: [b for b, e in ENTRIES.items() if e['NOC'] == noc] for noc in NOC_OF.values()}, up=2, count=2)
out.manifest(PREFIX, EVENT)

corrections.finish()
checks.finish()
