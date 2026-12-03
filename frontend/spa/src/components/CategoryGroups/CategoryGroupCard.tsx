import { CategoryGroupResponse } from '@hopps/api-client';
import { Download, Pencil, Plus, Tag, Trash2 } from 'lucide-react';
import { FC } from 'react';
import { useTranslation } from 'react-i18next';

import { RequiredBadge } from './CategoryGroupSetup';
import LockedAction from './LockedAction';
import PresetLock from './PresetLock';
import { presetRules, verbandTextOptions } from './presetRules';

import Emoji from '@/components/ui/Emoji';
import { useCategoryGroupValues } from '@/hooks/queries/useCategoryGroups';
import { useHasPermission } from '@/hooks/queries/usePermissions';
import { cn } from '@/lib/utils';
import { useBommelsStore } from '@/store/bommels/bommelsStore';

type CategoryGroupCardProps = {
    group: CategoryGroupResponse;
    rootId: number | undefined;
    onEdit: () => void;
    onExport: () => void;
    onDelete: () => void;
};

/**
 * How many categories a card previews before summing up the rest. Only the top level is shown (with the number of
 * subcategories), so a large group (a chart of accounts) keeps the card small; the full list is in the edit dialog.
 */
const MAX_CHIPS = 6;

const sectionLabel = 'mb-2 text-[11.5px] font-bold uppercase tracking-[0.08em] text-[var(--ink-faint)]';

/** One category group in the overview: name, required badge, the bommels it applies to and its categories. */
const CategoryGroupCard: FC<CategoryGroupCardProps> = ({ group, rootId, onEdit, onExport, onDelete }) => {
    const { t } = useTranslation();
    const allBommels = useBommelsStore((s) => s.allBommels);
    // Everyone sees the groups and can export them; owner and admins change them, within what is preset.
    const canEdit = useHasPermission('MANAGE_CATEGORIES');
    const rules = presetRules(group, useHasPermission('MANAGE_CATEGORY_PRESETS'));
    const byVerband = verbandTextOptions(rules);
    const { data: values } = useCategoryGroupValues(group.id, '', true, { topLevel: true });

    const valueCount = group.valueCount ?? 0;
    const shown = (values?.items ?? []).slice(0, MAX_CHIPS);
    // Everything the chips do not cover: further top-level categories and all subcategories below them
    const notShown = valueCount - shown.reduce((sum, item) => sum + 1 + (item.childCount ?? 0), 0);
    const bommelIds = group.bommelIds ?? [];

    return (
        <div className="flex min-w-0 flex-col gap-3.5 rounded-[var(--r-card)] border border-[var(--border-soft)] bg-[var(--background-secondary)] px-5 py-[18px]">
            <div className="flex items-start justify-between gap-3">
                <div className="flex min-w-0 items-center gap-3">
                    <span className="grid h-10 w-10 shrink-0 place-items-center rounded-[13px] bg-[var(--accent-surface)] text-purple-700">
                        <Tag size={19} />
                    </span>
                    <div className="min-w-0">
                        <div className="flex min-w-0 items-center gap-1.5">
                            <div className="truncate text-[15.5px] font-extrabold text-[var(--font-color)]">{group.name}</div>
                            {group.preset && (
                                <PresetLock
                                    size={15}
                                    label={t(rules.fromVerband ? 'categoryGroups.preset.lockedVerband' : 'categoryGroups.preset.locked', {
                                        name: group.name,
                                        ...byVerband,
                                    })}
                                    hint={t(
                                        rules.fromVerband
                                            ? 'categoryGroups.preset.groupHintVerband'
                                            : rules.canPreset
                                              ? 'categoryGroups.preset.groupHintOwner'
                                              : 'categoryGroups.preset.groupHint',
                                        byVerband
                                    )}
                                />
                            )}
                        </div>
                        {/* Who the group comes from, at a glance: an organization below several associations has presets of each */}
                        {rules.verbandName && (
                            <div
                                className="mt-0.5 truncate text-[12.5px] font-semibold text-purple-700"
                                // The full name on hover, as a narrow card cuts a long association name short
                                title={t('categoryGroups.preset.presetBy', { verband: rules.verbandName })}
                            >
                                {t('categoryGroups.preset.presetBy', { verband: rules.verbandName })}
                            </div>
                        )}
                        <div className="mt-1 flex items-center gap-[9px]">
                            <RequiredBadge required={!!group.required} />
                            <span className="whitespace-nowrap text-[12.5px] text-[var(--muted)]">
                                {t('categoryGroups.card.valueCount', { count: valueCount })}
                            </span>
                        </div>
                    </div>
                </div>
                <div className="flex shrink-0 gap-1">
                    {canEdit && (
                        <button
                            type="button"
                            onClick={onEdit}
                            aria-label={t('common.edit')}
                            className="grid rounded-lg p-1 text-[var(--muted)] hover:bg-[var(--surface-track)]"
                        >
                            <Pencil size={16} />
                        </button>
                    )}
                    <button
                        type="button"
                        onClick={onExport}
                        aria-label={t('categoryGroups.export')}
                        title={t('categoryGroups.export')}
                        className="grid rounded-lg p-1 text-[var(--muted)] hover:bg-[var(--surface-track)]"
                    >
                        <Download size={16} />
                    </button>
                    {canEdit &&
                        (rules.bound ? (
                            // Only whoever presets the group deletes it; the reason shows on hover and focus
                            <LockedAction
                                className="grid rounded-lg p-1 text-[var(--muted)]"
                                label={t('common.delete')}
                                reason={t(rules.fromVerband ? 'categoryGroups.preset.deleteLockedVerband' : 'categoryGroups.preset.deleteLocked', byVerband)}
                            >
                                <Trash2 size={16} />
                            </LockedAction>
                        ) : (
                            <button
                                type="button"
                                onClick={onDelete}
                                aria-label={t('common.delete')}
                                className="grid rounded-lg p-1 text-[var(--muted)] hover:bg-[var(--negative-surface)] hover:text-[var(--negative)]"
                            >
                                <Trash2 size={16} />
                            </button>
                        ))}
                </div>
            </div>

            <div className="border-t border-[var(--border-soft)] pt-3">
                <div className={sectionLabel}>{t('categoryGroups.card.appliesTo')}</div>
                {bommelIds.length === 0 ? (
                    <div className="text-sm text-[var(--muted)]">{t('categoryGroups.card.noBommel')}</div>
                ) : rootId != null && bommelIds.includes(rootId) ? (
                    <span className="inline-flex rounded-[var(--r-sm)] bg-[var(--accent-surface)] px-2.5 py-1 dark:border dark:border-[var(--purple-300)] dark:bg-[var(--accent-surface-strong)] text-[12.5px] font-bold text-purple-700">
                        {t('categoryGroups.card.allBommel')}
                    </span>
                ) : (
                    <div className="flex flex-wrap gap-[7px]">
                        {bommelIds.map((id) => {
                            const bommel = allBommels.find((b) => b.id === id);
                            return (
                                <span
                                    key={id}
                                    className="inline-flex items-center gap-1.5 rounded-[var(--r-sm)] bg-[var(--accent-surface)] px-2.5 py-1 dark:border dark:border-[var(--purple-300)] dark:bg-[var(--accent-surface-strong)] text-[12.5px] font-bold text-purple-700"
                                >
                                    {bommel?.emoji && <Emoji emoji={bommel.emoji} className="text-sm" />}
                                    {bommel?.name ?? `#${id}`}
                                </span>
                            );
                        })}
                    </div>
                )}
            </div>

            <div>
                <div className={sectionLabel}>{t('categoryGroups.card.values')}</div>
                <div className="flex flex-wrap gap-[7px]">
                    {shown.map((item) => (
                        <span
                            key={item.id}
                            className={cn(
                                'inline-flex max-w-full items-center gap-1.5 rounded-[var(--r-sm)] border border-[var(--border-soft)] dark:border-white px-[11px] py-[5px] text-[13px] font-semibold text-[var(--font-color)]',
                                item.hidden && 'opacity-50'
                            )}
                        >
                            <span className="truncate">{item.value}</span>
                            {(item.childCount ?? 0) > 0 && (
                                <span
                                    className="shrink-0 text-[12px] font-bold tabular-nums text-[var(--ink-faint)]"
                                    title={t('categoryGroups.card.subCount', { count: item.childCount })}
                                    aria-label={t('categoryGroups.card.subCount', { count: item.childCount })}
                                >
                                    {item.childCount}
                                </span>
                            )}
                        </span>
                    ))}
                    {/* The rest is in the edit dialog, which this opens */}
                    {notShown > 0 &&
                        shown.length > 0 &&
                        (canEdit ? (
                            <button
                                type="button"
                                onClick={onEdit}
                                className="inline-flex items-center rounded-[var(--r-sm)] px-1.5 py-[5px] text-[13px] font-bold text-purple-700 hover:bg-[var(--accent-surface)] hover:underline"
                            >
                                {t('categoryGroups.setup.moreValues', { count: notShown })}
                            </button>
                        ) : (
                            <span className="inline-flex items-center px-1.5 py-[5px] text-[13px] font-bold text-[var(--muted)]">
                                {t('categoryGroups.setup.moreValues', { count: notShown })}
                            </span>
                        ))}
                    {canEdit && (rules.canAddTopLevel || rules.canAddChild) && (
                        <button
                            type="button"
                            onClick={onEdit}
                            className="inline-flex items-center gap-[5px] rounded-[var(--r-sm)] border-[1.5px] border-dashed border-[var(--border-soft)] px-[11px] py-[5px] text-[13px] font-bold text-purple-700 hover:bg-[var(--accent-surface)]"
                        >
                            <Plus size={14} />
                            {t('categoryGroups.card.addValue')}
                        </button>
                    )}
                </div>
            </div>
        </div>
    );
};

export default CategoryGroupCard;
