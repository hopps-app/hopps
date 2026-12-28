import { MemberRoleInput, MemberStatus, MemberUpdateInput, NewMemberInput, OrganizationMemberResponse, Role } from '@hopps/api-client';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Info, Pencil, Trash2, UserPlus, Users } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { SectionCard } from '@/components/common/SectionCard';
import { AddUserDialog, type NewUserValues } from '@/components/Organization/AddUserDialog';
import { EditUserDialog, type EditUserValues } from '@/components/Organization/EditUserDialog';
import { OrganizationUsersSkeleton } from '@/components/Organization/OrganizationDetailsSkeleton';
import { roleSelectItems } from '@/components/Organization/roles';
import { SetupLinkDialog } from '@/components/Organization/SetupLinkDialog';
import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import Select from '@/components/ui/Select';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { useHasPermission } from '@/hooks/queries';
import { useInstance } from '@/hooks/use-instance';
import { useToast } from '@/hooks/use-toast';
import { memberConflict } from '@/lib/memberConflict';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

/** Class pairs rather than inline styles, so every tone can carry its dark-mode counterpart. */
const AVATAR_TONES = [
    'bg-[#F3EAFB] text-[#7E3FB4] dark:bg-[#33204A] dark:text-[#C9A6E6]',
    'bg-[#E7F4EC] text-[#1F7A50] dark:bg-[#16301F] dark:text-[#7FD3A0]',
    'bg-[#FBF1DD] text-[#B47C18] dark:bg-[#33280F] dark:text-[#E4B75B]',
    'bg-[#F1F1F4] text-[#6B6B76] dark:bg-[var(--surface-track)] dark:text-[#A0A0AC]',
];

// One grid for the whole user list, with each row as a subgrid: the columns are sized across all rows, so a long
// status pill ("Einladung fehlgeschlagen") no longer shifts that one row's columns out of line with the others.
// Below lg the email moves under the name, so name, role and status fit next to the sidebar without scrolling.
const USER_LIST_GRID =
    'grid grid-cols-[minmax(0,1fr)_auto_auto] lg:grid-cols-[minmax(150px,1.5fr)_minmax(150px,1.4fr)_minmax(140px,1fr)_minmax(104px,auto)] gap-x-3';
// Same columns plus one for the edit and remove buttons, for users who may manage members.
const USER_LIST_GRID_WITH_ACTIONS =
    'grid grid-cols-[minmax(0,1fr)_auto_auto_72px] lg:grid-cols-[minmax(150px,1.5fr)_minmax(150px,1.4fr)_minmax(140px,1fr)_minmax(104px,auto)_72px] gap-x-3';
const USER_ROW = 'col-span-full grid grid-cols-subgrid';

/** Remembers per organization and browser that the owner has seen the notice about the new roles (issue #959). */
const ROLES_NOTICE_KEY = 'hopps.rolesNotice.dismissed';

function rolesNoticeDismissed(slug: string | undefined): boolean {
    try {
        return !!slug && localStorage.getItem(`${ROLES_NOTICE_KEY}.${slug}`) === '1';
    } catch {
        return false;
    }
}

function dismissRolesNotice(slug: string | undefined) {
    try {
        if (slug) localStorage.setItem(`${ROLES_NOTICE_KEY}.${slug}`, '1');
    } catch {
        // Without storage the notice simply shows again next time.
    }
}

function displayName(member: OrganizationMemberResponse): string {
    return [member.firstName, member.lastName].filter(Boolean).join(' ') || member.email || '';
}

/** One tone per {@link MemberStatus}: gold while the invitation is pending, red once it could not be delivered. */
const STATUS_TONES: Record<MemberStatus, string> = {
    ACTIVE: 'bg-[#E7F4EC] text-[#1F7A50] dark:bg-[#16301F] dark:text-[#7FD3A0]',
    INVITED: 'bg-[#FBF1DD] text-[#B47C18] dark:bg-[#33280F] dark:text-[#E4B75B]',
    INVITATION_FAILED: 'bg-[#FBE9E7] text-[#B4342A] dark:bg-[#3A1D19] dark:text-[#F0958A]',
    NO_ACCESS: 'bg-[#F1F1F4] text-[#6B6B76] dark:bg-[var(--surface-track)] dark:text-[#A0A0AC]',
};

function StatusPill({ status }: { status: MemberStatus }) {
    const { t } = useTranslation();
    const tone = STATUS_TONES[status] ?? STATUS_TONES.NO_ACCESS;
    return (
        <span className={`inline-flex w-fit items-center rounded-full px-2.5 py-1 text-[12px] font-bold whitespace-nowrap ${tone}`}>
            {t(`organization.details.users.status.${status}`)}
        </span>
    );
}

function UserAvatar({ name }: { name: string }) {
    const initials =
        name
            .split(/\s+/)
            .filter(Boolean)
            .slice(0, 2)
            .map((part) => part[0]?.toUpperCase() ?? '')
            .join('') || '?';
    const tone = AVATAR_TONES[[...name].reduce((sum, char) => sum + char.charCodeAt(0), 0) % AVATAR_TONES.length];
    return (
        <span aria-hidden="true" className={`w-[30px] h-[30px] rounded-full grid place-items-center text-[12px] font-extrabold flex-shrink-0 ${tone}`}>
            {initials}
        </span>
    );
}

/** The people of the organization with their roles, and who may invite, change and remove them. */
export function MembersSection() {
    const { t } = useTranslation();
    const { toast } = useToast();
    const organization = useStore((state) => state.organization);
    const queryClient = useQueryClient();
    const [addUserOpen, setAddUserOpen] = useState(false);
    // Set-password link of a just added person whose invitation email could not be sent, for the admin to pass on.
    const [setupLink, setSetupLink] = useState<{ link: string; name: string } | null>(null);

    const handleAddUser = useCallback(
        async (values: NewUserValues) => {
            const input = new NewMemberInput();
            input.firstName = values.firstName;
            input.lastName = values.lastName;
            input.email = values.email;
            input.role = values.role;

            let added: OrganizationMemberResponse;
            try {
                added = await apiService.orgService.addOrganizationMember(input);
            } catch (error) {
                console.error('Failed to add member:', error);
                const conflict = memberConflict(error);
                if (conflict === 'invitationChanged') {
                    toast({ title: t('organization.details.users.invitationChanged'), variant: 'error' });
                    await queryClient.invalidateQueries({ queryKey: ['organization', organization?.slug, 'members'] });
                } else {
                    toast({ title: t(`organization.details.users.add.${conflict === 'alreadyMember' ? 'alreadyMember' : 'error'}`), variant: 'error' });
                }
                // Rethrow so the dialog stays open and the entered values are not lost.
                throw error;
            }

            await queryClient.invalidateQueries({ queryKey: ['organization', organization?.slug, 'members'] });
            toast({ title: t('organization.details.users.add.success'), variant: 'success' });
            if (added.setupLink) {
                setSetupLink({ link: added.setupLink, name: `${added.firstName ?? ''} ${added.lastName ?? ''}`.trim() });
            }
        },
        [organization?.slug, queryClient, t, toast]
    );

    const slug = organization?.slug;
    // The backend calls a hopps user linked to an organization a "Member" — these are not club members.
    const { data: users = [], isLoading: usersLoading } = useQuery<OrganizationMemberResponse[]>({
        queryKey: ['organization', slug, 'members'],
        queryFn: () => apiService.orgService.members(slug!),
        enabled: !!slug,
    });
    // The association the organization belongs to and its managers, who act as its owners without being members.
    // Shown to every member (transparency); nobody can remove them here.
    // A single-tenant installation has no associations, so nothing is asked there. (With several organizations, a
    // member who works here already changes their name and address themselves, so there is nothing to edit for them.)
    const isSingleOrganization = useInstance().tenancy === 'single';
    const { data: verbandAccess, isSuccess: verbandAccessKnown } = useQuery({
        queryKey: ['organization', slug, 'verband-access'],
        queryFn: () => apiService.orgService.getMyVerbandAccess(),
        enabled: !!slug && !isSingleOrganization,
    });
    const verband = verbandAccess?.verband as { slug?: string; name?: string } | undefined;
    const verbandManagers = verbandAccess?.managers ?? [];
    // In an organization of an association nobody can be made owner: its managers act as the owners (the backend refuses too).
    // Until the lookup has succeeded (still running, or failed) it counts as an association organization, so OWNER
    // neither flashes up nor falls back to being offered. Without associations (single mode) nothing is looked up.
    const ownerAssignable = isSingleOrganization || (verbandAccessKnown && !verband);
    const canManageMembers = useHasPermission('MANAGE_MEMBERS');
    const canManageRoles = useHasPermission('MANAGE_ROLES');
    // Appointing, changing and removing owners is for owners only (the backend refuses it for anyone else).
    const canManageOwners = useHasPermission('MANAGE_OWNERS');
    // Only the owner changes the organization details; everyone else sees them (issue #959).
    const canManageOrganization = useHasPermission('MANAGE_ORGANIZATION');
    const currentUserEmail = useStore((state) => state.user?.email)?.toLowerCase();

    const [memberToRemove, setMemberToRemove] = useState<OrganizationMemberResponse | null>(null);
    const [removingMember, setRemovingMember] = useState(false);
    const handleRemoveMember = useCallback(async () => {
        if (memberToRemove?.id == null) return;
        setRemovingMember(true);
        try {
            await apiService.orgService.removeOrganizationMember(memberToRemove.id);
            await queryClient.invalidateQueries({ queryKey: ['organization', slug, 'members'] });
            toast({ title: t('organization.details.users.remove.success'), variant: 'success' });
            setMemberToRemove(null);
        } catch (error) {
            console.error('Failed to remove member:', error);
            toast({ title: t('organization.details.users.remove.error'), variant: 'error' });
        } finally {
            setRemovingMember(false);
        }
    }, [memberToRemove, queryClient, slug, t, toast]);
    const userListGrid = canManageMembers ? USER_LIST_GRID_WITH_ACTIONS : USER_LIST_GRID;

    const [memberToEdit, setMemberToEdit] = useState<OrganizationMemberResponse | null>(null);
    const handleEditMember = useCallback(
        async (member: OrganizationMemberResponse, values: EditUserValues) => {
            if (member.id == null) return;
            const input = new MemberUpdateInput();
            input.firstName = values.firstName;
            input.lastName = values.lastName;
            input.email = values.email;
            let updated: OrganizationMemberResponse;
            try {
                updated = await apiService.orgService.updateOrganizationMember(member.id, input);
            } catch (error) {
                console.error('Failed to update member:', error);
                const conflict = memberConflict(error);
                if (conflict === 'invitationChanged') {
                    toast({ title: t('organization.details.users.invitationChanged'), variant: 'error' });
                    await queryClient.invalidateQueries({ queryKey: ['organization', slug, 'members'] });
                    throw error;
                }
                const editKey = conflict === 'alreadyMember' || conflict === 'nameManagedByPerson' ? conflict : 'error';
                toast({ title: t(`organization.details.users.edit.${editKey}`), variant: 'error' });
                // Rethrow so the dialog stays open and the entered values are not lost.
                throw error;
            }
            await queryClient.invalidateQueries({ queryKey: ['organization', slug, 'members'] });
            toast({ title: t('organization.details.users.edit.success'), variant: 'success' });
            if (updated.setupLink) {
                setSetupLink({ link: updated.setupLink, name: `${updated.firstName ?? ''} ${updated.lastName ?? ''}`.trim() });
            }
        },
        [queryClient, slug, t, toast]
    );

    const [changingRoleOf, setChangingRoleOf] = useState<number | null>(null);
    const handleChangeRole = useCallback(
        async (member: OrganizationMemberResponse, role: Role) => {
            if (member.id == null || role === member.role) return;
            setChangingRoleOf(member.id);
            try {
                const input = new MemberRoleInput();
                input.role = role;
                await apiService.orgService.changeOrganizationMemberRole(member.id, input);
                await queryClient.invalidateQueries({ queryKey: ['organization', slug, 'members'] });
                toast({ title: t('organization.details.users.changeRole.success'), variant: 'success' });
            } catch (error) {
                console.error('Failed to change member role:', error);
                toast({ title: t('organization.details.users.changeRole.error'), variant: 'error' });
            } finally {
                setChangingRoleOf(null);
            }
        },
        [queryClient, slug, t, toast]
    );

    // Shown once to the owner after roles were introduced; existing members all hold the board role by then.
    const [rolesNoticeHidden, setRolesNoticeHidden] = useState(() => rolesNoticeDismissed(slug));
    useEffect(() => setRolesNoticeHidden(rolesNoticeDismissed(slug)), [slug]);
    const showRolesNotice = canManageMembers && !rolesNoticeHidden && users.length > 1;

    return (
        <>
            <div className="min-w-0 pb-0">
                <div className="min-w-0">
                    <SectionCard
                        icon={<Users size={19} aria-hidden="true" />}
                        title={t('organization.details.users.title')}
                        action={
                            canManageMembers && (
                                <button
                                    type="button"
                                    onClick={() => setAddUserOpen(true)}
                                    className="inline-flex flex-shrink-0 items-center gap-2 rounded-[var(--btn-radius)] bg-[#ECE0F6] px-4 py-2 text-[13.5px] font-bold text-[#7E3FB4] transition-colors hover:bg-[#F3EAFB] dark:bg-[#33204A] dark:text-[#D2AEEE] dark:hover:bg-[#3E2859]"
                                >
                                    <UserPlus size={15} aria-hidden="true" />
                                    {t('organization.details.users.add.button')}
                                </button>
                            )
                        }
                    >
                        {showRolesNotice && (
                            <div
                                role="note"
                                data-testid="roles-notice"
                                className="mb-3 flex items-start gap-3 rounded-[12px] bg-[#F3EAFB] px-4 py-3 text-[13.5px] leading-snug text-[#5E2D88] dark:bg-[#2A1E38] dark:text-[#D2AEEE]"
                            >
                                <Info size={16} aria-hidden="true" className="mt-[2px] flex-shrink-0" />
                                <div className="flex flex-1 flex-col gap-1">
                                    <span className="font-bold">{t('organization.details.users.rolesNotice.title')}</span>
                                    <span>{t('organization.details.users.rolesNotice.text')}</span>
                                </div>
                                <Button
                                    type="button"
                                    variant="tonal"
                                    size="sm"
                                    className="flex-shrink-0"
                                    onClick={() => {
                                        dismissRolesNotice(slug);
                                        setRolesNoticeHidden(true);
                                    }}
                                >
                                    {t('organization.details.users.rolesNotice.dismiss')}
                                </Button>
                            </div>
                        )}
                        {usersLoading ? (
                            <OrganizationUsersSkeleton />
                        ) : users.length === 0 ? (
                            <p className="py-4 text-[13.5px] text-[#9A9AA3] dark:text-[#7A7A86]">{t('organization.details.users.empty')}</p>
                        ) : (
                            // Scoped to this table only: at narrow widths the grid's minimum column widths no
                            // longer fit, and this scrolls on its own instead of shifting the whole page sideways.
                            <div className="overflow-x-auto">
                                <div className={userListGrid}>
                                    <div
                                        className={`${USER_ROW} px-1 pb-2 text-[12px] font-bold uppercase tracking-[0.04em] text-[#6B6B76] dark:text-[#A0A0AC]`}
                                    >
                                        <span>{t('organization.details.users.name')}</span>
                                        <span className="hidden lg:block">{t('organization.details.users.email')}</span>
                                        <span>{t('organization.details.users.role')}</span>
                                        <span>{t('organization.details.users.status.title')}</span>
                                        {canManageMembers && <span />}
                                    </div>
                                    {users.map((user) => {
                                        const name = displayName(user);
                                        // Nobody can remove themselves (the backend refuses too).
                                        const isCurrentUser = !!currentUserEmail && user.email?.toLowerCase() === currentUserEmail;
                                        // Nobody changes their own role, and only owners change an owner's (the backend refuses too).
                                        // A role from an Authentik group follows the groups there and cannot be changed or removed here.
                                        const roleFromIdentityProvider = user.roleFromIdentityProvider === true;
                                        const canChangeRole =
                                            canManageRoles && !isCurrentUser && !roleFromIdentityProvider && (user.role !== 'OWNER' || canManageOwners);
                                        return (
                                            <div
                                                key={user.id ?? user.email}
                                                className={`${USER_ROW} items-center px-1 py-[11px] border-t border-[#E9E9EE] dark:border-[var(--border-soft)]`}
                                            >
                                                <span className="flex items-center gap-2.5 text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5] min-w-0">
                                                    <UserAvatar name={name} />
                                                    <span className="flex min-w-0 flex-col">
                                                        <span className="truncate">
                                                            {name}
                                                            {isCurrentUser && (
                                                                <span className="ml-1 font-normal text-[#6B6B76] dark:text-[#A0A0AC]">
                                                                    {t('organization.details.users.you')}
                                                                </span>
                                                            )}
                                                        </span>
                                                        <span className="truncate text-[13px] font-normal text-[#6B6B76] dark:text-[#A0A0AC] lg:hidden">
                                                            {user.email}
                                                        </span>
                                                    </span>
                                                </span>
                                                <span className="hidden text-[14px] text-[#6B6B76] dark:text-[#A0A0AC] truncate lg:block">{user.email}</span>
                                                {canChangeRole ? (
                                                    <Select
                                                        className="min-w-0"
                                                        size="sm"
                                                        value={user.role}
                                                        items={roleSelectItems(t, canManageOwners, user.role, { ownerAssignable })}
                                                        disabled={changingRoleOf === user.id}
                                                        onValueChanged={(role) => handleChangeRole(user, role as Role)}
                                                        ariaLabel={t('organization.details.users.changeRole.label', { name })}
                                                    />
                                                ) : (
                                                    <span
                                                        className="text-[14px] truncate text-[#6B6B76] dark:text-[#A0A0AC]"
                                                        title={roleFromIdentityProvider ? t('organization.details.users.roleFromIdentityProvider') : undefined}
                                                        data-testid={roleFromIdentityProvider ? 'role-from-identity-provider' : undefined}
                                                    >
                                                        {user.role ? t(`organization.details.users.roles.${user.role}.name`) : '–'}
                                                        {roleFromIdentityProvider && (
                                                            <span className="ml-1 text-[12.5px]">
                                                                {t('organization.details.users.roleFromIdentityProviderShort')}
                                                            </span>
                                                        )}
                                                    </span>
                                                )}
                                                <StatusPill status={user.status ?? 'NO_ACCESS'} />
                                                {canManageMembers && (
                                                    <span className="flex justify-end gap-1">
                                                        {(user.status !== 'ACTIVE' || isSingleOrganization) && (
                                                            <BaseButton
                                                                type="button"
                                                                variant="ghost"
                                                                size="icon"
                                                                onClick={() => setMemberToEdit(user)}
                                                                aria-label={t('organization.details.users.edit.button', { name })}
                                                                title={t('organization.details.users.edit.button', { name })}
                                                                className="h-8 w-8 text-[#9A9AA3] dark:text-[#7A7A86]"
                                                            >
                                                                <Pencil size={16} aria-hidden="true" />
                                                            </BaseButton>
                                                        )}
                                                        {/* Nobody can remove themselves, only owners remove owners, and a role from an Authentik group goes
                                                                with the group (the backend refuses too). */}
                                                        {!isCurrentUser && !roleFromIdentityProvider && (user.role !== 'OWNER' || canManageOwners) && (
                                                            <BaseButton
                                                                type="button"
                                                                variant="ghost"
                                                                size="icon"
                                                                onClick={() => setMemberToRemove(user)}
                                                                aria-label={t('organization.details.users.remove.button', { name })}
                                                                title={t('organization.details.users.remove.button', { name })}
                                                                className="h-8 w-8 text-[#9A9AA3] hover:bg-[#FBE9E7] hover:text-[#B4342A] dark:text-[#7A7A86] dark:hover:bg-[#3A1D19] dark:hover:text-[#F0958A]"
                                                            >
                                                                <Trash2 size={16} aria-hidden="true" />
                                                            </BaseButton>
                                                        )}
                                                    </span>
                                                )}
                                            </div>
                                        );
                                    })}
                                </div>
                            </div>
                        )}
                        {verband && (
                            <div data-testid="verband-access" className="mt-5 border-t border-[#E9E9EE] pt-4 dark:border-[var(--border-soft)]">
                                <h3 className="text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5]">
                                    {t('organization.details.users.verbandAccess.title', { name: verband.name ?? verband.slug })}
                                </h3>
                                <p className="mt-1 text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">{t('organization.details.users.verbandAccess.note')}</p>
                                {verbandManagers.length === 0 ? (
                                    <p className="mt-3 text-[13.5px] text-[#9A9AA3] dark:text-[#7A7A86]">
                                        {t('organization.details.users.verbandAccess.empty')}
                                    </p>
                                ) : (
                                    <ul className="mt-2 flex flex-col">
                                        {verbandManagers.map((manager, index) => (
                                            <li
                                                key={`${index}-${manager}`}
                                                className="flex items-center gap-2.5 py-2 text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5]"
                                            >
                                                <UserAvatar name={manager} />
                                                <span className="truncate">{manager}</span>
                                            </li>
                                        ))}
                                    </ul>
                                )}
                            </div>
                        )}
                    </SectionCard>
                </div>
            </div>

            {/* Outside any form: a portalled dialog still bubbles its submit up the React tree. */}
            <AddUserDialog
                open={addUserOpen}
                canManageOwners={canManageOwners}
                ownerAssignable={ownerAssignable}
                onClose={() => setAddUserOpen(false)}
                onSubmit={handleAddUser}
            />
            <EditUserDialog member={memberToEdit} onClose={() => setMemberToEdit(null)} onSubmit={handleEditMember} />
            <SetupLinkDialog link={setupLink?.link ?? null} name={setupLink?.name ?? ''} onClose={() => setSetupLink(null)} />
            <ConfirmDialog
                open={memberToRemove !== null}
                onOpenChange={(open) => !open && !removingMember && setMemberToRemove(null)}
                title={t('organization.details.users.remove.title')}
                description={t('organization.details.users.remove.description', { name: memberToRemove ? displayName(memberToRemove) : '' })}
                confirmLabel={t('organization.details.users.remove.confirm')}
                onConfirm={handleRemoveMember}
                destructive
                loading={removingMember}
            />
        </>
    );
}
