-- Auslagen: a receipt someone paid out of their own pocket (privately paid) starts a small reimbursement workflow.
-- The person responsible for the receipt's bommel, or someone who keeps the books, pays the money back and marks it as
-- reimbursed, or rejects it with a reason.
--
-- The reimbursement belongs to exactly one receipt, so it lives on the document row: it is deleted with the receipt and
-- shows up in the receipt's audit trail. reimbursement_status is null for receipts that are not reimbursed through
-- hopps, including every receipt marked privately paid before this migration (they predate the workflow, and starting
-- it for them now would flood the list with long-settled expenses).
alter table document
    add column reimbursement_status        varchar(32),
    add column reimbursement_payee_name    varchar(255),
    add column reimbursement_iban          varchar(34),
    add column reimbursement_email         varchar(255),
    add column reimbursement_reimbursed_on date,
    add column reimbursement_decided_at    timestamptz,
    add column reimbursement_decided_by    varchar(255),
    add column reimbursement_reject_reason text;

alter table document
    add constraint chk_document_reimbursement_status
        check (reimbursement_status in ('OPEN', 'REIMBURSED', 'REJECTED'));

create index idx_document_reimbursement_status on document (organization_id, reimbursement_status)
    where reimbursement_status is not null;
