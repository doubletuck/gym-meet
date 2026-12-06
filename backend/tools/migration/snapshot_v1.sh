#!/bin/sh
# Phase 0 of backend/docs/archive/migration-plan.md: snapshot a v1 database (default gymmeet_v1) into
# snapshot-v1/*.csv, keyed by values that survive the move to v2 (a division is its v1
# event title, discipline and age category; an athlete is surname, given name, discipline).
set -e
DB=${1:-gymmeet_v1}
OUT=$(dirname "$0")/snapshot-v1
mkdir -p "$OUT"
q() { docker exec gym-meet-postgres psql -U postgres -d "$DB" -v ON_ERROR_STOP=1 -Atc "copy ($2) to stdout with csv header" > "$OUT/$1.csv"; }

COMP="c.type_code||coalesce(' '||c.apparatus_code,'')||coalesce(' r'||c.round,'')||coalesce(' p'||c.part,'')"

q divisions "select e.title, f.discipline_code discipline, f.age_category_code age, e.slug, e.short_name, e.fig_event_number, e.start_date, e.end_date,
  f.team_format_code, f.aa_format_code, f.apparatus_format_code
  from event_format f join event e on e.id=f.event_id order by 1,2,3"

q counts "select e.title, x.discipline, x.age, x.what, x.n from event e join (
  select event_id, discipline_code discipline, age_category_code age, 'competitions' what, count(*) n from competition group by 1,2,3
  union all select c.event_id, c.discipline_code, c.age_category_code, 'scores', count(*) from score s join competition c on c.id=s.competition_id group by 1,2,3
  union all select c.event_id, c.discipline_code, c.age_category_code, 'judges', count(*) from judge j join competition c on c.id=j.competition_id group by 1,2,3
  union all select event_id, discipline_code, age_category_code, 'rankings', count(*) from ranking group by 1,2,3
  union all select r.event_id, r.discipline_code, r.age_category_code, 'team results', count(*) from team_result t join ranking r on r.id=t.ranking_id group by 1,2,3
  union all select r.event_id, r.discipline_code, r.age_category_code, 'all-around results', count(*) from all_around_result t join ranking r on r.id=t.ranking_id group by 1,2,3
  union all select r.event_id, r.discipline_code, r.age_category_code, 'apparatus results', count(*) from apparatus_result t join ranking r on r.id=t.ranking_id group by 1,2,3
  union all select r.event_id, r.discipline_code, r.age_category_code, 'team result scores', count(*) from team_result_score l join team_result t on t.id=l.team_result_id join ranking r on r.id=t.ranking_id group by 1,2,3
  union all select event_id, discipline_code, age_category_code, 'teams', count(*) from team group by 1,2,3
  union all select p.event_id, a.discipline_code, null, 'participants', count(*) from participant p join athlete a on a.id=p.athlete_id group by 1,2,3
) x on x.event_id=e.id order by 1,2,3,4"

q competitions "select e.title, c.discipline_code, c.age_category_code, $COMP competition, c.competition_date,
  (select count(*) from score s where s.competition_id=c.id) scores
  from competition c join event e on e.id=c.event_id order by 1,2,3,4"

q participants "select e.title, a.discipline_code, a.surname, a.given_name, p.bib_number, p.noc, p.entry_status_code, cl.name club
  from participant p join event e on e.id=p.event_id join athlete a on a.id=p.athlete_id left join club cl on cl.id=p.club_id order by 1,2,3,4"

q scores "select e.title, c.discipline_code, c.age_category_code, $COMP competition, a.discipline_code athlete_discipline, a.surname, a.given_name,
  s.apparatus_code, s.difficulty, s.execution, s.bonus, s.penalty, s.sj_penalty, s.score, s.status_code,
  s.second_difficulty, s.second_execution, s.second_score, s.second_status_code, s.combined_bonus, s.combined_sj_penalty, s.total_score
  from score s join competition c on c.id=s.competition_id join event e on e.id=c.event_id join participant p on p.id=s.participant_id join athlete a on a.id=p.athlete_id
  order by 1,2,3,4,5,6,7,8"

RANK="r.type_code||coalesce(' '||r.apparatus_code,'')||' '||r.purpose_code||' of '||(select string_agg($COMP, '+' order by $COMP) from ranking_competition rc join competition c on c.id=rc.competition_id where rc.ranking_id=r.id)"

q team_results "select e.title, r.discipline_code, r.age_category_code, $RANK ranking, t.name team, t.noc, x.total_score, x.sj_penalty, x.rank, x.rank_status_code, x.qualification_result_code
  from team_result x join ranking r on r.id=x.ranking_id join event e on e.id=r.event_id join team t on t.id=x.team_id order by 1,2,3,4,5"

q all_around_results "select e.title, r.discipline_code, r.age_category_code, $RANK ranking, a.surname, a.given_name, x.total_score, x.sj_penalty, x.rank, x.rank_status_code, x.qualification_result_code
  from all_around_result x join ranking r on r.id=x.ranking_id join event e on e.id=r.event_id join participant p on p.id=x.participant_id join athlete a on a.id=p.athlete_id order by 1,2,3,4,5,6"

q apparatus_results "select e.title, r.discipline_code, r.age_category_code, $RANK ranking, a.surname, a.given_name, x.total_score, x.rank, x.rank_status_code, x.qualification_result_code
  from apparatus_result x join ranking r on r.id=x.ranking_id join event e on e.id=r.event_id join participant p on p.id=x.participant_id join athlete a on a.id=p.athlete_id order by 1,2,3,4,5,6"

q team_result_scores "select e.title, r.discipline_code, r.age_category_code, $RANK ranking, t.name team, a.discipline_code athlete_discipline, a.surname, a.given_name,
  (select $COMP from competition c where c.id=s.competition_id) competition, s.apparatus_code, l.role_code
  from team_result_score l join team_result x on x.id=l.team_result_id join ranking r on r.id=x.ranking_id join event e on e.id=r.event_id join team t on t.id=x.team_id
  join score s on s.id=l.score_id join participant p on p.id=s.participant_id join athlete a on a.id=p.athlete_id order by 1,2,3,4,5,6,7,8,9,10"

q judges "select e.title, c.discipline_code, c.age_category_code, $COMP competition, j.discipline_code panel, j.apparatus_code, j.function_code, j.surname, j.given_name, j.noc_code
  from judge j join competition c on c.id=j.competition_id join event e on e.id=c.event_id order by 1,2,3,4,5,6,7,8,9"

wc -l "$OUT"/*.csv
