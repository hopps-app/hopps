-- Every membership gets its own invitation status and the name the person was invited under. Until now the status sat
-- on the person only, so someone with an account would show up as active in every organization they are invited to.
-- A membership turns ACTIVE once the person works in exactly that organization; until then the member list shows the
-- invitation name.
--
-- Existing memberships take the status of their person. Pending ones (not ACTIVE) take the person's name as the
-- invitation name: so far a person was invited into one organization only, under the name stored on the person.
-- A membership written without a status (one that does not come through an invitation) is ACTIVE, like in the entity.
alter table member_verein
    add column status             varchar(32) not null default 'ACTIVE',
    add column invited_first_name varchar(255),
    add column invited_last_name  varchar(255);

update member_verein mv
set status             = m.status,
    invited_first_name = case when m.status <> 'ACTIVE' then m.firstname end,
    invited_last_name  = case when m.status <> 'ACTIVE' then m.lastname end
from member m
where m.id = mv.member_id;
