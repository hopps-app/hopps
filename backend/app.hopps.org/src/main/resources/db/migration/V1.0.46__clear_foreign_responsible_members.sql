-- A bommel's responsible member has to belong to the bommel's organization. Until now a member who left an
-- organization but stayed in another one remained responsible for the bommels of the organization they left, and
-- before body ids were checked a member of another organization could be stored as well. Both are cleared here.
--
-- A bommel's organization is the one whose root bommel (organization.rootbommel_id) it sits under (bommel.parent_id).
with recursive bommel_organization (bommel_id, organization_id) as (
    select o.rootbommel_id, o.id
    from organization o
    where o.rootbommel_id is not null

    union

    select b.id, bo.organization_id
    from bommel b
             join bommel_organization bo on b.parent_id = bo.bommel_id
)
update bommel b
set responsiblemember_id = null
from bommel_organization bo
where bo.bommel_id = b.id
  and b.responsiblemember_id is not null
  and not exists (select 1
                  from member_verein mv
                  where mv.member_id = b.responsiblemember_id
                    and mv.organizations_id = bo.organization_id);
