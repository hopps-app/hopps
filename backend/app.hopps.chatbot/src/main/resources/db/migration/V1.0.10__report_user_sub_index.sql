-- "My reports": the list of a logged-in person finds their reports by account.
create index idx_forwarded_question_user_sub on forwarded_question (user_sub, created_at desc);
