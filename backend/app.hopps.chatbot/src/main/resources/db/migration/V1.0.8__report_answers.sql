-- Hoppler: the answer of the team to a forwarded question (#940). Either the FAQ entry that answers it, or a text that
-- is only for this question; never both. The chat message of an unknown answer points to its row in the question log,
-- so the log row can be marked as forwarded without the log knowing a conversation.

alter table forwarded_question
    add column answer_text   text,
    add column faq_entry_id  varchar(255) references faq_entry (id),
    add column answered_by   varchar(255),
    add column answered_at   timestamptz,
    add constraint forwarded_question_one_answer check (answer_text is null or faq_entry_id is null);

alter table chat_message
    add column question_log_id bigint references question_log (id) on delete set null;
