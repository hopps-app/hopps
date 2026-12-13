import { zodResolver } from '@hookform/resolvers/zod';
import {
    Address,
    ApiException,
    Currency,
    MemberRoleInput,
    MemberStatus,
    MemberUpdateInput,
    NewMemberInput,
    OrganizationInput,
    OrganizationMemberResponse,
    OrganizationType,
    Role,
} from '@hopps/api-client';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, Check, Coins, Globe, ImageIcon, Info, Landmark, Lock, Pencil, RotateCw, Trash2, Undo2, Upload, UserPlus, Users } from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { z } from 'zod';

import { SectionCard } from '@/components/common/SectionCard';
import { AddUserDialog, type NewUserValues } from '@/components/Organization/AddUserDialog';
import { EditUserDialog, type EditUserValues } from '@/components/Organization/EditUserDialog';
import { CARD } from '@/components/Organization/layout';
import { OrganizationDetailsSkeleton, OrganizationUsersSkeleton } from '@/components/Organization/OrganizationDetailsSkeleton';
import { roleSelectItems } from '@/components/Organization/roles';
import { SetupLinkDialog } from '@/components/Organization/SetupLinkDialog';
import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import Select from '@/components/ui/Select';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import TextField from '@/components/ui/TextField';
import { useHasPermission } from '@/hooks/queries';
import { useCountries } from '@/hooks/use-countries';
import { useInstance } from '@/hooks/use-instance';
import { usePageTitle } from '@/hooks/use-page-title';
import { useToast } from '@/hooks/use-toast';
import { useUnsavedChangesWarning } from '@/hooks/use-unsaved-changes-warning';
import { SUPPORTED_CURRENCIES, organizationCurrency } from '@/lib/currency';
import { memberConflict } from '@/lib/memberConflict';
import { organizationTypeLabelKey, organizationTypesForCountry } from '@/lib/organizationTypes';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';
import { getErrorBody } from '@/utils/errorUtils';

/** Design system: "Klar" — see the hopps design system tokens (colors.css / typography.css). */
const FONT = '"Hanken Grotesk", "Reddit Sans", sans-serif';

/** Field widths follow the design's 6-column grid; everything collapses to full width on small screens. */
const SPAN: Record<number, string> = {
    1: 'col-span-2 lg:col-span-1',
    2: 'col-span-2 lg:col-span-2',
    3: 'col-span-2 lg:col-span-3',
    4: 'col-span-2 lg:col-span-4',
    6: 'col-span-2 lg:col-span-6',
};

function isoToGerman(iso: string): string {
    const match = iso.match(/^(\d{4})-(\d{2})-(\d{2})$/);
    if (!match) return iso;
    return `${match[3]}.${match[2]}.${match[1]}`;
}

function germanToIso(german: string): string {
    const match = german.match(/^(\d{2})\.(\d{2})\.(\d{4})$/);
    if (!match) return german;
    return `${match[3]}-${match[2]}-${match[1]}`;
}

// ─── Layout primitives ────────────────────────────────────────────────────────

function FieldGrid({ children }: { children: React.ReactNode }) {
    return <div className="grid grid-cols-2 lg:grid-cols-6 gap-[14px]">{children}</div>;
}

/** Positions a field in the 6-column grid and renders the design's optional hint line underneath. */
function GridField({ span, hint, children }: { span: number; hint?: string; children: React.ReactNode }) {
    return (
        <div className={SPAN[span]}>
            {children}
            {hint && <p className="mt-1 text-[12.5px] leading-snug text-[#6B6B76] dark:text-[#A0A0AC]">{hint}</p>}
        </div>
    );
}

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

/**
 * One tone per {@link MemberStatus}: gold while the invitation is pending, red once it could not be delivered, grey once
 * it expired.
 */
const STATUS_TONES: Record<MemberStatus, string> = {
    ACTIVE: 'bg-[#E7F4EC] text-[#1F7A50] dark:bg-[#16301F] dark:text-[#7FD3A0]',
    INVITED: 'bg-[#FBF1DD] text-[#B47C18] dark:bg-[#33280F] dark:text-[#E4B75B]',
    INVITATION_FAILED: 'bg-[#FBE9E7] text-[#B4342A] dark:bg-[#3A1D19] dark:text-[#F0958A]',
    NO_ACCESS: 'bg-[#F1F1F4] text-[#6B6B76] dark:bg-[var(--surface-track)] dark:text-[#A0A0AC]',
    EXPIRED: 'bg-[#F1F1F4] text-[#6B6B76] dark:bg-[var(--surface-track)] dark:text-[#A0A0AC]',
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

/** Mirrors the server-side allow-list in OrganizationLogoService. */
const LOGO_ACCEPTED_TYPES = ['image/png', 'image/jpeg', 'image/svg+xml'];
const LOGO_MAX_SIZE_BYTES = 2 * 1024 * 1024;

/**
 * Vereinslogo card. Picking a file only stages it — the preview switches to the chosen file and the form becomes
 * dirty; the upload itself happens when the user saves.
 */
function LogoCard({
    pendingFile,
    onFileSelected,
    version,
    disabled,
}: {
    pendingFile: File | null;
    onFileSelected: (file: File) => void;
    /** Bumped after a save so a replaced logo is re-fetched even though hasLogo stayed true. */
    version: number;
    disabled: boolean;
}) {
    const { t } = useTranslation();
    const organization = useStore((state) => state.organization);
    const inputRef = useRef<HTMLInputElement>(null);
    const [storedUrl, setStoredUrl] = useState<string | null>(null);

    const hasLogo = !!organization?.hasLogo;

    // A staged file is previewed straight from disk, so nothing is uploaded before the user saves.
    const pendingUrl = useMemo(() => (pendingFile ? URL.createObjectURL(pendingFile) : null), [pendingFile]);
    useEffect(() => {
        return () => {
            if (pendingUrl) URL.revokeObjectURL(pendingUrl);
        };
    }, [pendingUrl]);

    useEffect(() => {
        if (!hasLogo || pendingFile) return;

        let objectUrl: string | null = null;
        let cancelled = false;

        apiService.orgService
            .logoGET()
            .then((res) => {
                if (cancelled) return;
                objectUrl = URL.createObjectURL(res.data);
                setStoredUrl(objectUrl);
            })
            .catch(() => {
                // 404 = the key is on the organization but the object is gone; fall back to the placeholder.
                if (!cancelled) setStoredUrl(null);
            });

        return () => {
            cancelled = true;
            if (objectUrl) URL.revokeObjectURL(objectUrl);
            // Drop the revoked URL so a replaced logo isn't rendered from a dead object URL.
            setStoredUrl(null);
        };
    }, [hasLogo, pendingFile, version]);

    const previewUrl = pendingUrl ?? storedUrl;

    function handleChange(event: React.ChangeEvent<HTMLInputElement>) {
        const file = event.target.files?.[0];
        // Reset the input so picking the same file again still fires a change event.
        event.target.value = '';
        if (file) onFileSelected(file);
    }

    return (
        <section className={`${CARD} px-6 py-5 flex flex-wrap items-center gap-[18px]`}>
            <div className="w-[58px] h-[58px] rounded-[16px] bg-[#F3EAFB] text-[#7E3FB4] dark:bg-[#33204A] dark:text-[#C9A6E6] grid place-items-center flex-shrink-0 overflow-hidden">
                {previewUrl ? (
                    <img src={previewUrl} alt={t('organization.details.logo.alt')} className="w-full h-full object-contain" />
                ) : (
                    <ImageIcon size={26} aria-hidden="true" />
                )}
            </div>
            <div className="flex flex-col gap-1 min-w-0">
                <span className="text-[15px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{t('organization.details.logo.title')}</span>
                <span className="text-[13.5px] text-[#6B6B76] dark:text-[#A0A0AC]">
                    {pendingFile ? t('organization.details.logo.pending', { name: pendingFile.name }) : t('organization.details.logo.note')}
                </span>
            </div>
            <div className="flex-1" />
            <input
                ref={inputRef}
                type="file"
                accept="image/png,image/jpeg,image/svg+xml,.png,.jpg,.jpeg,.svg"
                className="hidden"
                onChange={handleChange}
                aria-hidden="true"
                tabIndex={-1}
            />
            <button
                type="button"
                onClick={() => inputRef.current?.click()}
                disabled={disabled}
                className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] border border-[#E0E0E6] bg-white px-4 py-2 text-[13.5px] font-bold text-[#1B1B1F] hover:border-[#9A9AA3] dark:border-[var(--border-strong)] dark:bg-[var(--surface-track)] dark:text-[#F2F2F5] dark:hover:border-[#5A5A66] transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
            >
                <Upload size={16} />
                {hasLogo || pendingFile ? t('organization.details.logo.replace') : t('organization.details.logo.upload')}
            </button>
        </section>
    );
}

// ─── View ─────────────────────────────────────────────────────────────────────

function OrganizationDetailsSettingsView() {
    const { t } = useTranslation();
    usePageTitle(t('organization.details.title'));
    const { toast } = useToast();
    const organization = useStore((state) => state.organization);
    const countryOptions = useCountries();
    const setOrganization = useStore((state) => state.setOrganization);
    const queryClient = useQueryClient();

    // Same order as app.hopps.organization.domain.Currency; euro first because it is the default.
    const currencyOptions = useMemo(() => SUPPORTED_CURRENCIES.map((code) => ({ label: t(`organization.details.currency${code}`), value: code })), [t]);
    // The backend reports whether transactions or bank accounts exist; once they do, the currency select is read-only.
    // Asked anew here, not taken from the store: that is filled at app start, while accounts come and go in between. Kept
    // apart from the store so the answer does not reset the form.
    const { data: currentOrganization } = useQuery({
        queryKey: ['organization', 'currencyLock'],
        queryFn: () => apiService.orgService.myGET(),
        staleTime: 0,
    });
    const currencyLocked = (currentOrganization ?? organization)?.currencyLocked === true;

    const schema = useMemo(
        () =>
            z.object({
                name: z.string().min(1, t('organization.details.nameRequired')),
                type: z.string().min(1),
                currency: z.enum(SUPPORTED_CURRENCIES),
                website: z.string().optional(),
                street: z.string().optional(),
                number: z.string().optional(),
                city: z.string().optional(),
                plz: z.string().optional(),
                additionalLine: z.string().optional(),
                foundingDate: z
                    .string()
                    .optional()
                    .refine((val) => !val || /^\d{2}\.\d{2}\.\d{4}$/.test(val), {
                        message: t('organization.details.foundingDateFormat'),
                    }),
                registrationCourt: z.string().optional(),
                registrationNumber: z.string().optional(),
                country: z.string().optional(),
                taxNumber: z.string().optional(),
                email: z.string().optional(),
                phoneNumber: z.string().optional(),
            }),
        [t]
    );

    type FormValues = z.infer<typeof schema>;

    const {
        register,
        handleSubmit,
        reset,
        control,
        watch,
        setValue,
        formState: { errors, isSubmitting, isDirty, dirtyFields },
    } = useForm<FormValues>({
        resolver: zodResolver(schema),
        defaultValues: {
            name: '',
            type: 'EINGETRAGENER_VEREIN',
            currency: 'EUR',
            website: '',
            street: '',
            number: '',
            city: '',
            plz: '',
            additionalLine: '',
            foundingDate: '',
            registrationCourt: '',
            registrationNumber: '',
            country: 'DE',
            taxNumber: '',
            email: '',
            phoneNumber: '',
        },
    });

    // The legal forms depend on the country (an e.V. only exists in Germany), most common one first.
    const watchedCountry = watch('country');
    const typeOptions = useMemo(
        () => organizationTypesForCountry(watchedCountry).map((type) => ({ label: t(organizationTypeLabelKey(type)), value: type })),
        [watchedCountry, t]
    );

    // A logo picked but not yet uploaded. It counts towards the unsaved changes and goes up on submit.
    const [pendingLogo, setPendingLogo] = useState<File | null>(null);
    const [logoVersion, setLogoVersion] = useState(0);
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

    // An expired invitation is sent again under the same name, address and role.
    const [reinvitingId, setReinvitingId] = useState<number | null>(null);
    const handleInviteAgain = useCallback(
        async (member: OrganizationMemberResponse) => {
            if (member.id === undefined || !member.role) return;
            setReinvitingId(member.id);
            try {
                await handleAddUser({
                    firstName: member.firstName ?? '',
                    lastName: member.lastName ?? '',
                    email: member.email ?? '',
                    role: member.role as NewUserValues['role'],
                });
            } catch {
                // handleAddUser has told the user already.
            } finally {
                setReinvitingId(null);
            }
        },
        [handleAddUser]
    );

    const hasChanges = isDirty || pendingLogo !== null;
    const dirtyCount = Object.keys(dirtyFields).length + (pendingLogo ? 1 : 0);

    useUnsavedChangesWarning(hasChanges);

    const handleLogoSelected = useCallback(
        (file: File) => {
            // Check locally what the server checks too, so an unusable file is caught before the user hits save.
            if (!LOGO_ACCEPTED_TYPES.includes(file.type)) {
                toast({ title: t('organization.details.logo.errorType'), variant: 'error' });
                return;
            }
            if (file.size > LOGO_MAX_SIZE_BYTES) {
                toast({ title: t('organization.details.logo.errorTooLarge'), variant: 'error' });
                return;
            }
            setPendingLogo(file);
        },
        [t, toast]
    );

    const discardChanges = useCallback(() => {
        reset();
        setPendingLogo(null);
    }, [reset]);

    // Load organization data from store into form
    useEffect(() => {
        if (organization) {
            const raw = organization.foundingDate;
            let dateStr = '';
            if (raw) {
                const d = raw instanceof Date ? raw : new Date(String(raw));
                if (!isNaN(d.getTime())) {
                    const year = d.getFullYear();
                    const month = String(d.getMonth() + 1).padStart(2, '0');
                    const day = String(d.getDate()).padStart(2, '0');
                    dateStr = isoToGerman(`${year}-${month}-${day}`);
                }
            }
            reset({
                name: organization.name || '',
                type: organization.type || 'EINGETRAGENER_VEREIN',
                currency: organizationCurrency(organization),
                website: organization.website || '',
                street: organization.address?.street || '',
                number: organization.address?.number || '',
                city: organization.address?.city || '',
                plz: organization.address?.plz || '',
                additionalLine: organization.address?.additionalLine || '',
                foundingDate: dateStr,
                registrationCourt: organization.registrationCourt || '',
                registrationNumber: organization.registrationNumber || '',
                country: organization.country || 'DE',
                taxNumber: organization.taxNumber || '',
                email: organization.email || '',
                phoneNumber: organization.phoneNumber || '',
            });
        }
    }, [organization, reset]);

    // Reload from API if no org data in store
    useEffect(() => {
        if (!organization) {
            apiService.orgService
                .myGET()
                .then((org) => {
                    setOrganization(org);
                })
                .catch(() => {
                    toast({
                        title: t('organization.details.loadError'),
                        variant: 'error',
                    });
                });
        }
    }, [organization, setOrganization, t, toast]);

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

    const onSubmit = useCallback(
        async (data: FormValues) => {
            try {
                // The staged logo goes up first, so the field update below returns the organization with hasLogo set.
                if (pendingLogo) {
                    try {
                        await apiService.orgService.logoPOST({ data: pendingLogo, fileName: pendingLogo.name });
                        setPendingLogo(null);
                        setLogoVersion((current) => current + 1);
                    } catch (error) {
                        console.error('Failed to upload organization logo:', error);
                        const status = (error as { status?: number } | undefined)?.status;
                        const messageKey =
                            status === 415
                                ? 'logo.errorType'
                                : status === 413
                                  ? 'logo.errorTooLarge'
                                  : status === 400
                                    ? 'logo.errorTooSmall'
                                    : 'logo.errorGeneric';
                        toast({ title: t(`organization.details.${messageKey}`), variant: 'error' });
                        // Keep the staged file and the entered values so the user can correct and retry.
                        return;
                    }
                }

                const address = new Address();
                address.street = data.street || undefined;
                address.number = data.number || undefined;
                address.city = data.city || undefined;
                address.plz = data.plz || undefined;
                address.additionalLine = data.additionalLine || undefined;

                const input = new OrganizationInput();
                input.name = data.name;
                input.type = data.type as OrganizationType;
                input.website = data.website || undefined;
                input.address = address;
                input.foundingDate = data.foundingDate ? new Date(germanToIso(data.foundingDate)) : undefined;
                input.registrationCourt = data.registrationCourt || undefined;
                input.registrationNumber = data.registrationNumber || undefined;
                input.country = data.country || undefined;
                input.taxNumber = data.taxNumber || undefined;
                input.email = data.email || undefined;
                input.phoneNumber = data.phoneNumber || undefined;
                input.currency = data.currency as Currency;

                const updatedOrg = await apiService.orgService.myPUT(input);
                setOrganization(updatedOrg);
                reset(data);

                toast({
                    title: t('organization.details.saveSuccess'),
                    variant: 'success',
                });
            } catch (error) {
                console.error('Failed to save organization details:', error);
                // A transaction was created (by someone else) since this page loaded: explain, and reload the
                // organization so the select shows up as locked.
                const currencyLockedByNow = ApiException.isApiException(error) && error.status === 409 && getErrorBody(error)?.code === 'CURRENCY_LOCKED';
                toast({
                    title: t(currencyLockedByNow ? 'organization.details.currencyLockedError' : 'organization.details.saveError'),
                    variant: 'error',
                });
                if (currencyLockedByNow) {
                    apiService.orgService
                        .myGET()
                        .then(setOrganization)
                        .catch(() => undefined);
                }
            }
        },
        [pendingLogo, setOrganization, reset, t, toast]
    );

    if (!organization) {
        return <OrganizationDetailsSkeleton />;
    }

    return (
        <>
            {/* `relative`: inside a form, Radix Select renders an absolutely positioned hidden native <select>. Without a
                positioned ancestor it sits relative to the viewport, escapes the scrolling <main> and stretches the
                document, which shows a second, empty scrollbar. */}
            <form onSubmit={handleSubmit(onSubmit)} className="relative flex flex-col min-h-full" style={{ fontFamily: FONT }}>
                {/* Sticky page header — the save action only appears once something changed */}
                <header className="sticky top-0 z-10 -mx-4 sm:-mx-7 mb-[18px] px-4 sm:px-7 pt-1 pb-[18px] border-b border-[#E9E9EE] bg-[#F3F4F6]/85 dark:border-[var(--border-soft)] dark:bg-[#131317]/85 backdrop-blur-[10px]">
                    <div className="mx-auto w-full max-w-[940px] flex flex-wrap items-center justify-between gap-4">
                        <h1 className="text-[27px] font-extrabold tracking-[-0.02em] leading-tight text-[#1B1B1F] dark:text-[#F2F2F5]">
                            {t('organization.details.title')}
                        </h1>

                        {hasChanges && (
                            <div className="ml-auto flex items-center gap-2.5">
                                {/* The counter is the first thing to go when the row gets tight. */}
                                <span className="hidden lg:flex items-center gap-2 text-[13.5px] font-bold text-[#B47C18] dark:text-[#E4B75B] whitespace-nowrap">
                                    <Info size={16} />
                                    {t('organization.details.unsavedChanges', { count: dirtyCount })}
                                </span>
                                <button
                                    type="button"
                                    onClick={discardChanges}
                                    disabled={isSubmitting}
                                    className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] px-4 py-[9px] text-[13.5px] font-bold text-[#6B6B76] hover:bg-[#F1F1F4] hover:text-[#1B1B1F] dark:text-[#A0A0AC] dark:hover:bg-[var(--surface-track)] dark:hover:text-[#F2F2F5] transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                                >
                                    <Undo2 size={15} />
                                    {t('organization.details.discard')}
                                </button>
                                <button
                                    type="submit"
                                    disabled={isSubmitting}
                                    className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] bg-[#9955CC] px-5 py-[10px] text-[14px] font-bold text-white shadow-[0_1px_2px_rgba(120,60,180,0.25)] hover:bg-[#7E3FB4] dark:shadow-none dark:hover:bg-[#AE73DC] transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                                >
                                    <Check size={16} />
                                    {isSubmitting ? t('common.loading') : t('organization.details.saveChanges')}
                                </button>
                            </div>
                        )}
                    </div>
                </header>

                <div className="mx-auto w-full max-w-[940px] flex flex-col gap-[18px] pb-8">
                    <LogoCard
                        pendingFile={pendingLogo}
                        onFileSelected={handleLogoSelected}
                        version={logoVersion}
                        disabled={isSubmitting || !canManageOrganization}
                    />

                    {/* Placeholders use the design system's quiet ink (--ink-3) instead of the app-wide, much darker --muted. */}
                    <fieldset
                        disabled={isSubmitting || !canManageOrganization}
                        className="min-w-0 flex flex-col gap-[18px] [&_input::placeholder]:text-[#9A9AA3] dark:[&_input::placeholder]:text-[#6E6E7A]"
                    >
                        {/* Name & address */}
                        <SectionCard icon={<Building2 size={19} aria-hidden="true" />} title={t('organization.details.generalInfo')}>
                            <FieldGrid>
                                <GridField span={4}>
                                    <TextField
                                        label={t('organization.details.name')}
                                        placeholder={t('organization.details.placeholder.name')}
                                        error={errors.name?.message}
                                        required
                                        {...register('name')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <Controller
                                        name="type"
                                        control={control}
                                        render={({ field }) => (
                                            <Select
                                                label={t('organization.details.type')}
                                                items={typeOptions}
                                                value={field.value}
                                                onValueChanged={field.onChange}
                                                error={errors.type?.message}
                                                required
                                            />
                                        )}
                                    />
                                </GridField>
                                <GridField span={3}>
                                    <TextField
                                        label={t('organization.details.street')}
                                        placeholder={t('organization.details.placeholder.street')}
                                        {...register('street')}
                                    />
                                </GridField>
                                <GridField span={1}>
                                    <TextField
                                        label={t('organization.details.number')}
                                        placeholder={t('organization.details.placeholder.number')}
                                        {...register('number')}
                                    />
                                </GridField>
                                <GridField span={1}>
                                    <TextField
                                        label={t('organization.details.plz')}
                                        placeholder={t('organization.details.placeholder.plz')}
                                        {...register('plz')}
                                    />
                                </GridField>
                                <GridField span={1}>
                                    <TextField
                                        label={t('organization.details.city')}
                                        placeholder={t('organization.details.placeholder.city')}
                                        {...register('city')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <Controller
                                        name="country"
                                        control={control}
                                        render={({ field }) => (
                                            <Select
                                                label={t('organization.details.country')}
                                                items={countryOptions}
                                                value={field.value}
                                                onValueChanged={(country) => {
                                                    field.onChange(country);
                                                    // Keep the legal form valid for the new country.
                                                    const allowed = organizationTypesForCountry(country);
                                                    if (!allowed.includes(watch('type') as OrganizationType)) {
                                                        setValue('type', allowed[0], { shouldDirty: true });
                                                    }
                                                }}
                                            />
                                        )}
                                    />
                                </GridField>
                                <GridField span={4}>
                                    <TextField
                                        label={t('organization.details.additionalLine')}
                                        placeholder={t('organization.details.placeholder.additionalLine')}
                                        {...register('additionalLine')}
                                    />
                                </GridField>
                            </FieldGrid>
                        </SectionCard>

                        {/* Legal */}
                        <SectionCard icon={<Landmark size={19} aria-hidden="true" />} title={t('organization.details.legalInfo')}>
                            <FieldGrid>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.foundingDate')}
                                        placeholder={t('organization.details.placeholder.foundingDate')}
                                        error={errors.foundingDate?.message}
                                        {...register('foundingDate')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.registrationNumber')}
                                        placeholder={t('organization.details.placeholder.registrationNumber')}
                                        {...register('registrationNumber')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.registrationCourt')}
                                        placeholder={t('organization.details.placeholder.registrationCourt')}
                                        {...register('registrationCourt')}
                                    />
                                </GridField>
                                <GridField span={3}>
                                    <TextField
                                        label={t('organization.details.taxNumber')}
                                        placeholder={t('organization.details.placeholder.taxNumber')}
                                        {...register('taxNumber')}
                                    />
                                </GridField>
                            </FieldGrid>
                        </SectionCard>

                        {/* Contact */}
                        <SectionCard icon={<Globe size={19} aria-hidden="true" />} title={t('organization.details.contactInfo')}>
                            <FieldGrid>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.website')}
                                        placeholder={t('organization.details.placeholder.website')}
                                        {...register('website')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.email')}
                                        placeholder={t('organization.details.placeholder.email')}
                                        {...register('email')}
                                    />
                                </GridField>
                                <GridField span={2}>
                                    <TextField
                                        label={t('organization.details.phoneNumber')}
                                        placeholder={t('organization.details.placeholder.phoneNumber')}
                                        {...register('phoneNumber')}
                                    />
                                </GridField>
                            </FieldGrid>
                        </SectionCard>

                        {/* Currency */}
                        <SectionCard
                            icon={<Coins size={19} aria-hidden="true" />}
                            title={t('organization.details.currencyTitle')}
                            note={t('organization.details.currencyHint')}
                        >
                            <FieldGrid>
                                <GridField span={3}>
                                    <Controller
                                        name="currency"
                                        control={control}
                                        render={({ field }) => (
                                            <Select
                                                label={t('organization.details.currency')}
                                                items={currencyOptions}
                                                value={field.value}
                                                onValueChanged={field.onChange}
                                                error={errors.currency?.message}
                                                disabled={currencyLocked}
                                                required
                                            />
                                        )}
                                    />
                                </GridField>
                            </FieldGrid>
                            {currencyLocked && (
                                <div
                                    role="note"
                                    data-testid="currency-locked-note"
                                    className="flex items-start gap-3 rounded-[12px] bg-[#FBF1DD] px-4 py-3 text-[13.5px] leading-snug text-[#7A5410] dark:bg-[#33280F] dark:text-[#E4B75B]"
                                >
                                    <Lock size={16} aria-hidden="true" className="mt-[2px] flex-shrink-0" />
                                    <div className="flex flex-col gap-1">
                                        <span className="font-bold">{t('organization.details.currencyLockedTitle')}</span>
                                        <span>{t('organization.details.currencyLocked')}</span>
                                    </div>
                                </div>
                            )}
                        </SectionCard>
                    </fieldset>

                    {/* Users: outside the fieldset above, which is disabled for everyone who may not change the organization details. */}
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
                                            const expired = user.status === 'EXPIRED';
                                            const canChangeRole = canManageRoles && !isCurrentUser && !expired && (user.role !== 'OWNER' || canManageOwners);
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
                                                    <span className="hidden text-[14px] text-[#6B6B76] dark:text-[#A0A0AC] truncate lg:block">
                                                        {user.email}
                                                    </span>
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
                                                        <span className="text-[14px] truncate text-[#6B6B76] dark:text-[#A0A0AC]">
                                                            {user.role ? t(`organization.details.users.roles.${user.role}.name`) : '–'}
                                                        </span>
                                                    )}
                                                    <StatusPill status={user.status ?? 'NO_ACCESS'} />
                                                    {canManageMembers && (
                                                        <span className="flex justify-end gap-1">
                                                            {expired && (user.role !== 'OWNER' || canManageOwners) && (
                                                                <BaseButton
                                                                    type="button"
                                                                    variant="ghost"
                                                                    size="icon"
                                                                    onClick={() => handleInviteAgain(user)}
                                                                    disabled={reinvitingId === user.id}
                                                                    aria-label={t('organization.details.users.inviteAgain.button', { name })}
                                                                    title={t('organization.details.users.inviteAgain.button', { name })}
                                                                    className="h-8 w-8 text-[#9A9AA3] dark:text-[#7A7A86]"
                                                                >
                                                                    <RotateCw size={16} aria-hidden="true" />
                                                                </BaseButton>
                                                            )}
                                                            {!expired && (user.status !== 'ACTIVE' || isSingleOrganization) && (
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
                                                            {/* Nobody can remove themselves, and only owners remove owners (the backend refuses too). */}
                                                            {!isCurrentUser && (user.role !== 'OWNER' || canManageOwners) && (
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
            </form>

            {/* Outside the form on purpose: a portalled dialog still bubbles its submit up the React tree. */}
            <AddUserDialog
                open={addUserOpen}
                canManageOwners={canManageOwners}
                ownerAssignable={ownerAssignable}
                onClose={() => setAddUserOpen(false)}
                onSubmit={handleAddUser}
            />
            <EditUserDialog member={memberToEdit} currentUserEmail={currentUserEmail} onClose={() => setMemberToEdit(null)} onSubmit={handleEditMember} />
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

export default OrganizationDetailsSettingsView;
