-- Position of a bommel among its siblings (0 = first), so the order in the structure can be changed.
alter table bommel add column position integer not null default 0;

update bommel b
set position = ranked.pos
from (select id, row_number() over (partition by parent_id order by id) - 1 as pos from bommel) ranked
where b.id = ranked.id;
