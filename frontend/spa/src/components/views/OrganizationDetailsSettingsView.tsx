import { zodResolver } from '@hookform/resolvers/zod';
import { Address, ApiException, Currency, OrganizationInput, OrganizationType } from '@hopps/api-client';
import { Check, Info, Undo2 } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { FormProvider, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { Navigate, Route, Routes, useNavigate } from 'react-router-dom';

import { OrganizationDetailsSkeleton } from '@/components/Organization/OrganizationDetailsSkeleton';
import { AssistantSection } from '@/components/Organization/settings/AssistantSection';
import { AccountingSection } from '@/components/Organization/settings/AccountingSection';
import { FONT } from '@/components/Organization/settings/constants';
import { GeneralSection } from '@/components/Organization/settings/GeneralSection';
import { MembersSection } from '@/components/Organization/settings/MembersSection';
import {
    createOrganizationSchema,
    germanToIso,
    isoToGerman,
    LOGO_ACCEPTED_TYPES,
    LOGO_MAX_SIZE_BYTES,
    ORGANIZATION_FORM_DEFAULTS,
    type OrganizationFormValues,
} from '@/components/Organization/settings/organizationForm';
import { OrganizationSettingsContext } from '@/components/Organization/settings/OrganizationSettingsContext';
import { SubNav } from '@/components/ui/SubNav';
import { useHasPermission } from '@/hooks/queries';
import { usePageTitle } from '@/hooks/use-page-title';
import { useToast } from '@/hooks/use-toast';
import { useUnsavedChangesWarning } from '@/hooks/use-unsaved-changes-warning';
import { hopplerConfigured } from '@/lib/hopplerHost';
import { organizationCurrency } from '@/lib/currency';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';
import { getErrorBody } from '@/utils/errorUtils';

const BASE_PATH = '/admin/ngo-details';

/** The fields of an area, as a form: Enter saves, and the page header saves from every area. */
function FormArea({ children, submit }: { children: React.ReactNode; submit: (event?: React.BaseSyntheticEvent) => Promise<void> }) {
    // `relative`: inside a form, Radix Select renders an absolutely positioned hidden native <select>. Without a
    // positioned ancestor it sits relative to the viewport, escapes the scrolling <main> and stretches the document,
    // which shows a second, empty scrollbar.
    return (
        <form onSubmit={submit} className="relative flex flex-col gap-[18px]">
            {children}
        </form>
    );
}

/**
 * The settings of the organization in areas (organization, members, accounting). The form of the organization lives
 * here, so a change made in one area is kept when the person looks at another and one save sends everything.
 */
function OrganizationDetailsSettingsView() {
    const { t } = useTranslation();
    usePageTitle(t('organization.details.title'));
    const { toast } = useToast();
    const navigate = useNavigate();
    const organization = useStore((state) => state.organization);
    const setOrganization = useStore((state) => state.setOrganization);
    // Only the owner changes the organization details; everyone else sees them (issue #959).
    const canManageOrganization = useHasPermission('MANAGE_ORGANIZATION');
    // Owners and the board switch the assistant on and off (the board may not change the other details).
    const canManageAssistant = useHasPermission('MANAGE_ASSISTANT');

    const schema = useMemo(() => createOrganizationSchema(t), [t]);

    const form = useForm<OrganizationFormValues>({ resolver: zodResolver(schema), defaultValues: ORGANIZATION_FORM_DEFAULTS });
    const {
        handleSubmit,
        reset,
        formState: { isSubmitting, isDirty, dirtyFields },
    } = form;

    // A logo picked but not yet uploaded. It counts towards the unsaved changes and goes up on submit.
    const [pendingLogo, setPendingLogo] = useState<File | null>(null);
    const [logoVersion, setLogoVersion] = useState(0);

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

    const onSubmit = useCallback(
        async (data: OrganizationFormValues) => {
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

    // A field with an error can be in an area the person does not see: show the area with the organization details.
    const onInvalid = useCallback(() => {
        toast({ title: t('organization.details.saveError'), variant: 'error' });
        navigate(BASE_PATH);
    }, [navigate, t, toast]);
    const submit = useMemo(() => handleSubmit(onSubmit, onInvalid), [handleSubmit, onSubmit, onInvalid]);

    const settings = useMemo(
        () => ({
            submit,
            readOnly: isSubmitting || !canManageOrganization,
            pendingLogo,
            selectLogo: handleLogoSelected,
            logoVersion,
        }),
        [submit, isSubmitting, canManageOrganization, pendingLogo, handleLogoSelected, logoVersion]
    );

    if (!organization) {
        return <OrganizationDetailsSkeleton />;
    }

    return (
        <FormProvider {...form}>
            <OrganizationSettingsContext.Provider value={settings}>
                <div className="flex flex-col min-h-full" style={{ fontFamily: FONT }}>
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
                                        type="button"
                                        onClick={submit}
                                        disabled={isSubmitting}
                                        className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] bg-[#9955CC] px-5 py-[10px] text-[14px] font-bold text-white shadow-[0_1px_2px_rgba(120,60,180,0.25)] hover:bg-[#7E3FB4] dark:shadow-none dark:hover:bg-[#AE73DC] transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                                    >
                                        <Check size={16} />
                                        {isSubmitting ? t('common.loading') : t('organization.details.saveChanges')}
                                    </button>
                                </div>
                            )}
                        </div>
                        <div className="mx-auto mt-3 w-full max-w-[940px]">
                            <SubNav
                                ariaLabel={t('organization.details.sections.label')}
                                items={[
                                    { to: BASE_PATH, label: t('organization.details.sections.general'), end: true },
                                    { to: `${BASE_PATH}/members`, label: t('organization.details.sections.members') },
                                    { to: `${BASE_PATH}/accounting`, label: t('organization.details.sections.accounting') },
                                    ...(hopplerConfigured() && canManageAssistant
                                        ? [{ to: `${BASE_PATH}/assistant`, label: t('organization.details.sections.assistant') }]
                                        : []),
                                ]}
                            />
                        </div>
                    </header>

                    <div className="mx-auto w-full max-w-[940px] pb-8">
                        <Routes>
                            <Route
                                index
                                element={
                                    <FormArea submit={submit}>
                                        <GeneralSection />
                                    </FormArea>
                                }
                            />
                            <Route
                                path="accounting"
                                element={
                                    <FormArea submit={submit}>
                                        <AccountingSection />
                                    </FormArea>
                                }
                            />
                            <Route
                                path="assistant"
                                element={hopplerConfigured() && canManageAssistant ? <AssistantSection /> : <Navigate to={BASE_PATH} replace />}
                            />
                            <Route path="members" element={<MembersSection />} />
                            <Route path="*" element={<Navigate to={BASE_PATH} replace />} />
                        </Routes>
                    </div>
                </div>
            </OrganizationSettingsContext.Provider>
        </FormProvider>
    );
}

export default OrganizationDetailsSettingsView;
