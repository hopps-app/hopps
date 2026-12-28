-- A screenshot that a report took outlives the conversation it came from: deleting the conversation after the
-- retention period only clears the link. Screenshots no report took are deleted by their own cleanup.
alter table report_attachment
    alter column conversation_id drop not null;

alter table report_attachment
    drop constraint report_attachment_conversation_id_fkey;

alter table report_attachment
    add constraint report_attachment_conversation_id_fkey
        foreign key (conversation_id) references conversation (id) on delete set null;

create index idx_report_done_at on report (done_at);
create index idx_report_answered_at on report (answered_at);
