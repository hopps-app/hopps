-- Category groups the owner presets (and, later, an association): `preset` marks a group or value as given, which the
-- organization's admins may hide but not delete, move or reshape. `preset_source` says who gave the group (OWNER or
-- VERBAND) and is set exactly when the group is a preset. `extension_rule` says what admins may add to a preset group:
-- NONE (nothing, only hide), CHILDREN_ONLY (own children under preset top-level values) or FREE (own top-level values
-- too). Existing groups and values are the organization's own: no preset, rule FREE.
alter table category_group
    add column preset         boolean     not null default false,
    add column preset_source  varchar(16) null,
    add column extension_rule varchar(16) not null default 'FREE',
    add constraint ck_category_group_preset_source
        check ((preset and preset_source in ('OWNER', 'VERBAND')) or (not preset and preset_source is null)),
    add constraint ck_category_group_extension_rule
        check (extension_rule in ('NONE', 'CHILDREN_ONLY', 'FREE'));

alter table category_group_value
    add column preset boolean not null default false;
