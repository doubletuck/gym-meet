#!/usr/bin/env python3
"""Keep a local copy of World Gymnastics (FIG) judges, and check results books' judges against it.

    python3 -I fig_judges.py sync   [--discipline MAG] [--max-age 30]
    python3 -I fig_judges.py search --lastname RODRIGUEZ [--given Francisco] [--country CHI]
                                    [--id 3941] [--discipline MAG] [--online]
    python3 -I fig_judges.py check  data/2026/2026-SOUTH-AMERICAN-GAMES [--refresh] [--rows]

`sync` downloads every MAG and WAG judge FIG lists (one request per discipline) and merges them
into `data/judges/FIG-JUDGES.csv`, one row per FIG id and discipline: a judge holding both
brevets has one id, listed under each discipline with its own category. A row FIG no longer
lists is kept; `Last Seen` shows when FIG last listed it. Without `--max-age` it always
downloads; with it, only a discipline last synced longer ago.

`search` looks judges up in that file, or with `--online` asks FIG (and merges what it returns).

`check` compares JUDGES.csv files (a file, or every one under a folder) with the reference files:
FIG-JUDGES.csv and the hand-curated data/judges/JUDGES.csv. Each official, by name and NOC as
printed, is settled by a JUDGES.csv row, or by the one FIG judge of that name and NOC. For the
rest it suggests the FIG judges of that NOC listed under another form of the name (shorter or
longer, spaced differently, a compound surname cut or extended: "RODRIGUEZ Francisco" for
"RODRIGUEZ SILVA Francisco"), or else points out similar names (a misspelling) and the same
name under another NOC. `--rows` prints the officials with one such suggestion as JUDGES.csv
rows, to review and add. It changes nothing: a name the book has wrong is corrected through
the meet's CORRECTIONS.csv, and an official is tied to a FIG judge, or recorded as not one,
in JUDGES.csv. It syncs first when the copy is older than 30 days, or with `--refresh`.

See backend/docs/results-sourcing.md.
"""
import argparse, csv, difflib, glob, json, os, sys, urllib.parse, urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from fig_events import REPO, SITE, USER_AGENT, write_csv
from fig_athletes import last_synced, name_key, read_rows, same_country, same_name, stale, today

DISCIPLINES = ['MAG', 'WAG']
JUDGES_DIR = os.path.join(REPO, 'data', 'judges')
FIG_JUDGES = os.path.join(JUDGES_DIR, 'FIG-JUDGES.csv')
JUDGES = os.path.join(JUDGES_DIR, 'JUDGES.csv')
FIG_COLUMNS = ['FIG Judge ID', 'Discipline', 'Category', 'Surname', 'Given Name', 'NOC Code', 'Birth Date',
               'Gender', 'First Seen', 'Last Seen']
JUDGES_COLUMNS = ['NOC Code', 'Surname', 'Given Name', 'FIG Judge ID', 'Source', 'Note']
# FIG record field -> FIG-JUDGES.csv column (First Seen and Last Seen are ours)
FIG_FIELDS = {'idfig': 'FIG Judge ID', 'discipline': 'Discipline', 'category': 'Category',
              'preferredlastname': 'Surname', 'preferredfirstname': 'Given Name', 'country': 'NOC Code',
              'birth': 'Birth Date', 'gender': 'Gender'}
MAX_AGE_DAYS = 30
SIMILAR = 0.85  # how alike two names must be for check to point one out
# NOC codes some books credit judges to that are not a federation: European Gymnastics' judges at its championships.
# FIG lists them under their own federation, whichever it is.
BODIES = {'EG'}

# ---------------------------------------------------------------- FIG site
def search_judges(discipline='', country='', id='', category='', lastname=''):
    """FIG's judge search, as its judges page calls it. Every criterion may be empty."""
    params = {'function': 'search', 'discipline': discipline, 'country': country, 'id': id,
              'category': category, 'lastname': lastname}
    url = SITE + '/api/judges.php?' + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers={
        'User-Agent': USER_AGENT, 'Accept': 'application/json', 'X-Requested-With': 'XMLHttpRequest',
        'Referer': SITE + '/site/judges/jud_view.php'})
    with urllib.request.urlopen(req, timeout=120) as resp:
        body = resp.read()
    return parse_records(body)

def parse_records(body):
    try:
        records = json.loads(body)
    except ValueError:
        records = None
    if not isinstance(records, list) or not all(isinstance(r, dict) and FIG_FIELDS.keys() <= r.keys()
                                                for r in records):
        sys.exit('FIG judge search returned something other than a list of judges; '
                 'the endpoint (/api/judges.php?function=search) may have changed')
    return records

# ---------------------------------------------------------------- the reference files
def key(row):
    return row['FIG Judge ID'], row['Discipline']

def write_fig_judges(rows, path=FIG_JUDGES):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    rows.sort(key=lambda r: (name_key(r['Surname']), name_key(r['Given Name']),
                             int(r['FIG Judge ID']) if r['FIG Judge ID'].isdigit() else 0, r['FIG Judge ID'],
                             r['Discipline']))
    write_csv(path, FIG_COLUMNS, rows)

def merge(rows, records, seen):
    """Merges FIG records into FIG-JUDGES.csv rows by id and discipline; returns (added, changed) rows."""
    by_key = {key(r): r for r in rows}
    added, changed = [], []
    for record in records:
        values = {column: str(record[field] or '').strip() for field, column in FIG_FIELDS.items()}
        row = by_key.get(key(values))
        if row is None:
            row = {**values, 'First Seen': seen, 'Last Seen': seen}
            by_key[key(values)] = row
            rows.append(row)
            added.append(row)
            continue
        if any(row.get(c) != v for c, v in values.items()):
            changed.append((dict(row), row))
        row.update(values)
        row['Last Seen'] = max(row.get('Last Seen', ''), seen)
    return added, changed

def sync(disciplines=DISCIPLINES, max_age=None, path=FIG_JUDGES, quiet=False):
    rows = read_rows(path)
    for discipline in disciplines:
        if max_age is not None and not stale(rows, discipline, max_age):
            if not quiet:
                print(f'{discipline}: synced {last_synced(rows, discipline)}, within {max_age} days; not downloaded')
            continue
        before = {r['FIG Judge ID'] for r in rows if r['Discipline'] == discipline}
        records = [r for r in search_judges(discipline=discipline) if r['discipline'] == discipline]
        if not records:
            sys.exit(f'FIG returned no {discipline} judges; nothing merged')
        added, changed = merge(rows, records, today())
        gone = sorted(before - {str(r['idfig']).strip() for r in records})
        print(f'{discipline}: {len(records)} judges; {len(added)} new, {len(changed)} changed, '
              f'{len(gone)} no longer listed')
        for old, new in changed:
            diffs = ', '.join(f'{c} {old.get(c)!r} -> {new[c]!r}' for c in FIG_COLUMNS
                              if c not in ('First Seen', 'Last Seen') and old.get(c) != new[c])
            print(f'  changed {new["FIG Judge ID"]} {new["Surname"]} {new["Given Name"]}: {diffs}')
        write_fig_judges(rows, path)
    return rows

def fresh_rows(refresh, path=FIG_JUDGES):
    return sync(max_age=-1 if refresh else MAX_AGE_DAYS, path=path, quiet=True)

# ---------------------------------------------------------------- matching
def given_agrees(printed, fig):
    """Whether two given names can be one person's: the same first name, or one's names all in the other's
    ("Shirley" for "Shirley Dawn", "Pravin Ramchandra" for "Pravin")."""
    printed, fig = name_key(printed).split(), name_key(fig).split()
    return bool(printed and fig) and (printed[0] == fig[0] or set(printed) <= set(fig) or set(fig) <= set(printed))

def same_judge_country(noc, fig_noc):
    return noc in BODIES or same_country(noc, fig_noc)

def surnames_agree(surname, given, fig_surname, fig_given):
    """Whether one surname is part of the other, a compound one cut or extended ("RODRIGUEZ" for
    "RODRIGUEZ SILVA", "PEREZ ARIAS" for "PEREZ", "CORDEIRO ANDRADE" for "ANDRADE"), and the given names agree.
    Looser than same_name, so check turns to it only when no name is another form of the printed one."""
    words, fig_words = set(name_key(surname).split()), set(name_key(fig_surname).split())
    return bool(words and fig_words) and (words <= fig_words or fig_words <= words) and given_agrees(given, fig_given)

def similar(surname, given, fig_surname, fig_given):
    """Whether two names differ by a letter or two: a misspelling ("CORBITT Jonatan", "GONZALES"), or
    another transliteration ("AL BOUAINAIN")."""
    return difflib.SequenceMatcher(None, name_key(f'{surname} {given}'),
                                   name_key(f'{fig_surname} {fig_given}')).ratio() >= SIMILAR

class Judge:
    """One FIG judge: their FIG-JUDGES.csv rows, one per discipline."""

    def __init__(self, rows):
        self.rows = rows
        last = max(rows, key=lambda r: r['Last Seen'])
        self.id, self.surname, self.given, self.noc = (last['FIG Judge ID'], last['Surname'], last['Given Name'],
                                                       last['NOC Code'])

    def brevets(self):
        return ', '.join(f'{r["Discipline"]} cat. {r["Category"]}' for r in sorted(self.rows, key=lambda r: r['Discipline']))

    def __str__(self):
        return f'{self.id} {self.surname} {self.given} ({self.noc}, {self.brevets()})'

class Reference:
    """FIG-JUDGES.csv and JUDGES.csv, indexed by id, by name and by NOC."""

    def __init__(self, fig_rows, judges_rows):
        rows_by_id = {}
        for r in fig_rows:
            rows_by_id.setdefault(r['FIG Judge ID'], []).append(r)
        self.by_id = {i: Judge(rows) for i, rows in rows_by_id.items()}
        self.by_name = {}
        for j in self.by_id.values():
            self.by_name.setdefault((name_key(j.surname), name_key(j.given)), []).append(j)
        self.hand = {(r['NOC Code'], name_key(r['Surname']), name_key(r['Given Name'])): r for r in judges_rows}

    def compare(self, surname, given, noc):
        """What the reference files say of an official printed with this name and NOC: a list of issues,
        empty when they settle who it is."""
        hand = self.hand.get((noc, name_key(surname), name_key(given)))
        if hand is not None:
            fig_id = hand.get('FIG Judge ID', '').strip()
            if fig_id and fig_id not in self.by_id:
                return [f'JUDGES.csv gives FIG judge {fig_id}, which FIG-JUDGES.csv lacks']
            return []
        named = self.by_name.get((name_key(surname), name_key(given)), [])
        if not noc:
            if len(named) == 1:
                return []
            if named:
                return ['no NOC printed; FIG lists several judges of this name: ' + listed(named)]
            return ['no NOC printed, and FIG lists no judge of this name']
        same = [j for j in named if same_judge_country(noc, j.noc)]
        if len(same) == 1:
            return []
        if same:
            return ['FIG lists several judges of this name and NOC: ' + listed(same)]
        like = self.like(surname, given, noc)
        if like:
            return ['FIG lists ' + listed(like)]
        issues = ['FIG lists no judge of this name and NOC']
        alike = [j for j in self.of_country(noc) if similar(surname, given, j.surname, j.given)]
        if alike:
            issues.append('a similar name: ' + listed(alike))
        if named:
            issues.append('this name under another NOC: ' + listed(named))
        return issues

    def of_country(self, noc):
        return [j for j in self.by_id.values() if same_judge_country(noc, j.noc)]

    def like(self, surname, given, noc):
        """FIG's judges of this NOC whose name another form of the printed one is ("NGUYEN MINH Tuan",
        "ABDULHADI Farah Ann"), or failing those, whose surname is the printed one cut or extended."""
        country = self.of_country(noc)
        return ([j for j in country if same_name(surname, given, j.surname, j.given)]
                or [j for j in country if surnames_agree(surname, given, j.surname, j.given)])

def listed(judges):
    return '; '.join(map(str, judges))

# ---------------------------------------------------------------- the books' judges
def judge_files(paths):
    """The meets' JUDGES.csv files: those named, and those under the folders named (not the reference files,
    whose FIG-JUDGES.csv the pattern would find too)."""
    files = []
    for path in paths:
        if os.path.isdir(path):
            files += [f for f in glob.glob(os.path.join(path, '**', '*-JUDGES.csv'), recursive=True)
                      if os.path.dirname(os.path.abspath(f)) != JUDGES_DIR]
        else:
            files.append(path)
    return sorted(files)

def officials(files):
    """The officials of JUDGES.csv files, by name and NOC as printed: {(surname, given, noc): [file, …]}."""
    found = {}
    for path in files:
        with open(path, encoding='utf-8-sig', newline='') as f:
            for row in csv.DictReader(f):
                k = (row['Surname'].strip(), row['Given Name'].strip(), row.get('NOC Code', '').strip())
                where = found.setdefault(k, [])
                if path not in where:
                    where.append(path)
    return found

def check(paths, ref, out=sys.stdout):
    found = officials(judge_files(paths))
    count = 0
    for (surname, given, noc), files in sorted(found.items(), key=lambda i: (name_key(i[0][0]), name_key(i[0][1]), i[0][2])):
        issues = ref.compare(surname, given, noc)
        if not issues:
            continue
        count += 1
        where = ', '.join(os.path.basename(p).removesuffix('-JUDGES.csv') for p in files)
        print(f'{surname} {given} ({noc or "no NOC"}) in {where}: ' + ' | '.join(issues), file=out)
    print(f'{len(found)} officials, {count} not settled by the reference files', file=out)
    return count

def suggested_rows(paths, ref):
    """JUDGES.csv rows for the officials check finds one FIG judge for under another form of their name: to
    review and add to JUDGES.csv. An official with an exact match, a JUDGES.csv row, no NOC or several
    candidates gets none."""
    rows = []
    for surname, given, noc in officials(judge_files(paths)):
        if not noc or not ref.compare(surname, given, noc):
            continue
        like = ref.like(surname, given, noc)
        if len(like) == 1:
            rows.append({'NOC Code': noc, 'Surname': surname, 'Given Name': given, 'FIG Judge ID': like[0].id,
                         'Source': 'FIG judges database', 'Note': f'FIG lists {like[0].surname} {like[0].given}'})
    rows.sort(key=lambda r: (r['NOC Code'], name_key(r['Surname']), name_key(r['Given Name'])))
    return rows

# ---------------------------------------------------------------- commands
def cmd_sync(args):
    sync(args.discipline or DISCIPLINES, args.max_age)

def cmd_search(args):
    disciplines = [args.discipline] if args.discipline else DISCIPLINES
    if args.online:
        records = [r for d in disciplines for r in search_judges(d, args.country or '', args.id or '', '',
                                                                 args.lastname or '')]
        rows = read_rows(FIG_JUDGES)
        added, _ = merge(rows, records, today())
        write_fig_judges(rows)
        print(f'FIG returned {len(records)} judges ({len(added)} new to FIG-JUDGES.csv)')
    rows = [r for r in read_rows(FIG_JUDGES)
            if r['Discipline'] in disciplines
            and (not args.id or r['FIG Judge ID'] == args.id)
            and (not args.country or r['NOC Code'] == args.country.upper())
            and (not args.lastname or name_key(args.lastname) in name_key(r['Surname']))
            and (not args.given or name_key(args.given) in name_key(r['Given Name']))]
    w = csv.writer(sys.stdout, lineterminator='\n')
    w.writerow(FIG_COLUMNS)
    w.writerows([r.get(c, '') for c in FIG_COLUMNS] for r in rows)

def cmd_check(args):
    ref = Reference(fresh_rows(args.refresh), read_rows(JUDGES))
    if not args.rows:
        check(args.paths, ref)
        return
    rows = suggested_rows(args.paths, ref)
    w = csv.writer(sys.stdout, lineterminator='\n')
    w.writerow(JUDGES_COLUMNS)
    w.writerows([r[c] for c in JUDGES_COLUMNS] for r in rows)
    print(f'{len(rows)} officials with one FIG judge under another form of their name', file=sys.stderr)

def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = p.add_subparsers(dest='command', required=True)
    s = sub.add_parser('sync', help='download FIG judges into data/judges/FIG-JUDGES.csv')
    s.add_argument('--discipline', choices=DISCIPLINES, action='append')
    s.add_argument('--max-age', type=int, metavar='DAYS', help='skip a discipline synced within this many days')
    q = sub.add_parser('search', help='look judges up in FIG-JUDGES.csv, or with --online on the FIG site')
    q.add_argument('--lastname')
    q.add_argument('--given', help='given name (FIG-JUDGES.csv only; FIG cannot search by it)')
    q.add_argument('--country', help='NOC code')
    q.add_argument('--id', help="FIG's judge id")
    q.add_argument('--discipline', choices=DISCIPLINES)
    q.add_argument('--online', action='store_true', help='ask FIG, and merge what it returns')
    c = sub.add_parser('check', help='compare JUDGES.csv files with the reference files')
    c.add_argument('paths', nargs='+', help='JUDGES.csv files, or folders searched for them')
    c.add_argument('--refresh', action='store_true', help='sync first, however recent the copy')
    c.add_argument('--rows', action='store_true',
                   help='print, as JUDGES.csv rows, the officials with one FIG judge under another form of their name')
    args = p.parse_args(argv)
    if args.command == 'search' and not any((args.lastname, args.given, args.country, args.id)):
        p.error('search needs at least one of --lastname, --given, --country, --id')
    {'sync': cmd_sync, 'search': cmd_search, 'check': cmd_check}[args.command](args)

if __name__ == '__main__':
    main()
