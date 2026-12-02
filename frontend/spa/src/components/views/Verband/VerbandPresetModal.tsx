import {
    CategoryValueEntry,
    ExtensionRule,
    VerbandCategoryGroupCreateRequest,
    VerbandCategoryGroupResponse,
    VerbandCategoryGroupUpdateRequest,
    VerbandCategoryValueResponse,
    VerbandCategoryValuesRequest,
    VerbandCategoryValueUpdateRequest,
} from '@hopps/api-client';
import { Check, CornerDownRight, Lock, Plus, X } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { DEFAULT_RULE, EXTENSION_RULES, isLooser, ReopenImpact, reopenImpact, verbandPresetErrorKey, verbandPresetRules } from './verbandPresets';

import CategoryValueList, { CategoryRow, ParentOption } from '@/components/CategoryGroups/CategoryValueList';
import { inTreeOrder, PendingCategory, withoutCategory } from '@/components/CategoryGroups/categoryValues';
import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/Dialog';
import { InfoTooltip } from '@/components/ui/InfoTooltip';
import Select from '@/components/ui/Select';
import { BaseInput } from '@/components/ui/shadecn/BaseInput';
import { BaseSwitch } from '@/components/ui/shadecn/BaseSwitch';
import {
    useAddVerbandPresetValues,
    useCreateVerbandPreset,
    useUpdateVerbandPreset,
    useUpdateVerbandPresetValue,
    useWithdrawVerbandPresetValue,
} from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';
import { cn } from '@/lib/utils';

type VerbandPresetModalProps = {
    slug: string;
    open: boolean;
    /** The preset to edit, as listed (kept current after each change); omit to create one. */
    group?: VerbandCategoryGroupResponse;
    onClose: () => void;
};

/**
 * Creates or edits a category preset of an association. Name, mandatory flag and rule are saved with the button; making
 * the group mandatory first shows how many confirmed transactions in how many organizations would be reset to draft.
 * The categories of a saved preset change right away, in every organization below. A preset from an association above
 * keeps its name, mandatory flag and categories; here only categories within its rule and a stricter rule are added.
 */
export function VerbandPresetModal({ slug, open, group, onClose }: VerbandPresetModalProps) {
    return (
        <Dialog open={open} onOpenChange={(isOpen) => !isOpen && onClose()}>
            {/* Header and footer across the full width; between them the settings on the left and the categories on the
                right. Only the category list scrolls. Below md everything is one column that scrolls as a whole. */}
            <DialogContent className="flex max-h-[90vh] max-w-[960px] flex-col gap-0 overflow-hidden rounded-[20px] border-none p-0 shadow-[var(--shadow-lg)] md:h-[min(760px,90vh)]">
                {/* Mounted only while the dialog is open, so every opening starts from the preset as it is. */}
                <PresetEditor slug={slug} group={group} onClose={onClose} />
            </DialogContent>
        </Dialog>
    );
}

function PresetEditor({ slug, group, onClose }: Omit<VerbandPresetModalProps, 'open'>) {
    const { t } = useTranslation();
    const { showSuccess, showError } = useToast();
    const isCreate = group == null;
    const inherited = !!group?.inherited;
    const verbandName = group?.verband?.name ?? '';

    const [name, setName] = useState(group?.name ?? '');
    const [required, setRequired] = useState(!!group?.required);
    const [rule, setRule] = useState<ExtensionRule>(group?.extensionRule ?? DEFAULT_RULE);
    const [pendingValues, setPendingValues] = useState<PendingCategory[]>([]);
    /** The parent the next added category goes under; set from a row's plus button. */
    const [addUnder, setAddUnder] = useState<ParentOption | undefined>(undefined);
    const valueInputRef = useRef<HTMLInputElement>(null);
    const [valueInput, setValueInput] = useState('');
    const [saving, setSaving] = useState(false);
    /** Set while the confirmation for resetting transactions to draft is open. */
    const [reopen, setReopen] = useState<ReopenImpact | null>(null);
    /** The category whose withdrawal is being confirmed. */
    const [withdrawing, setWithdrawing] = useState<VerbandCategoryValueResponse | null>(null);

    const createPreset = useCreateVerbandPreset(slug);
    const updatePreset = useUpdateVerbandPreset(slug);
    const addValues = useAddVerbandPresetValues(slug);
    const updateValue = useUpdateVerbandPresetValue(slug);
    const withdrawValue = useWithdrawVerbandPresetValue(slug);

    const rules = verbandPresetRules(group);
    const canAdd = addUnder ? rules.canAddChild : rules.canAddTopLevel;
    const lockedNoticeId = useId();
    const addHintId = useId();
    const lockedBy = inherited ? lockedNoticeId : undefined;
    const canSave = name.trim().length > 0 && !saving;

    const serverValues = group?.values ?? [];
    const serverValue = (row: CategoryRow) => serverValues.find((v) => v.value === row.value) as VerbandCategoryValueResponse;
    const rows: CategoryRow[] = isCreate
        ? inTreeOrder(pendingValues).map((v) => ({ ...v, parentHidden: false, childCount: pendingValues.filter((c) => c.parent === v.value).length }))
        : serverValues.map((v) => ({
              value: v.value ?? '',
              parent: v.parentValue ?? undefined,
              bookable: v.bookable ?? true,
              hidden: false,
              parentHidden: false,
              childCount: serverValues.filter((c) => c.parentId != null && c.parentId === v.id).length,
              preset: !!v.inherited,
          }));
    const parentOptions: ParentOption[] = isCreate
        ? pendingValues.filter((v) => v.parent == null).map((v) => ({ value: v.value }))
        : serverValues.filter((v) => v.parentId == null).map((v) => ({ id: v.id, value: v.value ?? '' }));

    const failed = (error: unknown) => showError(t(verbandPresetErrorKey(error)));

    // The plus next to a category is the way to add a subcategory (under some rules the only one): typing goes there next
    useEffect(() => {
        if (addUnder) {
            valueInputRef.current?.focus();
        }
    }, [addUnder]);

    const addValue = () => {
        const value = valueInput.trim();
        if (!value || !canAdd) {
            return;
        }
        // Names are unique within a preset; the text stays in the input to be changed
        if (rows.some((row) => row.value === value)) {
            showError(t('verband.presets.modal.valueExists', { name: value }));
            return;
        }
        if (isCreate) {
            setPendingValues((prev) => [...prev, { value, parent: addUnder?.value, bookable: true, hidden: false }]);
        } else {
            addValues.mutate(
                { id: group.id as number, body: new VerbandCategoryValuesRequest({ values: [value], parentId: addUnder?.id }) },
                { onError: failed }
            );
        }
        setValueInput('');
    };

    const changeValue = (value: VerbandCategoryValueResponse, patch: { parentId?: number; bookable?: boolean }) =>
        updateValue.mutate(
            {
                id: group?.id as number,
                valueId: value.id as number,
                body: new VerbandCategoryValueUpdateRequest({
                    parentId: 'parentId' in patch ? patch.parentId : value.parentId,
                    bookable: patch.bookable ?? value.bookable ?? true,
                }),
            },
            { onError: failed }
        );

    const patchPending = (value: string, patch: Partial<PendingCategory>) =>
        setPendingValues((prev) => prev.map((v) => (v.value === value ? { ...v, ...patch } : v)));

    const save = async (confirmReopen: boolean) => {
        if (!canSave) {
            return;
        }
        setSaving(true);
        try {
            if (isCreate) {
                await createPreset.mutateAsync(
                    new VerbandCategoryGroupCreateRequest({
                        name: name.trim(),
                        required,
                        extensionRule: rule,
                        values: pendingValues.map((v) => new CategoryValueEntry({ value: v.value, parent: v.parent, bookable: v.bookable })),
                        confirmReopen,
                    })
                );
                showSuccess(t('verband.presets.created'));
            } else {
                await updatePreset.mutateAsync({
                    id: group.id as number,
                    body: new VerbandCategoryGroupUpdateRequest({ name: name.trim(), required, extensionRule: rule, confirmReopen }),
                });
                showSuccess(t('verband.presets.saved'));
            }
            onClose();
        } catch (error) {
            // Nothing was saved: the server asks first when confirmed transactions would become drafts
            const impact = confirmReopen ? undefined : reopenImpact(error);
            if (impact) {
                setReopen(impact);
            } else {
                failed(error);
            }
        } finally {
            setSaving(false);
        }
    };

    return (
        <>
            <DialogHeader className="shrink-0 px-7 pr-16 pt-[26px]">
                <DialogTitle className="text-[21px] font-extrabold leading-tight">
                    {t(isCreate ? 'verband.presets.modal.createTitle' : 'verband.presets.modal.editTitle')}
                </DialogTitle>
                <DialogDescription className="text-sm text-[var(--muted)]">{t('verband.presets.modal.subtitle')}</DialogDescription>
            </DialogHeader>

            <div className="grid min-h-0 flex-1 grid-cols-1 overflow-y-auto md:grid-cols-[320px_minmax(0,1fr)] md:grid-rows-[minmax(0,1fr)] md:overflow-hidden">
                <div className="flex flex-col gap-4 px-7 pb-5 pt-5 md:overflow-y-auto md:border-r md:border-[var(--border-soft)]">
                    {inherited && (
                        <div
                            id={lockedNoticeId}
                            className="flex items-start gap-2 rounded-xl bg-[var(--accent-surface)] px-3.5 py-2.5 text-[13px] leading-snug text-purple-700"
                        >
                            <Lock size={15} className="mt-px shrink-0" aria-hidden="true" />
                            {t('verband.presets.modal.inheritedNotice', { verband: verbandName })}
                        </div>
                    )}

                    <div>
                        <label htmlFor="verband-preset-name" className="mb-2 block text-[14.5px] font-bold text-[var(--font-color)]">
                            {t('categoryGroups.modal.name')}
                        </label>
                        <BaseInput
                            id="verband-preset-name"
                            autoFocus={isCreate}
                            readOnly={inherited}
                            aria-describedby={lockedBy}
                            value={name}
                            onChange={(e) => setName(e.target.value)}
                            placeholder={t('categoryGroups.modal.namePlaceholder')}
                        />
                    </div>
                    <div className="flex items-center gap-3">
                        <BaseSwitch
                            id="verband-preset-required"
                            checked={required}
                            aria-disabled={inherited || undefined}
                            aria-describedby={lockedBy}
                            className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"
                            onCheckedChange={inherited ? undefined : setRequired}
                        />
                        <label htmlFor="verband-preset-required" className="text-[14.5px] font-bold text-[var(--font-color)]">
                            {t('categoryGroups.modal.required')}
                        </label>
                        <InfoTooltip content={t('verband.presets.modal.requiredHint')} label={t('verband.presets.modal.requiredHint')} className="-ml-1.5" />
                    </div>

                    <Select
                        label={t('categoryGroups.preset.rule')}
                        value={rule}
                        onValueChanged={(next) => setRule(next as ExtensionRule)}
                        items={EXTENSION_RULES.map((option) => {
                            // Below an association the rule can only get stricter than the one from above
                            const looser = inherited && isLooser(option, group?.inheritedExtensionRule ?? 'FREE');
                            return {
                                value: option,
                                label: t(`categoryGroups.preset.rules.${option}`),
                                description: looser
                                    ? t('verband.presets.modal.ruleLooser', { verband: verbandName })
                                    : t(`verband.presets.ruleHints.${option}`),
                                disabled: looser,
                                locked: looser,
                            };
                        })}
                    />
                </div>

                <section className="flex min-h-[360px] flex-col px-7 pb-4 pt-5 md:min-h-0">
                    <div className="mb-2 flex items-center gap-2 text-[14.5px] font-bold text-[var(--font-color)]">
                        {t('categoryGroups.modal.values')}
                        {rows.length > 0 && (
                            <span className="rounded-full bg-[var(--surface-track)] px-2 py-0.5 text-[12px] font-bold tabular-nums text-[var(--muted)]">
                                {rows.length}
                            </span>
                        )}
                    </div>
                    {addUnder && (
                        <div className="mb-2 flex items-center gap-1.5 text-[13px] font-semibold text-purple-700">
                            <CornerDownRight size={14} aria-hidden="true" />
                            {t('categoryGroups.values.addingUnder', { name: addUnder.value })}
                            <button
                                type="button"
                                className="grid text-[var(--ink-faint)] hover:text-[var(--negative)]"
                                aria-label={t('common.cancel')}
                                onClick={() => setAddUnder(undefined)}
                            >
                                <X size={14} />
                            </button>
                        </div>
                    )}
                    {!canAdd && (
                        <div id={addHintId} className="mb-2 text-[13px] leading-snug text-[var(--muted)]">
                            {t(rules.canAddChild ? 'categoryGroups.preset.addChildrenOnly' : 'verband.presets.modal.addNone', { verband: verbandName })}
                        </div>
                    )}
                    {(rules.canAddTopLevel || rules.canAddChild) && (
                        <div className="flex gap-2.5">
                            <BaseInput
                                ref={valueInputRef}
                                readOnly={!canAdd}
                                aria-describedby={canAdd ? undefined : addHintId}
                                value={valueInput}
                                onChange={(e) => setValueInput(e.target.value)}
                                onKeyDown={(e) => {
                                    if (e.key === 'Enter') {
                                        e.preventDefault();
                                        addValue();
                                    }
                                }}
                                placeholder={t('categoryGroups.modal.valuePlaceholder')}
                                className="flex-1"
                            />
                            <Button
                                variant="tonal"
                                size="sm"
                                className={cn('h-10', !canAdd && 'cursor-not-allowed opacity-50')}
                                aria-disabled={!canAdd || undefined}
                                aria-describedby={canAdd ? undefined : addHintId}
                                onClick={addValue}
                            >
                                <Plus />
                                {t('categoryGroups.modal.addValue')}
                            </Button>
                        </div>
                    )}

                    <div className="mt-2.5 flex min-h-0 flex-1 flex-col">
                        {rows.length > 0 ? (
                            <CategoryValueList
                                className="flex-1"
                                level="association"
                                rows={rows}
                                rules={rules}
                                parentOptions={parentOptions}
                                onMove={(row, parent) =>
                                    isCreate ? patchPending(row.value, { parent: parent?.value }) : changeValue(serverValue(row), { parentId: parent?.id })
                                }
                                onToggleBookable={(row) =>
                                    isCreate ? patchPending(row.value, { bookable: !row.bookable }) : changeValue(serverValue(row), { bookable: !row.bookable })
                                }
                                onAddChild={(row) => setAddUnder({ id: isCreate ? undefined : serverValue(row).id, value: row.value })}
                                onRemove={(row) => (isCreate ? setPendingValues((prev) => withoutCategory(prev, row.value)) : setWithdrawing(serverValue(row)))}
                            />
                        ) : (
                            <div className="text-[13px] text-[var(--ink-faint)]">{t('categoryGroups.modal.noValues')}</div>
                        )}
                    </div>
                </section>
            </div>

            <div className="flex shrink-0 justify-end gap-2.5 border-t border-[var(--border-soft)] px-7 py-4">
                <Button variant="outline" size="sm" className="h-10" onClick={onClose}>
                    {t('common.cancel')}
                </Button>
                <Button size="sm" className="h-10" disabled={!canSave} onClick={() => save(false)}>
                    <Check />
                    {t('common.save')}
                </Button>
            </div>

            <ConfirmDialog
                open={reopen != null}
                onOpenChange={(isOpen) => !isOpen && setReopen(null)}
                title={t('verband.presets.reopen.title')}
                description={t('verband.presets.reopen.description', {
                    count: reopen?.affectedCount ?? 0,
                    organizations: t('verband.presets.reopen.organizations', { count: reopen?.organizationCount ?? 0 }),
                    group: name.trim(),
                })}
                confirmLabel={t('verband.presets.reopen.confirm')}
                onConfirm={() => {
                    setReopen(null);
                    void save(true);
                }}
            />

            <ConfirmDialog
                open={withdrawing != null}
                onOpenChange={(isOpen) => !isOpen && setWithdrawing(null)}
                title={t('verband.presets.withdrawValueTitle')}
                description={t('verband.presets.withdrawValueDescription', { name: withdrawing?.value ?? '' })}
                confirmLabel={t('verband.presets.withdrawConfirm')}
                destructive
                onConfirm={() => {
                    const value = withdrawing;
                    setWithdrawing(null);
                    if (value) {
                        withdrawValue.mutate({ id: group?.id as number, valueId: value.id as number }, { onError: failed });
                    }
                }}
            />
        </>
    );
}
