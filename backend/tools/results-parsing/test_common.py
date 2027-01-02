import csv, glob, os, sys, tempfile, unittest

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

        out.team_roles('E-WAG-JR', {'ITA': ['1', '2', '3', '4']}, up=4, count=3)
        corrections.finish()

        with open(os.path.join(tmp.name, 'E-WAG-JR-SCORES-C1-UB.csv'), encoding='utf-8') as f:
            written = {r['Bib']: (r['Status'], r['Team Role']) for r in csv.DictReader(f)}
        self.assertEqual([], errors)
        self.assertEqual(('DNS', 'DROPPED'), written['5'])
        self.assertEqual(('COMPLETED', 'DROPPED'), written['4'])
        self.assertEqual(('COMPLETED', 'INDIVIDUAL'), written['6'])
        self.assertEqual(3, sum(role == 'COUNTING' for _, role in written.values()))


class TeamRolesTest(unittest.TestCase):
    """The best `count` of a team's scores count, by the meet's format (mag-wag-meets.md §4)."""

    def roles(self, scores, total, **format_):
        with tempfile.TemporaryDirectory() as tmp:
            out = common.Output(tmp)
            header = ['Apparatus', 'Bib', 'Name', 'NOC Code', 'Status', 'Total']
            rows = [dict(zip(header, ('UB', bib, 'N', 'BOL', 'COMPLETED' if score else 'DNS', score)))
                    for bib, score in scores.items()]
            out.csv('E-WAG-SR-SCORES-C1-UB.csv', header, rows)
            team = {'Competition': 'C1', 'Part': '', 'NOC Code': 'BOL', 'UB Total': total}
            out.csv('E-WAG-SR-RANKING-FINAL-TEAM.csv', list(team), [team])
            out.team_roles('E-WAG-SR', {'BOL': list(scores)}, **format_)
            with open(os.path.join(tmp, 'E-WAG-SR-SCORES-C1-UB.csv'), encoding='utf-8') as f:
                return {r['Bib']: r['Team Role'] for r in csv.DictReader(f)}

    def test_a_zero_counts_where_the_team_has_no_more_scores_than_count(self):
        # The 2026 South American Games: four up, four counting, one of them 0.000
        roles = self.roles({'8': '9.567', '9': '8.534', '10': '0.000', '11': '6.167'}, '24.268', up=5, count=4)
        self.assertEqual({'COUNTING'}, set(roles.values()))

    def test_a_zero_is_dropped_where_enough_others_count(self):
        roles = self.roles({'1': '9.000', '2': '8.000', '3': '7.000', '4': '0.000', '5': ''}, '24.000', up=4, count=3)
        self.assertEqual(['COUNTING'] * 3 + ['DROPPED'] * 2, list(roles.values()))

    def test_the_book_marks_which_tied_score_counted(self):
        # The 2026 African Championships: Cameroon's two zeros on pommel horse, one of them in bold
        scores = {'1': '9.466', '2': '2.866', '3': '0.000', '4': '0.000'}
        roles = self.roles(scores, '12.332', up=4, count=3, marked={('UB', '1'), ('UB', '2'), ('UB', '4')})
        self.assertEqual({'3': 'DROPPED', '4': 'COUNTING'}, {b: roles[b] for b in '34'})
        with self.assertRaisesRegex(SystemExit, 'not the ones the book marks'):
            self.roles(scores, '12.332', up=4, count=3, marked={('UB', '1'), ('UB', '2')})

    def test_the_marks_of_a_team_report_are_read_in_the_order_printed(self):
        # The 2026 World Championships' Spain on pommel horse, whose 5.100 and 12.500 are printed more than once
        words = [('5.100', True), ('11.433', True), ('4.700', False), ('12.500', False),
                 ('5.100', False), ('13.433', False), ('4.200', True), ('12.500', True)]
        routines = [('FX', '175', '11.433'), ('PH', '175', '12.500'), ('FX', '177', '13.433'), ('PH', '177', '12.500')]
        self.assertEqual({('PH', '175'), ('FX', '177')}, common.counting_scores(words, routines))
        with self.assertRaisesRegex(SystemExit, 'PH 12.600 of bib 177 not found'):
            common.counting_scores(words, routines[:3] + [('PH', '177', '12.600')])

    def test_words_are_read_line_by_line(self):
        # An italic word sits a little higher or lower than the upright ones on its line
        words = [(101, 300, 'c', False), (100, 200, 'b', True), (120, 100, 'd', False), (102, 100, 'a', False)]
        self.assertEqual([('a', False), ('b', True), ('c', False), ('d', False)], common.reading_order(words, 3))

    def test_scores_that_do_not_fit_the_format_fail(self):
        scores = {'1': '9.000', '2': '8.000', '3': '7.000', '4': '6.000'}
        with self.assertRaisesRegex(SystemExit, 'has 4 team scores, but 3 may be up'):
            self.roles(scores, '24.000', up=3, count=3)
        with self.assertRaisesRegex(SystemExit, 'best 4 team scores make 30.000, not 24.000'):
            self.roles(scores, '24.000', up=4, count=4)


class RankBasisTest(unittest.TestCase):
    """A ranking states `ADJUSTED` exactly where a logged correction changes one of its ranks (mag-wag-meets.md §3.3)."""

    def test_adjusted_rankings_are_those_with_a_logged_rank(self):
        data = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', '..', 'data')
        corrected, adjusted, vaults = set(), set(), set()  # (file, basis column); two-attempt vault files
        for path in glob.glob(os.path.join(data, '*', '*', '*.csv')):
            name = os.path.basename(path).removesuffix('.csv')
            if '-RANKING-' not in name and '-SCORES-' not in name:
                continue
            with open(path, encoding='utf-8') as f:
                rows = list(csv.DictReader(f))
            if 'Status1' in rows[0]:
                vaults.add(name)
            for basis in common.RANK_BASIS.values():
                stated = {r.get(basis) for r in rows}
                if 'ADJUSTED' in stated:
                    self.assertEqual({'ADJUSTED'}, stated, name)
                    adjusted.add((name, basis))
        for path in glob.glob(os.path.join(data, '*', '*', '*-CORRECTIONS.csv')):
            event = os.path.basename(path).removesuffix('-CORRECTIONS.csv')
            with open(path, encoding='utf-8') as f:
                for r in csv.DictReader(f):
                    if r['Field'] in common.RANK_BASIS:
                        name = f'{event}-{r["File"]}'
                        # Only a two-attempt vault has a second ranking
                        corrected.add((name, common.RANK_BASIS[r['Field'] if name in vaults else 'Rank']))
        self.assertTrue(corrected)
        self.assertEqual(corrected, adjusted)

    def written(self, name, header, field):
        """The header and rows written for a file with one correction, of bib 5's `field` from 2 to 3."""
        with tempfile.TemporaryDirectory() as folder:
            with open(os.path.join(folder, 'E-CORRECTIONS.csv'), 'w', encoding='utf-8') as f:
                f.write(','.join(common.CORRECTIONS) + f'\nWAG-JR-{name},5,{field},2,3,TIE_BREAK,report,why\n')
            errors = []
            out = common.Output(folder, common.Corrections(folder, 'E', ['WAG-JR'], errors.append))
            for file in (name, 'SCORES-C1-BB'):
                rows = [{**dict.fromkeys(header, ''), 'Rank': '2', 'Qualification Rank': '2', 'Bib': bib} for bib in '45']
                out.csv(f'E-WAG-JR-{file}.csv', header, rows)
                if file == name:
                    # Read back and written again, as `team_roles` does: the column is added once
                    path = os.path.join(folder, f'E-WAG-JR-{file}.csv')
                    with open(path, encoding='utf-8') as f:
                        reader = csv.DictReader(f)
                        again = reader.fieldnames, list(reader)
                    out.csv(f'E-WAG-JR-{file}.csv', *again, correct=False)
                else:
                    with open(os.path.join(folder, f'E-WAG-JR-{file}.csv'), encoding='utf-8') as f:
                        self.assertEqual(header, next(csv.reader(f)))  # no correction, no column
            self.assertEqual([], errors)
            with open(os.path.join(folder, f'E-WAG-JR-{name}.csv'), encoding='utf-8') as f:
                reader = csv.DictReader(f)
                return reader.fieldnames, list(reader)

    def test_scores_state_the_basis_beside_the_corrected_rank(self):
        plain, vault = common.score_header(False, True), common.score_header(True, True)
        plain.insert(plain.index('Rank') + 1, 'Rank Status')
        for name, header, field, basis, after in (
                ('SCORES-C1-UB', plain, 'Rank', 'Rank Basis', 'Rank Status'),
                ('SCORES-C1-UB', plain, 'Qualification Rank', 'Rank Basis', 'Rank Status'),
                ('SCORES-C1-VT', vault, 'Rank', 'Rank Basis', 'Rank'),
                ('SCORES-C1-VT', vault, 'Qualification Rank', 'Qualification Rank Basis', 'Qualification Rank')):
            with self.subTest(name=name, field=field):
                i = header.index(after) + 1
                written, rows = self.written(name, header, field)
                self.assertEqual(header[:i] + [basis] + header[i:], written)
                self.assertEqual(['ADJUSTED', 'ADJUSTED'], [r[basis] for r in rows])


class AwardsLimitTest(unittest.TestCase):
    """At most two athletes per country get a medal, and every rank stays as printed (mag-wag-meets.md §3.5)."""

    HEADER = ['Rank', 'Bib', 'NOC Code']

    def medals(self, *placed, header=HEADER):
        rows = [{'Rank': rank, 'Rank Status': '', 'Bib': str(i), 'NOC Code': noc} for i, (rank, noc) in enumerate(placed)]
        header = common.with_awards_limit(header, rows)
        self.assertEqual([rank for rank, _ in placed], [r['Rank'] for r in rows])
        return header, [r.get('Medal') for r in rows], list(common.medals_of(rows).values())

    def test_the_bronze_goes_past_a_third_compatriot(self):
        # The 2026 African Championships' junior men: EGY 1st to 3rd, RSA 4th
        header, column, medals = self.medals(('1', 'EGY'), ('2', 'EGY'), ('3', 'EGY'), ('4', 'RSA'), ('', 'MAR'))
        self.assertEqual(['Rank', 'Medal', 'Bib', 'NOC Code'], header)
        self.assertEqual(['GOLD', 'SILVER', '', 'BRONZE', ''], column)
        self.assertEqual(column, medals)

    def test_no_column_where_the_medals_are_the_first_three_ranks(self):
        header, column, medals = self.medals(('1', 'EGY'), ('2', 'EGY'), ('3', 'ALG'), ('4', 'EGY'))
        self.assertEqual(self.HEADER, header)
        self.assertEqual([None] * 4, column)
        self.assertEqual(['GOLD', 'SILVER', 'BRONZE', ''], medals)

    def test_no_bronze_where_no_other_country_competed(self):
        self.assertEqual(['GOLD', 'SILVER', ''], self.medals(('1', 'LBN'), ('2', 'LBN'), ('3', 'LBN'))[1])

    def test_a_tie_shares_the_medal(self):
        self.assertEqual(['GOLD', 'GOLD', '', 'BRONZE', 'BRONZE'],
                         self.medals(('1', 'USA'), ('1', 'USA'), ('3', 'USA'), ('4', 'CAN'), ('4', 'BRA'))[1])

    def test_the_column_follows_the_rank_status(self):
        header = self.medals(('1', 'EGY'), ('2', 'EGY'), ('3', 'EGY'), header=['Rank', 'Rank Status', 'Bib'])[0]
        self.assertEqual(['Rank', 'Rank Status', 'Medal', 'Bib'], header)


if __name__ == '__main__':
    unittest.main()
