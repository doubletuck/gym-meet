"""Check that parsing a meet again gives the files it has now, so that every change to a book's values
survives a re-scrape.

Usage, from the repository root (needs poppler's pdftotext on PATH):

    python3 -I backend/tools/results-parsing/check_rescrape.py                                  # every meet
    python3 -I backend/tools/results-parsing/check_rescrape.py data/2026/2026-LUXEMBOURG-OPEN   # one meet

For each meet, copies its folder to a temporary one, deletes the files that its parsers write, runs the
parsers there (the commands in their docstrings) and compares. The meet's own folder is never written.
Reports, and exits non-zero for:

- a parser that fails;
- a file that a re-scrape writes differently, or not at all: a value changed by hand and not logged in
  `<event>-CORRECTIONS.csv`, or a parser changed since;
- a logged correction that no parser applies.
"""
import concurrent.futures, csv, filecmp, os, re, shutil, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
GENERATED = re.compile(r'-(PARTICIPANTS|JUDGES|SCORES-.*|RANKING-.*)\.csv$|-IMPORT\.json$')
# Files that no parser can write from the book, which the meet's parser reads instead
INPUTS = {
    # Built by hand before the parsers existed (instructions-results-parsing.md §5.1)
    '2026-EUROPEAN-CHAMPIONSHIPS': re.compile(r'-(PARTICIPANTS|JUDGES|SCORES-.*|RANKING-(QUAL|FINAL)-TEAM)\.csv$'),
    # The split of each name into surname and given name, and the clubs
    '2026-US-CHAMPIONSHIPS': re.compile(r'-PARTICIPANTS\.csv$'),
}


def commands(docstring):
    """The (parser, [PDF paths]) of each `python3 -I` command in a parser's docstring."""
    text = re.sub(r'\\+\n', ' ', docstring)
    return [(parser, pdfs.split()) for parser, pdfs in
            re.findall(r'python3 -I (parse_\S+\.py)((?:\s+data/\S+\.pdf)+)', text)]


def meets():
    """{event folder: its parsers' commands}, from every parser's docstring."""
    found = {}
    for name in sorted(os.listdir(HERE)):
        if re.fullmatch(r'parse_\d{4}_\w+\.py', name):
            with open(os.path.join(HERE, name), encoding='utf-8') as f:
                for parser, pdfs in commands(f.read().split('"""')[1]):
                    found.setdefault(os.path.dirname(pdfs[0]), []).append((parser, pdfs))
    return found


def logged(folder):
    path = os.path.join(folder, f'{os.path.basename(folder)}-CORRECTIONS.csv')
    if not os.path.exists(path):
        return 0
    with open(path, encoding='utf-8') as f:
        return sum(1 for _ in csv.DictReader(f))


def differences(before, after):
    """The generated files that differ between two folders, each with how."""
    old, new = ({n for n in os.listdir(d) if GENERATED.search(n)} for d in (before, after))
    changed = [n for n in old & new
               if not filecmp.cmp(os.path.join(before, n), os.path.join(after, n), shallow=False)]
    return sorted([f'{n}: a re-scrape does not write it' for n in old - new] +
                  [f'{n}: only a re-scrape writes it' for n in new - old] +
                  [f'{n}: a re-scrape writes other values' for n in changed])


def check(folder, parsers):
    """The problems found by parsing the meet again in a temporary copy."""
    event = os.path.basename(folder)
    inputs = INPUTS.get(event)
    with tempfile.TemporaryDirectory() as tmp:
        # At its depth in data/<year>/, beside the reference files that some parsers read
        copy = os.path.join(tmp, 'data', 'year', event)
        shutil.copytree(folder, copy)
        for name in ('athletes', 'judges'):
            os.symlink(os.path.join(HERE, '..', '..', '..', 'data', name), os.path.join(tmp, 'data', name))
        for name in os.listdir(copy):
            if GENERATED.search(name) and not (inputs and inputs.search(name)):
                os.remove(os.path.join(copy, name))
        problems, applied = [], 0
        for parser, pdfs in parsers:
            # A path can hold a pattern for a meet's several books (`1856[5-8]-*.pdf`): the shell expands it
            args = ' '.join(f'"{copy}"/{os.path.basename(p)}' for p in pdfs)
            run = subprocess.run(f'"{sys.executable}" -I "{os.path.join(HERE, parser)}" {args}', shell=True,
                                 capture_output=True, text=True)
            if run.returncode:
                problems.append(f'{parser} failed:\n' + '\n'.join((run.stdout + run.stderr).splitlines()[-8:]))
            applied += sum(int(n) for n in re.findall(r'^(\d+) corrections applied$', run.stdout, re.M))
        if not problems:
            problems = differences(folder, copy)
            if applied != logged(folder):
                problems.append(f'{logged(folder)} corrections are logged, but the parsers apply {applied}')
        return problems, applied


def main(folders):
    known = meets()
    wanted = [os.path.normpath(f) for f in folders] or sorted(known)
    if unknown := [f for f in wanted if f not in known]:
        sys.exit(f'No parser names these folders: {", ".join(unknown)}')
    failed = 0
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for folder, (problems, applied) in zip(wanted, pool.map(lambda f: check(f, known[f]), wanted)):
            event = os.path.basename(folder)
            print(f'{event}: {"PROBLEMS" if problems else "same files"}, {applied} corrections applied')
            for p in problems:
                print(f'  {p}')
            failed += bool(problems)
    print(f'\n{len(wanted)} meets checked, {failed} with problems')
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main(sys.argv[1:])
