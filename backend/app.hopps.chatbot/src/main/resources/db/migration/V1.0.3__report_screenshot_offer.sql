-- Report mode offers to attach a screenshot before the draft
alter table chat_message drop constraint chat_message_kind_check;
alter table chat_message add constraint chat_message_kind_check
    check (kind in ('FAQ', 'EXPLAIN', 'UNKNOWN', 'REPORT_QUESTION', 'REPORT_SCREENSHOT', 'REPORT_DRAFT'));
