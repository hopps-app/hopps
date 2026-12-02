-- Changes by association managers who are no members of the organization are marked with the association they acted
-- through. A copy like the other actor fields of the audit trail, so no foreign key: the entry stays as it is when the
-- association goes.
alter table audit_log
    add column via_verband_id bigint;
