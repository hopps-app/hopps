-- The organization a member last selected, used when a request does not name one (X-Hopps-Organization header).
-- Cleared when the organization is deleted; a stale value without membership is ignored by the resolver.
alter table member
    add column last_organization_id bigint references organization (id) on delete set null;
