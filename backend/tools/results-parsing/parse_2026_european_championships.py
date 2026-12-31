"""Parse the 2026 European Championships: MAG and WAG, seniors and juniors.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_european_championships.py \\
        data/2026/2026-EUROPEAN-CHAMPIONSHIPS/2026-EUROPEAN-CHAMPIONSHIPS-MAG-RESULTS.pdf

Reads the women's book (`<event>-WAG-RESULTS.pdf`) and European Gymnastics' all-around lists from the same
folder. Writes there every CSV and manifest of the four divisions except EVENT.csv and CORRECTIONS.csv, which
are inputs. FIG/Swiss Timing layout (docs/instructions-results-parsing.md §5.1): a report is found by its
printed title, round and age category, because footer codes are reused.

- `PARTICIPANTS`, from "Entry List By BIB". The other files take each name from here, by bib, because the
  tables cut long names short.
- `JUDGES`, from "Judges Assignment".
- `SCORES`, from "Results By Apparatus". The vault qualification joins the first-vault ranking, which has every
  gymnast, with the two-vault one. The juniors' (WAG) first-vault ranking leaves out bib 430, whose vault comes
  from the Tie Break report printed two days later; CORRECTIONS.csv has the ranks that follow.
- `RANKING-QUAL-TEAM` and `RANKING-FINAL-TEAM`, from "Team Results" and "Team Final Results", and each C1 score's
  `Team Role`, from the gymnasts listed under each team. A medallist of "Team Medallists" who is in no results
  gets a `DNS` row on each apparatus whose start list has them, logged in CORRECTIONS.csv (mag-wag-meets.md §4.1).
- `RANKING-FINAL-AA`. MAG JR has an All-Around Final. Competition I decides the other three titles: the directives
  rank 24 gymnasts, at most two per federation, on "a separate All-Around Final result list". The books leave
  that list out; European Gymnastics publishes it apart (`<prefix>-AA-TOP-24.pdf`). Every gymnast of the
  qualification's "All-Around Results" is written, those who missed an apparatus included, with the ranks the
  book prints: the women's book has the full ranking, the men's only the dated medallists, so the men's rows
  come from European Gymnastics' copy of the report (`<event>-MAG-SR-AA-QUALIFICATION.pdf`). CORRECTIONS.csv
  then gives the final list's ranks, which is why the ranking is `ADJUSTED`.

Checks, besides sums, vault averages and rank order:

- every line that starts with a bib is read, and each name and NOC agrees with the entry list;
- the gymnasts in the results are as many as the "Number of Entries by NOC" total;
- each apparatus rank is the gymnast's place in the table, and the Tie Break, team and all-around reports
  give the same ranks, D scores and totals as the apparatus tables;
- each team's apparatus total is the sum of its best three scores;
- everyone with a qualification result is on that apparatus's start list;
- each final has the qualifiers; a replacement is printed, not an error;
- every panel has its supervisor, two D judges and seven E judges;
- all-around: everyone with a score on every apparatus is there; the men's medallists are ranks 1-3 and dated
  on qualification day; after the corrections the ranks are exactly the Top 24 list's, and those the limit gives.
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
corrections = common.Corrections(OUT, EVENT, ['MAG-SR', 'MAG-JR', 'WAG-SR', 'WAG-JR'], err)
out = common.Output(OUT, corrections)
PAGES = {disc: common.pdf_pages(book) for disc, book in BOOKS.items()}
AGES = {'SR': 'SENIORS', 'JR': 'JUNIORS'}
# From the Competition Schedule pages, never the footers (§4.4). The seniors' men's apparatus finals are held
# over two days; the reports' print times say which apparatus was on which.
DATES = {
    'MAG-SR': {'QUAL': '2026-08-19',
               'EVENT': {'FX': '2026-08-21', 'PH': '2026-08-21', 'SR': '2026-08-21',
                         'VT': '2026-08-22', 'PB': '2026-08-22', 'HB': '2026-08-22'}, 'TEAM': '2026-08-23'},
    'MAG-JR': {'QUAL': '2026-08-20', 'EVENT': '2026-08-22', 'AA': '2026-08-23'},
    'WAG-SR': {'QUAL': '2026-08-13', 'EVENT': '2026-08-15', 'TEAM': '2026-08-16'},
    'WAG-JR': {'QUAL': '2026-08-14', 'EVENT': '2026-08-16'},
}
REPORT = {'QUAL': 'Qualification', 'EVENT': 'Apparatus Final', 'AA': 'All-Around Final', 'TEAM': 'Team Final'}


# ---------------------------------------------------------------- finding a report's pages
def report_pages(disc, age, rnd, title, footer=''):
    """Each page of a report, {index: lines}: its title and round are lines of the heading (footer codes are reused
    for different reports), and its footer code contains `footer`."""
    found = {}
    for i, text in enumerate(PAGES[disc]):
        lines = [l for l in text.split('\n') if l.strip()]
        head = [re.sub(r'\s{2,}REVISED.*', '', l.strip()) for l in lines[:12]]
        code = next((l.split()[0] for l in reversed(lines) if re.search(r'Page \d+\s*/\s*\d+', l)), '')
        if title in head and AGES[age] in head and (not rnd or REPORT[rnd] in head) and footer in code:
            found[i] = lines
    if not found:
        raise SystemExit(f'{disc} {age} {rnd}: no {title!r} pages {footer}')
    return found


def report(*args):
    """The lines of each page of a report."""
    return list(report_pages(*args).values())


# ---------------------------------------------------------------- entry lists
names = {}  # prefix -> {bib: (name, NOC)}


def participants(disc, age):
    prefix, rows = f'{EVENT}-{disc}-{age}', []
    ev = events[prefix]
    for lines in report(disc, age, None, 'Entry List By BIB'):
        for line in lines:
            m = re.match(r'^\s*(\d+)\s+([A-Z][A-Z0-9]{2})\s+(\d{3})\s+(\d+)\s+(\S.*?)\s{2,}(\d{4})\s*$', line)
            if not m:
                if re.match(r'^\s*\d+\s+[A-Z][A-Z0-9]{2}\s', line):
                    err(f'{prefix} entry list: unparsed {line.strip()!r}')
                continue
            order, noc, bib, licence, name, year = m.groups()
            surname, given = common.split_surname_first(name)
            if not surname or not given:
                err(f'{prefix} entry list: name {name!r} -> {surname!r} / {given!r}')
            if int(order) != len(rows) + 1:
                err(f'{prefix} entry list: order {order} follows {len(rows)}')
            rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age,
                         'Event Start Date': ev['Start Date'], 'Order': order, 'NOC Code': noc, 'Bib Number': bib,
                         'FIG License': licence, 'Name': name, 'Surname': surname, 'Given Name': given,
                         'Birth Year': year, 'Birth Date': ''})
    if len({r['Bib Number'] for r in rows}) != len(rows):
        err(f'{prefix} entry list: a bib twice')
    names[prefix] = {r['Bib Number']: (r['Name'], r['NOC Code']) for r in rows}
    out.csv(f'{prefix}-PARTICIPANTS.csv', common.PARTICIPANTS, rows)


def entry_name(ctx, prefix, bib, printed, noc):
    """The entry list's name for a bib. A results table can cut a long name short, but no more."""
    name, entry_noc = names[prefix].get(bib, (None, None))
    if name is None:
        err(f'{ctx}: bib {bib} {printed} not in the entry list')
        return printed
    if noc != entry_noc or not name.startswith(printed):
        err(f'{ctx}: bib {bib} is {printed} ({noc}), the entry list has {name} ({entry_noc})')
    return name


# ---------------------------------------------------------------- judges
PANELS = {'MAG': [('FX', 'PH'), ('SR', 'VT'), ('PB', 'HB')], 'WAG': [('VT', 'UB'), ('BB', 'FX')]}  # the icon grid
JUDGE = re.compile(r'^\s*(SV|[DE]\d|[TL]\d?|RES(?: \d)?)\s+(\S.*?)\s{2,}([A-Z][A-Z0-9]{1,2})\s*$')


def judges(disc, age, rounds):
    prefix, rows = f'{EVENT}-{disc}-{age}', []
    ev = events[prefix]

    def add(rnd, apparatus, function, name, noc):
        surname, given = common.split_surname_first(name)
        if not surname or not given:
            err(f'{prefix} judges: name {name!r} -> {surname!r} / {given!r}')
        rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': age,
                     'Event Start Date': ev['Start Date'], 'Competition': common.COMPETITION[rnd],
                     'Apparatus': apparatus, 'Function': function, 'Name': name, 'Surname': surname,
                     'Given Name': given, 'NOC Code': noc})

    for rnd in rounds:
        pages, block, split_at, seen = report(disc, age, rnd, 'Judges Assignment'), -1, None, set()
        if len(pages) != 1:
            err(f'{prefix} {rnd} judges: {len(pages)} pages')
        for line in pages[0]:
            if re.match(r'^\s*LEGEND', line):
                break
            m = re.match(r'^\s+(President|Vice-President|Member)\s+(\S.*?)\s{2,}([A-Z]{2,3})\s*$', line)
            if m and block < 0:
                add(rnd, '', m.group(1), m.group(2), m.group(3))
            elif re.match(r'^\s*Function\s+Name.*Function\s+Name', line):
                block += 1
                split_at = line.index('Function', line.index('Name')) - 4
            elif block >= 0:
                for apparatus, part in zip(PANELS[disc][block], (line[:split_at], line[split_at:])):
                    m = JUDGE.match(part)
                    if m:
                        function = re.sub(r'^RES ?', 'R', m.group(1))
                        add(rnd, apparatus, function, m.group(2), m.group(3))
                        if (apparatus, function) in seen:
                            err(f'{prefix} {rnd} judges: {apparatus} {function} twice')
                        seen.add((apparatus, function))
                    elif part.strip():
                        err(f'{prefix} {rnd} judges: unparsed {part.strip()!r}')
        for pair in PANELS[disc]:
            for a in pair:
                missing = {'SV', 'D1', 'D2', *(f'E{n}' for n in range(1, 8))} - {f for x, f in seen if x == a}
                if missing:
                    err(f'{prefix} {rnd} judges: {a} has no {sorted(missing)}')
    out.csv(f'{prefix}-JUDGES.csv', common.JUDGES, rows)


# ---------------------------------------------------------------- apparatus tables
ROW = re.compile(r'^\s*(?:(\d+)\s+)?(\d{3})\s+([^\W\d_].*?)\s+([A-Z][A-Z0-9]{2})\s+([\d!].*?)\s*$')
MARKER = re.compile(r'^(Q|R\d|NR)$')
E_FIRST = {'PH', 'UB', 'BB'}  # men's tables but the pommel horse's print D first; two-vault tables E first


def attempt(tokens, e_first, bonus, ctx):
    """One routine's values: D and E in the table's order, B where the table has one, a penalty (always
    negative), and the total. `0.000 DNS` is a DNS; an all-zero vault prints `0.0 0.000` with or without E."""
    if tokens[-1] == 'DNS':
        if any(D(t) for t in tokens[:-1]):
            err(f'{ctx}: scores beside DNS: {tokens}')
        return dict(Status='DNS', D='', E='', B='', Penalty='', Total='')
    tokens, r = list(tokens), dict(Status='COMPLETED', D='', E='', B='', Penalty='', Total='')
    r['Total'] = tokens.pop()
    if tokens and tokens[-1].startswith('-'):
        r['Penalty'] = tokens.pop()
    if bonus and len(tokens) == 3:
        r['B'] = tokens.pop()
    if len(tokens) == 2:
        r['E'], r['D'] = tokens if e_first else tokens[::-1]
    elif len(tokens) == 1 and not D(r['Total']):
        r['D'] = tokens[0]
    if not (re.fullmatch(r'\d+\.\d{3}', r['Total']) and re.fullmatch(r'!?\d+\.\d', r['D']) and
            re.fullmatch(r'\d+\.\d{3}|', r['E']) and re.fullmatch(r'\d\.\d|', r['B']) and
            re.fullmatch(r'-\d+\.\d{2}|', r['Penalty'])) or bonus and not r['B'] and D(r['Total']):
        err(f'{ctx}: unreadable routine {tokens} -> {r}')
        return r
    checks.check_sum(ctx, r['Total'], r['D'].lstrip('!'), r['E'], r['B'], r['Penalty'])
    return r


def count_rows(pages, parsed, ctx):
    """Every line with a bib in the bib's place was read."""
    n = sum(1 for lines in pages for l in lines if re.match(r'^\s*(\d{1,3}\s+)?\d{3}\s+[^\W\d_]', l))
    if n != len(parsed) or len({r['Bib'] for r in parsed}) != len(parsed):
        err(f'{ctx}: read {len(parsed)} rows of {n}, or a bib twice')


def is_two_vault(lines):
    return any(re.match(r'^\s*Rank\s+Bib\s+Name\s+NOC\s+Vault', l) for l in lines)


def single_table(prefix, rnd, a):
    """A "Results By Apparatus" table with a routine a row, the first vaults' too."""
    disc, age = prefix.split('-')[-2:]
    ctx, rows = f'{prefix} {rnd} {a}', []
    if rnd in ('QUAL', 'EVENT', 'AA'):
        pages = report(disc, age, rnd, 'Results By Apparatus', f'1AP{a}')
    else:  # the team final's tables share a footer code: the legend names the apparatus
        pages = report(disc, age, rnd, 'Results By Apparatus')
        pages = [p for p in pages if any(APPARATUS_NAMES[a] in l for l in p)]
    pages = [p for p in pages if not is_two_vault(p)]
    e_first = disc == 'WAG' or a in E_FIRST
    for lines in pages:
        for line in lines:
            m = ROW.match(line)
            if not m:
                continue
            rank, bib, name, noc, rest = m.groups()
            tokens = re.sub(r'!\s+', '!', rest).split()
            marker = tokens.pop() if MARKER.match(tokens[-1]) else ''
            r = attempt(tokens, e_first, disc == 'MAG' and a != 'PH', f'{ctx} bib {bib}')
            if bool(rank) != (r['Status'] == 'COMPLETED'):
                err(f'{ctx} bib {bib}: rank {rank!r} beside {r["Status"]}')
            rows.append({'Rank': rank or '', 'Bib': bib, 'Name': entry_name(ctx, prefix, bib, name, noc),
                         'NOC Code': noc, 'Qualification': marker, **r})
    count_rows(pages, rows, ctx)
    checks.check_rank_order(ctx, rows)
    return rows


APPARATUS_NAMES = {'FX': 'Floor exercise', 'PH': 'Pommel horse', 'SR': 'Rings', 'VT': 'Vault',
                   'PB': 'Parallel bars', 'HB': 'Horizontal bar', 'UB': 'Uneven bars', 'BB': 'Balance beam'}


def two_vault_table(prefix, rnd):
    """The vault table of two attempts: {bib: row}, in order. A `*` on the result is the women's +0.2."""
    disc, age = prefix.split('-')[-2:]
    ctx, rows, r = f'{prefix} {rnd} two vaults', [], None
    pages = [p for p in report(disc, age, rnd, 'Results By Apparatus', '1APVT') if is_two_vault(p)]
    for lines in pages:
        for line in lines:
            m = ROW.match(line)
            second = re.match(r'^\s+2\s+(\S.*?)\s*$', line)
            if m and m.group(5).startswith('1 '):
                rank, bib, name, noc, rest = m.groups()
                tokens = re.sub(r'!\s+', '!', rest).split()[1:]
                marker = tokens.pop() if MARKER.match(tokens[-1]) else ''
                total = tokens.pop()
                r = {'Rank': rank or '', 'Bib': bib, 'Name': entry_name(ctx, prefix, bib, name, noc), 'NOC Code': noc,
                     'Qualification': marker, 'Combined Bonus': '0.2' if total.endswith('*') else '',
                     'Total': '' if total == 'DNF' else total.rstrip('*'),
                     1: attempt(tokens, True, disc == 'MAG', f'{ctx} bib {bib} vault 1'), 2: None}
                rows.append(r)
            elif m:
                err(f'{ctx}: unparsed {line.strip()!r}')
            elif second and r and r[2] is None:
                tokens = re.sub(r'!\s+', '!', second.group(1)).split()
                r[2] = attempt(tokens, True, disc == 'MAG', f'{ctx} bib {r["Bib"]} vault 2')
    for r in rows:
        if r[2] is None:
            err(f'{ctx} bib {r["Bib"]}: no second vault line')
            r[2] = attempt(['DNS'], True, False, ctx)
        if r['Total']:
            checks.check_vault_average(f'{ctx} bib {r["Bib"]}', r[1]['Total'], r[2]['Total'], r['Combined Bonus'],
                                       r['Total'])
        elif r[2]['Status'] != 'DNS' or r['Rank']:
            err(f'{ctx} bib {r["Bib"]}: DNF, but ranked or with a second vault')
    count_rows(pages, rows, ctx)
    checks.check_rank_order(ctx, rows)
    return {r['Bib']: r for r in rows}


def vault_columns(n, r):
    status = 'INVALID_VAULT' if r['Status'] == 'COMPLETED' and not D(r['Total']) else r['Status']
    return {f'Status{n}': status, f'D{n}': r['D'], f'E{n}': r['E'], f'B{n}': r['B'],
            f'Penalty{n}': r['Penalty'], f'SJ Penalty{n}': '', f'Total{n}': r['Total']}


NO_VAULT = dict(Status='', D='', E='', B='', Penalty='', Total='')


def scores(prefix, rnd, a, left_out=()):
    """Writes `<prefix>-SCORES-<competition>-<a>.csv`. `left_out`: rows that the table leaves out."""
    ev, qual, competition = events[prefix], rnd == 'QUAL', common.COMPETITION[rnd]
    date = DATES[prefix.removeprefix(EVENT + '-')][rnd]
    meta = {'Event Name': ev['Title'], 'Discipline': ev['Disciplines'], 'Age Category': ev['Age Category'],
            'Competition Start Date': date if isinstance(date, str) else date[a], 'Competition': competition,
            'Part': '', 'Apparatus': a}
    two = a == 'VT' and rnd in ('QUAL', 'EVENT')
    vaults = two_vault_table(prefix, rnd) if two else {}
    rows = []
    if rnd == 'EVENT' and two:
        for v in vaults.values():
            rows.append({**meta, **v, **vault_columns(1, v[1]), **vault_columns(2, v[2])})
    else:
        table = single_table(prefix, rnd, a)
        for extra in left_out:
            table.insert(1 + max(i for i, r in enumerate(table) if D(r['Total']) >= D(extra['Total'])), extra)
        for r in table:
            row = {**meta, **r, 'SJ Penalty': '', 'Qualification Rank': r['Rank']}
            if two:
                v = vaults.pop(r['Bib'], None)
                first = {k: r[k] for k in NO_VAULT}
                # The two-vault table leaves out the E of an invalid vault, which the first-vault table prints
                if v and {**v[1], 'E': v[1]['E'] or first['E']} != first:
                    err(f'{prefix} {rnd} VT bib {r["Bib"]}: the first vault is {first} and {v[1]}')
                row.update({**vault_columns(1, first), **vault_columns(2, v[2] if v else NO_VAULT),
                            'Combined Bonus': v['Combined Bonus'] if v else '', 'Total': v['Total'] if v else r['Total'],
                            'Qualification': v['Qualification'] if v else '',
                            'Qualification Rank': v['Rank'] if v else ''})
            rows.append(row)
        if vaults:
            err(f'{prefix} {rnd} VT: {sorted(vaults)} have two vaults and no first vault')
    out.csv(f'{prefix}-SCORES-{competition}-{a}.csv', common.score_header(two, qual), rows)
    return rows


# ---------------------------------------------------------------- team reports
def team_report(prefix, rnd):
    """The teams of a "Team Results" report, in order, with every member's routines: each is `D Total Rk.` on the
    line above the name (the column tells its apparatus) and E, unsigned penalty below it."""
    disc, age = prefix.split('-')[-2:]
    ctx, teams, columns, above = f'{prefix} {rnd} teams', [], None, None
    n = len(APPARATUS[disc])
    for lines in report(disc, age, rnd, 'Team Results' if rnd == 'QUAL' else 'Team Final Results'):
        for line in lines:
            if re.match(r'^\s*D\s+Total\s+Rk', line):
                columns = [m.start() for m in re.finditer(r'Total', line)]
                continue
            m = re.match(r'^\s*(?:(\d+)\s+)?([^\W\d_].*?)\s{2,}(?!DN[SF])([A-Z][A-Z0-9]{2})\s+([-\d. ]+?)(?:\s+(DNF))?(?:\s+(Q|R\d|NR))?\s*$', line)
            if m:
                rank, name, noc, values, dnf, marker = m.groups()
                numbers = [(x.start() + m.start(4), x.group()) for x in re.finditer(r'\S+', m.group(4))]
                total = '' if dnf else numbers.pop()[1]
                t = {'Rank': rank or '', 'NOC Code': noc, 'Name': name, 'Total': total, 'Qualification': marker or '',
                     'SJ Penalty': '', 'members': {}}
                for pos, value in numbers:
                    column = min(range(n), key=lambda k: abs(columns[k] - pos))
                    a = APPARATUS[disc][column]
                    if f'{a} Total' in t or abs(columns[column] - pos) > 9:
                        err(f'{ctx} {noc}: {value} is under no apparatus of its own')
                    t[f'{a} Total'] = value
                for a in APPARATUS[disc]:
                    t.setdefault(f'{a} Total', '')
                teams.append(t)
                above = None
            elif re.match(r'^\s*(\d+\.\d{3}|!? ?\d\.\d\s|DNS)', line) and teams:
                triples = [(x.start(2) if x.group(2) else x.start(), x) for x in
                           re.finditer(r'(!? ?\d\.\d)\s+(\d+\.\d{3})\s+(\d+)|DNS', line)]
                if triples:
                    above = {}
                    for pos, x in triples:
                        above[APPARATUS[disc][min(range(n), key=lambda k: abs(columns[k] - pos))]] = \
                            (x.group(1).replace(' ', ''), x.group(2), x.group(3)) if x.group(2) else ('', '', '')
                    if len(above) != len(triples):
                        err(f'{ctx} {teams[-1]["NOC Code"]}: two routines under one apparatus: {line.strip()!r}')
            elif teams and above is not None and re.match(r"^\s*[^\W\d_]", line):
                # The member's name: long ones are cut short, and the running total can share the line
                printed = re.split(r'\s{2,}', line.strip())[0]
                noc = teams[-1]['NOC Code']
                bibs = [b for b, (name, x) in names[prefix].items() if x == noc and name.startswith(printed)]
                if len(bibs) != 1 or bibs[0] in teams[-1]['members']:
                    err(f'{ctx} {noc}: {printed!r} is {bibs or "nobody"} on the entry list')
                    continue
                teams[-1]['members'][bibs[0]] = above
                above = None
    for t in teams:
        for a in APPARATUS[disc]:
            best = sorted((D(r[a][1]) for r in t['members'].values() if a in r), reverse=True)[:3]
            if sum(best) != D(t[f'{a} Total']):
                err(f'{ctx} {t["NOC Code"]} {a}: the best three make {sum(best)}, printed {t[f"{a} Total"]}')
        if t['Total']:
            checks.check_sum(f'{ctx} {t["NOC Code"]} total', t['Total'], *[t[f'{a} Total'] for a in APPARATUS[disc]])
    return teams


def team_ranking(prefix, rnd):
    """Writes the team ranking and returns its teams."""
    ev, teams = events[prefix], team_report(prefix, rnd)
    head = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank', 'NOC Code'] + \
        [f'{a} Total' for a in common.APPARATUS[ev['Disciplines']]] + ['SJ Penalty', 'Total', 'Qualification']
    rows = [{'Event Name': ev['Title'], 'Discipline': ev['Disciplines'], 'Age Category': ev['Age Category'],
             'Event Start Date': ev['Start Date'], 'Competition': common.COMPETITION[rnd], 'Part': '', **t} for t in teams]
    checks.check_rank_order(f'{prefix} {rnd} teams', [dict(r, Bib=r['NOC Code']) for r in rows])
    out.ranking(prefix, 'TEAM', head, rows, ev)
    return teams


# ---------------------------------------------------------------- team members who did not compete
def start_lists(prefix):
    """{apparatus: bibs} on the qualification's start lists: panels in the judges' icon grid, two side by side. A
    team's member who isn't up on the apparatus is listed without an order number, and `#` marks the order number
    of an individual beside the team."""
    disc, age = prefix.split('-')[-2:]
    found = {a: set() for a in APPARATUS[disc]}
    for lines in report(disc, age, 'QUAL', 'Start List'):
        block, split_at = -1, None
        for line in lines:
            if re.match(r'^\s*Order\s+Bib.*Order\s+Bib', line):
                block += 1
                split_at = line.rindex('Order') - 1
            elif block >= 0:
                for a, part in zip(PANELS[disc][block], (line[:split_at], line[split_at:])):
                    m = re.match(r'^\s*(?:\d+#?\s+)?(\d{3})\s+([^\W\d_].*?)\s+([A-Z][A-Z0-9]{2})(?:\s+\*)?\s*$', part)
                    if m:
                        entry_name(f'{prefix} {a} start list', prefix, *m.groups())
                        found[a].add(m.group(1))
    return found


def medal_teams(prefix):
    """{NOC: bibs} from the "Team Medallists" page, which names every member, whether or not they competed."""
    disc, age = prefix.split('-')[-2:]
    teams, noc = {}, None
    for line in report(disc, age, None, 'Team Medallists')[0]:
        m = re.match(r'^\s*(?:GOLD|SILVER|BRONZE)\s+([A-Z][A-Z0-9]{2})\s', line)
        if m:
            noc = m.group(1)
            teams[noc] = []
        elif noc and re.match(r'^\s+[^\W\d_]', line):
            bibs = [b for b, entry in names[prefix].items() if entry == (line.strip(), noc)]
            if len(bibs) != 1:
                err(f'{prefix} team medallists: {line.strip()!r} ({noc}) is {bibs or "nobody"} on the entry list')
            teams[noc] += bibs
    if len(teams) != 3:
        err(f'{prefix} team medallists: {sorted(teams)}')
    return teams


def idle_members(prefix):
    """The bibs of the medal teams' members whom no team report lists: they did not compete
    (mag-wag-meets.md §4.1)."""
    reported = set()
    for rnd in ('QUAL', 'TEAM'):
        if rnd in DATES[prefix.removeprefix(EVENT + '-')]:
            reported |= {b for t in team_report(prefix, rnd) for b in t['members']}
    return [b for bibs in medal_teams(prefix).values() for b in bibs if b not in reported]


# ---------------------------------------------------------------- checks between reports
def tie_breaks(prefix, rnd, a, first_vault=True):
    """{bib: rank, total, E, D} from the table's Tie Break report, which lists only the tied gymnasts."""
    disc, age = prefix.split('-')[-2:]
    footer, found = f'1AP{a}' if rnd != 'TEAM' else 'TEAM', {}
    try:
        pages = report(disc, age, rnd, 'Tie Break', footer)
    except SystemExit:
        return {}
    if rnd == 'TEAM':
        pages = [p for p in pages if any(APPARATUS_NAMES[a] in l for l in p)]
    for lines in pages:
        for line in lines:
            m = re.match(r'^\s*(=?)(\d+)\s+(\d{3})\s+(\S.*?)\s+([A-Z][A-Z0-9]{2})\s+(\d+\.\d{3})((?:\s+\d+\.\d{3})+)\s*$', line)
            if m:
                found.setdefault(m.group(3), []).append((m.group(2), m.group(6), m.group(7).split()))
    return found


def check_ranks(prefix, rnd, a, rows):
    """After the corrections: each rank is its place in the table, or the one above's in a tie, and the ranks are
    the Tie Break report's."""
    score = 'Total1' if a == 'VT' and rnd == 'QUAL' else 'Total'
    ranked = [r for r in rows if r['Rank']]
    for place, r in enumerate(ranked, 1):
        above = ranked[place - 2] if place > 1 else {'Rank': '', score: ''}
        if r['Rank'] != str(place) and (r['Rank'], r[score]) != (above['Rank'], above[score]):
            err(f'{prefix} {rnd} {a} bib {r["Bib"]}: ranked {r["Rank"]} in place {place}')
    ranks = {(r['Bib'], r[score]): r['Rank'] for r in rows}
    if a == 'VT' and rnd == 'QUAL':
        # Its second report ranks the two-vault results, before any bonus is told apart
        ranks2 = {(r['Bib'], r['Total']): r['Qualification Rank'] for r in rows if r['Total2']}
    for bib, listed in tie_breaks(prefix, rnd, a).items():
        for n, (rank, total, _) in enumerate(listed):
            known = [x for x in (ranks.get((bib, total)), ranks2.get((bib, total)) if a == 'VT' and rnd == 'QUAL' else None) if x]
            # A shared rank of three digits loses its last one (`=10` for 103)
            if rank not in known and not any(len(x) == 3 and x[:2] == rank for x in known):
                err(f'{prefix} {rnd} {a} bib {bib}: ranked {known}, the Tie Break report has {rank} with {total}')


def check_teams(prefix, rnd, teams, written):
    """Every routine of the team report is in the apparatus table with the same D, total and rank."""
    for t in teams:
        for bib, routines in t['members'].items():
            for a, (d, total, rank) in routines.items():
                r = written[a].get(bib)
                if r is None:
                    err(f'{prefix} {rnd} {a} bib {bib}: in the team report only, {d} {total}')
                    continue
                vault1 = 'Total1' in r
                have = (r['D1' if vault1 else 'D'], r['Total1' if vault1 else 'Total'], r['Rank'])
                if (d.lstrip('!'), D(total), rank) != (have[0].lstrip('!'), D(have[1]), have[2]):
                    err(f'{prefix} {rnd} {a} bib {bib}: the team report has {(d, total, rank)}, the table {have}')


def check_entries(prefix):
    """The book's "Number of Entries by NOC" counts the entries that its results list: it leaves out those who
    were entered and never competed."""
    disc, age = prefix.split('-')[-2:]
    total = [int(l.split()[-1]) for text in PAGES[disc] for l in text.split('\n')
             if '_C30' in text and AGES[age] in text and re.search(r'Total:.*\d\s*$', l)]
    listed = set().union(*(bibs for (p, _), tables in written.items() if p == prefix for bibs in tables.values()))
    if total != [len(listed)]:
        err(f'{prefix}: {len(listed)} gymnasts in the results, the entries by NOC total {total}')
    absent = [f'{bib} {name} ({noc})' for bib, (name, noc) in names[prefix].items() if bib not in listed]
    if absent:
        print(f'  {prefix}: entered, in no results: {", ".join(absent)}')


def check_finalists(prefix, a, qualification, final):
    """The finalists are the eight marked Q, or a reserve or compatriot in the place of one: printed."""
    q = {r['Bib'] for r in qualification if r['Qualification'] == 'Q'}
    f = {r['Bib'] for r in final}
    last = max(int(r['Qualification Rank']) for r in qualification if r['Bib'] in q)
    tied = sum(1 for r in qualification if r['Bib'] in q and int(r['Qualification Rank']) == last)
    if not 8 <= len(q) < 8 + tied:  # a tie for the last place takes in everyone tied
        err(f'{prefix} {a}: {len(q)} qualifiers')
    if q != f:
        marks = {r['Bib']: r['Qualification'] for r in qualification}
        print(f'  {prefix} {a} final: {sorted(q - f)} out, {[(b, marks.get(b)) for b in sorted(f - q)]} in')


def check_all_around_ranks(prefix, competition, printed, written):
    """The all-around report's rank of each routine is the apparatus table's."""
    for bib, ranks in printed.items():
        for a, rank in ranks.items():
            r = written[a].get(bib)
            if rank and (r is None or r['Rank'] != rank):
                err(f'{prefix} {competition} {a} bib {bib}: the all-around report ranks it {rank}, the table '
                    f'{r and r["Rank"]!r}')


# ---------------------------------------------------------------- entry lists, judges, scores and team rankings
written = {}  # (prefix, round) -> {apparatus: {bib: row}}
members = {}  # prefix -> {NOC: bibs}
counting = {}  # prefix -> {(apparatus, bib)}, the Competition I scores that count for a team
for division, dates in DATES.items():
    prefix = f'{EVENT}-{division}'
    disc, age = division.split('-')
    participants(disc, age)
    judges(disc, age, list(dates))
    started, idle = start_lists(prefix), idle_members(prefix)
    if idle:
        out.idle_members(prefix, {a: [b for b in idle if b in started[a]] for a in APPARATUS[disc]},
                         '\n'.join(report(disc, age, None, 'Team Medallists')[0]))
    for rnd in dates:
        tables = {}
        for a in APPARATUS[disc]:
            left_out = []
            if (division, rnd, a) == ('WAG-JR', 'QUAL', 'VT'):
                # The first ranking leaves out one gymnast; the Tie Break report printed later has her vault
                (_, total, (_, e, d)), = tie_breaks(prefix, rnd, a)['430']
                left_out.append({'Rank': '', 'Bib': '430', 'Name': names[prefix]['430'][0], 'NOC Code': names[prefix]['430'][1],
                                 'Qualification': '', 'Status': 'COMPLETED', 'D': d[:-2], 'E': e, 'B': '', 'Penalty': '',
                                 'Total': total})
                checks.check_sum(f'{prefix} bib 430 vault', total, d, e)
            tables[a] = scores(prefix, rnd, a, left_out)
            check_ranks(prefix, rnd, a, tables[a])
        written[prefix, rnd] = {a: {r['Bib']: r for r in rows} for a, rows in tables.items()}
    check_entries(prefix)
    for a, rows in written[prefix, 'QUAL'].items():
        if set(rows) - started[a]:
            err(f'{prefix} QUAL {a}: {sorted(set(rows) - started[a])} have a result and are on no start list')
    for a in APPARATUS[disc]:
        check_finalists(prefix, a, written[prefix, 'QUAL'][a].values(), written[prefix, 'EVENT'][a].values())
    for rnd in ('QUAL', 'TEAM'):
        if rnd in dates:
            teams = team_ranking(prefix, rnd)
            check_teams(prefix, rnd, teams, written[prefix, rnd])
            if rnd == 'QUAL':
                members[prefix] = {t['NOC Code']: list(t['members']) for t in teams}
                # The report prints the discarded scores in italics
                words = common.italic_words(BOOKS[disc], report_pages(disc, age, 'QUAL', 'Team Results'))
                counting[prefix] = common.counting_scores(words, [
                    (a, bib, routines[a][1]) for t in teams for bib, routines in t['members'].items()
                    for a in APPARATUS[disc] if a in routines and routines[a][1]])

ATHLETE = re.compile(r'^\s*(\d+)?\s+(\d{2,4})\s+(\S.*?\S)\s{2,}([A-Z][A-Z0-9]{2,3})\s*$')
NUMBER = re.compile(r'^-?\d+\.\d+$')


def apparatus_totals(line, disc, ctx):
    """D / Total / Rk per apparatus, or `DNS` alone (a blank total): the inquiry marker `!` sits apart from
    its D score."""
    tokens, totals, ranks = line.replace('! ', '!').split(), [], []
    while tokens:
        if tokens[0] == 'DNS':
            totals.append('')
            ranks.append('')
            tokens = tokens[1:]
        else:
            ranks.append(tokens[2] if len(tokens) > 2 else '?')
            totals.append(tokens[1] if len(tokens) > 2 else '?')
            tokens = tokens[3:]
    if len(totals) != len(APPARATUS[disc]) or not all(NUMBER.match(t) for t in totals if t):
        err(f'{ctx}: expected D/Total/Rk or DNS for {len(APPARATUS[disc])} apparatus: {line.strip()}')
        return None, None
    return totals, ranks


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
    rows, apparatus_ranks = [], {}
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
            totals, ranks = apparatus_totals(lines[i - 1], disc, ctx)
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
            apparatus_ranks[bib] = dict(zip(APPARATUS[disc], ranks))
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
    check_all_around_ranks(prefix, competition, apparatus_ranks, written[prefix, 'AA' if competition == 'C2' else 'QUAL'])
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
out.ranking(PREFIX, 'AA', header('MAG'), rows, events[PREFIX])
for prefix, (title_rows, qualification_ranks) in {SENIORS: (senior_rows, senior_ranks), **women}.items():
    disc = events[prefix]['Disciplines']
    out.ranking(prefix, 'AA', header(disc), title_rows, events[prefix], rank_basis='ADJUSTED')
    check_top_24(prefix, title_rows, qualification_ranks)


# ---------------------------------------------------------------- team members, from the Team Results pages
for prefix, teams in members.items():
    out.team_roles(prefix, teams, up=4, count=3, marked=counting[prefix])
    out.manifest(prefix, events[prefix])

corrections.finish()
checks.finish()
