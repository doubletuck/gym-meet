"""Shared helpers for the per-meet results parsers in this folder.

Each meet gets its own `parse_<year>_<event>.py` (source layouts differ too much to share a
parser), but they all write the same CSV standard (docs/import-file-model.md) and run the
same kinds of checks (docs/instructions-results-parsing.md §3). Those parts live here.

Parsers run with `python3 -I`, which leaves the script's folder off sys.path, so import this as:

    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import common
"""
import collections, csv, html, json, os, re, subprocess, sys
from decimal import Decimal

# ---------------------------------------------------------------- sources
def pdf_pages(path):
    """`pdftotext -layout` output split into physical pages (index 0 = page 1)."""
    return subprocess.run(['pdftotext', '-layout', path, '-'], check=True, capture_output=True,
                          text=True).stdout.split('\f')

def italic_words(path, pages):
    """The words of `pages` (indexes into `pdf_pages`) in reading order, as (word, whether it is in italics)."""
    found = []
    for page in pages:
        xml = subprocess.run(['pdftohtml', '-xml', '-i', '-hidden', '-stdout', '-f', str(page + 1), '-l', str(page + 1),
                              path], check=True, capture_output=True, text=True).stdout
        words = []
        for top, left, text in re.findall(r'<text top="(-?\d+)" left="(-?\d+)"[^>]*>(.*?)</text>', xml):
            italic = False
            for part in re.split(r'(<[^>]+>)', text):
                if part.startswith('<'):
                    italic = {'<i>': True, '</i>': False}.get(part, italic)
                else:
                    words += [(int(top), int(left), w, italic) for w in html.unescape(part).split()]
        found += reading_order(words, 3)
    return found

def struck_words(path, pages):
    """The words of `pages` in reading order, as (word, whether a line is drawn through its middle)."""
    found = []
    for page in pages:
        only = ['-f', str(page + 1), '-l', str(page + 1)]
        svg = subprocess.run(['pdftocairo', '-svg', *only, path, '-'], check=True, capture_output=True, text=True).stdout
        # A strike is a thin filled box: `M x y L x2 y L x2 y2 L x y2 Z`
        boxes = [tuple(map(float, b)) for b in re.findall(
            r'd="M ([\d.]+) ([\d.]+) L ([\d.]+) [\d.]+ L [\d.]+ ([\d.]+) L [\d.]+ [\d.]+ Z', svg)]
        boxes = [(x, (y + y2) / 2, x2) for x, y, x2, y2 in boxes if abs(y2 - y) < 2]
        bbox = subprocess.run(['pdftotext', '-bbox', *only, path, '-'], check=True, capture_output=True, text=True).stdout
        words = []
        for x, y, x2, y2, word in re.findall(
                r'<word xMin="([\d.]+)" yMin="([\d.]+)" xMax="([\d.]+)" yMax="([\d.]+)">(.*?)</word>', bbox):
            x, y, x2, y2 = map(float, (x, y, x2, y2))
            quarter = (y2 - y) / 4
            struck = any(b <= x + 1 and c >= x2 - 1 and y + quarter < mid < y2 - quarter for b, mid, c in boxes)
            words.append((y, x, html.unescape(word), struck))
        found += reading_order(words, 2)
    return found

def reading_order(words, tolerance):
    """[(top, left, word, mark)] as [(word, mark)], line by line: tops within `tolerance` of a line's first are on it."""
    lines, start = [], None
    for w in sorted(words, key=lambda w: w[0]):
        if start is None or w[0] - start > tolerance:
            lines.append([])
            start = w[0]
        lines[-1].append(w)
    return [(word, mark) for line in lines for _, _, word, mark in sorted(line, key=lambda w: w[1])]

def counting_scores(words, routines):
    """The scores a team report counts, {(apparatus, bib)}, for `Output.team_roles`'s `marked`. `words` are the report's,
    each with whether it carries the mark of a discarded score (`italic_words`, `struck_words`); `routines` are its
    members' scores in the order printed, [(apparatus, bib, score as printed)]."""
    counting, words = set(), iter(words)
    for apparatus, bib, score in routines:
        discarded = next((mark for word, mark in words if word == score), None)
        if discarded is None:
            raise SystemExit(f'team report: {apparatus} {score} of bib {bib} not found in its place on the page')
        if not discarded:
            counting.add((apparatus, bib))
    return counting

def read_events(out_dir, event_prefix):
    """Rows of `<event_prefix>-EVENT.csv`, keyed by their Prefix column."""
    with open(os.path.join(out_dir, f'{event_prefix}-EVENT.csv'), encoding='utf-8') as f:
        return {r['Prefix']: r for r in csv.DictReader(f)}

# ---------------------------------------------------------------- values
def D(s):
    """A printed score as a Decimal; blank counts as zero."""
    return Decimal(s) if s else Decimal(0)

def rank_number(v):
    """Tie markers vary by source (1T, 45=, 2*); the stored rank is the number alone."""
    return re.sub(r'[T=*]$', '', v)

# ---------------------------------------------------------------- names
PARTICLES = {'Mc', 'van', 'der', 'den', 'de', 'le', 'la', 'du', 'da', 'di', 'von', 'dos', 'del'}

def surname_word(w):
    return re.fullmatch(r"(Mc|Mac)?[^a-z]*[A-Z][^a-z]*", w) is not None

def split_surname_first(name):
    """'SURNAME Given' (FIG results books) -> (surname, given). The surname is the leading run of
    upper-case words, including lowercase particles (`van POL`) and `McDONALD`-style prefixes."""
    words = name.split(' ')
    i = 0
    while i < len(words) and (surname_word(words[i]) or words[i] in PARTICLES):
        i += 1
    return ' '.join(words[:i]), ' '.join(words[i:])

def split_given_first(name):
    """'Given SURNAME' (organizer books) -> (surname, given). The surname is the trailing run of
    upper-case words (`Kilan VAN DER AA`)."""
    words = name.split(' ')
    i = len(words)
    while i > 0 and surname_word(words[i - 1]):
        i -= 1
    return ' '.join(words[i:]), ' '.join(words[:i])

# ---------------------------------------------------------------- column sets (docs/import-file-model.md)
# The competition code written for each of a book's reports, by the name the books give them:
# Competition I (qualification), the all-around final, the apparatus finals, the team final. A meet
# whose only competition is Competition I (Oceania, US Championships) writes C1 for it whatever
# its book calls it.
COMPETITION = {'QUAL': 'C1', 'AA': 'C2', 'EVENT': 'C3', 'TEAM': 'C4'}

SCORE_META = ['Event Name', 'Discipline', 'Age Category', 'Competition Start Date', 'Competition', 'Part',
              'Apparatus', 'Rank', 'Bib', 'Name', 'NOC Code']
ROUTINE = ['Status', 'D', 'E', 'B', 'Penalty', 'SJ Penalty', 'Total']
VAULT = [f'{c}{n}' for n in (1, 2) for c in ROUTINE] + ['Combined Bonus', 'Total']
QUALIFICATION = ['Qualification', 'Qualification Rank']
# A SCORES file's rank columns, each with the column that states the basis of the ranking it gives
RANK_BASIS = {'Rank': 'Rank Basis', 'Qualification Rank': 'Qualification Rank Basis'}
PARTICIPANTS = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Order', 'NOC Code', 'Bib Number',
                'FIG License', 'Name', 'Surname', 'Given Name', 'Birth Year', 'Birth Date']
JUDGES = ['Event Name', 'Discipline', 'Age Category', 'Event Start Date', 'Competition', 'Apparatus', 'Function',
          'Name', 'Surname', 'Given Name', 'NOC Code']
APPARATUS = {'MAG': ['FX', 'PH', 'SR', 'VT', 'PB', 'HB'], 'WAG': ['FX', 'BB', 'UB', 'VT'],
             # A mixed team's apparatus, each named with its discipline (both have floor)
             'MIX': ['MAG FX', 'MAG PB', 'MAG HB', 'WAG UB', 'WAG BB', 'WAG FX']}
# A ranking's format column in EVENT.csv, by what it ranks (an apparatus code: the apparatus titles)
FORMAT_COLUMNS = {'TEAM': 'Team Format', 'AA': 'AA Format'}

def with_round(header):
    """A header with `Round` after `Competition`: a competition held in elimination rounds (the Youth
    Olympic Games' mixed team final)."""
    i = header.index('Competition') + 1
    return header[:i] + ['Round'] + header[i:]

def with_match(header, name=False):
    """A header with `Match` after `Part`: a competition held as contests side by side (the 2026 DTB Mixed
    Cup's gold and bronze finals). With `name` (SCORES only), `Competition Name` follows it: the name the
    book prints for the competition ("Gold Final")."""
    i = header.index('Part') + 1
    return header[:i] + ['Match'] + (['Competition Name'] if name else []) + header[i:]

def with_team(header):
    """A PARTICIPANTS header with `Team` after `NOC Code`: a book that lists each team's members, so that one
    who never competes is on the team too (mixed-teams.md §4.3)."""
    i = header.index('NOC Code') + 1
    return header[:i] + ['Team'] + header[i:]

def with_rotation(header):
    """A SCORES header with `Rotation` after `Apparatus`: a competition held in rotations that the book gives
    each routine's (the 2026 DTB Mixed Cup and Swiss Cup qualifications)."""
    i = header.index('Apparatus') + 1
    return header[:i] + ['Rotation'] + header[i:]

# A team ranking's columns for where each team marked Q goes on to: a `Round` and a `Match` of C4
NEXT = ['Next Round', 'Next Match']

def mixed_judges_header():
    """JUDGES header for a mixed slice: `Round` (blank: every round), and `Panel`, the discipline of the
    panel the judge sat on, since both disciplines have a floor panel."""
    header = with_round(JUDGES)
    return header[:header.index('Apparatus')] + ['Panel'] + header[header.index('Apparatus'):]

def score_header(vault, qual, combined_sj_penalty=False, team_role=False, rounds=False,
                 counted_score=False):
    """SCORES-* header: single-routine or two-attempt vault shape, with or without qualification columns.
    The vault shape's optional `Combined SJ Penalty` follows `Combined Bonus`; the optional `Team Role`
    comes next to last, and `counted_score` adds `Counted Score` after it (what a counting score added to
    its team's total where that isn't its routine score: the 2026 Swiss Cup's doubled score and two-vault
    averages); `rounds` adds `Round`."""
    cols = VAULT if vault else ROUTINE
    if vault and combined_sj_penalty:
        cols = VAULT[:-1] + ['Combined SJ Penalty', 'Total']
    header = SCORE_META + cols + (QUALIFICATION if qual else []) + (['Team Role'] if team_role else []) + \
        (['Counted Score'] if counted_score else [])
    return with_round(header) if rounds else header


def noc_limited_ranks(rows, limit=2):
    """The places when at most `limit` athletes per country count, from the printed order of a list that ranks
    everyone. Use it to check a published final ranking that leaves the others out, and to find the medallists
    (`with_awards_limit`); never to replace printed ranks (mag-wag-meets.md §3.5). Returns {bib: rank, or '' for an athlete left out}. Places run on
    among those counted; a printed tie stays a tie."""
    ordered = sorted((r for r in rows if r['Rank']), key=lambda r: int(r['Rank']))
    placed, per_noc, ranks = [], collections.Counter(), {}
    for r in ordered:
        per_noc[r['NOC Code']] += 1
        if per_noc[r['NOC Code']] > limit:
            ranks[r['Bib']] = ''
            continue
        placed.append(r)
        ranks[r['Bib']] = str(1 + sum(1 for p in placed if int(p['Rank']) < int(r['Rank'])))
    return ranks

MEDALS = {'1': 'GOLD', '2': 'SILVER', '3': 'BRONZE'}

def medals_of(rows):
    """The medals of a final ranking's rows, {bib: 'GOLD', 'SILVER', 'BRONZE' or ''}: the `Medal` column where the
    rows have one, otherwise the first three ranks, as the importer gives them."""
    return {r['Bib']: r['Medal'] if 'Medal' in r else MEDALS.get(r['Rank'], '') for r in rows}

def with_awards_limit(header, rows, limit=2):
    """A final ranking whose awards, not its ranks, are limited to `limit` athletes per country (mag-wag-meets.md
    §3.5): every rank stays as printed, and the medals go to the first three athletes within the limit, so a third
    compatriot ranked 3rd has none and the next athlete takes the bronze. Returns the header, with `Medal` after
    `Rank` (and `Rank Status`) and filled on every row where the medals aren't simply the first three ranks';
    elsewhere the header as it is, since the importer gives those medals itself. Call it on the ranks as written:
    a correction that moves a rank among the medals has to be applied first."""
    limited = noc_limited_ranks(rows, limit)
    medals = {r['Bib']: MEDALS.get(limited.get(r['Bib'], ''), '') for r in rows}
    if medals == medals_of(rows):
        return list(header)
    for r in rows:
        r['Medal'] = medals[r['Bib']]
    i = header.index('Rank Status' if 'Rank Status' in header else 'Rank') + 1
    return list(header[:i]) + ['Medal'] + list(header[i:])

# ---------------------------------------------------------------- corrections
CORRECTIONS = ['File', 'Key', 'Field', 'Printed', 'Corrected', 'Category', 'Source', 'Note']

def team_key(row):
    """The team a team ranking row ranks: its `Team` where the file names teams (two teams of one NOC, the
    2026 International Gymnix's `CAN 1` and `CAN 2`), else its NOC."""
    return row.get('Team') or row['NOC Code']

def row_key(name, row):
    """How a CORRECTIONS row names the row it corrects: the bib, a team ranking's team (`team_key`), or a judge's
    `Competition Apparatus Function` (apparatus `-` when blank; a mixed team's with its `Panel` before it). A judge correction can instead name
    the judge as printed, for every row with that name. A judge of one round of a competition held in
    rounds has the round after the competition (`C4 2 WAG FX E2`). A team ranking file holding a team in
    several competitions (the 2026 Swiss Cup's qualifying rankings of Competition I and of rounds 1 and 2)
    names the row by competition, round and team where the team alone matches more than one: see
    `round_key`."""
    if 'JUDGES' in name:
        rnd = f'{row["Round"]} ' if row.get('Round') else ''
        panel = f'{row["Panel"]} ' if row.get('Panel') else ''
        return f'{row["Competition"]} {rnd}{panel}{row["Apparatus"] or "-"} {row["Function"]}'
    return row.get('Bib') or row.get('Bib Number') or team_key(row)

def round_key(row):
    """A team ranking row's key with its competition and round (`C4 1 GER`), for a file that ranks the team
    more than once (`row_key`)."""
    rnd = f' {row["Round"]}' if row.get('Round') else ''
    return f'{row["Competition"]}{rnd} {team_key(row)}'

class Corrections:
    """`<event>-CORRECTIONS.csv`: the values written differently from the results book, and why
    (docs/import-file-model.md). Applied as each file is written; a correction whose printed value
    isn't the row's, or that never applies, is an error, so the log can't drift from the files.
    A folder's parsers share the file; each takes the rows for the prefixes it writes (`MAG-SR`, …)."""

    def __init__(self, out_dir, event_prefix, scopes, err):
        self.prefix, self.err = event_prefix, err
        path = os.path.join(out_dir, f'{event_prefix}-CORRECTIONS.csv')
        self.rows = []
        if os.path.exists(path):
            with open(path, encoding='utf-8') as f:
                reader = csv.DictReader(f)
                if reader.fieldnames != CORRECTIONS:
                    raise SystemExit(f'{path}: header {reader.fieldnames} != {CORRECTIONS}')
                self.rows = [dict(r, used=False) for r in reader
                             if any(r['File'].startswith(s + '-') for s in scopes)]

    def apply(self, name, header, rows):
        label = name.removeprefix(self.prefix + '-').removesuffix('.csv')
        # Rows are found by their printed key and name, whatever corrections apply first
        keys = [(row_key(name, r), r.get('Name')) for r in rows]
        for c in self.rows:
            if c['File'] != label:
                continue
            c['used'] = True
            if c['Field'] not in header:
                self.err(f'correction {label} {c["Key"]}: no column {c["Field"]!r}'); continue
            hits = [r for r, (key, _) in zip(rows, keys) if key == c['Key']]
            if not hits and '-RANKING-' in name and 'NOC Code' in header:
                hits = [r for r in rows if round_key(r) == c['Key']]
            if not hits and 'JUDGES' in name:
                # A judge's printed name corrects every panel they sat on
                hits = [r for r, (_, printed) in zip(rows, keys) if printed == c['Key']]
            elif len(hits) > 1:
                hits = []
            if not hits:
                self.err(f'correction {label} {c["Key"]}: no single row matches'); continue
            for hit in hits:
                if str(hit[c['Field']]) != c['Printed']:
                    self.err(f'correction {label} {c["Key"]} {c["Field"]}: printed {c["Printed"]!r}, '
                             f'the row has {hit[c["Field"]]!r}')
                else:
                    hit[c['Field']] = c['Corrected']

    def fields(self, name):
        """The columns of a file that have a correction."""
        label = name.removeprefix(self.prefix + '-').removesuffix('.csv')
        return {c['Field'] for c in self.rows if c['File'] == label}

    def finish(self):
        for c in self.rows:
            if not c['used']:
                self.err(f'correction {c["File"]} {c["Key"]} {c["Field"]}: no such file written')
        if self.rows:
            print(f'{len(self.rows)} corrections applied')

# ---------------------------------------------------------------- output
class Output:
    """Writes CSVs and the IMPORT.json manifest into one event folder, applying any corrections."""

    def __init__(self, out_dir, corrections=None):
        self.dir = out_dir
        self.corrections = corrections
        self.participants = {}  # rows of each PARTICIPANTS file written, by prefix
        self.rankings = set()
        self.idle = {}  # prefix -> {apparatus: bibs}, from idle_members

    def idle_members(self, prefix, bibs, medallists):
        """Team members who are in no results (mag-wag-meets.md §4.1), `{apparatus: bibs}`. Call it after the
        prefix's PARTICIPANTS and before its scores: each Competition I SCORES file then gets a row for them, whose
        status, `DNS`, comes from CORRECTIONS.csv, and `team_roles` counts them as members. `medallists` is
        the text of the book's team medallists pages, which has to name them."""
        entries = {r['Bib Number']: r['Name'] for r in self.participants[prefix]}
        for bib in set().union(*bibs.values()):
            if bib not in entries or entries[bib] not in medallists:
                raise SystemExit(f'{prefix}: bib {bib} {entries.get(bib)} is not a team medallist')
        self.idle[prefix] = bibs

    def idle_rows(self, name, header, rows):
        """The rows that a Competition I SCORES file needs for its idle members."""
        m = re.fullmatch(r'(.+)-SCORES-C1-([A-Z]{2})\.csv', name)
        bibs = self.idle.get(m.group(1), {}).get(m.group(2), []) if m else []
        if not bibs:
            return []
        if clash := {r['Bib'] for r in rows} & set(bibs):
            raise SystemExit(f'{name}: {sorted(clash)} have a result, so they are not idle members')
        entries = {r['Bib Number']: r for r in self.participants[m.group(1)]}
        shared = header[:header.index('Apparatus') + 1]
        return [{**dict.fromkeys(header, ''), **{h: rows[0][h] for h in shared}, 'Bib': b,
                 'Name': entries[b]['Name'], 'NOC Code': entries[b]['NOC Code']} for b in bibs]

    def with_rank_basis(self, name, header, rows):
        """A SCORES header with `ADJUSTED` stated for each ranking that has a corrected rank (mag-wag-meets.md §3.3):
        `Rank Basis` after `Rank` and `Rank Status`, and, on a two-attempt vault, `Qualification Rank Basis` after
        `Qualification Rank`. Elsewhere the two rank columns give one ranking, so `Rank Basis` is enough.
        A file read back and written again (`team_roles`) has the columns already."""
        corrected = self.corrections.fields(name)
        if 'Status1' not in header and 'Qualification Rank' in corrected:
            corrected |= {'Rank'}
        header = list(header)
        for field, basis in RANK_BASIS.items():
            if field not in corrected or basis in header or field == 'Qualification Rank' and 'Status1' not in header:
                continue
            after = 'Rank Status' if field == 'Rank' and 'Rank Status' in header else field
            header.insert(header.index(after) + 1, basis)
            for r in rows:
                r[basis] = 'ADJUSTED'
        return header

    def csv(self, name, header, rows, correct=True):
        if correct:
            idle = self.idle_rows(name, header, rows)
            rows = rows + idle if idle else rows
            if self.corrections:
                self.corrections.apply(name, header, rows)
            for r in idle:
                if r['Status1' if 'Status1' in header else 'Status'] != 'DNS':
                    raise SystemExit(f'{name}: bib {r["Bib"]} is in no results, and no correction says DNS')
        # Whoever applied the corrections: some parsers do it themselves, before their checks
        if self.corrections and '-SCORES-' in name:
            header = self.with_rank_basis(name, header, rows)
        if name.endswith('-PARTICIPANTS.csv'):
            self.participants[name.removesuffix('-PARTICIPANTS.csv')] = rows
        with open(os.path.join(self.dir, name), 'w', newline='', encoding='utf-8') as f:
            w = csv.writer(f, lineterminator='\n')
            w.writerow(header)
            for r in rows:
                missing = [h for h in header if h not in r]
                if missing:
                    raise SystemExit(f'{name}: row missing {missing}: {r}')
                w.writerow([r[h] for h in header])
        print(f'{name}: {len(rows)} rows')

    def ranking(self, prefix, kind, header, rows, event, left_out_from=None, last_round=None,
                rank_basis=None):
        """`<prefix>-RANKING-{QUAL,FINAL}-<kind>.csv` (kind `TEAM`, `AA` or an apparatus code): standings
        whose rows each name the competition they rank (`Competition`, `Part`, and `Match` where the header
        has it: blank ranks every match together). The parser's header has
        neither `Purpose` nor `Rank Status`; they're added here.

        - Purpose follows the event's format (EVENT.csv): a ranking of C1 for a title its own final
          decided is `QUALIFYING`; a split competition's part rows `INFORMATIONAL`; otherwise `FINAL`.
          A final ranking qualifies no one: its `Qualification` column is dropped, an `NR` becoming
          the `NOC_LIMIT` rank status, and any other marker is an error.
        - `left_out_from`: the rows of a qualifying ranking printed over the same routines for a
          title Competition I decided (2026 Asian Championships). Only the final ranking is written,
          with the teams or athletes it leaves out added unranked, as the qualifying ranking has them.
        - `last_round`: for a competition held in elimination rounds, the deciding one; a row of an
          earlier round (its `Round` column) is `QUALIFYING`.
        - `rank_basis`: `ADJUSTED` (ranks of another official source, or written over the printed ones) or `CALCULATED` (no
          source prints the ranking), written on every row as `Rank Basis`; without it the ranks are as printed.
        - A header with `NEXT` says where each team goes on to: in a qualifying ranking every `Q` row, and no
          other, must; a final ranking's columns are dropped.
        - Corrections apply next, then every blank rank gets its Rank Status (`rank_status`)."""
        header = list(header)
        header.insert(header.index('Match' if 'Match' in header else 'Part') + 1, 'Purpose')
        header.insert(header.index('Rank') + 1, 'Rank Status')
        if rank_basis:
            header.insert(header.index('Rank Status') + 1, 'Rank Basis')
            for r in rows:
                r['Rank Basis'] = rank_basis
        title_format = event[FORMAT_COLUMNS.get(kind, 'Apparatus Format')]
        if not title_format:
            raise SystemExit(f'{prefix}: EVENT.csv has no {FORMAT_COLUMNS.get(kind, "Apparatus Format")}')
        for r in rows:
            r['Purpose'] = ('INFORMATIONAL' if r['Part'] else
                            'QUALIFYING' if r['Competition'] == 'C1' and title_format == 'FINAL' else
                            'QUALIFYING' if r.get('Round') and int(r['Round']) < last_round else 'FINAL')
            r.setdefault('Rank Status', '')
        purposes = {r['Purpose'] for r in rows if not r['Part']}
        if len(purposes) != 1:
            raise SystemExit(f'{prefix} {kind}: rows of purposes {sorted(purposes)} in one ranking')
        final = purposes == {'FINAL'}
        name = f'{prefix}-RANKING-{"FINAL" if final else "QUAL"}-{kind}.csv'
        if name in self.rankings:
            raise SystemExit(f'{name}: written twice; a title has one ranking per purpose')
        self.rankings.add(name)
        if left_out_from:
            key = team_key if kind == 'TEAM' else (lambda r: r['Bib'])
            present = {key(r) for r in rows}
            for q in left_out_from:
                if key(q) not in present:
                    rows.append({**{h: q.get(h, '') for h in header}, 'Competition': rows[0]['Competition'],
                                 'Purpose': 'FINAL', 'Rank': '',
                                 'Rank Status': 'NOC_LIMIT' if q.get('Qualification') == 'NR' else ''})
        if self.corrections:
            self.corrections.apply(name, header, rows)
        if final and 'Qualification' in header:
            for r in rows:
                if r['Qualification'] not in ('', 'NR'):
                    raise SystemExit(f'{name}: {r.get("Bib") or team_key(r)} marked {r["Qualification"]} on a '
                                     'final ranking; look at it')
                if r['Qualification'] == 'NR':
                    if r['Rank']:
                        raise SystemExit(f'{name}: {r.get("Bib") or team_key(r)} is ranked and marked NR')
                    r['Rank Status'] = 'NOC_LIMIT'
            header.remove('Qualification')
        if NEXT[0] in header:
            if final:
                header = [h for h in header if h not in NEXT]
            for r in [] if final else rows:
                if (r['Qualification'] == 'Q') != any(r[h] for h in NEXT):
                    raise SystemExit(f'{name}: {team_key(r)} is marked {r["Qualification"]!r}, but goes on to '
                                     f'{[r[h] for h in NEXT]}')
        participants = self.participants_of(prefix)
        for r in rows:
            if not r['Rank'] and not r['Rank Status']:
                r['Rank Status'] = rank_status(r, kind, event['Disciplines'], rows, participants)
                if not r['Rank Status']:
                    raise SystemExit(f'{name}: no rule gives a rank status for {r.get("Bib") or team_key(r)} '
                                     f'{r.get("Name", "")}; look at it')
        self.csv(name, header, rows, correct=False)

    def participants_of(self, prefix):
        """The PARTICIPANTS rows written for the prefix, or the file already in the folder. A mixed slice
        with no entry list of its own has the men's and women's gymnasts (a meet that is only a mixed team,
        the 2026 American Cup, has one)."""
        own = os.path.join(self.dir, f'{prefix}-PARTICIPANTS.csv')
        if '-MIX-' in prefix and prefix not in self.participants and not os.path.exists(own):
            return self.participants_of(prefix.replace('-MIX-', '-MAG-')) + \
                self.participants_of(prefix.replace('-MIX-', '-WAG-'))
        if prefix not in self.participants:
            path = os.path.join(self.dir, f'{prefix}-PARTICIPANTS.csv')
            with open(path, encoding='utf-8') as f:
                self.participants[prefix] = list(csv.DictReader(f))
        return self.participants[prefix]

    def team_roles(self, prefix, members, *, up, count, marked=None, tolerance=Decimal(0)):
        """Adds `Team Role` to the prefix's Competition I SCORES files, from who the book's team report
        lists on each team (`members`: {team: bibs}, the team as `team_key` names it: its NOC, or its
        `Team` where the ranking names teams), so a member none of whose scores counted is on the team
        too. Call it once the prefix's SCORES files and its team ranking of C1 are written. A mixed slice's
        files name the discipline (`SCORES-C1-MAG-FX`), matched to the ranking's `MAG FX Total`.

        `up` and `count` are the meet's format (mag-wag-meets.md §9): how many of a team's gymnasts may
        compete on an apparatus, and how many of their scores count. For each team with a row in that
        ranking, its members' best `count` scores (on vault, the first vault) are `COUNTING`, and all of
        them where it has no more than that, a 0.000 too; the rest are `DROPPED`, a DNS too. Another
        athlete of the team's NOC is `INDIVIDUAL`. Other NOCs' rows stay blank. Where the ranking has a
        `Team` column, the scores get one too, naming each member's team (blank for an individual).

        `marked` is the counting scores as the book marks them, {(apparatus, bib)}, where the parser reads
        them: they settle which of two tied scores counted, and must be the scores worked out. Without it,
        a tie for the last counting place goes to the first row, and is printed for checking.

        Raises if a ranked team has no members, has more than `up` scores on an apparatus, or its counting
        scores don't add up to its printed `<APP> Total` within `tolerance` (a book that adds unrounded
        scores, the 2026 International Gymnix: 0.001)."""
        files = sorted(os.listdir(self.dir))
        team_files = [f for f in files if re.fullmatch(rf'{re.escape(prefix)}-RANKING-(QUAL|FINAL)-TEAM\.csv', f)]
        totals, nocs, named = {}, {}, False  # team -> {apparatus: total}, team -> NOC
        for name in team_files:
            with open(os.path.join(self.dir, name), encoding='utf-8') as f:
                reader = csv.DictReader(f)
                named = named or 'Team' in reader.fieldnames
                for r in reader:
                    if r['Competition'] == 'C1' and not r['Part']:
                        totals[team_key(r)] = {k.removesuffix(' Total'): v for k, v in r.items()
                                               if k.endswith(' Total') and v}
                        nocs[team_key(r)] = r['NOC Code']
        if not totals:
            raise SystemExit(f'{prefix}: no team ranking of C1 to take the team roles from')
        members = {team: set(bibs) for team, bibs in members.items()}
        noc_of = {r['Bib Number']: r['NOC Code'] for r in self.participants.get(prefix, [])}
        for bib in set().union(*self.idle.get(prefix, {}).values()):
            members[noc_of[bib]].add(bib)
        for team in totals:
            if not members.get(team):
                raise SystemExit(f'{prefix}: team {team} is ranked, but no members were given')
        for name in [f for f in files if re.fullmatch(rf'{re.escape(prefix)}-SCORES-C1-((MAG|WAG)-)?[A-Z]{{2}}\.csv', f)]:
            path = os.path.join(self.dir, name)
            with open(path, encoding='utf-8') as f:
                reader = csv.DictReader(f)
                header = [h for h in reader.fieldnames if h not in ('Team', 'Team Role')] + \
                    (['Team'] if named else []) + ['Team Role']
                rows = list(reader)
            discipline = re.search(r'-SCORES-C1-(MAG|WAG)-', name)
            apparatus = (f'{discipline.group(1)} ' if discipline else '') + (rows[0]['Apparatus'] if rows else '')
            score = 'Total1' if 'Total1' in header else 'Total'
            for team, team_totals in totals.items():
                noc = nocs[team]
                on_team = [r for r in rows if r['NOC Code'] == noc and r['Bib'] in members[team]]
                ranked = sorted((r for r in on_team if r[score]),
                                key=lambda r: (-D(r[score]), (apparatus, r['Bib']) not in (marked or ())))
                if len(ranked) > up:
                    raise SystemExit(f'{name}: {team} has {len(ranked)} team scores, but {up} may be up')
                target = team_totals.get(apparatus)
                best = ranked[:count] if target is not None else []
                total = sum((D(r[score]) for r in best), Decimal(0))
                if target is not None and abs(total - D(target)) > tolerance:
                    raise SystemExit(f'{name}: {team} best {count} team scores make {total}, not {target}')
                if marked is not None and {r['Bib'] for r in best} != {b for a, b in marked if a == apparatus} \
                        & {r['Bib'] for r in on_team}:
                    raise SystemExit(f'{name}: {team} counting scores are not the ones the book marks')
                if marked is None and best and len(ranked) > count and ranked[count][score] == best[-1][score]:
                    tied = [f"{r['Bib']} {r['Name']}" for r in ranked if r[score] == best[-1][score]]
                    print(f"  {name}: {team} tie for the last counting score, {best[-1][score]}: {', '.join(tied)}")
                counting = {id(r) for r in best}
                on_nocs_teams = set().union(*(members[t] for t in totals if nocs[t] == noc))
                for r in rows:
                    if r['NOC Code'] == noc and r['Bib'] in members[team]:
                        r['Team Role'] = 'COUNTING' if id(r) in counting else 'DROPPED'
                        r['Team'] = team
                    elif r['NOC Code'] == noc and r['Bib'] not in on_nocs_teams:
                        r['Team Role'], r['Team'] = 'INDIVIDUAL', ''
            for r in rows:
                r.setdefault('Team Role', '')
                r.setdefault('Team', '')
            self.csv(name, header, rows, correct=False)

    def manifest(self, prefix, event):
        """`<prefix>-IMPORT.json`: the EVENT.csv row, its formats included, plus every file written for
        this prefix."""
        files = sorted(os.listdir(self.dir))
        formats = {key: event.get(column, '') for key, column in
                   (('teamFormat', 'Team Format'), ('aaFormat', 'AA Format'), ('apparatusFormat', 'Apparatus Format'))}
        if not all(formats.values()):
            raise SystemExit(f'{prefix}: EVENT.csv needs Team Format, AA Format and Apparatus Format')
        # An optional Slug names the event's address, shared by a meet's divisions; an optional Event Title
        # names the meet where its divisions have titles of their own
        slug = {'slug': event['Slug']} if event.get('Slug') else {}
        rules = {'rules': event['Rules']} if event.get('Rules') else {}
        event_title = {'eventTitle': event['Event Title']} if event.get('Event Title') else {}
        manifest = {
            'event': {**slug, **event_title, 'title': event['Title'], 'shortName': event['Short Name'],
                      'disciplines': event['Disciplines'],
                      'ageCategory': event['Age Category'], 'level': event['Level'],
                      'startDate': event['Start Date'], 'endDate': event['End Date'], 'city': event['City'],
                      'country': event['Country'], 'figEventNumber': event['FIG Event Number'],
                      'venue': event['Venue'], 'apparatusSuppliers': event['Apparatus Suppliers'], **formats, **rules},
            'participants': [f for f in files if f.startswith(prefix + '-PARTICIPANTS')],
            'judges': [f for f in files if f.startswith(prefix + '-JUDGES')],
            'scores': [f for f in files if f.startswith(prefix + '-SCORES-')],
            'rankings': [f for f in files if f.startswith(prefix + '-RANKING-')],
        }
        with open(os.path.join(self.dir, f'{prefix}-IMPORT.json'), 'w') as f:
            json.dump(manifest, f, indent=4, separators=(',', ' : '))
            f.write('\n')


def rank_status(row, kind, discipline, rows, participants):
    """Why a ranking row has no rank (import-file-model.md, Rank Status), by rule, in order:

    - an hors concours entry (`Entry Status`; a team all of whose entries are): `HORS_CONCOURS`;
    - a partial all-around, an entry who started no apparatus included, or a team missing an
      apparatus total: `INCOMPLETE`;
    - a split competition's part row: `UNPLACED` (US Championships print no day-2 places);
    - in a final ranking, an athlete outside its printed places: `NOC_LIMIT` when two compatriots
      are ranked and the total beats the lowest ranked total (the two-per-country limit cost a
      place), otherwise `UNPLACED`; a team outside them: `UNPLACED`.

    None where no rule applies (a full all-around unranked in a qualifying ranking)."""
    hors_concours = {p['Bib Number'] for p in participants if p.get('Entry Status') == 'HORS_CONCOURS'}
    entries = collections.defaultdict(set)
    for p in participants:
        entries[p['NOC Code']].add(p['Bib Number'])
    hors_concours_nocs = {noc for noc, bibs in entries.items() if noc and bibs and bibs <= hors_concours}
    if kind == 'TEAM' and row['NOC Code'] in hors_concours_nocs or row.get('Bib') in hors_concours:
        return 'HORS_CONCOURS'
    totals = [row.get(a + ' Total', '') for a in APPARATUS[discipline]] if kind in ('TEAM', 'AA') else []
    # A split competition's combined row prints a total but no apparatus totals
    if totals and not all(totals) and (any(totals) or not row['Total']):
        return 'INCOMPLETE'
    if row['Part']:
        return 'UNPLACED'
    if row['Purpose'] != 'FINAL':
        return None
    if kind == 'AA':
        ranked = [r for r in rows if r['Rank']]
        lowest = min((D(r['Total']) for r in ranked if r['Total']), default=None)
        compatriots = sum(1 for r in ranked if r['NOC Code'] == row['NOC Code'])
        if compatriots >= 2 and lowest is not None and row['Total'] and D(row['Total']) > lowest:
            return 'NOC_LIMIT'
    return 'UNPLACED'

# ---------------------------------------------------------------- checks
class Checks:
    """Collects check failures; `finish()` prints them and exits non-zero if there were any."""

    def __init__(self):
        self.errors = []

    def err(self, msg):
        self.errors.append(msg)

    def check_sum(self, ctx, total, *parts):
        """Routine components (D, E, bonus, penalty, …) must add up to the printed score."""
        if sum((D(p) for p in parts), Decimal(0)) != D(total):
            self.err(f'{ctx}: {" + ".join(p or "0" for p in parts)} != {total}')

    def check_vault_average(self, ctx, first, second, combined_bonus, published, tolerance=None):
        """A two-vault result is the average of the attempts, truncated to 3 decimals, plus any
        combined bonus. With `tolerance`, within that of the average either way: a book that averages
        the unrounded scores (the 2026 International Gymnix) can differ from the printed ones' by 0.001."""
        avg = (D(first) + D(second)) / 2 + D(combined_bonus)
        if tolerance is not None:
            if abs(avg - D(published)) > tolerance:
                self.err(f'{ctx}: average {avg} != published {published}')
        elif not Decimal(0) <= avg - D(published) < Decimal('0.001'):
            self.err(f'{ctx}: average {avg} != published {published}')

    def check_rank_order(self, ctx, rows):
        """Ranked rows: ranks never decrease, totals never increase, tied ranks have equal totals."""
        ranked = [r for r in rows if r['Rank']]
        for a, b in zip(ranked, ranked[1:]):
            if int(b['Rank']) < int(a['Rank']) or D(b['Total']) > D(a['Total']):
                self.err(f'{ctx}: rank order broken at bib {b["Bib"]}')
            if int(b['Rank']) == int(a['Rank']) and D(b['Total']) != D(a['Total']):
                self.err(f'{ctx}: tied rank with different totals at bib {b["Bib"]}')

    def finish(self):
        print(f'\n{len(self.errors)} errors')
        for e in self.errors:
            print(' ', e)
        sys.exit(1 if self.errors else 0)
