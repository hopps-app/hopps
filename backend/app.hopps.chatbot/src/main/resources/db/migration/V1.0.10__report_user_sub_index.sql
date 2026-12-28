-- "My reports": the list of a logged-in person finds their reports by account.
create index idx_report_user_sub on report (user_sub, created_at desc);
