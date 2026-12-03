-- Support access: platform admins (realm role admin) act in any organization as its owner, without a membership.
--
-- Each time an admin opens an organization from the admin portal, a row is written here: who, which organization,
-- when. Like impersonation_audit it has no foreign keys and is never pruned: the record outlives the organization and
-- the account, so the identifiers, the e-mail address and the slug are copies taken at that moment.
create sequence support_access_audit_seq start with 1 increment by 50;

create table support_access_audit (
    id                bigint       not null,
    actor_keycloak_id varchar(255) not null,
    actor_email       varchar(255),
    organization_id   bigint       not null,
    organization_slug varchar(255) not null,
    created_at        timestamptz  not null,
    primary key (id)
);

create index idx_support_access_audit_created on support_access_audit (created_at desc);
create index idx_support_access_audit_organization on support_access_audit (organization_id, created_at desc);

-- Changes made through support access are marked in the audit trail, next to the association a manager acted through
-- (via_verband_id): the actor is named as for anyone, the mark tells that they acted as hopps support.
alter table audit_log
    add column via_platform_admin boolean not null default false;
