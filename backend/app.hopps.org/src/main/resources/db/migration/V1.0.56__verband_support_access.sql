-- Support access for associations: a platform admin (realm role admin) opens an association from the admin portal and
-- manages it like its managers, without an appointment.
--
-- The opening is recorded in support_access_audit like that of an organization. A row names either an organization or
-- an association, never both; like the organization fields, the association's id and slug are copies taken at that
-- moment, without a foreign key.
alter table support_access_audit
    alter column organization_id drop not null,
    alter column organization_slug drop not null,
    add column verband_id   bigint,
    add column verband_slug varchar(255),
    add constraint chk_support_access_audit_target check (
        (organization_id is not null and organization_slug is not null and verband_id is null and verband_slug is null)
        or (organization_id is null and organization_slug is null and verband_id is not null and verband_slug is not null));

create index idx_support_access_audit_verband on support_access_audit (verband_id, created_at desc);
