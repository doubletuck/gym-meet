-- Where a team went on to, the rotation of a routine, and how a ranking's ranks were set (docs/mixed-teams.md)

alter table team_result add column next_competition_id bigint;
alter table team_result add constraint fk_team_result_next_competition
    foreign key (next_competition_id) references competition (id);
create index ix_team_result_next_competition on team_result (next_competition_id);

alter table score add column rotation integer;

-- Every ranking stored so far was imported as printed
alter table ranking add column rank_basis_code varchar(20) default 'PRINTED' not null;
