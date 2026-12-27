-- Memberships whose role comes from a group at the identity provider (Authentik, app.hopps.org.auth.authentik.role-groups.*).
-- hopps keeps such a role in line with the person's groups on every login and removes the membership once they are in
-- none of the mapped groups any more; members cannot change or remove it in hopps. Memberships from invitations, the
-- sign-up and the initial setup keep false.
alter table member_verein
    add column role_from_identity_provider boolean not null default false;
