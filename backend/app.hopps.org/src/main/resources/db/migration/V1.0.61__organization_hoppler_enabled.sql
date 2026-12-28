-- Whether the assistant Hoppler is offered to the members of the organization.
alter table organization add column hopplerenabled boolean not null default true;
