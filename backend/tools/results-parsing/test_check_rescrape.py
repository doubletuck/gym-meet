import os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import check_rescrape
import common


class CommandsTest(unittest.TestCase):
    def test_command_over_two_lines_and_two_books(self):
        doc = 'Usage:\n\n    python3 -I parse_2026_a.py \\\\\n        data/2026/A/1.pdf \\\\\n        data/2026/A/2.pdf\n\nWrites x'
        self.assertEqual([('parse_2026_a.py', ['data/2026/A/1.pdf', 'data/2026/A/2.pdf'])],
                         check_rescrape.commands(doc))

    def test_every_parser_has_a_command(self):
        parsers = {n for n in os.listdir(check_rescrape.HERE) if n.startswith('parse_') and n.endswith('.py')}
        self.assertEqual(parsers, {p for runs in check_rescrape.meets().values() for p, _ in runs})


class InputsTest(unittest.TestCase):
    """A file listed in INPUTS is not parsed again, so a change to it goes unnoticed."""

    def test_only_the_us_entry_lists_are_exempt(self):
        exempt = [(event, name) for event, pattern in check_rescrape.INPUTS.items()
                  for name in ('E-MAG-SR-PARTICIPANTS.csv', 'E-MAG-SR-JUDGES.csv', 'E-MAG-SR-SCORES-C1-VT.csv',
                               'E-MAG-SR-RANKING-QUAL-TEAM.csv', 'E-MAG-SR-IMPORT.json') if pattern.search(name)]
        self.assertEqual([('2026-US-CHAMPIONSHIPS', 'E-MAG-SR-PARTICIPANTS.csv')], exempt)


class DifferencesTest(unittest.TestCase):
    def folder(self, files):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        for name, text in files.items():
            with open(os.path.join(tmp.name, name), 'w', encoding='utf-8') as f:
                f.write(text)
        return tmp.name

    def test_reports_changed_missing_and_new_files_only(self):
        before = self.folder({'E-MAG-SR-SCORES-C1-FX.csv': '14.1', 'E-MAG-SR-JUDGES.csv': 'a', 'E-MAG-SR-IMPORT.json': '{}',
                              'E-CORRECTIONS.csv': 'x'})
        after = self.folder({'E-MAG-SR-SCORES-C1-FX.csv': '14.2', 'E-MAG-SR-IMPORT.json': '{}',
                             'E-MAG-SR-RANKING-FINAL-AA.csv': '1', 'E-CORRECTIONS.csv': 'y'})
        self.assertEqual(['E-MAG-SR-JUDGES.csv: a re-scrape does not write it',
                          'E-MAG-SR-RANKING-FINAL-AA.csv: only a re-scrape writes it',
                          'E-MAG-SR-SCORES-C1-FX.csv: a re-scrape writes other values'],
                         check_rescrape.differences(before, after))


class CorrectionsTest(unittest.TestCase):
    """What the re-scrape relies on: a correction applies to the printed value only, and never silently."""

    def corrections(self, printed):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        with open(os.path.join(tmp.name, 'E-CORRECTIONS.csv'), 'w', encoding='utf-8') as f:
            f.write(','.join(common.CORRECTIONS) + f'\nMAG-SR-RANKING-FINAL-AA,7,Rank,{printed},4,RANK,FIG,why\n')
        self.errors = []
        return common.Corrections(tmp.name, 'E', ['MAG-SR'], self.errors.append)

    def test_applies_to_the_printed_value(self):
        rows = [{'Bib': '7', 'Name': 'A', 'Rank': '5'}]
        c = self.corrections('5')
        c.apply('E-MAG-SR-RANKING-FINAL-AA.csv', ['Bib', 'Name', 'Rank'], rows)
        c.finish()
        self.assertEqual(('4', []), (rows[0]['Rank'], self.errors))

    def test_another_printed_value_is_an_error(self):
        rows = [{'Bib': '7', 'Name': 'A', 'Rank': '6'}]
        self.corrections('5').apply('E-MAG-SR-RANKING-FINAL-AA.csv', ['Bib', 'Name', 'Rank'], rows)
        self.assertEqual('6', rows[0]['Rank'])
        self.assertEqual(1, len(self.errors))

    def test_an_unused_correction_is_an_error(self):
        self.corrections('5').finish()
        self.assertEqual(1, len(self.errors))


if __name__ == '__main__':
    unittest.main()
