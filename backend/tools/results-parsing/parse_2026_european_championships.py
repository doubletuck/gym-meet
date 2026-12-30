"""Parse the 2026 European Championships all-around rankings: the junior men's final, and the senior men's,
senior women's and junior women's titles, decided in Competition I.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_european_championships.py \\
        data/2026/2026-EUROPEAN-CHAMPIONSHIPS/2026-EUROPEAN-CHAMPIONSHIPS-MAG-RESULTS.pdf

The other 2026 Europeans files were written before these parsers existed. Writes, next to the PDF,
in the current standard (docs/import-file-model.md):

- `2026-EUROPEAN-CHAMPIONSHIPS-MAG-JR-RANKING-FINAL-AA.csv`, from the juniors' "All-Around Results"
  of the All-Around Final (the routines, `SCORES-C2-*`, were already written), and the MAG JR
  manifest. FIG/Swiss Timing layout (instructions-results-parsing.md §5.1): each athlete takes three
  lines, the D / Total / Rk of each apparatus above the rank, bib, name and NOC, then E / Pen. / B
  (and the SJ penalty, when there is one) below it, then the all-around total. Checks: each
  apparatus total equals the athlete's C2 score, the apparatus totals and any SJ penalty add up to
  the total, ranks and totals are in order, and every bib is in the entry list.
- `RANKING-FINAL-AA` of MAG SR, WAG SR and WAG JR, whose title Competition I decides. The directives rank
  24 gymnasts, at most two per federation, on "a separate All-Around Final result list". The books leave
  that list out; European Gymnastics publishes it apart (`<prefix>-AA-TOP-24.pdf`). Every gymnast of
  the qualification's "All-Around Results" is written, those who missed an apparatus included, with the ranks the book prints: the women's book
  has the full ranking, the men's only the dated medallists, so the men's rows come from European
  Gymnastics' copy of the report (`2026-EUROPEAN-CHAMPIONSHIPS-MAG-SR-AA-QUALIFICATION.pdf`). The event's
  CORRECTIONS.csv then gives the final list's ranks (`RANK`), which is why the ranking is `ADJUSTED`.
  Checks: each apparatus total equals the C1 score (the first vault on vault) and they add up to the
  total; everyone with a C1 score on every apparatus is there; the medallists are ranks 1-3 and dated on
  qualification day (men); and after the corrections the ranks are exactly those of the Top 24 list, and
  those the limit gives.
- The `Team Role` column of every division's `SCORES-C1-*` files, men's and women's (the women's book,
  `2026-EUROPEAN-CHAMPIONSHIPS-WAG-RESULTS.pdf`, is read from the same folder). The "Team Results"
  pages of each book's qualification list each team's gymnasts by name under the team's line; a name
  is matched to its bib in the C1 scores of the team's NOC. Checks: every team of the C1 team
  ranking is on those pages, and every name listed is found.
- The manifests, so that they carry the EVENT.csv rows as they stand.
"""
import csv, os, re, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D

PDF = sys.argv[1]
OUT = sys.argv[2] if len(sys.argv) > 2 else os.path.dirname(os.path.abspath(PDF))
EVENT = '2026-EUROPEAN-CHAMPIONSHIPS'
PREFIX = f'{EVENT}-MAG-JR'
SENIORS = f'{EVENT}-MAG-SR'
BOOKS = {'MAG': PDF, 'WAG': os.path.join(os.path.dirname(os.path.abspath(PDF)), f'{EVENT}-WAG-RESULTS.pdf')}
APPARATUS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['VT', 'UB', 'BB', 'FX']}  # in the reports' order


def header(disc):
    return ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank', 'Bib',
            'Name', 'NOC Code'] + [f'{a} Total' for a in common.APPARATUS[disc]] + ['SJ Penalty', 'Total']


checks = common.Checks()
err = checks.err
events = common.read_events(OUT, EVENT)

ATHLETE = re.compile(r'^\s*(\d+)?\s+(\d{2,4})\s+(\S.*?\S)\s{2,}([A-Z][A-Z0-9]{2,3})\s*$')
NUMBER = re.compile(r'^-?\d+\.\d+$')


def apparatus_totals(line, disc, ctx):
    """D / Total / Rk per apparatus, or `DNS` alone (a blank total): the inquiry marker `!` sits apart from
    its D score."""
    tokens, totals = line.replace('! ', '!').split(), []
    while tokens:
        if tokens[0] == 'DNS':
            totals.append('')
            tokens = tokens[1:]
        else:
            totals.append(tokens[1] if len(tokens) > 2 else '?')
            tokens = tokens[3:]
    if len(totals) != len(APPARATUS[disc]) or not all(NUMBER.match(t) for t in totals if t):
        err(f'{ctx}: expected D/Total/Rk or DNS for {len(APPARATUS[disc])} apparatus: {line.strip()}')
        return None
    return totals


def sj_penalty(line, disc, totals, ctx):
    """E / Pen. / B per apparatus (pommel horse and the women's have no B; one not started has only a Pen.,
    and a zero score no E), then an SJ penalty if one applies."""
    tokens, base = line.split(), 0
    for a, total in zip(APPARATUS[disc], totals):
        columns = 3 if disc == 'MAG' and a != 'PH' else 2
        base += 1 if not total else columns - 1 if not D(total) else columns
    if len(tokens) not in (base, base + 1):
        err(f'{ctx}: expected {base} E/Pen./B values (or one more for an SJ penalty), found {len(tokens)}')
        return ''
    return tokens[base] if len(tokens) > base else ''


def all_around(book, prefix, competition):
    """The rows of a book's "All-Around Results" for a division: the All-Around Final's (C2) or the
    qualification's (C1), with the ranks it prints. Checked against the scores already written."""
    ev = events[prefix]
    disc, age = ev['Disciplines'], ev['Age Category']
    heads = ('All-Around Results', 'All-Around Final' if competition == 'C2' else 'Qualification',
             'JUNIORS' if age == 'JR' else 'SENIORS')
    rows = []
    for text in common.pdf_pages(book):
        if not all(h in text for h in heads):
            continue
        lines = [l for l in text.split('\n') if l.strip()]
        for i, line in enumerate(lines):
            m = ATHLETE.match(line)
            if not m or i == 0 or i + 2 >= len(lines):
                continue
            rank, bib, name, noc = m.groups()
            ctx = f'{prefix} bib {bib}'
            totals = apparatus_totals(lines[i - 1], disc, ctx)
            total = lines[i + 2].strip()
            if totals is None or not (NUMBER.match(total) or total == 'DNF' and not all(totals)):
                err(f'{ctx}: unreadable row around "{line.strip()}"')
                continue
            penalty = sj_penalty(lines[i + 1], disc, totals, ctx)
            total = '' if total == 'DNF' else total
            row = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age,
                   'Event Start Date': ev['Start Date'], 'Competition': competition, 'Part': '',
                   'Rank': rank or '', 'Bib': bib, 'Name': name, 'NOC Code': noc,
                   'SJ Penalty': penalty if D(penalty) else '', 'Total': total}
            for a, t in zip(APPARATUS[disc], totals):
                row[f'{a} Total'] = t
            rows.append(row)
    if not rows:
        err(f'{prefix}: no All-Around Results rows found')

    # Checks against the files already written for this slice
    with open(os.path.join(OUT, f'{prefix}-PARTICIPANTS.csv'), encoding='utf-8') as f:
        entries = {r['Bib Number']: r for r in csv.DictReader(f)}
    scores = {}  # bib -> {apparatus: total}
    for a in APPARATUS[disc]:
        with open(os.path.join(OUT, f'{prefix}-SCORES-{competition}-{a}.csv'), encoding='utf-8') as f:
            for r in csv.DictReader(f):
                total = r.get('Total1', r['Total']) if a == 'VT' else r['Total']
                if total:
                    scores.setdefault(r['Bib'], {})[a] = total
    for r in rows:
        ctx = f'{prefix} bib {r["Bib"]} {r["Name"]}'
        if r['Bib'] not in entries:
            err(f'{ctx}: not in the entry list')
        elif entries[r['Bib']]['NOC Code'] and entries[r['Bib']]['NOC Code'] != r['NOC Code']:
            err(f'{ctx}: NOC {r["NOC Code"]} differs from the entry list\'s {entries[r["Bib"]]["NOC Code"]}')
        for a in APPARATUS[disc]:
            score = scores.get(r['Bib'], {}).get(a, '')
            if D(r[f'{a} Total']) != D(score):
                err(f'{ctx}: {a} total {r[f"{a} Total"]} differs from the {competition} score {score!r}')
        if r['Total']:
            checks.check_sum(f'{ctx} total', r['Total'], *[r[f'{a} Total'] for a in APPARATUS[disc]],
                             r['SJ Penalty'])
        elif r['Rank']:
            err(f'{ctx}: ranked without a total')
    checks.check_rank_order(f'{prefix} all-around', rows)
    listed = {r['Bib'] for r in rows}
    full = {bib for bib, totals in scores.items() if competition == 'C2' or len(totals) == len(APPARATUS[disc])}
    if full - listed:
        err(f'{prefix}: {competition} scores for bibs {sorted(full - listed)} have no all-around result')
    return rows


# ---------------------------------------------------------------- titles decided in Competition I
def medallists():
    """The "Men's - All-Around" gold, silver and bronze of the seniors' Medallists By Event, with
    its date."""
    for text in common.pdf_pages(PDF):
        if 'Medallists By Event' not in text or 'SENIORS' not in text:
            continue
        lines = [l for l in text.split('\n') if l.strip()]
        for i, line in enumerate(lines):
            m = re.search(r"Men's - All-Around\s+(\d{2})/(\d{2})/(\d{4})\s+GOLD\s+(\S+)\s+(\S.*\S)\s*$", line)
            if not m:
                continue
            month, day, year, noc, name = m.groups()
            medals = [(noc, name)]
            for medal, next_line in zip(('SILVER', 'BRONZE'), lines[i + 1:i + 3]):
                n = re.match(rf'^\s*{medal}\s+(\S+)\s+(\S.*\S)\s*$', next_line)
                if not n:
                    err(f'MAG SR medallists: no {medal} line after the all-around gold')
                    return None, []
                medals.append(n.groups())
            return f'{year}-{month}-{day}', medals
    err('MAG SR medallists: no Men\'s - All-Around entry in a seniors\' Medallists By Event page')
    return None, []


def top_24(prefix):
    """{(name, NOC): (rank, total)} from European Gymnastics' "All-Around Results - Top 24". A rank can
    sit on the line above its gymnast's, so ranks and gymnasts are each read in order, then paired."""
    ranks, gymnasts = [], []
    for text in common.pdf_pages(os.path.join(os.path.dirname(os.path.abspath(PDF)), f'{prefix}-AA-TOP-24.pdf')):
        if text.strip() and 'All-Around Results - Top 24' not in text:
            err(f'{prefix}: a page of the Top 24 list has another title')
        for line in text.split('\n'):
            if re.match(r'^\s*\d{1,2}\s*$', line):
                ranks.append(line.strip())
            m = re.match(r'^\s*(\d{1,2})?\s+([A-Z]\S+ .*?\S)\s{2,}([A-Z][A-Z0-9]{2})\s.*?(\d{2}\.\d{3})\s*$', line)
            if m:
                if m.group(1):
                    ranks.append(m.group(1))
                gymnasts.append((m.group(2), m.group(3), m.group(4)))
    if len(ranks) != 24 or len(gymnasts) != 24:
        err(f'{prefix}: read {len(ranks)} ranks and {len(gymnasts)} gymnasts from the Top 24 list')
    return {(name, noc): (rank, total) for rank, (name, noc, total) in zip(ranks, gymnasts)}


def check_top_24(prefix, rows, qualification_ranks):
    """After the corrections: the ranks are the Top 24 list's, and those that two per federation give."""
    official = top_24(prefix)
    for r in rows:
        rank, total = official.pop((r['Name'], r['NOC Code']), ('', r['Total']))
        if (r['Rank'], r['Total']) != (rank, total):
            err(f'{prefix} all-around: bib {r["Bib"]} {r["Name"]} is ranked {r["Rank"] or "nowhere"} with {r["Total"]}, '
                f'the Top 24 list has {rank or "no rank"} with {total}')
    for name, noc in official:
        err(f'{prefix} all-around: {name} ({noc}) is on the Top 24 list, not in the qualification')
    limited = common.noc_limited_ranks([dict(r, Rank=qualification_ranks[r['Bib']]) for r in rows])
    for r in rows:
        expected = limited.get(r['Bib'], '')
        if r['Rank'] != (expected if expected and int(expected) <= 24 else ''):
            err(f'{prefix} all-around: bib {r["Bib"]} {r["Name"]} is ranked {r["Rank"] or "nowhere"}, two per federation '
                f'give {expected or "no rank"}')


# The junior men's all-around final
rows = all_around(PDF, PREFIX, 'C2')

# The senior men's: the book prints only the medallists' ranks
senior_rows = all_around(os.path.join(os.path.dirname(os.path.abspath(PDF)), f'{SENIORS}-AA-QUALIFICATION.pdf'),
                         SENIORS, 'C1')
senior_ranks = {r['Bib']: r['Rank'] for r in senior_rows}
medal_date, medals = medallists()
with open(os.path.join(OUT, f'{SENIORS}-SCORES-C1-FX.csv'), encoding='utf-8') as f:
    c1_date = next(csv.DictReader(f))['Competition Start Date']
if medal_date and medal_date != c1_date:
    err(f'MAG SR all-around medals dated {medal_date}, not the C1 date {c1_date}')
for r in senior_rows:
    place = medals.index((r['NOC Code'], r['Name'])) + 1 if (r['NOC Code'], r['Name']) in medals else ''
    if (r['Rank'] if D(r['Rank']) <= 3 else '') != str(place):
        err(f'MAG SR all-around: bib {r["Bib"]} {r["Name"]} is ranked {r["Rank"]}, the medallists page has {place or "no medal"}')
    r['Rank'] = str(place)

women = {}  # prefix -> (rows, ranks as printed)
for age in ('SR', 'JR'):
    prefix = f'{EVENT}-WAG-{age}'
    printed = all_around(BOOKS['WAG'], prefix, 'C1')
    women[prefix] = printed, {r['Bib']: r['Rank'] for r in printed}

if checks.errors:
    checks.finish()
corrections = common.Corrections(OUT, EVENT, ['MAG-SR', 'MAG-JR', 'WAG-SR', 'WAG-JR'], err)
out = common.Output(OUT, corrections)
out.ranking(PREFIX, 'AA', header('MAG'), rows, events[PREFIX])
out.manifest(PREFIX, events[PREFIX])
for prefix, (title_rows, qualification_ranks) in {SENIORS: (senior_rows, senior_ranks), **women}.items():
    disc = events[prefix]['Disciplines']
    out.ranking(prefix, 'AA', header(disc), title_rows, events[prefix], rank_basis='ADJUSTED')
    out.manifest(prefix, events[prefix])
    check_top_24(prefix, title_rows, qualification_ranks)


# ---------------------------------------------------------------- team members, from the Team Results pages
TEAM_LINE = re.compile(r'^\s*(\d+)?\s+\S.*?\s{2,}([A-Z][A-Z0-9]{2,3})\s+\d+\.\d{3}\s')


def team_members(book, prefix, age):
    """{NOC: bibs} from the book's "Team Results" pages of the age group's qualification."""
    names = {}  # NOC -> {name: bib}, from the C1 scores
    for name in os.listdir(OUT):
        if name.startswith(f'{prefix}-SCORES-C1-'):
            with open(os.path.join(OUT, name), encoding='utf-8') as f:
                for r in csv.DictReader(f):
                    names.setdefault(r['NOC Code'], {})[r['Name']] = r['Bib']
    members, noc = {}, None
    for text in common.pdf_pages(book):
        head = ' '.join(text.split('\n')[:12])
        if 'Team Results' not in head or age not in head or 'Qualification' not in head:
            continue
        for line in text.split('\n'):
            m = TEAM_LINE.match(line)
            if m:
                noc = m.group(2)
                members.setdefault(noc, [])
                continue
            words = line.strip()
            if noc and words and not re.match(r'^[-\d.]', words):
                found = [bib for name, bib in names.get(noc, {}).items()
                         if re.match(rf'{re.escape(name)}(\s|$)', words)]
                if len(found) == 1:
                    members[noc].append(found[0])
                elif re.match(r"^[A-Z][A-Z'\-]+( [A-Z][A-Z'\-]+)* [A-Z][a-z]", words):
                    err(f'{prefix} team {noc}: {words!r} is not one of its C1 gymnasts')
    return members


for disc, book in BOOKS.items():
    for age, label in (('SR', 'SENIORS'), ('JR', 'JUNIORS')):
        prefix = f'{EVENT}-{disc}-{age}'
        out.team_roles(prefix, team_members(book, prefix, label))

corrections.finish()
checks.finish()
