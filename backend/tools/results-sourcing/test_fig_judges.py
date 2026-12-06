"""Tests for fig_judges.py. Run from the repo root:

    python3 -I -m unittest discover -s backend/tools/results-sourcing
"""
import datetime, io, json, os, sys, tempfile, unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import fig_judges as fj

def record(id='3941', surname='RODRIGUEZ SILVA', given='Francisco', country='CHI', birth='1981-09-30',
           discipline='MAG', category='3'):
    return {'idfig': id, 'discipline': discipline, 'category': category, 'preferredlastname': surname,
            'preferredfirstname': given, 'birth': birth, 'gender': 'Male', 'country': country}

def fig_rows(*records):
    rows = []
    fj.merge(rows, list(records) or [record()], '2026-11-01')
    return rows

def reference(*records, hand=None):
    return fj.Reference(fig_rows(*records), hand or [])

class FigSiteTest(unittest.TestCase):
    def test_parse_records(self):
        self.assertEqual(fj.parse_records(json.dumps([record()]).encode())[0]['idfig'], '3941')

    def test_parse_records_fails_clearly_when_the_endpoint_changes(self):
        for body in (b'<html>error</html>', b'{"data": []}', json.dumps([{'id': 1}]).encode()):
            with self.assertRaises(SystemExit) as e:
                fj.parse_records(body)
            self.assertIn('may have changed', str(e.exception))

class MergeTest(unittest.TestCase):
    def test_new_judge_is_added_with_its_seen_dates(self):
        rows = []
        added, _ = fj.merge(rows, [record()], '2026-12-06')
        self.assertEqual(len(added), 1)
        self.assertEqual((rows[0]['FIG Judge ID'], rows[0]['Category'], rows[0]['NOC Code']), ('3941', '3', 'CHI'))
        self.assertEqual((rows[0]['First Seen'], rows[0]['Last Seen']), ('2026-12-06', '2026-12-06'))

    def test_a_judge_of_both_disciplines_has_a_row_for_each(self):
        rows = fig_rows(record(category='2'), record(discipline='WAG', category='3'))
        self.assertEqual([(r['Discipline'], r['Category']) for r in rows], [('MAG', '2'), ('WAG', '3')])
        self.assertEqual(reference(record(category='2'), record(discipline='WAG', category='3'))
                         .by_id['3941'].brevets(), 'MAG cat. 2, WAG cat. 3')

    def test_listed_again_updates_last_seen_and_reports_a_new_category(self):
        rows = fig_rows()
        added, changed = fj.merge(rows, [record(category='2')], '2026-12-06')
        self.assertEqual((added, len(changed)), ([], 1))
        self.assertEqual(rows[0]['Category'], '2')
        self.assertEqual((rows[0]['First Seen'], rows[0]['Last Seen']), ('2026-11-01', '2026-12-06'))

    def test_sync_keeps_judges_no_longer_listed(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, 'FIG-JUDGES.csv')
            fj.write_fig_judges(fig_rows(record(), record(id='1', surname='ABAD', given='Daniel', country='ECU')), path)
            with mock.patch.object(fj, 'search_judges', return_value=[record()]), \
                    mock.patch('sys.stdout', io.StringIO()) as out:
                rows = fj.sync(['MAG'], path=path)
            self.assertIn('1 no longer listed', out.getvalue())
            self.assertEqual(sorted(r['FIG Judge ID'] for r in rows), ['1', '3941'])
            kept = next(r for r in fj.read_rows(path) if r['FIG Judge ID'] == '1')
            self.assertEqual(kept['Last Seen'], '2026-11-01')

    def test_sync_within_max_age_downloads_nothing(self):
        with tempfile.TemporaryDirectory() as d:
            path = os.path.join(d, 'FIG-JUDGES.csv')
            rows = fig_rows()
            rows[0]['Last Seen'] = datetime.date.today().isoformat()
            fj.write_fig_judges(rows, path)
            with mock.patch.object(fj, 'search_judges') as search, mock.patch('sys.stdout', io.StringIO()):
                fj.sync(['MAG'], max_age=30, path=path)
            search.assert_not_called()

class NamesTest(unittest.TestCase):
    def test_given_agrees(self):
        self.assertTrue(fj.given_agrees('Shirley', 'Shirley Dawn'))
        self.assertTrue(fj.given_agrees('Juan José', 'Juan Jose'))
        self.assertTrue(fj.given_agrees('Douglas', 'José Douglas'))
        self.assertFalse(fj.given_agrees('Juan', 'Daniel'))

    def test_surnames_agree(self):
        self.assertTrue(fj.surnames_agree('RODRIGUEZ', 'Francisco', 'RODRIGUEZ SILVA', 'Francisco'))
        self.assertTrue(fj.surnames_agree('CORDEIRO ANDRADE', 'Tiago', 'ANDRADE', 'Tiago'))
        self.assertFalse(fj.surnames_agree('ABAD', 'Juan', 'ABAD', 'Daniel'))
        self.assertFalse(fj.surnames_agree('RODRIGUEZ', 'Francisco', 'SILVA', 'Francisco'))

    def test_similar(self):
        self.assertTrue(fj.similar('CORBITT', 'Jonatan', 'CORBITT', 'Jonathan'))
        self.assertFalse(fj.similar('BERNAL', 'Diana', 'BERNAL', 'Julio'))

class CompareTest(unittest.TestCase):
    MEX = record(id='39672', surname='RODRIGUEZ', given='Francisco', country='MEX', category='4')
    COL = record(id='48544', surname='RODRIGUEZ', given='Francisco', country='COL')

    def test_exact_name_and_noc_is_settled(self):
        self.assertEqual(reference().compare('Rodriguez Silva', 'Francisco', 'CHI'), [])

    def test_the_noc_tells_namesakes_apart(self):
        ref = reference(self.MEX, self.COL, record())
        self.assertEqual(ref.compare('RODRIGUEZ', 'Francisco', 'COL'), [])
        self.assertEqual(ref.compare('RODRIGUEZ', 'Francisco', 'CHI'),
                         ['FIG lists 3941 RODRIGUEZ SILVA Francisco (CHI, MAG cat. 3)'])
        self.assertEqual(ref.compare('RODRIGUEZ', 'Francisco', ''),
                         ['no NOC printed; FIG lists several judges of this name: '
                          '39672 RODRIGUEZ Francisco (MEX, MAG cat. 4); 48544 RODRIGUEZ Francisco (COL, MAG cat. 3)'])

    def test_another_form_of_the_name_comes_before_a_cut_surname(self):
        ref = reference(record(id='1', surname='NGUYEN', given='Minh Tuan', country='VIE'),
                        record(id='2', surname='NGUYEN', given='Tuan Dat', country='VIE'))
        self.assertEqual([j.id for j in ref.like('NGUYEN MINH', 'Tuan', 'VIE')], ['1'])

    def test_home_nations_and_european_gymnastics_judges(self):
        ref = reference(record(id='87756', surname='DAVISON', given='Stephen', country='GBR'))
        self.assertEqual(ref.compare('DAVISON', 'Stephen', 'ENG'), [])
        self.assertEqual(ref.compare('DAVISON', 'Stephen', 'EG'), [])

    def test_unknown_official_gets_similar_names_and_the_name_under_another_noc(self):
        ref = reference(record(id='1865', surname='CORBITT', given='Jonathan', country='USA'),
                        record(id='32418', surname='DENG', given='Shudi', country='CHN'))
        self.assertEqual(ref.compare('CORBITT', 'Jonatan', 'USA'),
                         ['FIG lists no judge of this name and NOC',
                          'a similar name: 1865 CORBITT Jonathan (USA, MAG cat. 3)'])
        self.assertEqual(ref.compare('DENG', 'Shudi', 'AUS'),
                         ['FIG lists no judge of this name and NOC',
                          'this name under another NOC: 32418 DENG Shudi (CHN, MAG cat. 3)'])

    def test_judges_csv_settles_an_official(self):
        hand = [{'NOC Code': 'CHI', 'Surname': 'RODRIGUEZ', 'Given Name': 'Francisco', 'FIG Judge ID': '3941'},
                {'NOC Code': 'USA', 'Surname': 'HAMMOND', 'Given Name': 'Nat', 'FIG Judge ID': ''},
                {'NOC Code': 'PER', 'Surname': 'AGUILAR', 'Given Name': 'Rebeca', 'FIG Judge ID': '99'}]
        ref = reference(hand=hand)
        self.assertEqual(ref.compare('RODRIGUEZ', 'Francisco', 'CHI'), [])
        self.assertEqual(ref.compare('HAMMOND', 'Nat', 'USA'), [])
        self.assertEqual(ref.compare('AGUILAR', 'Rebeca', 'PER'),
                         ['JUDGES.csv gives FIG judge 99, which FIG-JUDGES.csv lacks'])

class FilesTest(unittest.TestCase):
    HEADER = 'Event Name,Discipline,Age Category,Event Start Date,Competition,Apparatus,Function,Name,Surname,Given Name,NOC Code\n'

    def write(self, d, name, text):
        path = os.path.join(d, name)
        with open(path, 'w', encoding='utf-8') as f:
            f.write(self.HEADER + text)
        return path

    def test_check_reports_each_official_once_with_the_files_they_are_in(self):
        with tempfile.TemporaryDirectory() as d:
            self.write(d, 'X-MAG-SR-JUDGES.csv',
                       'X,MAG,SR,2026-09-13,C1,FX,D2,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,CHI\n'
                       'X,MAG,SR,2026-09-13,C1,VT,D2,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,CHI\n'
                       'X,MAG,SR,2026-09-13,C1,VT,D1,RODRIGUEZ SILVA Francisco,RODRIGUEZ SILVA,Francisco,CHI\n')
            self.write(d, 'X-MAG-JR-JUDGES.csv',
                       'X,MAG,JR,2026-09-13,C1,FX,D2,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,CHI\n')
            out = io.StringIO()
            self.assertEqual(fj.check([d], reference(), out), 1)
            self.assertIn('RODRIGUEZ Francisco (CHI) in X-MAG-JR, X-MAG-SR: FIG lists 3941', out.getvalue())
            self.assertIn('2 officials, 1 not settled', out.getvalue())

    def test_suggested_rows(self):
        with tempfile.TemporaryDirectory() as d:
            self.write(d, 'X-MAG-SR-JUDGES.csv',
                       'X,MAG,SR,2026-09-13,C1,FX,D2,RODRIGUEZ Francisco,RODRIGUEZ,Francisco,CHI\n'
                       'X,MAG,SR,2026-09-13,C1,FX,D1,CORBITT Jonatan,CORBITT,Jonatan,USA\n')
            rows = fj.suggested_rows([d], reference())
            self.assertEqual([(r['NOC Code'], r['Surname'], r['FIG Judge ID'], r['Note']) for r in rows],
                             [('CHI', 'RODRIGUEZ', '3941', 'FIG lists RODRIGUEZ SILVA Francisco')])

    def test_folders_skip_the_reference_files(self):
        with mock.patch.object(fj, 'JUDGES_DIR', os.path.join('/nowhere')), tempfile.TemporaryDirectory() as d:
            judges = os.path.join(d, 'judges')
            os.mkdir(judges)
            self.write(judges, 'FIG-JUDGES.csv', '')
            self.write(d, 'X-MAG-SR-JUDGES.csv', '')
            self.assertEqual(len(fj.judge_files([d])), 2)
            with mock.patch.object(fj, 'JUDGES_DIR', judges):
                self.assertEqual([os.path.basename(f) for f in fj.judge_files([d])], ['X-MAG-SR-JUDGES.csv'])

if __name__ == '__main__':
    unittest.main()
