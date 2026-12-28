import { useQuery } from '@tanstack/react-query';
import { Coins, Lock } from 'lucide-react';
import { useMemo } from 'react';
import { Controller, useFormContext } from 'react-hook-form';
import { useTranslation } from 'react-i18next';

import { SectionCard } from '@/components/common/SectionCard';
import Select from '@/components/ui/Select';
import { SUPPORTED_CURRENCIES } from '@/lib/currency';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

import { FieldGrid, GridField } from './FieldGrid';
import type { OrganizationFormValues } from './organizationForm';
import { useOrganizationSettings } from './OrganizationSettingsContext';

/** What the books are kept in. */
export function AccountingSection() {
    const { t } = useTranslation();
    const organization = useStore((state) => state.organization);
    const { readOnly } = useOrganizationSettings();
    const {
        control,
        formState: { errors },
    } = useFormContext<OrganizationFormValues>();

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

    return (
        <fieldset disabled={readOnly} className="min-w-0 flex flex-col gap-[18px]">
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
    );
}
