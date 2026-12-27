-- Remembers whether an invitation created the person's identity provider account. Only such an account, still unused
-- and without any other membership, may move to a corrected address; any other person keeps their account, and a
-- corrected address becomes an invitation of its own.
--
-- Existing memberships cannot tell, so they count as not created by their invitation: correcting their address takes
-- the person out of the organization and invites the new address instead of moving the account.
alter table member_verein
    add column created_by_invitation boolean not null default false;
