# Mixed teams: decisions

This document records why the rules in [mixed-teams.md](mixed-teams.md) are what they are. Each decision gives its
date, its reason, its evidence and the meets it came from. When a rule changes, update the rules document and add the
decision here.

"Recorded" is the date that the documents or the repository's history give for the decision. All meets are from 2026 unless a year is given.
Two archived documents hold the longer analysis:
[mixed-team-decisions.md](archive/mixed-team-decisions.md) has the first proposals, and
[competition-models.md](archive/competition-models.md#8-mixed-teams-youth-olympic-games-dakar-2026) shows how each meet
was first analyzed.

## 1. Which rules apply

### 1.1 A format sheet for every meet

- **Recorded:** 1 December 2026.
- **Decision:** Complete a format sheet before writing a parser, and do not copy another meet's answers.
- **Reason:** No two mixed meets were run in the same way. They differ in the size of the field, the scores that count,
  the apparatus, and who goes on.
- **Evidence:** FIG's Technical Regulations first include a mixed team in the
  [2027 edition](https://www.gymnastics.sport/publicdir/rules/files/en_1.1%20-%20Technical%20Regulations%202027.pdf)
  (Section 2, Art. 5.1.6). The Youth Olympic Games and the invitational meets write their own rules.

## 2. Storing the stages

### 2.1 Rounds, parts, rotations and matches are different things

- **Recorded:** 28 December 2026.
- **Decision:** A round resets the scores, a part adds scores across days, a rotation adds scores within one session, and
  a match is one of several contests held side by side.
- **Reason:** The first proposal stored the Swiss Cup's preliminary rounds as parts. They were held in one session, so
  they are rotations of one competition.
- **Meets:** Youth Olympic Games and American Cup (rounds), DTB Mixed Cup (rotations and matches), Swiss Cup (all but
  parts).

### 2.2 A qualification can have no routines of its own

- **Recorded:** 1 December 2026.
- **Decision:** Store it as a ranking of the men's and women's Competition I, with no new competition.
- **Evidence:** The Youth Olympic Games' mixed qualification adds each country's best score on each apparatus from
  Competition I.

### 2.3 A mixed-only meet has only a mixed division

- **Recorded:** December 2026, with version 2 of the data model.
- **Decision:** Enter the gymnasts in the mixed division, each with their own discipline.
- **Reason:** The American Cup's entry lists were first stored as men's and women's divisions, which stayed empty.
- **Meets:** American Cup, DTB Mixed Cup, Swiss Cup.

## 3. Ranks

### 3.1 Consecutive final places replace a match's ranks

- **Recorded:** 28 December 2026.
- **Decision:** Store the places 3 and 4 for a bronze final whose book prints 1 and 2, and mark the ranking `ADJUSTED`.
- **Reason:** The match decides those places, and its winner receives the bronze medal.
- **Evidence:** The DTB Mixed Cup prints AUS and CAN as 1 and 2 in the Bronze Final.

### 3.2 A knockout that decides who goes on keeps its ranks

- **Recorded:** 28 December 2026.
- **Decision:** Keep each match's ranks of 1 and 2, and give the losers no final place.
- **Reason:** The rules give the losing teams no place, so a calculated 4th and 5th would be invented.
- **Meets:** Swiss Cup.

### 3.3 Eliminated teams keep the places of their round

- **Recorded:** November 2026.
- **Decision:** Leave the places of eliminated teams in the ranking of the round that eliminated them. The page of the
  last round reads them back through the rounds.
- **Reason:** Every place shown is one that the book printed, and nothing is stored twice.
- **Evidence:** The Youth Olympic Games print places 9–12 in round 1 and 5–8 in round 2.

### 3.4 Calculate a ranking that the book does not print

- **Recorded:** 28 December 2026.
- **Decision:** Calculate it from the meet's rules, log each value, and mark the ranking `CALCULATED`.
- **Evidence:** The 2023 DTB Mixed Cup prints the qualification scores and no team ranking. The calculated order matches
  the teams that met in the finals.

### 3.5 Ranks on each apparatus are left out

- **Recorded:** November 2026.
- **Decision:** Do not store the apparatus ranks that a book prints inside a mixed team ranking.
- **Reason:** A ranking has no discipline of its own, so men's and women's floor would be ranked together. The men's and
  women's team rankings leave the same ranks out.
- **Evidence:** The Youth Olympic Games print `(0)` for every team on the men's parallel bars and high bar.

## 4. Scores and members

### 4.1 State the role of each score

- **Recorded:** 1 December 2026.
- **Decision:** Write a `Team Role` for each score when more than one can count on an apparatus.
- **Reason:** Without roles, the importer counts only a team's best score on each apparatus. That fits the Youth Olympic
  Games but not a pair whose scores are added.
- **Evidence:** GER's men's floor total at the DTB Mixed Cup is 24.150, from 11.850 and 12.300.

### 4.2 Store what a score added, not a weight

- **Recorded:** December 2026, in the data design review.
- **Decision:** Write a `Counted Score` for a doubled score or a two-vault average.
- **Reason:** The first proposal was a weight of 2. A weight cannot describe a vault average, and a counted score covers
  both cases.
- **Evidence:** At the Swiss Cup, Florian Langenegger's vault of 13.800 counted as 27.600.

### 4.3 A tie for the best score counts for both gymnasts

- **Recorded:** November 2026.
- **Decision:** Both gymnasts are contributors, and the team's total includes the score once.
- **Evidence:** Two German men scored 12.366 on floor at the Youth Olympic Games.

### 4.4 Every gymnast on the roster is a member

- **Recorded:** 28 December 2026.
- **Decision:** Every gymnast on a mixed roster is a member, even if they did not compete. Without a roster, only
  gymnasts with a counting score are members.
- **Reason:** A gymnast can be planned for a later round that the team does not reach. The entry lists of a larger meet
  do not say who was designated for the mixed team.
- **Evidence:** Diogo Paes was on BRA's roster for the American Cup, but BRA went out in round 1. At the Youth Olympic
  Games, the medallists page lists the gymnasts whose scores counted and the final pair, and leaves out CHN's other
  entries.

### 4.5 Record where each team goes next

- **Recorded:** 28 December 2026.
- **Decision:** Write the next stage beside the `Q`.
- **Reason:** Teams from one ranking can go to different stages, which `Q` alone does not show.
- **Evidence:** The Swiss Cup sends its leader to the semi-finals and the other four teams to the knockout. The DTB Mixed
  Cup sends two teams to each final.

## 5. Display

### 5.1 Count the whole division

- **Recorded:** 28 December 2026.
- **Decision:** Count athletes, nations and teams from every mixed team in the division, not only from the final.
- **Evidence:** The Youth Olympic Games had 78 athletes from 29 nations, but the final had 24 athletes from 12.

## 6. Follow-ups

No imported mixed meet breaks a rule. The gaps in the application are in
[mixed-teams.md](mixed-teams.md#7-gaps-in-the-application).
