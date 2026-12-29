# 2026 International Gymnix transcriptions

Two books, two meets: `18386-ResultsbookMedia.pdf`, the Senior Cup (FIG event 18386, in `SR/`), and
`18479-ResultsbookMedia.pdf`, the Junior Cup (FIG event 18479, in `JR/`), laid out the same. Both were
typed in Google Docs. Their schedules, entry counts, medallists, entry lists and tie-break reports are
text, which the parser (`../../parse_2026_international_gymnix.py`) reads from the PDF. Every results
table, start list and judges sheet is an image: a gym art (gymart.org) print or a photo. They were
transcribed by eye, then checked number by number against an OCR reading (`ocr_pages.swift`). The "List of
qualifiers" pages are the same images as the qualification tables, so they aren't transcribed twice.

Pipe-separated, and `#` starts a comment (`# p12` gives the PDF page). A line starting with `!` is an
unreviewed draft line and fails the parser. Values are copied as printed:

- `---` where the book prints it;
- `0.00` for no neutral deduction (written blank);
- names as the results print them (`Lia-Monica Fontaine`), matched to the entry list's `Lia Monica
  FONTAINE` without case or hyphens;
- teams in French, as printed (`CANADA 1`, `ÉTATS-UNIS`, `BELGIQUE INDIV.`), mapped to a NOC and team
  name by the parser's `TEAMS`.

The files:

- `QUAL-TEAM.txt`: the team results, `T|rank|team|VT|UB|BB|FX|total`. Each gymnast follows as
  `M|name|VT|UB|BB|FX`. `*` marks a score printed in bold, which counted for the team.
- `QUAL-AA.txt`: the all-around report, which prints every routine, each with the field's rank on that
  apparatus (vault: vault 1).
  - Seniors: `name|team|AA|R|VT|R|UB|R|BB|R|FX|R`, with final scores only.
  - Juniors: `name|team|SV|FS|R`, then `SV|FS|R` for each apparatus. `SV` is the start value, D + 10.
  - `T` after a rank is a shared rank, as printed.
- `QUAL-UB.txt`, `QUAL-BB.txt`, `QUAL-FX.txt`: the qualification tables, `rank|Q|name|team|FS|D|E|ND`.
  `ND` is the neutral deduction, printed unsigned. The juniors print no `ND` column, so their lines
  stop at `E`. `Q1`…`Q8` number the qualifiers in the final's draw order.
- `QUAL-VT.txt`: the two-vault table, `rank|Q|name|team|bonus|total`. The juniors print no bonus.
  Then one `V|n|FS|D|E|ND` line per vault (juniors: `V|n|NF|D|E`).
- `FINAL-VT.txt`, `FINAL-UB.txt`, `FINAL-BB.txt`, `FINAL-FX.txt`: the finals, `rank|name|team|NF|D|E|DN`.
  Vault: `rank|name|team|bonus|total`, then `V|n|NF|D|E|DN`. The juniors print no
  bonus, and their finals print shared ranks (`1T`).
- `START-QUAL.txt`, `START-FINAL.txt`: the start lists, `apparatus|name|team` in start order.
- `JUDGES-QUAL.txt`, `JUDGES-FINAL.txt`: the judges sheets, `apparatus|function|name|NAT`, each as
  printed. The CJP line has apparatus `-`. A national official prints `national` (or `National`) as
  their NAT.
- `TIE-BREAKS.txt`: the tie-break reports, `QUAL` or `FINAL`, then `|apparatus|name|value|rank or
  marker`. The value is the one that broke the tie: the best vault on vault, the E score elsewhere.
