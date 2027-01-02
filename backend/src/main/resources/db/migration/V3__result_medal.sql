-- The medal each result won, apart from its rank: where awards are limited per country, a third compatriot
-- keeps the rank and the next athlete takes the medal (docs/mag-wag-meets.md, 3.5)

alter table team_result add column medal_code varchar(10);
alter table all_around_result add column medal_code varchar(10);
alter table apparatus_result add column medal_code varchar(10);

-- Until now a final ranking's first three ranks were its medals
update team_result
set medal_code = case rank when 1 then 'GOLD' when 2 then 'SILVER' else 'BRONZE' end
where rank between 1 and 3
  and (rank_status_code is null or rank_status_code <> 'HORS_CONCOURS')
  and ranking_id in (select id from ranking where purpose_code = 'FINAL');

update all_around_result
set medal_code = case rank when 1 then 'GOLD' when 2 then 'SILVER' else 'BRONZE' end
where rank between 1 and 3
  and (rank_status_code is null or rank_status_code <> 'HORS_CONCOURS')
  and ranking_id in (select id from ranking where purpose_code = 'FINAL');

update apparatus_result
set medal_code = case rank when 1 then 'GOLD' when 2 then 'SILVER' else 'BRONZE' end
where rank between 1 and 3
  and (rank_status_code is null or rank_status_code <> 'HORS_CONCOURS')
  and ranking_id in (select id from ranking where purpose_code = 'FINAL');
