import { OrganizationInput } from '@hopps/api-client';
import { ArrowLeft, ArrowUpRight, ChevronRight, LifeBuoy, type LucideIcon, Mail, Plus, UserRound } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { OrganizationFields } from '@/components/Forms/OrganizationFields/OrganizationFields';
import Button from '@/components/ui/Button';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { useInstance } from '@/hooks/use-instance';
import { adminPortalUrl, isPlatformAdminToken } from '@/lib/adminPortal';
import { DEFAULT_ORGANIZATION_FIELDS, organizationFieldErrors, type OrganizationFieldValues } from '@/lib/organizationTypes';
import { createSlug } from '@/lib/slug';
import apiService from '@/services/ApiService';
import authService from '@/services/auth/auth.service';
import { fetchInstanceInfo } from '@/services/instance/instanceService';
import { organizationSelection } from '@/services/organizationSelection';
import { useStore } from '@/store/store';
import { getErrorStatus } from '@/utils/errorUtils';

/**
 * What the screen shows: the choice, the note for someone waiting to be invited, the form for a new organization, or
 * the way to the admin portal for a platform administrator.
 */
type Step = 'choose' | 'wait' | 'create' | 'admin';

/**
 * Whether the account may act somewhere by now: in an organization it was invited to, or in an association it was
 * made a manager of.
 */
async function hasAccessNow(): Promise<boolean> {
    // A slug kept from an earlier membership would make the question fail for that organization only.
    organizationSelection.clear();
    try {
        await apiService.orgService.myGET();
        return true;
    } catch {
        // No organization; an association may still be there.
    }
    try {
        return (await apiService.orgService.getMyVerbaende()).some((verband) => verband.slug);
    } catch {
        return false;
    }
}

/**
 * Shown to a logged-in account without an organization. The account first chooses: wait for an invitation, or create
 * an organization of its own. The form comes only after that choice, so an account that is without an organization
 * for a while (its membership ended, the invitation is not there yet) does not create one by filling in what is in
 * front of it. On a single-tenant installation this screen only appears during the initial setup (see App.tsx); there
 * is nothing to choose then, and it shows the form at once. A platform administrator is first pointed to the admin
 * portal, where they open the organization they want to work in; the choice stays one step away. The card is white in
 * the light theme and follows the dark theme, as the form fields in it do.
 */
function OrganizationErrorView() {
    const { t } = useTranslation();
    const isSetup = useInstance().tenancy === 'single';
    const user = useStore((state) => state.user);
    // Platform administrators exist on a multi-tenant installation only. Read once: the token stays the same here.
    const [isPlatformAdmin] = useState(() => !isSetup && isPlatformAdminToken(authService.getAuthToken()));
    const [chosen, setChosen] = useState<Step>(isPlatformAdmin ? 'admin' : 'choose');
    const step: Step = isSetup ? 'create' : chosen;
    const [checking, setChecking] = useState(false);
    const [notYet, setNotYet] = useState(false);
    const headingRef = useRef<HTMLHeadingElement>(null);
    const firstRender = useRef(true);

    // A step replaces the whole card, so the focus moves to its heading; screen readers announce the new step.
    useEffect(() => {
        if (firstRender.current) {
            firstRender.current = false;
            return;
        }
        headingRef.current?.focus();
    }, [step]);

    const goTo = (next: Step) => {
        setChosen(next);
        setNotYet(false);
    };

    const checkAgain = async () => {
        if (checking) return;
        setChecking(true);
        setNotYet(false);
        if (await hasAccessNow()) {
            // Start over, so the app loads with the organization or association as it does after a login.
            window.location.reload();
            return;
        }
        setNotYet(true);
        setChecking(false);
    };
    const [organization, setOrganization] = useState<OrganizationFieldValues>(DEFAULT_ORGANIZATION_FIELDS);
    const [submitting, setSubmitting] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [fieldErrors, setFieldErrors] = useState<ReturnType<typeof organizationFieldErrors>>({});

    const handleLogout = async () => {
        try {
            await authService.logout();
        } catch (err) {
            console.error('Logout failed:', err);
        }
    };

    const handleCreate = async (e: React.FormEvent) => {
        e.preventDefault();
        const trimmed = organization.name.trim();
        if (!trimmed || submitting) return;
        const errors = organizationFieldErrors(organization, t);
        setFieldErrors(errors);
        if (Object.keys(errors).length > 0) return;

        setSubmitting(true);
        setError(null);
        try {
            const organisation = await apiService.orgService.myPOST(
                OrganizationInput.fromJS({
                    name: trimmed,
                    slug: createSlug(trimmed),
                    type: organization.type,
                    // The backend derives the currency from the country.
                    country: organization.country,
                    email: organization.email.trim() || undefined,
                })
            );
            // On a single-tenant installation this completed the initial setup; refresh so the app no longer offers it.
            if (isSetup) {
                useStore.getState().setInstance(await fetchInstanceInfo());
            }
            // The organization is now linked to the user. Leave the error screen and enter the app.
            useStore.getState().setOrganization(organisation);
            useStore.getState().setOrganizationError(false);
        } catch (err) {
            console.error('Failed to create organization:', err);
            const status = getErrorStatus(err);
            if (status === 403 && isSetup) {
                // Someone else completed the initial setup in the meantime (code SETUP_COMPLETE). From now on this
                // account needs an invitation, which the no-access screen explains.
                useStore.getState().setInstance(await fetchInstanceInfo());
                return;
            }
            // 409 = the generated slug (i.e. the name) is already taken.
            setError(status === 409 ? t('organization.create.slugConflict') : t('organization.create.error'));
            setSubmitting(false);
        }
    };

    const logout = (
        <button
            type="button"
            onClick={handleLogout}
            className="mt-4 w-full text-sm text-gray-500 dark:text-muted-foreground hover:text-gray-800 dark:hover:text-foreground transition-colors"
        >
            {t('header.logout')}
        </button>
    );
    const back = !isSetup && (
        <button
            type="button"
            onClick={() => goTo('choose')}
            className="mb-4 inline-flex items-center gap-1.5 text-sm font-semibold text-gray-600 dark:text-muted-foreground hover:text-gray-900 dark:hover:text-foreground transition-colors"
        >
            <ArrowLeft size={16} aria-hidden="true" />
            {t('organization.unassigned.back')}
        </button>
    );
    const portal = adminPortalUrl();
    const header = (Icon: LucideIcon, title: string, description: string) => (
        <div className="mb-6 text-center">
            <div className="mx-auto flex items-center justify-center h-12 w-12 rounded-full bg-primary/10 mb-4 text-primary dark:bg-white/10 dark:text-[var(--purple-800)]">
                <Icon size={24} aria-hidden="true" />
            </div>
            <h1 ref={headingRef} tabIndex={-1} className="text-xl font-semibold text-gray-900 dark:text-foreground mb-2 outline-none">
                {title}
            </h1>
            <p className="text-gray-600 dark:text-muted-foreground text-sm">{description}</p>
        </div>
    );
    const option = (Icon: LucideIcon, title: string, text: string, onClick: () => void) => (
        <button
            type="button"
            onClick={onClick}
            className="group flex w-full items-start gap-3 rounded-2xl border border-gray-200 dark:border-[var(--border-strong)] p-4 text-left transition-colors hover:border-primary hover:bg-primary/5 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        >
            <span className="grid h-10 w-10 shrink-0 place-items-center rounded-full bg-primary/10 text-primary dark:bg-white/10 dark:text-[var(--purple-800)]">
                <Icon size={20} aria-hidden="true" />
            </span>
            <span className="min-w-0 flex-1">
                <span className="block font-semibold text-gray-900 dark:text-foreground">{title}</span>
                <span className="mt-0.5 block text-sm text-gray-600 dark:text-muted-foreground">{text}</span>
            </span>
            <ChevronRight
                size={18}
                className="mt-2.5 shrink-0 text-gray-400 dark:text-muted-foreground transition-transform group-hover:translate-x-0.5"
                aria-hidden="true"
            />
        </button>
    );

    return (
        <div className="min-h-screen flex items-center justify-center bg-gray-50 p-4 dark:bg-background">
            <div className="max-w-md w-full bg-white shadow-lg rounded-[30px] p-8 dark:bg-background-secondary">
                {step === 'choose' && (
                    <>
                        {header(UserRound, t('organization.unassigned.title'), t('organization.unassigned.description'))}
                        <div className="space-y-3">
                            {option(Mail, t('organization.unassigned.wait.option'), t('organization.unassigned.wait.optionText'), () => goTo('wait'))}
                            {option(Plus, t('organization.unassigned.create.option'), t('organization.unassigned.create.optionText'), () => goTo('create'))}
                        </div>
                        {user?.email && (
                            <p className="mt-5 text-center text-xs text-gray-400 dark:text-muted-foreground">
                                {t('organization.unassigned.signedInAs', { email: user.email })}
                            </p>
                        )}
                    </>
                )}

                {step === 'admin' && (
                    <>
                        {header(LifeBuoy, t('organization.unassigned.admin.title'), t('organization.unassigned.admin.description'))}
                        {portal ? (
                            <BaseButton asChild className="w-full gap-1.5">
                                <a href={portal}>
                                    {t('organization.unassigned.admin.openPortal')}
                                    <ArrowUpRight size={16} aria-hidden="true" />
                                </a>
                            </BaseButton>
                        ) : (
                            <p className="text-center text-sm text-gray-600 dark:text-muted-foreground">{t('organization.unassigned.admin.noPortal')}</p>
                        )}
                        <button
                            type="button"
                            onClick={() => goTo('choose')}
                            className="mt-5 w-full text-sm font-semibold text-gray-600 dark:text-muted-foreground hover:text-gray-900 dark:hover:text-foreground transition-colors"
                        >
                            {t('organization.unassigned.admin.other')}
                        </button>
                        {user?.email && (
                            <p className="mt-5 text-center text-xs text-gray-400 dark:text-muted-foreground">
                                {t('organization.unassigned.signedInAs', { email: user.email })}
                            </p>
                        )}
                    </>
                )}

                {step === 'wait' && (
                    <>
                        {back}
                        {header(
                            Mail,
                            t('organization.unassigned.wait.title'),
                            user?.email ? t('organization.unassigned.wait.description') : t('organization.unassigned.wait.noEmail')
                        )}
                        {user?.email && (
                            <p className="mb-4 rounded-xl bg-gray-50 dark:bg-background px-4 py-3 text-center font-semibold text-gray-900 dark:text-foreground break-all">
                                {user.email}
                            </p>
                        )}
                        <p className="mb-5 text-center text-sm text-gray-600 dark:text-muted-foreground">{t('organization.unassigned.wait.hint')}</p>
                        <Button type="button" variant="outline" onClick={() => void checkAgain()} disabled={checking} className="w-full">
                            {checking ? t('organization.unassigned.wait.checking') : t('organization.unassigned.wait.check')}
                        </Button>
                        <p role="status" className="mt-2 min-h-5 text-center text-[13px] text-gray-600 dark:text-muted-foreground">
                            {notYet ? t('organization.unassigned.wait.notYet') : ''}
                        </p>
                    </>
                )}

                {step === 'create' && (
                    <>
                        {back}
                        {header(
                            Plus,
                            isSetup ? t('organization.setup.header') : t('organization.create.title'),
                            isSetup ? t('organization.setup.existingAccountSubtitle') : t('organization.unassigned.create.description')
                        )}
                        <form onSubmit={handleCreate} className="space-y-4">
                            <div className="text-left">
                                <OrganizationFields
                                    value={organization}
                                    errors={fieldErrors}
                                    onChange={(next) => {
                                        setOrganization(next);
                                        setError(null);
                                    }}
                                />
                                {error && <p className="mt-1.5 text-[13px] text-red-600">{error}</p>}
                            </div>

                            <Button type="submit" variant="default" disabled={!organization.name.trim() || submitting} className="w-full">
                                {submitting ? '…' : isSetup ? t('organization.setup.submit') : t('organization.create.submit')}
                            </Button>
                        </form>
                    </>
                )}

                {logout}
            </div>
        </div>
    );
}

export default OrganizationErrorView;
