-- REPORT_SCREENSHOT is longer than the column allowed
alter table chat_message alter column kind type varchar(32);
