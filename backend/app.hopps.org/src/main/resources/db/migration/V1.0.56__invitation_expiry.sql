-- Invitations expire after the retention period hopps.retention.invitations, counted from invited_at. An expired
-- membership has the status EXPIRED: it stays in the member list, gives no access, and can be invited again.
--
-- Pending invitations from before have no send date: they count from today, so none expires right away.
alter table member_verein
    add column invited_at timestamptz;

update member_verein
set invited_at = now()
where status in ('INVITED', 'INVITATION_FAILED');

create index idx_member_verein_pending_invited_at on member_verein (invited_at)
    where status in ('INVITED', 'INVITATION_FAILED');

-- Whether hopps created the person's identity provider account. Only such an account is ever deleted by hopps: when the
-- person is deleted, or when their invitation expired before they used it.
--
-- Existing persons count as created by hopps only where an invitation recorded it (created_by_invitation on a
-- membership or an appointment as association manager). Founders' accounts from before are never deleted.
alter table member
    add column account_created_by_hopps boolean not null default false;

update member m
set account_created_by_hopps = true
where exists (select 1 from member_verein mv where mv.member_id = m.id and mv.created_by_invitation)
   or exists (select 1 from verband_manager vm where vm.member_id = m.id and vm.created_by_invitation);
