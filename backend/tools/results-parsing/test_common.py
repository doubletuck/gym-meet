import csv, os, sys, tempfile, unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import common


class IdleTeamMemberTest(unittest.TestCase):
    """A team member in no results (mag-wag-meets.md §4.1): a logged DNS row, which keeps them on the team."""

    def output(self, folder, corrections=None):
        out = common.Output(folder, corrections)
        out.csv('E-WAG-JR-PARTICIPANTS.csv', ['Bib Number', 'Name', 'NOC Code'],
                [{'Bib Number': '5', 'Name': 'D Five', 'NOC Code': 'ITA'}])
        return out

    def test_must_be_a_medallist_without_a_result_and_logged(self):
        with tempfile.TemporaryDirectory() as folder:
            out = self.output(folder)
            with self.assertRaisesRegex(SystemExit, 'not a team medallist'):
                out.idle_members('E-WAG-JR', {'UB': ['5']}, 'GOLD ITA Italy')
            out.idle_members('E-WAG-JR', {'UB': ['5']}, 'D Five')
            header = ['Apparatus', 'Bib', 'Name', 'NOC Code', 'Status']
            for bib, message in (('5', 'have a result'), ('1', 'no correction says DNS')):
                with self.assertRaisesRegex(SystemExit, message):
                    out.csv('E-WAG-JR-SCORES-C1-UB.csv', header, [dict(zip(header, ('UB', bib, 'N', 'ITA', 'COMPLETED')))])

    def test_is_dropped_and_leaves_the_total_alone(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        with open(os.path.join(tmp.name, 'E-CORRECTIONS.csv'), 'w', encoding='utf-8') as f:
            f.write(','.join(common.CORRECTIONS) + '\nWAG-JR-SCORES-C1-UB,5,Status,,DNS,ROW,start list,why\n')
        errors = []
        corrections = common.Corrections(tmp.name, 'E', ['WAG-JR'], errors.append)
        out = self.output(tmp.name, corrections)
        out.idle_members('E-WAG-JR', {'UB': ['5']}, 'GOLD ITA Italy\n  D Five')
        scores = [('1', 'ITA', 'COMPLETED', '13.000'), ('2', 'ITA', 'COMPLETED', '12.000'),
                  ('3', 'ITA', 'COMPLETED', '11.000'), ('4', 'ITA', 'COMPLETED', '10.000'),
                  ('6', 'ITA', 'COMPLETED', '9.000')]
        header = ['Apparatus', 'Bib', 'Name', 'NOC Code', 'Status', 'Total']
        out.csv('E-WAG-JR-SCORES-C1-UB.csv', header, [dict(zip(header, ('UB', s[0], 'N', *s[1:]))) for s in scores])
        team = {'Competition': 'C1', 'Part': '', 'NOC Code': 'ITA', 'UB Total': '36.000'}
        out.csv('E-WAG-JR-RANKING-FINAL-TEAM.csv', list(team), [team])

        out.team_roles('E-WAG-JR', {'ITA': ['1', '2', '3', '4']})
        corrections.finish()

        with open(os.path.join(tmp.name, 'E-WAG-JR-SCORES-C1-UB.csv'), encoding='utf-8') as f:
            written = {r['Bib']: (r['Status'], r['Team Role']) for r in csv.DictReader(f)}
        self.assertEqual([], errors)
        self.assertEqual(('DNS', 'DROPPED'), written['5'])
        self.assertEqual(('COMPLETED', 'DROPPED'), written['4'])
        self.assertEqual(('COMPLETED', 'INDIVIDUAL'), written['6'])
        self.assertEqual(3, sum(role == 'COUNTING' for _, role in written.values()))


if __name__ == '__main__':
    unittest.main()
