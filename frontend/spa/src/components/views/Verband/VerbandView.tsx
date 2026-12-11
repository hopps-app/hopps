import type { VerbandVereinResponse } from '@hopps/api-client';
import { Building2, ChevronRight, Network, Plus, Tag, Users } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router-dom';

import { CreateUnterverbandDialog } from './CreateUnterverbandDialog';
import { CreateVereinDialog } from './CreateVereinDialog';
import { ManagersDialog } from './ManagersDialog';

import { LoadingState } from '@/components/common/LoadingState';
import { SectionCard } from '@/components/common/SectionCard';
import { SupportAccessNotice } from '@/components/SupportAccessBanner';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { useVerband } from '@/hooks/queries/useVerband';
import { usePageTitle } from '@/hooks/use-page-title';
import { useSwitchOrganization } from '@/hooks/use-switch-organization';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import { SUB_ASSOCIATIONS_ENABLED } from '@/lib/features';

/** The association above, as the overview gets it. */
type VerbandRefValue = { slug?: string; name?: string };

const HEADER_BUTTON =
    'inline-flex flex-shrink-0 items-center gap-2 rounded-[var(--btn-radius)] bg-[#ECE0F6] px-4 py-2 text-[13.5px] font-bold text-[#7E3FB4] transition-colors hover:bg-[#F3EAFB] dark:bg-[#33204A] dark:text-[#D2AEEE] dark:hover:bg-[#3E2859]';

function LastActivity({ at }: { at: string | undefined }) {
    const { t, i18n } = useTranslation();
    if (!at) return <span>{t('verband.vereine.neverActive')}</span>;
    const date = new Date(at).toLocaleDateString(i18n.language, { day: '2-digit', month: '2-digit', year: 'numeric' });
    return <span>{t('verband.vereine.lastActive', { date })}</span>;
}

function VereinRow({ verein, onOpen }: { verein: VerbandVereinResponse; onOpen: () => void }) {
    const { t } = useTranslation();
    const admins = verein.admins ?? [];
    return (
        <li className="flex flex-wrap items-center gap-x-4 gap-y-1 py-3 first:pt-0 last:pb-0">
            <span className="flex min-w-0 flex-1 flex-col">
                <span className="truncate text-[14.5px] font-bold text-[#1B1B1F] dark:text-[#F2F2F5]">{verein.name}</span>
                <span className="text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">
                    {admins.length > 0 ? t('verband.vereine.admins', { names: admins.join(', ') }) : t('verband.vereine.noAdmin')}
                </span>
            </span>
            <span className="text-[13px] text-[#6B6B76] dark:text-[#A0A0AC]">
                <LastActivity at={verein.lastActivityAt} />
            </span>
            <BaseButton
                type="button"
                variant="ghost"
                size="sm"
                onClick={onOpen}
                aria-label={t('verband.vereine.openFor', { name: verein.name })}
                className="gap-1 font-bold text-[#7E3FB4] dark:text-[#D2AEEE]"
            >
                {t('verband.vereine.open')}
                <ChevronRight size={15} aria-hidden="true" />
            </BaseButton>
        </li>
    );
}

/**
 * The start page of an association for its managers: the association above, its sub-associations and organizations
 * (name, admins, last activity), and from there creating organizations and sub-associations, the category presets and
 * the managers.
 * Opening an organization switches the tab into it, like the organization switcher.
 */
export function VerbandView() {
    const { t } = useTranslation();
    const { slug } = useParams<{ slug: string }>();
    const navigate = useGuardedNavigate();
    const switchTo = useSwitchOrganization();
    const { data: verband, isLoading, isError } = useVerband(slug);
    const [dialog, setDialog] = useState<'verein' | 'unterverband' | 'managers' | null>(null);
    usePageTitle(verband?.name ?? t('verband.title'));

    if (isLoading) {
        return <LoadingState className="py-12" />;
    }
    if (isError || !verband || !slug) {
        return <p className="py-12 text-center text-[14.5px] text-[#6B6B76] dark:text-[#A0A0AC]">{t('verband.notFound')}</p>;
    }

    const parent = verband.parent as VerbandRefValue | undefined;
    const unterverbaende = verband.unterverbaende ?? [];
    const vereine = verband.vereine ?? [];
    const closeDialog = () => setDialog(null);

    return (
        <div className="flex flex-col gap-5">
            {/* A platform admin who opened the association from the admin portal, without managing it themselves. */}
            {verband.supportAccess && <SupportAccessNotice description={t('supportAccess.verbandDescription', { verband: verband.name ?? slug })} />}
            <header className="flex flex-wrap items-end justify-between gap-4">
                <div className="flex min-w-0 flex-col gap-1">
                    <span className="text-[12px] font-bold uppercase tracking-[0.04em] text-[#6B6B76] dark:text-[#A0A0AC]">{t('verband.title')}</span>
                    <h1 className="text-[24px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{verband.name}</h1>
                    {SUB_ASSOCIATIONS_ENABLED && parent?.slug && (
                        <span className="text-[13.5px] text-[#6B6B76] dark:text-[#A0A0AC]">
                            {t('verband.partOf')}{' '}
                            <button
                                type="button"
                                onClick={() => navigate(`/verband/${parent.slug}`)}
                                className="font-bold text-[#7E3FB4] underline-offset-2 hover:underline dark:text-[#D2AEEE]"
                            >
                                {parent.name ?? parent.slug}
                            </button>
                        </span>
                    )}
                </div>
                {verband.canManage && (
                    <div className="flex flex-wrap gap-2">
                        <button type="button" className={HEADER_BUTTON} onClick={() => setDialog('verein')}>
                            <Plus size={15} aria-hidden="true" />
                            {t('verband.createVerein.button')}
                        </button>
                        {SUB_ASSOCIATIONS_ENABLED && (
                            <button type="button" className={HEADER_BUTTON} onClick={() => setDialog('unterverband')}>
                                <Plus size={15} aria-hidden="true" />
                                {t('verband.createUnterverband.button')}
                            </button>
                        )}
                        <button type="button" className={HEADER_BUTTON} onClick={() => navigate(`/verband/${slug}/vorgaben`)}>
                            <Tag size={15} aria-hidden="true" />
                            {t('verband.presets.title')}
                        </button>
                        <button type="button" className={HEADER_BUTTON} onClick={() => setDialog('managers')}>
                            <Users size={15} aria-hidden="true" />
                            {t('verband.managers.title')}
                        </button>
                    </div>
                )}
            </header>

            {SUB_ASSOCIATIONS_ENABLED && (
                <SectionCard icon={<Network size={19} aria-hidden="true" />} title={t('verband.unterverbaende.title')}>
                    {unterverbaende.length === 0 ? (
                        <p className="text-[13.5px] text-[#9A9AA3] dark:text-[#7A7A86]">{t('verband.unterverbaende.empty')}</p>
                    ) : (
                        <ul className="flex flex-wrap gap-2">
                            {unterverbaende.map((unterverband) => (
                                <li key={unterverband.slug}>
                                    <button
                                        type="button"
                                        onClick={() => navigate(`/verband/${unterverband.slug}`)}
                                        className="inline-flex items-center gap-1 rounded-full bg-[#F3EAFB] px-3 py-1.5 text-[13.5px] font-bold text-[#7E3FB4] transition-colors hover:bg-[#ECE0F6] dark:bg-[#33204A] dark:text-[#D2AEEE]"
                                    >
                                        {unterverband.name}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                </SectionCard>
            )}

            <div data-testid="verband-vereine">
                <SectionCard icon={<Building2 size={19} aria-hidden="true" />} title={t('verband.vereine.title', { count: vereine.length })}>
                    {vereine.length === 0 ? (
                        <p className="text-[13.5px] text-[#9A9AA3] dark:text-[#7A7A86]">{t('verband.vereine.empty')}</p>
                    ) : (
                        <ul className="flex flex-col divide-y divide-[#E9E9EE] dark:divide-[var(--border-soft)]">
                            {vereine.map((verein) => (
                                <VereinRow
                                    key={verein.slug}
                                    verein={verein}
                                    onOpen={() => {
                                        if (verein.slug) void switchTo(verein.slug);
                                    }}
                                />
                            ))}
                        </ul>
                    )}
                </SectionCard>
            </div>

            <CreateVereinDialog verbandSlug={slug} open={dialog === 'verein'} onClose={closeDialog} />
            {SUB_ASSOCIATIONS_ENABLED && <CreateUnterverbandDialog verbandSlug={slug} open={dialog === 'unterverband'} onClose={closeDialog} />}
            <ManagersDialog verbandSlug={slug} verbandName={verband.name ?? slug} open={dialog === 'managers'} onClose={closeDialog} />
        </div>
    );
}

export default VerbandView;
