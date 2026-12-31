"""Parse the 2026 South American Youth Games (Panama) artistic gymnastics results into the CSV standard.

Usage (needs poppler's pdftotext on PATH):

    python3 -I parse_2026_south_american_youth_games.py data/2026/2026-SOUTH-AMERICAN-YOUTH-GAMES/18562-ResultsbookMedia.pdf

Writes PARTICIPANTS, JUDGES, SCORES-{C1,C3}-<APP>, RANKING-FINAL-TEAM and RANKING-FINAL-AA, and an
IMPORT.json, per discipline next to the PDF, reading event metadata from the EVENT.csv already there.
Exits non-zero if any check fails (docs/instructions-results-parsing.md §3; this source format is
§5.24, a sibling of the South American Games' §5.22).

The book (108 pages, every page with text) is the Games' artistic media book, in the same bilingual
Bornan print as the South American Games: front matter (pp. 2-8), MAG (pp. 9-62), WAG (pp. 63-107).
Footer codes put the report family first, without a letter on the results
(`C73.GARM1APFX-------------QUAL--------.ENG`). Qualification ran over two days (16 April: MAG FX PH
SR, WAG VT UB; 17 April: the rest), then apparatus finals (18 April). The schedule lists the team
and all-around at the end of qualification's last subdivision; their reports, titled Final, rank
the qualification's routines (team: four of five up counting; all-around: the whole field, no limit
per NOC). So Competition I decided both titles: a RANKING-FINAL-TEAM and a RANKING-FINAL-AA of C1
(§4.9, as at the South American Games).

Sources: the apparatus tables give every qualification and final routine, except vault, whose
qualification table lists only the two-vault athletes. Both disciplines print a First Vault list
(every first vault, ranked over the field). Everything the team and all-around reports print is
checked against the tables. The entry list's bibs are the results' bibs. The start lists, lists of
qualifiers, tie-break reports and the medallists (by event, and per final) are cross-checks.
"""
import os, re, sys
from collections import Counter, defaultdict
from decimal import Decimal

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common
from common import D, split_surname_first

PDF = sys.argv[1]
OUT = os.path.dirname(os.path.abspath(PDF))
EVENT_PREFIX = '2026-SOUTH-AMERICAN-YOUTH-GAMES'
AGE = 'JR'
PAGES = common.pdf_pages(PDF)
EVENTS = common.read_events(OUT, EVENT_PREFIX)
checks = common.Checks()
err = checks.err
out = common.Output(OUT, common.Corrections(OUT, EVENT_PREFIX, [f'MAG-{AGE}', f'WAG-{AGE}'], err))

PREFIX = {d: f'{EVENT_PREFIX}-{d}-{AGE}' for d in ('MAG', 'WAG')}
G = {'MAG': 'M', 'WAG': 'W'}
# The team and all-around reports' icon columns, the judges' panels and the finals start lists are
# in this order (legend; panels and start lists read left to right, top to bottom), proven by the values
APPS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['VT', 'UB', 'BB', 'FX']}
SUMMARY_APPS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['FX', 'BB', 'UB', 'VT']}
# From the Competition Schedule page (§4.4): qualification over 16-17 April (C1 takes its first
# day), every apparatus final on 18 April. The medallists by event date the team and all-around
# titles 17 April (the day qualification ended) and the finals 18 April (checked).
QUAL_DATE, FINALS_DATE, TITLES_DATE = '2026-04-16', '2026-04-18', '2026-04-17'
TEAM_COUNTING = 4
NAME_START = 'A-ZÁÉÍÓÚÑÜ'
SCORE = r'\d+\.\d{3}'
ROUTINE_KEYS = ['Status', 'D', 'E', 'B', 'Penalty', 'SJ Penalty', 'Total']
# A finalist who wasn't a qualifier, and the qualifier they replaced (start list already names the
# replacement; the book gives no reason): MAG floor GODOY (Q, 10th) out, SALCEDO (R1) in; MAG rings
# MARTÍNEZ (Q, 10th) out, ATENCIO (R1) in. Both went on to other finals that day
REPLACEMENTS = {('MAG', 'FX'): ({'20'}, {'18'}), ('MAG', 'SR'): ({'14'}, {'23'})}
# Vault (Rk) printed in the team and all-around reports for an athlete the two-vault table doesn't
# list (the reports' vault rank is otherwise the two-vault table's): WAG SOARES DA SILVA CRUZ (one
# vault, then DNS on the rest) and ESTRADA PEREZ (vault and bars, then DNS). Neither is her First
# Vault rank (29th, 16th); checked as printed, not written.
ODD_VAULT_RANK = {('WAG', '215'): '18', ('WAG', '221'): '17'}
# A bare `0` in a report's bonus line: none in this book
ZERO_BONUS = set()

def penalty(v):
    """Unsigned penalties on the tables and reports; `0.0` is none (written blank)."""
    return '' if not v or D(v) == 0 else '-' + v

# ---------------------------------------------------------------- page lookup
def footer_code(page):
    """`C73.GARM1APFX-------------QUAL--------.ENG  Report Created …` -> `C73.GARM1APFXQUAL`."""
    m = re.search(r'^\s*(C\d+[A-Z]?)\.(GAR[\w-]*?)\.ENG\s+Report Created', page, re.M)
    return f'{m.group(1)}.{m.group(2).replace("-", "")}' if m else ''

CODES = [footer_code(p) for p in PAGES]

def find(pattern, copies=1):
    """The pages whose footer code matches, in one run (or `copies` identical runs: the first)."""
    idx = [i for i, c in enumerate(CODES) if re.fullmatch(pattern, c)]
    if not idx:
        raise SystemExit(f'no pages with code {pattern}')
    runs = [[idx[0]]]
    for i in idx[1:]:
        if i == runs[-1][-1] + 1:
            runs[-1].append(i)
        else:
            runs.append([i])
    if len(runs) != copies:
        err(f'{pattern}: pages {[i + 1 for i in idx]} in {len(runs)} runs, expected {copies}')
    for run in runs[1:]:
        if [PAGES[i] for i in run] != [PAGES[i] for i in runs[0]]:
            err(f'{pattern}: the copy at pages {[i + 1 for i in run]} differs from the first')
    return runs[0]

def body(i):
    """A page's lines, up to its legend."""
    lines = PAGES[i].split('\n')
    for j, l in enumerate(lines):
        if re.match(r'^\s*(Legend:|Note:|Pos\. Position)', l):
            return lines[:j]
    return lines

def name_continuation(line):
    """A line holding only the rest of a wrapped name (`Nicolas`), or None."""
    m = re.match(rf'^\s+([{NAME_START}a-záéíóúñü][^\d()]*?)\s*$', line)
    return m.group(1) if m else None

# ---------------------------------------------------------------- routines
def empty_routine():
    return dict.fromkeys(ROUTINE_KEYS, '')

def routine(d, e, b, pen, total, status='COMPLETED'):
    return dict(empty_routine(), Status=status, D=d, E=e, B=b, Penalty=penalty(pen), Total=total)

def dns():
    return dict(empty_routine(), Status='DNS')

def check_routine(ctx, r):
    """D + E + B - penalty = the score, which never goes below zero (§4.3)."""
    if r['Status'] == 'DNS':
        return
    s = D(r['D']) + D(r['E']) + D(r['B']) + D(r['Penalty'])
    if s != D(r['Total']) and not (s < 0 and D(r['Total']) == 0):
        err(f'{ctx}: {r["D"]} + {r["E"]} + {r["B"] or 0} {r["Penalty"] or "- 0"} != {r["Total"]}')

def check_average(ctx, t1, t2, bonus, total):
    """A two-vault result: the average of the vaults rounded to 3 decimals, plus any combined bonus.
    Halves print either way (MAG final ROSSEL 13.6335 -> 13.633, MARSON 12.9335 -> 12.934), so
    0.0005 either side is allowed."""
    avg = (D(t1) + D(t2)) / 2 + D(bonus)
    if abs(avg - D(total)) > Decimal('0.0005'):
        err(f'{ctx}: average {avg} != printed {total}')

def same(ctx, got, want, keys=ROUTINE_KEYS):
    """Two prints of one routine agree (numerically: the reports print `0.100`, the tables `0.1`)."""
    for k in keys:
        a, b = got.get(k, ''), want.get(k, '')
        if (a == '') != (b == '') or (a and k != 'Status' and D(a) != D(b)) or (k == 'Status' and a != b):
            err(f'{ctx} {k}: {a!r} != {b!r}')

# ---------------------------------------------------------------- tables
def label_edges(lines, names):
    """Right edge of each column label, read from the header lines (labels may sit on the line above
    or below, e.g. `Vault`/`Score`)."""
    edges = {}
    for l in lines:
        for m in re.finditer(r'\S+', l):
            if m.group() in names and m.group() not in edges:
                edges[m.group()] = m.end()
    if set(edges) != set(names):
        raise SystemExit(f'header labels {sorted(edges)} != {sorted(names)}')
    return edges

def place(ctx, line, start, edges, total=False):
    """Values right-aligned under their labels: each token goes to the label whose right edge is
    nearest (within 4), one token per label (§2.6). `Total` isn't aligned with its label: with
    `total`, a row's last value, if it has three decimals, is the total."""
    vals = {}
    found = list(re.finditer(r'\S+', line[start:]))
    if total and found and re.fullmatch(SCORE, found[-1].group()):
        vals['Total'] = found.pop().group()
    edges = {k: v for k, v in edges.items() if k != 'Total'}
    for m in found:
        end = start + m.end()
        label, edge = min(edges.items(), key=lambda kv: abs(kv[1] - end))
        if abs(edge - end) > 4 or label in vals:
            err(f'{ctx}: cannot place {m.group()!r} at {end} in {line.strip()!r}')
            continue
        vals[label] = m.group()
    return vals

ROW = re.compile(r'^\s*(\d+|--)\s+(\d+)\s+(\S.*?)\s{2,}([A-Z]{3})(?=\s|$)(.*?)(?:\s+(Q|R\d))?\s*$')

def table_pages(disc, rnd, app):
    return find(rf'C73\.GAR{G[disc]}1AP{app}{"QUAL" if rnd == "QUAL" else "FNL"}')

def header_lines(lines):
    k = next(j for j, l in enumerate(lines) if re.match(r'^\s*Rank\s+Bib\s+Name', l))
    return k, lines[k - 1:k + 2]

def count_rows(lines):
    return sum(1 for l in lines if re.match(rf'^\s*(\d+|--)\s+\d+\s+[{NAME_START}]', l))

def single_table(ctx, lines):
    """`Rank Bib Name NOC D E B Pen. Total [Q|R1]` -> rows, a long name wrapping onto the next line;
    `--  bib name NOC DNS` is DNS."""
    k, hdr = header_lines(lines)
    edges = label_edges(hdr, ['D', 'E', 'B', 'Pen.', 'Total'])
    rows = []
    for j in range(k + 1, len(lines)):
        l = lines[j]
        m = ROW.match(l)
        if not m:
            continue
        rank, bib, name, noc, rest, marker = m.groups()
        more = name_continuation(lines[j + 1]) if j + 1 < len(lines) else None
        r = {'Rank': '' if rank == '--' else rank, 'Bib': bib, 'Name': f'{name} {more}' if more else name,
             'NOC': noc, 'Q': marker or ''}
        if rest.strip() == 'DNS':
            if rank != '--':
                err(f'{ctx}: ranked DNS bib {bib}')
            r.update(dns())
        else:
            v = place(f'{ctx} bib {bib}', l[:m.end(5)], m.start(5), edges, total=True)
            r.update(routine(v.get('D', ''), v.get('E', ''), v.get('B', ''), v.get('Pen.', ''), v.get('Total', '')))
            check_routine(f'{ctx} bib {bib}', r)
        rows.append(r)
    n = count_rows(lines[k + 1:])
    if n != len(rows) or not rows:
        err(f'{ctx}: {len(rows)} rows parsed, {n} counted')
    return rows

def vault_table(ctx, disc, lines):
    """Two-vault table: `rank bib name NOC 1 D E [Pen.] Score Total [Q|R1]`, then `[rest of name] 2 D E
    Pen. Score [B]`. MAG's B on a line is that vault's bonus (inside its score); WAG's is the combined
    bonus (§4.5)."""
    k, hdr = header_lines(lines)
    edges = label_edges(hdr, ['D', 'E', 'Pen.', 'Score', 'B', 'Total'])
    rows = []
    for j in range(k + 1, len(lines)):
        m = re.match(r'^\s*(\d+)\s+(\d+)\s+(\S.*?)\s{2,}([A-Z]{3})\s+1(?=\s)(.*?)(?:\s+(Q|R\d))?\s*$', lines[j])
        if not m:
            continue
        rank, bib, name, noc, _, marker = m.groups()
        c = f'{ctx} bib {bib}'
        v1 = place(c, lines[j][:m.end(5)], m.start(5), edges, total=True)
        m2 = re.match(rf'^\s+(?:([{NAME_START}][^\d]*?)\s{{2,}})?2(?=\s|$)', lines[j + 1])
        if not m2:
            err(f'{c}: no vault 2 line'); continue
        if m2.group(1):
            name = f'{name} {m2.group(1)}'
        v2 = place(c, lines[j + 1], m2.end(), edges)
        r = {'Rank': rank, 'Bib': bib, 'Name': name, 'NOC': noc, 'Q': marker or '', 'Total': v1.pop('Total', ''),
             'Combined Bonus': ''}
        for n, v in (('1', v1), ('2', v2)):
            b = v.get('B', '')
            if b and disc == 'WAG':
                if n == '1':
                    err(f'{c}: combined bonus on vault 1')
                r['Combined Bonus'], b = b, ''
            if not v:
                err(f'{c}: vault {n} blank')
                r[n] = dns()
                continue
            x = routine(v.get('D', ''), v.get('E', ''), b, v.get('Pen.', ''), v.get('Score', ''))
            if D(x['Total']) == 0:
                x['Status'] = 'INVALID_VAULT'
            r[n] = x
            check_routine(f'{c} vault {n}', x)
        check_average(c, r['1']['Total'], r['2']['Total'], r['Combined Bonus'], r['Total'])
        rows.append(r)
    n = count_rows(lines[k + 1:])
    if n != len(rows) or not rows:
        err(f'{ctx}: {len(rows)} rows parsed, {n} counted')
    return rows

def first_vault_list(disc):
    """First Vault list (`Primer Salto`, the qualification vault report's last page): every first
    vault, ranked over the field."""
    idx = [i for i in table_pages(disc, 'QUAL', 'VT') if 'First Vault' in PAGES[i]]
    lines = [l for i in idx for l in body(i)]
    k, hdr = header_lines(lines)
    edges = label_edges(hdr, ['D', 'E', 'Pen.', 'Total'])
    rows = []
    for l in lines[k + 1:]:
        m = ROW.match(l)
        if not m:
            continue
        rank, bib, name, noc, rest, _ = m.groups()
        v = place(f'{disc} first vault bib {bib}', l[:m.end(5)], m.start(5), edges, total=True)
        r = {'Rank': rank, 'Bib': bib, 'Name': name, 'NOC': noc,
             **routine(v.get('D', ''), v.get('E', ''), '', v.get('Pen.', ''), v.get('Total', ''))}
        if D(r['Total']) == 0:
            r['Status'] = 'INVALID_VAULT'
        check_routine(f'{disc} first vault bib {bib}', r)
        rows.append(r)
    if count_rows(lines[k + 1:]) != len(rows) or not rows:
        err(f'{disc} first vault list: {len(rows)} rows')
    checks.check_rank_order(f'{disc} first vault list', rows)
    return rows

def tables(disc, rnd, app):
    ctx = f'{disc} {rnd} {app}'
    idx = table_pages(disc, rnd, app)
    if app == 'VT':
        idx = [i for i in idx if 'First Vault' not in PAGES[i]]
        rows = vault_table(ctx, disc, [l for i in idx for l in body(i)])
        checks.check_rank_order(ctx, [{'Rank': r['Rank'], 'Total': r['Total'], 'Bib': r['Bib']} for r in rows])
    else:
        rows = single_table(ctx, [l for i in idx for l in body(i)])
        checks.check_rank_order(ctx, [r for r in rows if r['Rank']])
    return rows

# ---------------------------------------------------------------- team and all-around reports
def tokens(line):
    """Numbers, `(rank)`s, `DNS` and `DNF` with their end columns; the rest is text (a wrapped name,
    a NOC)."""
    toks, text = [], line
    for m in re.finditer(r'\(\d+\)|(?<!\S)(?:\d+\.\d+|0|DNS|DNF)(?!\S)', line):
        toks.append((m.group(), m.end()))
        text = text[:m.start()] + ' ' * (m.end() - m.start()) + text[m.end():]
    return toks, ' '.join(text.split())

def split_lines(rest):
    """A report entry's lines after line A: the value lines (an E line, then a rank line) and the
    text they carry (the rest of the name, the `NOC - Country`)."""
    parts, text = [], []
    for l in rest:
        toks, t = tokens(l)
        if t:
            text.append(t)
        if toks:
            parts.append(toks)
    return parts, text

def line_a(ctx, disc, bib, vals, known, dns_apps=None):
    """Line A's values in apparatus order: a `D Score` pair per routine (one value where the table
    prints no D), `DNS` for an entered routine not done. `dns_apps`, where given, says which apparatus
    each DNS is under (the team report, by position); otherwise DNS stands in the next routine's place.
    Returns ({app: DNS routine}, [(app, D, score)], the values left)."""
    vals = list(vals)
    apps, performed = {}, []
    for app in APPS[disc]:
        k = known(app, bib)
        if (app in dns_apps) if dns_apps is not None else (vals and vals[0] == 'DNS' and (not k or k['Status'] == 'DNS')):
            if dns_apps is None:
                vals.pop(0)
            if k and k['Status'] != 'DNS':
                err(f'{ctx} {app}: DNS, the table {k["Total"]}')
            apps[app] = dns()
            continue
        if not k or k['Status'] == 'DNS':
            continue
        take = 2 if k['D'] else 1
        got, vals = vals[:take], vals[take:]
        if len(got) != take or any(not re.fullmatch(r'\d+\.\d+', v) for v in got):
            err(f'{ctx} {app}: values {got}'); continue
        performed.append((app, got[0] if take == 2 else '', got[-1]))
    return apps, performed, vals

def resolve(ctx, disc, bib, performed, e_line, c_line, known):
    """A report's E line (each routine's E, then its penalty if any) and rank line (each routine's
    bonus if any, then its rank) for the routines line A printed: `performed` is [(app, D, score)].
    Every routine is checked against the tables. Returns {app: routine}."""
    e = [t for t, _ in e_line if not t.startswith('(')]
    if any(t.startswith('(') for t, _ in e_line):
        err(f'{ctx}: rank on the E line')
    got, want_c = {}, []
    for app, d, score in performed:
        c = f'{ctx} {app}'
        if not e:
            err(f'{c}: E line short'); return got
        k = known(app, bib)
        x = routine(d, e.pop(0), '', '', score)
        if k['Penalty']:
            x['Penalty'] = '-' + e.pop(0) if e else ''
        x['B'] = k['B']
        x['Status'] = k['Status']
        same(c, x, k)
        check_routine(c, x)
        got[app] = x
        if x['B']:
            want_c.append(x['B'])
        rank = ODD_VAULT_RANK.get((disc, bib)) if app == 'VT' and (disc, bib) in ODD_VAULT_RANK else known_rank(app, bib)
        if rank:
            want_c.append(f'({rank})')
    if e:
        err(f'{ctx}: E line has {e} left over')
    c_toks = [t for t, _ in c_line]
    if '0' in c_toks:
        if (disc, bib) not in ZERO_BONUS:
            err(f'{ctx}: bare 0 on the rank line')
        c_toks = [t for t in c_toks if t != '0']
    norm = lambda ts: [t if t.startswith('(') else D(t) for t in ts]
    if norm(c_toks) != norm(want_c):
        err(f'{ctx}: rank line {c_toks} != {want_c}')
    return got

MEMBER = re.compile(rf'^\s+(\d+) ([{NAME_START}][^\d(]*?)(?=\s+(?:\d|DNS\b)|\s*$)')

def team_report(disc, known):
    """`rank  NOC - Country  <app totals>  total`, then per member: `bib NAME  [D Score | DNS] …` (a
    member's columns blank where they weren't up), an E line and a rank line, the name wrapping onto
    them. The values are read in order, the tables saying which routines a member did; a `DNS` is
    placed by the header's `Score` columns."""
    ctx0 = f'{disc} team report'
    napps = len(APPS[disc])
    teams = []
    for i in find(rf'C73\.GAR{G[disc]}TEAMFNL'):
        lines = body(i)
        k = next(j for j, l in enumerate(lines) if re.search(r'\bD\s+Score\s+D\s+Score', l))
        edges = [m.end() for m in re.finditer(r'Score', lines[k])]
        if len(edges) != napps:
            err(f'{ctx0} p. {i + 1}: {len(edges)} columns')
        blocks = []  # [line A, following lines]
        for l in lines[k + 3:]:
            if not l.strip():
                continue
            if re.match(r'^\s*\d+\s+[A-Z]{3} - ', l) or MEMBER.match(l):
                blocks.append([l, []])
            elif blocks:
                blocks[-1][1].append(l)
            else:
                err(f'{ctx0} p. {i + 1}: stray line {l.strip()!r}')
        for l, rest in blocks:
            t = re.match(r'^\s*(\d+)\s+([A-Z]{3}) - \S.*?\s{2,}((?:' + SCORE + r'\s*)+)$', l)
            if t:
                vals = re.findall(SCORE, t.group(3))
                if len(vals) != napps + 1 or rest:
                    err(f'{ctx0}: team line {l.strip()!r}')
                teams.append({'Rank': t.group(1), 'NOC': t.group(2), 'totals': dict(zip(APPS[disc], vals[:-1])),
                              'Total': vals[-1], 'members': []})
                continue
            m = MEMBER.match(l)
            bib = m.group(1)
            ctx = f'{ctx0} {teams[-1]["NOC"]} bib {bib}'
            toks = tokens(l[m.end():])[0]
            dns_apps = set()
            for tok, end in toks:
                if tok == 'DNS':
                    end += m.end()
                    col = min(range(napps), key=lambda a: abs(edges[a] - end))
                    if abs(edges[col] - end) > 6:
                        err(f'{ctx}: DNS at {end} under no column')
                    dns_apps.add(APPS[disc][col])
            apps, performed, left = line_a(ctx, disc, bib, [t for t, _ in toks if t != 'DNS'], known, dns_apps)
            if left:
                err(f'{ctx}: values left {left}')
            parts, text = split_lines(rest)
            if len(parts) > 2:
                err(f'{ctx}: {len(parts)} value lines')
            name = ' '.join([m.group(2).strip()] + text)
            apps.update(resolve(ctx, disc, bib, performed, parts[0] if parts else [],
                                parts[1] if len(parts) > 1 else [], known))
            teams[-1]['members'].append({'Bib': bib, 'Name': name, 'apps': apps})
    for t in teams:
        ctx = f'{ctx0} {t["NOC"]}'
        for app in APPS[disc]:
            scores = sorted((D(x['apps'][app]['Total']) for x in t['members']
                             if app in x['apps'] and x['apps'][app]['Status'] != 'DNS'), reverse=True)
            if sum(scores[:TEAM_COUNTING]) != D(t['totals'][app]):
                err(f'{ctx} {app}: best {TEAM_COUNTING} of {scores} != {t["totals"][app]}')
        if sum(D(v) for v in t['totals'].values()) != D(t['Total']):
            err(f'{ctx}: apparatus totals != {t["Total"]}')
    checks.check_rank_order(ctx0, [{'Rank': t['Rank'], 'Total': t['Total'], 'Bib': t['NOC']} for t in teams])
    if [t['Rank'] for t in teams] != [str(n + 1) for n in range(len(teams))]:
        err(f'{ctx0}: ranks {[t["Rank"] for t in teams]}')
    return teams

def aa_report(disc, known):
    """`[rank] bib NAME  D Score … total` (every apparatus; `DNS`, and a `DNF` total, for an all-arounder
    who stopped), then an E line and a rank line; a long name wraps onto them, before the
    `NOC - Country` (itself wrapped at times). Values are read in order, the tables saying where a D is
    blank."""
    ctx0 = f'{disc} all-around report'
    lines = [l for i in find(rf'C73\.GAR{G[disc]}1AAFNL') for l in body(i)]
    v = rf'(?:{SCORE}|DNS|DNF)'
    head = re.compile(rf'^\s*(?:(\d+)\s+)?(\d+)\s+([{NAME_START}][^\d(]*?)\s+({v}(?:\s+{v})*)\s*$')
    starts = [j for j, l in enumerate(lines) if head.match(l)]
    athletes = []
    for n, j in enumerate(starts):
        rank, bib, name, vals = head.match(lines[j]).groups()
        ctx = f'{ctx0} bib {bib}'
        parts, text = split_lines(lines[j + 1:starts[n + 1] if n + 1 < len(starts) else len(lines)])
        full = ' '.join(' '.join([name] + text).split())
        mm = re.fullmatch(r'(.+?) ([A-Z]{3}) - \S.*', full)
        if not mm:
            err(f'{ctx}: no NOC in {full!r}'); continue
        apps, performed, left = line_a(ctx, disc, bib, vals.split(), known)
        if len(left) != 1:
            err(f'{ctx}: values left {left}'); continue
        total = left[0]
        if len(parts) not in (1, 2):
            err(f'{ctx}: {len(parts)} value lines'); continue
        apps.update(resolve(ctx, disc, bib, performed, parts[0], parts[1] if len(parts) > 1 else [], known))
        if total == 'DNF':
            if rank or not any(r['Status'] == 'DNS' for r in apps.values()):
                err(f'{ctx}: DNF, rank {rank!r}, {sorted(apps)}')
            total = ''
        elif len(apps) != len(APPS[disc]) or any(r['Status'] == 'DNS' for r in apps.values()) or not rank:
            err(f'{ctx}: total {total} without every apparatus, or unranked')
        elif sum(D(x['Total']) for x in apps.values()) != D(total):
            err(f'{ctx}: apparatus scores != {total}')
        athletes.append({'Rank': rank or '', 'Bib': bib, 'Name': mm.group(1), 'NOC': mm.group(2), 'apps': apps,
                         'Total': total})
    if len(athletes) != len(starts):
        err(f'{ctx0}: {len(athletes)} of {len(starts)} athletes read')
    return athletes

# ---------------------------------------------------------------- entries
def entries(disc):
    """Entry List by NOC (printed twice: in the front matter and the discipline's section):
    `NOC - Country (n)`, then `SURNAME Given  licence  bib  year`."""
    rows, counts, noc = [], {}, None
    for l in [l for i in find(rf'C32A\.GAR{G[disc]}', copies=2) for l in body(i)]:
        h = re.match(r'^\s*([A-Z]{3}) - .+?\((\d+)\)\s*$', l)
        if h:
            noc = h.group(1)
            counts[noc] = int(h.group(2))
            continue
        m = re.match(r'^\s+(\S.*?)\s{2,}(\d+)\s+(\d+)\s+(\d{4})\s*$', l)
        if m and noc:
            rows.append({'NOC': noc, 'Name': m.group(1), 'Licence': m.group(2), 'Bib': m.group(3),
                         'Year': m.group(4)})
    got = Counter(r['NOC'] for r in rows)
    if got != counts:
        err(f'{disc} entries: {dict(got)} != headings {counts}')
    if len({r['Bib'] for r in rows}) != len(rows):
        err(f'{disc} entries: a bib twice')
    # Number of Entries by NOC
    col = 0 if disc == 'MAG' else 1
    printed = {}
    for l in [l for i in find(r'C30\.GAR') for l in body(i)]:
        m = re.match(r'^\s*([A-Z]{3}) \S.*?\s{2,}(\d+)\s+(\d+)\s+(\d+)\s*$', l)
        if m:
            printed[m.group(1)] = int(m.group(2 + col))
            if int(m.group(2)) + int(m.group(3)) != int(m.group(4)):
                err(f'entries by NOC {m.group(1)}: total')
    if {k: v for k, v in printed.items() if v} != dict(got):
        err(f'{disc} entries: {dict(got)} != entries by NOC {printed}')
    return rows

NAMES = {}   # disc -> bib -> (name, noc)

def participants(disc, ents):
    ev = EVENTS[PREFIX[disc]]
    rows = []
    for n, e in enumerate(ents, 1):
        sur, giv = split_surname_first(e['Name'])
        if not sur or not giv:
            err(f'{disc} entry {e["Name"]}: split {sur!r} / {giv!r}')
        rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE,
                     'Event Start Date': ev['Start Date'], 'Order': str(n), 'NOC Code': e['NOC'], 'Bib Number': e['Bib'],
                     'FIG License': e['Licence'], 'Name': e['Name'], 'Surname': sur, 'Given Name': giv,
                     'Birth Year': e['Year'], 'Birth Date': ''})
    out.csv(f'{PREFIX[disc]}-PARTICIPANTS.csv', common.PARTICIPANTS, rows)
    NAMES[disc] = {r['Bib Number']: (r['Name'], r['NOC Code']) for r in rows}

def check_name(disc, ctx, bib, name, noc, prefix=False):
    """The bib's name and NOC are the entry's (`prefix`: a start list's name, cut short or wrapped,
    starts the entry's)."""
    want = NAMES[disc].get(bib)
    name = ' '.join(name.split())
    if not want or want[1] != noc or not (want[0].startswith(name) if prefix else want[0] == name):
        err(f'{ctx}: bib {bib} {name} ({noc}), the entry is {want}')

START_ROW = re.compile(rf'(?<!\S)(\d+)\s+(\d+)\s+([{NAME_START}][^\d]*?)\s{{2,}}([A-Z]{{3}})(?!\S)')

def start_lists(disc):
    """Every qualification start list row's bib, name and NOC agree with the entries."""
    n = 0
    for i in find(rf'C51\.GAR{G[disc]}QUAL'):
        for l in body(i):
            for m in START_ROW.finditer(l):
                check_name(disc, f'{disc} start list p. {i + 1}', m.group(2), m.group(3), m.group(4), prefix=True)
                n += 1
    print(f'  {disc}: {n} start list rows checked')

# ---------------------------------------------------------------- judges
def judge_function(f, panel):
    """PR is the President, AS the apparatus supervisor; an unnumbered `L` beside an `L2` is `L1`
    (§4.7)."""
    if f == 'PR':
        return 'President'
    if f == 'AS':
        return 'SV'
    if f in ('T', 'L') and f + '2' in panel:
        return f + '1'
    return f

JUDGE = re.compile(r'(?<!\S)(\d+)\s+(PR|AS|D\d|E\d|L\d?|T\d?|R\d?)\s+(\S.*?)\s{2,}([A-Z]{3})(?!\S)')

def judges(disc):
    """Judges Assignments, qualification and finals: an optional Superior Jury (`PR`, MAG only), then
    panels two by two, headed by icons, in APPS order (rendered pages; §2.7)."""
    ev = EVENTS[PREFIX[disc]]
    rows = []
    for rnd, code in (('QUAL', 'QUAL'), ('EVENT', 'FNL')):
        panels, sj, pair = [], [], None
        for i in find(rf'C57A\.GAR{G[disc]}{code}'):
            for l in body(i):
                heads = [m.start() for m in re.finditer(r'(?<!\S)#(?!\S)', l)]
                if len(heads) == 2:
                    pair = (heads[1], [], [])
                    panels += [pair[1], pair[2]]
                    continue
                for m in JUDGE.finditer(l):
                    judge = (m.group(2), m.group(3), m.group(4))
                    if pair is None:
                        sj.append(judge)
                    else:
                        (pair[1] if m.start() < pair[0] - 3 else pair[2]).append(judge)
        if len(panels) != len(APPS[disc]):
            err(f'{disc} {rnd} judges: {len(panels)} panels')
        if any(f != 'PR' for f, _, _ in sj) or len(sj) > 1:
            err(f'{disc} {rnd} judges: superior jury {sj}')
        for app, members in [(None, sj)] + list(zip(APPS[disc], panels)):
            fns = [f for f, _, _ in members]
            if Counter(fns).most_common(1) and Counter(fns).most_common(1)[0][1] > 1:
                err(f'{disc} {rnd} judges {app}: functions {fns}')
            if app and not {'D1', 'D2', 'E1', 'E2'} <= set(fns):
                err(f'{disc} {rnd} judges {app}: panel {fns}')
            for fn, name, noc in members:
                sur, giv = split_surname_first(name)
                rows.append({'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE,
                             'Event Start Date': ev['Start Date'], 'Competition': common.COMPETITION[rnd],
                             'Apparatus': app or '', 'Function': judge_function(fn, fns),
                             'Name': name, 'Surname': sur, 'Given Name': giv, 'NOC Code': noc})
    out.csv(f'{PREFIX[disc]}-JUDGES.csv', common.JUDGES, rows)

# ---------------------------------------------------------------- writing scores
def meta(disc, rnd, app, rank, bib):
    ev = EVENTS[PREFIX[disc]]
    name, noc = NAMES[disc][bib]
    return {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE,
            'Competition Start Date': QUAL_DATE if rnd == 'QUAL' else FINALS_DATE,
            'Competition': common.COMPETITION[rnd], 'Part': '', 'Apparatus': app, 'Rank': rank, 'Bib': bib,
            'Name': name, 'NOC Code': noc}

def routine_cols(r, n=''):
    return {f'{k}{n}': r[k] for k in ROUTINE_KEYS}

def vault_row(disc, rnd, rank, bib, v1, v2=None, bonus='', total=None, q='', qrank=''):
    row = meta(disc, rnd, 'VT', rank, bib)
    row.update(routine_cols(v1, '1'))
    row.update(routine_cols(v2, '2') if v2 else {f'{k}2': '' for k in ROUTINE_KEYS})
    row['Combined Bonus'] = bonus
    row['Total'] = (v1['Total'] if v1['Status'] != 'DNS' else '') if total is None else total
    if rnd == 'QUAL':
        row['Qualification'], row['Qualification Rank'] = q, qrank
    return row

# ---------------------------------------------------------------- finals checks
def lists_of_qualifiers(disc):
    """List of Qualifiers per apparatus: `Pos. Bib Name Score NOC`, Pos. the qualification rank of a
    qualifier or the reserve's `R1`/`R2`."""
    got = {}
    for i, c in enumerate(CODES):
        m = re.fullmatch(rf'C53\.GAR{G[disc]}1AP(\w\w)QUAL', c)
        if m:
            got[m.group(1)] = [re.match(r'^\s*(\d+|R\d)\s+(\d+)\s+(\S.*?)\s{2,}(' + SCORE + r')\s+([A-Z]{3})\s*$', l).groups()
                               for l in body(i) if re.match(rf'^\s*(\d+|R\d)\s+\d+\s+[{NAME_START}]', l)]
    if set(got) != set(APPS[disc]):
        err(f'{disc} lists of qualifiers: {sorted(got)}')
    return got

def check_qualifiers(disc, app, rows, listed):
    ctx = f'{disc} {app} list of qualifiers'
    marked = sorted((r for r in rows if r['Qualification']), key=lambda r: int(r['Qualification Rank']))
    want = [(r['Qualification Rank'] if r['Qualification'] == 'Q' else r['Qualification'], r['Bib'], r['Total'],
             r['NOC Code']) for r in marked]
    got = [(p, b, s, n) for p, b, _, s, n in listed]
    if got != want:
        err(f'{ctx}: {got} != {want}')
    for p, b, name, s, n in listed:
        check_name(disc, ctx, b, name, n)

def finals_start_lists(disc):
    """The apparatus finals start lists: two finals side by side under each `Order Bib Name` header,
    in APPS order. Names are cut short and wrapped."""
    finals = []
    for i in find(rf'C51\.GAR{G[disc]}FNL'):
        for l in body(i):
            heads = [m.start() for m in re.finditer(r'(?<!\S)Order(?!\S)', l)]
            if len(heads) == 2:
                pair = (heads[1], [], [])
                finals += [pair[1], pair[2]]
                continue
            for m in START_ROW.finditer(l):
                check_name(disc, f'{disc} finals start list p. {i + 1}', m.group(2), m.group(3), m.group(4),
                           prefix=True)
                (pair[1] if m.start() < pair[0] - 3 else pair[2]).append((m.group(1), m.group(2)))
    if len(finals) != len(APPS[disc]):
        err(f'{disc} finals start lists: {len(finals)} finals')
    got = {}
    for app, rows in zip(APPS[disc], finals):
        if [o for o, _ in rows] != [str(n + 1) for n in range(len(rows))]:
            err(f'{disc} {app} finals start list: order {[o for o, _ in rows]}')
        got[app] = [b for _, b in rows]
    return got

def check_final(disc, app, qual_rows, final_rows, start_list):
    ctx = f'{disc} EVENT {app}'
    qualified = {r['Bib'] for r in qual_rows if r['Qualification'] == 'Q'}
    competed = {r['Bib'] for r in final_rows}
    out_, in_ = REPLACEMENTS.get((disc, app), (set(), set()))
    if competed != (qualified - out_) | in_ or not out_ <= qualified or in_ & qualified:
        err(f'{ctx}: finalists {sorted(competed)}, qualifiers {sorted(qualified)}')
    if set(start_list) != competed or len(start_list) != 8:
        err(f'{ctx}: start list {start_list}, finalists {sorted(competed)}')
    if [r['Rank'] for r in final_rows] != [str(n + 1) for n in range(len(final_rows))] and \
            any(D(a['Total']) != D(b['Total']) for a, b in zip(final_rows, final_rows[1:]) if a['Rank'] == b['Rank']):
        err(f'{ctx}: ranks {[r["Rank"] for r in final_rows]}')

def check_tie_breaks(disc, results):
    """Tie-Break Output pages reprint tied athletes' rows from a table: rank, bib and total agree.
    `results` maps (round, apparatus) to bib -> (rank, total)."""
    n = 0
    for i, c in enumerate(CODES):
        m = re.fullmatch(rf'C77\.GAR{G[disc]}1AP(\w\w)(QUAL|FNL)', c)
        if not m:
            continue
        key = ('QUAL' if m.group(2) == 'QUAL' else 'EVENT', m.group(1))
        rows = 0
        for l in body(i):
            t = re.match(r'^\s*(\d+)\s+(\d+)\s+\S.*?\s{2,}[A-Z]{3}\s+(?:1\s+)?.*?(' + SCORE + r')(?:\s+(?:Q|R\d))?\s*$', l)
            if t:
                rows += 1
                rank, bib, total = t.groups()
                if results[key].get(bib) != (rank, total):
                    err(f'{disc} {key} tie break: bib {bib} {rank} {total}, the table {results[key].get(bib)}')
        if not rows:
            err(f'{disc} {key} tie break p. {i + 1}: no rows')
        n += 1
    print(f'  {disc}: {n} tie-break reports checked')

MEDAL = re.compile(r'(Gold|Silver|Bronze)\s+(\S.*?)\s{2,}([A-Z]{3}) - ')

def check_medallists(disc, podiums):
    """Medallists by Event (a summary page, §3.10; WAG's prints no footer code, so it is found by its
    title) and each final's Medallists page, and their dates, against the results."""
    pages = [i for i, p in enumerate(PAGES) if 'Medallists by Event' in p
             and re.search(r"^\s*Men's\s*$" if disc == 'MAG' else r"^\s*Woman's\s*$", p, re.M)]
    if len(pages) != 1:
        err(f'{disc} medallists by event: pages {pages}')
    got, event = defaultdict(set), None
    for l in [l for i in pages for l in body(i)]:
        m = re.match(r"^\s*(Team|All-Around|(?:Men|Women)'s - (\w\w) - Final)\s+(\d+)-Apr-26\s", l)
        if m:
            event = 'TEAM' if m.group(1) == 'Team' else 'AA' if m.group(1) == 'All-Around' else m.group(2)
            want = TITLES_DATE if event in ('TEAM', 'AA') else FINALS_DATE
            if want != f'2026-04-{m.group(3)}':
                err(f'{disc} medallists {event}: dated {m.group(3)} April')
        m = MEDAL.search(l)
        if m and event:
            got[event].add((m.group(1), m.group(3), None if event == 'TEAM' else m.group(2)))
    for k, want in podiums.items():
        if got.get(k) != want:
            err(f'{disc} medallists {k}: page {sorted(got.get(k, ()))}, results {sorted(want)}')
    if set(got) != set(podiums):
        err(f'{disc} medallists: events {sorted(set(got) ^ set(podiums))}')
    for app in APPS[disc]:
        per_final = {(m.group(1), m.group(3), m.group(2)) for i in find(rf'C92A\.GAR{G[disc]}1AP{app}')
                     for l in body(i) for m in [MEDAL.search(l)] if m}
        if per_final != podiums[app]:
            err(f'{disc} {app} medallists page: {sorted(per_final)}, results {sorted(podiums[app])}')

def podium(rows, team=False):
    medal = {'1': 'Gold', '2': 'Silver', '3': 'Bronze'}
    return {(medal[r['Rank']], r['NOC Code'], None if team else r['Name']) for r in rows if r['Rank'] in medal}

# ---------------------------------------------------------------- summaries
def summary_team(disc, teams):
    ev = EVENTS[PREFIX[disc]]
    hdr = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank', 'NOC Code'] + \
          [f'{a} Total' for a in SUMMARY_APPS[disc]] + ['SJ Penalty', 'Total']
    rows = []
    for t in teams:
        # Competition I decided the title: the team final ranks its routines
        r = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE, 'Event Start Date': ev['Start Date'],
             'Competition': 'C1', 'Part': '', 'Rank': t['Rank'], 'NOC Code': t['NOC'], 'SJ Penalty': '',
             'Total': t['Total']}
        r.update({f'{a} Total': t['totals'][a] for a in SUMMARY_APPS[disc]})
        rows.append(r)
    out.ranking(PREFIX[disc], 'TEAM', hdr, rows, ev)
    return rows

def summary_aa(disc, athletes):
    ev = EVENTS[PREFIX[disc]]
    hdr = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Part', 'Rank', 'Bib', 'Name',
           'NOC Code'] + [f'{a} Total' for a in SUMMARY_APPS[disc]] + ['SJ Penalty', 'Total']
    rows = []
    for a in athletes:
        # Competition I decided the title: the all-around final ranks its routines
        r = {'Event Name': ev['Title'], 'Discipline': disc, 'Age Category': AGE, 'Event Start Date': ev['Start Date'],
             'Competition': 'C1', 'Part': '', 'Rank': a['Rank'], 'Bib': a['Bib'], 'Name': NAMES[disc][a['Bib']][0],
             'NOC Code': a['NOC'], 'SJ Penalty': '', 'Total': a['Total']}
        r.update({f'{x} Total': a['apps'][x]['Total'] if x in a['apps'] else '' for x in SUMMARY_APPS[disc]})
        rows.append(r)
    out.ranking(PREFIX[disc], 'AA', hdr, rows, ev)
    # The whole field ranked, 1..n, a rank shared only on equal totals; the DNF rows last, unranked
    ranked = [r for r in rows if r['Rank']]
    if rows[:len(ranked)] != ranked:
        err(f'{disc} AA final: an unranked row among the ranked')
    checks.check_rank_order(f'{disc} AA final', ranked)
    for k, r in enumerate(ranked):
        if r['Rank'] != str(k + 1) and not (k and r['Rank'] == ranked[k - 1]['Rank']):
            err(f'{disc} AA final: rank {r["Rank"]} at place {k + 1}')
    return rows

# ---------------------------------------------------------------- run
def run(disc):
    print(f'===== {disc}')
    participants(disc, entries(disc))
    qual = {app: tables(disc, 'QUAL', app) for app in APPS[disc]}
    final = {app: tables(disc, 'EVENT', app) for app in APPS[disc]}
    fv = {r['Bib']: r for r in first_vault_list(disc)}
    two = {r['Bib']: r for r in qual['VT']}
    for bib, r in two.items():
        if bib not in fv:
            err(f'{disc} QUAL VT bib {bib}: on the two-vault table, not the First Vault list')
        else:
            same(f'{disc} QUAL VT bib {bib} vault 1', r['1'], fv[bib])
    by_app = {app: {r['Bib']: r for r in qual[app]} for app in APPS[disc] if app != 'VT'}
    def known(app, bib):
        return fv.get(bib) if app == 'VT' else by_app[app].get(bib)
    global known_rank
    def known_rank(app, bib):
        if app == 'VT':
            return two[bib]['Rank'] if bib in two else ''
        r = by_app[app].get(bib)
        return r['Rank'] if r and r['Status'] != 'DNS' else ''
    teams = team_report(disc, known)
    aa = aa_report(disc, known)
    # Identity: every bib the results print, with its name and NOC
    for rows in list(qual.values()) + list(final.values()) + [list(fv.values())]:
        for r in rows:
            check_name(disc, f'{disc} table', r['Bib'], r['Name'], r['NOC'])
    for t in teams:
        if {x['Bib'] for x in t['members']} != {b for b, (_, n) in NAMES[disc].items() if n == t['NOC']}:
            err(f'{disc} team {t["NOC"]}: members are not its entries')
        for x in t['members']:
            check_name(disc, f'{disc} team report', x['Bib'], x['Name'], t['NOC'])
    for a in aa:
        check_name(disc, f'{disc} all-around report', a['Bib'], a['Name'], a['NOC'])
    start_lists(disc)
    # A DNS only the team or all-around report prints (none expected: the tables list their DNS)
    for x in [m for t in teams for m in t['members']] + aa:
        for app, r in x['apps'].items():
            if r['Status'] == 'DNS' and app != 'VT' and x['Bib'] not in by_app[app]:
                err(f'{disc} bib {x["Bib"]} {app}: DNS in a report, not in the table')
    # The all-arounders are those with a routine on every apparatus; the report's DNF rows started
    # all-around and stopped
    full = {b for b in NAMES[disc] if b in fv and all(b in by_app[a] and by_app[a][b]['Status'] != 'DNS' for a in by_app)}
    if {a['Bib'] for a in aa if a['Total']} != full:
        err(f'{disc} all-around: report {sorted(a["Bib"] for a in aa if a["Total"])}, every apparatus {sorted(full)}')

    qualifiers = lists_of_qualifiers(disc)
    starts = finals_start_lists(disc)
    results, podiums = defaultdict(dict), {}
    for app in APPS[disc]:
        if app == 'VT':
            rows = []
            for bib, f in fv.items():
                t = two.get(bib)
                if t:
                    rows.append(vault_row(disc, 'QUAL', f['Rank'], bib, f, t['2'], t['Combined Bonus'], t['Total'],
                                          t['Q'], t['Rank']))
                else:
                    rows.append(vault_row(disc, 'QUAL', f['Rank'], bib, f))
            out.csv(f'{PREFIX[disc]}-SCORES-C1-VT.csv', common.score_header(True, True), rows)
            results[('QUAL', 'VT')] = {r['Bib']: (r['Qualification Rank'], r['Total']) for r in rows if r['Qualification Rank']}
            f_rows = [vault_row(disc, 'EVENT', t['Rank'], t['Bib'], t['1'], t['2'], t['Combined Bonus'], t['Total'])
                      for t in final[app]]
            out.csv(f'{PREFIX[disc]}-SCORES-C3-VT.csv', common.score_header(True, False), f_rows)
        else:
            rows = []
            for t in qual[app]:
                row = meta(disc, 'QUAL', app, t['Rank'], t['Bib'])
                row.update(routine_cols(t))
                row['Qualification'], row['Qualification Rank'] = t['Q'], t['Rank']
                rows.append(row)
            out.csv(f'{PREFIX[disc]}-SCORES-C1-{app}.csv', common.score_header(False, True), rows)
            results[('QUAL', app)] = {r['Bib']: (r['Rank'], r['Total']) for r in rows}
            f_rows = []
            for t in final[app]:
                row = meta(disc, 'EVENT', app, t['Rank'], t['Bib'])
                row.update(routine_cols(t))
                f_rows.append(row)
            out.csv(f'{PREFIX[disc]}-SCORES-C3-{app}.csv', common.score_header(False, False), f_rows)
        results[('EVENT', app)] = {r['Bib']: (r['Rank'], r['Total']) for r in f_rows}
        check_qualifiers(disc, app, rows, qualifiers[app])
        check_final(disc, app, rows, f_rows, starts[app])
        podiums[app] = podium(f_rows)
    check_tie_breaks(disc, results)
    judges(disc)
    t_rows = summary_team(disc, teams)
    a_rows = summary_aa(disc, aa)
    podiums['TEAM'] = podium(t_rows, team=True)
    podiums['AA'] = podium(a_rows)
    check_medallists(disc, podiums)
    competed = {r for rows in results.values() for r in rows} | set(fv)
    print(f'  {disc}: {len(competed & set(NAMES[disc]))} of {len(NAMES[disc])} entries have results; '
          f'none: {sorted(set(NAMES[disc]) - competed)}')
    out.team_roles(PREFIX[disc], {t['NOC']: [x['Bib'] for x in t['members']] for t in teams},
                   up=5, count=TEAM_COUNTING)
    out.manifest(PREFIX[disc], EVENTS[PREFIX[disc]])

for disc in ('MAG', 'WAG'):
    run(disc)
out.corrections.finish()
checks.finish()
