import type { VerbandCategoryGroupResponse } from '@hopps/api-client';
import { ArrowLeft, FileUp, Pencil, Plus, Tag, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router-dom';

import { VerbandPresetImportDialog } from './VerbandPresetImportDialog';
import { VerbandPresetModal } from './VerbandPresetModal';

import { RequiredBadge } from '@/components/CategoryGroups/CategoryGroupSetup';
import LockedAction from '@/components/CategoryGroups/LockedAction';
import PresetLock from '@/components/CategoryGroups/PresetLock';
import { LoadingState } from '@/components/common/LoadingState';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { useVerband, useVerbandPresets, useWithdrawVerbandPreset } from '@/hooks/queries/useVerband';
import { usePageTitle } from '@/hooks/use-page-title';
import { useToast } from '@/hooks/use-toast';
import { useGuardedNavigate } from '@/hooks/use-unsaved-changes-warning';
import { SUB_ASSOCIATIONS_ENABLED } from '@/lib/features';

const HEADER_BUTTON =
    'inline-flex flex-shrink-0 items-center gap-2 rounded-[var(--btn-radius)] bg-[#ECE0F6] px-4 py-2 text-[13.5px] font-bold text-[#7E3FB4] transition-colors hover:bg-[#F3EAFB] dark:bg-[#33204A] dark:text-[#D2AEEE] dark:hover:bg-[#3E2859]';

const ICON_BUTTON = 'grid rounded-lg p-1 text-[var(--muted)] hover:bg-[var(--surface-track)]';

/** How many top-level categories a card previews before summing up the rest; the full list is in the editor. */
const MAX_CHIPS = 8;

/**
 * One preset: name, who presets it (for one from above), mandatory flag, rule and the top-level categories with the
 * number of their subcategories.
 */
function PresetCard({
    group,
    headingLevel,
    onEdit,
    onWithdraw,
}: {
    group: VerbandCategoryGroupResponse;
    /** 2 directly below the page heading, 3 inside a section. */
    headingLevel: 2 | 3;
    onEdit: () => void;
    onWithdraw: () => void;
}) {
    const { t } = useTranslation();
    const Heading = headingLevel === 2 ? 'h2' : 'h3';
    const values = group.values ?? [];
    const topLevel = values.filter((v) => v.parentId == null);
    const shown = topLevel.slice(0, MAX_CHIPS);
    const verband = group.verband?.name ?? '';
    const rule = group.extensionRule ?? 'FREE';

    return (
        <article className="flex flex-col gap-3.5 rounded-[var(--r-card)] border border-[var(--border-soft)] bg-[var(--background-secondary)] px-5 py-[18px]">
            <div className="flex items-start justify-between gap-3">
                <div className="flex min-w-0 items-center gap-3">
                    <span className="grid h-10 w-10 shrink-0 place-items-center rounded-[13px] bg-[var(--accent-surface)] text-purple-700">
                        <Tag size={19} aria-hidden="true" />
                    </span>
                    <div className="min-w-0">
                        <div className="flex min-w-0 items-center gap-1.5">
                            <Heading className="truncate text-[15.5px] font-extrabold text-[var(--font-color)]">{group.name}</Heading>
                            {group.inherited && (
                                <PresetLock
                                    size={15}
                                    label={t('categoryGroups.preset.lockedVerband_named', { name: group.name, verband })}
                                    hint={t('verband.presets.groupHint', { verband })}
                                />
                            )}
                        </div>
                        {group.inherited && (
                            <div className="mt-0.5 truncate text-[12.5px] font-semibold text-purple-700">
                                {t('categoryGroups.preset.presetBy', { verband })}
                            </div>
                        )}
                        <div className="mt-1 flex flex-wrap items-center gap-[9px]">
                            <RequiredBadge required={!!group.required} />
                            <span className="text-[12.5px] text-[var(--muted)]">
                                {t('verband.presets.rule', { rule: t(`categoryGroups.preset.rules.${rule}`) })}
                            </span>
                            <span className="whitespace-nowrap text-[12.5px] text-[var(--muted)]">
                                {t('categoryGroups.card.valueCount', { count: values.length })}
                            </span>
                        </div>
                    </div>
                </div>
                <div className="flex shrink-0 gap-1">
                    <button type="button" onClick={onEdit} aria-label={t('verband.presets.edit', { name: group.name })} className={ICON_BUTTON}>
                        <Pencil size={16} />
                    </button>
                    {group.inherited ? (
                        // A preset from above is withdrawn only where it comes from; the reason shows on hover and focus
                        <LockedAction
                            className={ICON_BUTTON}
                            label={t('verband.presets.withdraw', { name: group.name })}
                            reason={t('verband.presets.withdrawLocked', { verband })}
                        >
                            <Trash2 size={16} />
                        </LockedAction>
                    ) : (
                        <button
                            type="button"
                            onClick={onWithdraw}
                            aria-label={t('verband.presets.withdraw', { name: group.name })}
                            className="grid rounded-lg p-1 text-[var(--muted)] hover:bg-[var(--negative-surface)] hover:text-[var(--negative)]"
                        >
                            <Trash2 size={16} />
                        </button>
                    )}
                </div>
            </div>

            <div className="flex flex-wrap gap-[7px] border-t border-[var(--border-soft)] pt-3">
                {shown.length === 0 && <span className="text-sm text-[var(--muted)]">{t('categoryGroups.modal.noValues')}</span>}
                {shown.map((value) => {
                    const children = values.filter((c) => c.parentId === value.id).length;
                    return (
                        <span
                            key={value.id}
                            className="inline-flex max-w-full items-center gap-1.5 rounded-[var(--r-sm)] border border-[var(--border-soft)] px-[11px] py-[5px] text-[13px] font-semibold text-[var(--font-color)] dark:border-white"
                        >
                            <span className="truncate">{value.value}</span>
                            {children > 0 && (
                                <span
                                    className="shrink-0 text-[12px] font-bold tabular-nums text-[var(--ink-faint)]"
                                    title={t('categoryGroups.card.subCount', { count: children })}
                                    aria-label={t('categoryGroups.card.subCount', { count: children })}
                                >
                                    {children}
                                </span>
                            )}
                        </span>
                    );
                })}
                {topLevel.length > shown.length && (
                    <button
                        type="button"
                        onClick={onEdit}
                        className="inline-flex items-center rounded-[var(--r-sm)] px-1.5 py-[5px] text-[13px] font-bold text-purple-700 hover:bg-[var(--accent-surface)] hover:underline"
                    >
                        {t('categoryGroups.setup.moreValues', { count: topLevel.length - shown.length })}
                    </button>
                )}
            </div>
        </article>
    );
}

/**
 * The category presets of an association for its managers: its own groups, which apply in every organization below
 * it, and those of the associations above it, which it may extend within their rule. Creating, editing and
 * withdrawing happen here; each change reaches the organizations right away.
 */
export function VerbandPresetsView() {
    const { t } = useTranslation();
    const { slug } = useParams<{ slug: string }>();
    const navigate = useGuardedNavigate();
    const { showSuccess, showError } = useToast();
    const { data: verband, isLoading: verbandLoading, isError: verbandError } = useVerband(slug);
    const { data: groups = [], isLoading, isError } = useVerbandPresets(slug);
    const withdrawPreset = useWithdrawVerbandPreset(slug ?? '');
    /** The editor and the preset in it (none for a new one); the id stays while the dialog closes, so it keeps its title. */
    const [editor, setEditor] = useState<{ open: boolean; id?: number }>({ open: false });
    const [withdrawing, setWithdrawing] = useState<VerbandCategoryGroupResponse | null>(null);
    const [importOpen, setImportOpen] = useState(false);
    usePageTitle(t('verband.presets.title'));

    if (verbandLoading || isLoading) {
        return <LoadingState className="py-12" />;
    }
    if (verbandError || isError || !verband || !slug) {
        return <p className="py-12 text-center text-[14.5px] text-[#6B6B76] dark:text-[#A0A0AC]">{t('verband.notFound')}</p>;
    }

    const own = groups.filter((g) => !g.inherited);
    const fromAbove = groups.filter((g) => g.inherited);
    const editedGroup = editor.id != null ? groups.find((g) => g.id === editor.id) : undefined;

    const withdraw = (group: VerbandCategoryGroupResponse) =>
        withdrawPreset.mutate(group.id as number, {
            onSuccess: () => showSuccess(t('verband.presets.withdrawn', { name: group.name })),
            onError: () => showError(t('verband.presets.errors.generic')),
        });

    const renderCards = (list: VerbandCategoryGroupResponse[], headingLevel: 2 | 3) => (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
            {list.map((group) => (
                <PresetCard
                    key={group.id}
                    group={group}
                    headingLevel={headingLevel}
                    onEdit={() => setEditor({ open: true, id: group.id })}
                    onWithdraw={() => setWithdrawing(group)}
                />
            ))}
        </div>
    );

    return (
        <div className="flex flex-col gap-5">
            <header className="flex flex-wrap items-end justify-between gap-4">
                <div className="flex min-w-0 flex-col gap-1">
                    <button
                        type="button"
                        onClick={() => navigate(`/verband/${slug}`)}
                        className="inline-flex items-center gap-1 self-start text-[13px] font-bold text-[#7E3FB4] underline-offset-2 hover:underline dark:text-[#D2AEEE]"
                    >
                        <ArrowLeft size={14} aria-hidden="true" />
                        {verband.name}
                    </button>
                    <h1 className="text-[24px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{t('verband.presets.title')}</h1>
                    <p className="max-w-[720px] text-[13.5px] text-[#6B6B76] dark:text-[#A0A0AC]">
                        {t(SUB_ASSOCIATIONS_ENABLED ? 'verband.presets.description' : 'verband.presets.descriptionFlat')}
                    </p>
                </div>
                <div className="flex flex-wrap gap-2.5">
                    <button type="button" className={HEADER_BUTTON} onClick={() => setImportOpen(true)}>
                        <FileUp size={15} aria-hidden="true" />
                        {t('verband.presets.import.button')}
                    </button>
                    <button type="button" className={HEADER_BUTTON} onClick={() => setEditor({ open: true })}>
                        <Plus size={15} aria-hidden="true" />
                        {t('verband.presets.create')}
                    </button>
                </div>
            </header>

            {own.length === 0 && fromAbove.length === 0 && <p className="text-[13.5px] text-[#9A9AA3] dark:text-[#7A7A86]">{t('verband.presets.empty')}</p>}
            {own.length > 0 && renderCards(own, 2)}
            {fromAbove.length > 0 && (
                <section className="flex flex-col gap-3">
                    <h2 className="text-[16.5px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{t('verband.presets.fromAbove')}</h2>
                    {renderCards(fromAbove, 3)}
                </section>
            )}

            <VerbandPresetImportDialog slug={slug} open={importOpen} groups={groups} onClose={() => setImportOpen(false)} />

            <VerbandPresetModal slug={slug} open={editor.open} group={editedGroup} onClose={() => setEditor((prev) => ({ ...prev, open: false }))} />

            <ConfirmDialog
                open={withdrawing != null}
                onOpenChange={(isOpen) => !isOpen && setWithdrawing(null)}
                title={t('verband.presets.withdrawTitle')}
                description={t('verband.presets.withdrawDescription', { name: withdrawing?.name ?? '' })}
                confirmLabel={t('verband.presets.withdrawConfirm')}
                destructive
                onConfirm={() => {
                    const group = withdrawing;
                    setWithdrawing(null);
                    if (group) {
                        withdraw(group);
                    }
                }}
            />
        </div>
    );
}

export default VerbandPresetsView;
