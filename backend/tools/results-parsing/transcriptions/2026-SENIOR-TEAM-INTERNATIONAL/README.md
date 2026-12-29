# 2026 Senior Team International transcriptions

`18677-ResultsbookMedia.pdf` was typed in Word: the schedule, entry counts, medallists, medal standings,
entry list and judges' assignments have text, which the parser reads from the PDF, but the start lists
(pp. 7–16), the results (pp. 18–31) and the tie-break reports (pp. 32–34) are pictures of bgscore
(JasperReports) prints. They were rendered at 220 dpi and read by eye (an OCR draft dropped too many
values to help). British Gymnastics publishes the same results prints with a text layer, kept in the
event folder; the parser (`../../parse_2026_senior_team_international.py`) compares every file here with
them value by value, and checks each routine's arithmetic, the ranks, the team totals and the
all-around report against the tables.

Pipe-separated, `#` starts a comment (`# p18` gives the book page). A line starting with `!` is an
unreviewed draft line and fails the parser. Values are copied as printed: penalties unsigned, D to two
decimals, names as each table prints them.

- `<DISC>-<APP>.txt` (not vault): `rank|bib|SURNAME Given|NOC|D|E|Pen|Total`.
- `<DISC>-VT.txt`: `rank|bib|SURNAME Given|NOC|D|E|Score|Pen|Total`, one vault each. A `V2|D|E|Score|Pen`
  line is a second line printed under the athlete above it (MAG MOULLEC only; not written, see the
  parser).
- `WAG-AA.txt`: `bib|SURNAME Given|NOC|VT|UB|BB|FX|Total|Rank`, `0.000` as printed where the gymnast
  had no routine.
- `<DISC>-TEAM.txt`: `Team|Total|Rank`, the team name as printed.
- `<DISC>-START.txt`: `rotation|APP|NOC|bibs`, bibs in printed order; `*` after a bib as printed
  ("* indicates 2 Vaults").
- `MAG-FX-TIE-BREAK.txt`, `WAG-VT-TIE-BREAK.txt`: `rank|Name (bib)|Total`; every step prints `null`.
