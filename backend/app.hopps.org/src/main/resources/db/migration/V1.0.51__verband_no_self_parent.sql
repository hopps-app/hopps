-- An association is never its own parent. Longer cycles (an association below one of its own sub-associations) are
-- refused by the application when an association is moved.
alter table verband
    add constraint ck_verband_not_own_parent check (parent_id is null or parent_id <> id);
