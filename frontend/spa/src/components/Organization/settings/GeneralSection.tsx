import { OrganizationType } from '@hopps/api-client';
import { Building2, Globe, Landmark } from 'lucide-react';
import { useMemo } from 'react';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';

import { SectionCard } from '@/components/common/SectionCard';
import Select from '@/components/ui/Select';
import TextField from '@/components/ui/TextField';
import { useCountries } from '@/hooks/use-countries';
import { organizationTypeLabelKey, organizationTypesForCountry } from '@/lib/organizationTypes';

import { FieldGrid, GridField } from './FieldGrid';
import { LogoCard } from './LogoCard';
import type { OrganizationFormValues } from './organizationForm';
import { useOrganizationSettings } from './OrganizationSettingsContext';

/** Logo, name and address, legal details and contact of the organization. */
export function GeneralSection() {
    const { t } = useTranslation();
    const countryOptions = useCountries();
    const { readOnly, pendingLogo, selectLogo, logoVersion } = useOrganizationSettings();
    const {
        register,
        control,
        watch,
        setValue,
        formState: { errors },
    } = useFormContext<OrganizationFormValues>();

    // The legal forms depend on the country (an e.V. only exists in Germany), most common one first.
    const watchedCountry = watch('country');
    const typeOptions = useMemo(
        () => organizationTypesForCountry(watchedCountry).map((type) => ({ label: t(organizationTypeLabelKey(type)), value: type })),
        [watchedCountry, t]
    );

    return (
        <div className="flex flex-col gap-[18px]">
            <LogoCard pendingFile={pendingLogo} onFileSelected={selectLogo} version={logoVersion} disabled={readOnly} />

            {/* Placeholders use the design system's quiet ink (--ink-3) instead of the app-wide, much darker --muted. */}
            <fieldset
                disabled={readOnly}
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
                            <TextField label={t('organization.details.plz')} placeholder={t('organization.details.placeholder.plz')} {...register('plz')} />
                        </GridField>
                        <GridField span={1}>
                            <TextField label={t('organization.details.city')} placeholder={t('organization.details.placeholder.city')} {...register('city')} />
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
            </fieldset>
        </div>
    );
}
