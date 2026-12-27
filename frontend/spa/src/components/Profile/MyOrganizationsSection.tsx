import type { MyOrganizationResponse } from '@hopps/api-client';
import { Building2, LogOut } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { SectionCard } from '@/components/common/SectionCard';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { useLeaveOrganization, useMyOrganizations } from '@/hooks/queries/useProfile';
import { useMyVerbaende } from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';
import { allowLeavingPage, hasUnsavedChanges } from '@/hooks/use-unsaved-changes-warning';
import { organizationSelection } from '@/services/organizationSelection';
import { getErrorBody, getErrorStatus } from '@/utils/errorUtils';

/**
 * The organizations the current user belongs to, with their role in each, and a way to leave one.
 *
 * Leaving another organization only refreshes the list. Leaving the one this tab acts in drops the tab's selection and
 * reloads, like a switch: the backend then picks the last selected or oldest remaining organization, and without any
 * left the app shows that there is no access.
 */
export function MyOrganizationsSection() {
    const { t } = useTranslation();
    const { toast } = useToast();
    const { data: organizations } = useMyOrganizations();
    const { data: verbaende = [], isLoading: verbaendeLoading } = useMyVerbaende();
    const leaveOrganization = useLeaveOrganization();
    // Kept after the dialog closes, so its text does not lose the name while it fades out.
    const [toLeave, setToLeave] = useState<MyOrganizationResponse | null>(null);
    const [confirmOpen, setConfirmOpen] = useState(false);

    if (!organizations || organizations.length === 0) {
        return null;
    }

    // Leaving the last membership deletes the person's details in hopps, unless they still manage an association: then
    // they keep them. Organizations reached through an association or through support access are no membership and do
    // not count.
    const isMembership = (organization: MyOrganizationResponse) => !organization.viaVerband && !(organization.supportAccess && !organization.role);
    const memberships = organizations.filter(isMembership);
    const managesAnAssociation = verbaende.length > 0 || organizations.some((organization) => organization.viaVerband);
    // While the associations are still loading, the warning that the details get deleted is not shown (it might be wrong).
    const leavingLastMembership = memberships.length === 1 && !verbaendeLoading && !managesAnAssociation;

    const leave = async () => {
        const organization = toLeave;
        if (!organization?.slug) return;
        // Leaving the current organization reloads the page, which drops unsaved profile changes. Ask before the
        // membership ends: the page's own leave prompt would come after it, and declining it would strand the tab in an
        // organization it no longer belongs to.
        if (organization.current && hasUnsavedChanges() && !window.confirm(t('common.unsavedChangesWarning'))) {
            setConfirmOpen(false);
            return;
        }
        try {
            await leaveOrganization.mutateAsync(organization);
        } catch (error) {
            console.error('Failed to leave the organization:', error);
            const lastOwner = getErrorStatus(error) === 409 && getErrorBody(error)?.code === 'LAST_OWNER';
            toast({ title: t(lastOwner ? 'myProfile.organizations.leave.lastOwner' : 'myProfile.organizations.leave.error'), variant: 'error' });
            setConfirmOpen(false);
            return;
        }
        setConfirmOpen(false);
        if (organization.current) {
            organizationSelection.clear();
            allowLeavingPage();
            window.location.assign('/dashboard');
            return;
        }
        toast({ title: t('myProfile.organizations.leave.success', { organization: organization.name }), variant: 'success' });
    };

    return (
        <SectionCard icon={<Building2 size={19} aria-hidden="true" />} title={t('myProfile.organizations.title')} note={t('myProfile.organizations.note')}>
            <ul className="flex flex-col divide-y divide-[#E9E9EE] dark:divide-[var(--border-soft)]">
                {organizations.map((organization) => (
                    <li key={organization.slug} className="flex flex-wrap items-center gap-3 py-3 first:pt-0 last:pb-0">
                        <span className="flex min-w-0 flex-1 flex-col">
                            <span className="flex min-w-0 items-center gap-2">
                                <span className="text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5] truncate">{organization.name}</span>
                                {organization.current && (
                                    <span className="flex-shrink-0 rounded-full bg-[#F3EAFB] px-2 py-0.5 text-[11.5px] font-bold text-[#7E3FB4] dark:bg-[#33204A] dark:text-[#C9A6E6]">
                                        {t('organizationSwitcher.current')}
                                    </span>
                                )}
                            </span>
                            {organization.role ? (
                                <span className="text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">
                                    {t(`organization.details.users.roles.${organization.role}.name`)}
                                </span>
                            ) : (
                                (organization.viaVerband || organization.supportAccess) && (
                                    <span className="text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">
                                        {t(organization.viaVerband ? 'myProfile.organizations.viaAssociation' : 'organizationSwitcher.supportAccess')}
                                    </span>
                                )
                            )}
                        </span>
                        {/* Access through an association is no membership: it ends when the association's managers remove the
                            person. Support access is none either: there is nothing to leave. */}
                        {isMembership(organization) && (
                            <BaseButton
                                type="button"
                                variant="ghost"
                                size="sm"
                                onClick={() => {
                                    setToLeave(organization);
                                    setConfirmOpen(true);
                                }}
                                aria-label={t('myProfile.organizations.leave.buttonFor', { organization: organization.name })}
                                className="gap-2 font-bold text-[var(--negative)] hover:text-[var(--negative)]"
                            >
                                <LogOut size={15} aria-hidden="true" />
                                {t('myProfile.organizations.leave.button')}
                            </BaseButton>
                        )}
                    </li>
                ))}
            </ul>

            <ConfirmDialog
                open={confirmOpen}
                onOpenChange={(open) => !open && !leaveOrganization.isPending && setConfirmOpen(false)}
                title={t('myProfile.organizations.leave.title')}
                description={t(leavingLastMembership ? 'myProfile.organizations.leave.descriptionLast' : 'myProfile.organizations.leave.description', {
                    organization: toLeave?.name ?? '',
                })}
                confirmLabel={t('myProfile.organizations.leave.confirm')}
                onConfirm={() => void leave()}
                destructive
                loading={leaveOrganization.isPending}
            />
        </SectionCard>
    );
}

export default MyOrganizationsSection;
