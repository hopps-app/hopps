import {
    CategoryGroupCreateRequest,
    CategoryGroupResponse,
    CategoryGroupTemplateDetail,
    CategoryGroupUpdateRequest,
    CategoryGroupValueResponse,
    CategoryGroupValueUpdateRequest,
    CategoryValueEntry,
    ExtensionRule,
    ReopenImpactRequest,
} from '@hopps/api-client';
import { Check, CornerDownRight, Lock, Plus, Search, X } from 'lucide-react';
import { FC, ReactNode, useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import BommelMultiSelector from './BommelMultiSelector';
import CategoryValueCombobox from './CategoryValueCombobox';
import CategoryValueList, { CategoryRow, ParentOption } from './CategoryValueList';
import { inTreeOrder, PendingCategory, withoutCategory } from './categoryValues';
import { categoryErrorKey, presetRules, verbandTextOptions } from './presetRules';
import ReopenAffectedTransactionsDialog from './ReopenAffectedTransactionsDialog';

import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/Dialog';
import { InfoTooltip } from '@/components/ui/InfoTooltip';
import Select from '@/components/ui/Select';
import { BaseInput } from '@/components/ui/shadecn/BaseInput';
import { BaseSwitch } from '@/components/ui/shadecn/BaseSwitch';
import {
    useAddCategoryGroupValues,
    useCategoryGroupTemplates,
    useCategoryGroupValuesInfinite,
    useCreateCategoryGroup,
    useDeleteCategoryGroupValue,
    useSetCategoryGroupPreset,
    useSetCategoryGroupValuePreset,
    useUpdateCategoryGroup,
    useUpdateCategoryGroupValue,
} from '@/hooks/queries/useCategoryGroups';
import { useHasPermission } from '@/hooks/queries/usePermissions';
import { useToast } from '@/hooks/use-toast';
import { cn } from '@/lib/utils';
import apiService from '@/services/ApiService';

type CategoryGroupModalProps = {
    open: boolean;
    /** The group to edit; omit to create a new one. */
    group?: CategoryGroupResponse;
    /** Pre-fills a new group from this template (first-use setup). The bommel choice is then mandatory. */
    template?: CategoryGroupTemplateDetail;
    onClose: () => void;
    onSaved: () => void;
};

/** "No template" entry of the template select; template ids are always positive. */
const NO_TEMPLATE = '0';

/** Above this many categories a search field helps to find one. */
const VALUE_SEARCH_THRESHOLD = 8;

/** Order of the extension rules in the select, from the strictest. */
const EXTENSION_RULES: ExtensionRule[] = ['NONE', 'CHILDREN_ONLY', 'FREE'];

/** The rule a group gets when it is preset: the one for a uniform chart that organizations extend by subcategories. */
const DEFAULT_RULE: ExtensionRule = 'CHILDREN_ONLY';

type PresetState = Pick<CategoryGroupResponse, 'preset' | 'presetSource' | 'extensionRule' | 'presetVerbandName'>;

const CategoryGroupModal: FC<CategoryGroupModalProps> = ({ open, group, template, onClose, onSaved }) => {
    const { t } = useTranslation();
    const { showSuccess, showError } = useToast();
    const isCreate = group == null;

    const [name, setName] = useState('');
    const [required, setRequired] = useState(false);
    const [bommelIds, setBommelIds] = useState<number[]>([]);
    const [pendingValues, setPendingValues] = useState<PendingCategory[]>([]);
    /** The parent the next added category goes under; set from a row's plus button. */
    const [addUnder, setAddUnder] = useState<ParentOption | undefined>(undefined);
    const valueInputRef = useRef<HTMLInputElement>(null);
    const [templateId, setTemplateId] = useState<number | undefined>(undefined);
    const [valueInput, setValueInput] = useState('');
    const [valueQuery, setValueQuery] = useState('');
    const [wizardCount, setWizardCount] = useState(0);
    const [wizardOpen, setWizardOpen] = useState(false);
    const [saving, setSaving] = useState(false);
    /** Whether and how the group is preset; changes are saved right away, so this follows the server's answer. */
    const [presetState, setPresetState] = useState<PresetState | undefined>(undefined);

    const createMutation = useCreateCategoryGroup();
    const updateMutation = useUpdateCategoryGroup();
    const addValuesMutation = useAddCategoryGroupValues();
    const deleteValueMutation = useDeleteCategoryGroupValue();
    const updateValueMutation = useUpdateCategoryGroupValue();
    const setPresetMutation = useSetCategoryGroupPreset();
    const setValuePresetMutation = useSetCategoryGroupValuePreset();

    // What is preset binds admins (and everyone, for a group of the association); the owner sets it.
    const mayPreset = useHasPermission('MANAGE_CATEGORY_PRESETS');
    const rules = presetRules(isCreate ? undefined : (presetState ?? group), mayPreset);
    // A new category goes under the chosen parent or onto the top level
    const canAdd = addUnder ? rules.canAddChild : rules.canAddTopLevel;
    // Only subcategories can be added: the parent is chosen first, in a field of its own
    const childrenOnly = !isCreate && rules.bound && !rules.canAddTopLevel && rules.canAddChild;
    // Locked controls stay focusable and point to the text that says why
    const lockedNoticeId = useId();
    const addHintId = useId();
    const lockedBy = rules.bound ? lockedNoticeId : undefined;
    const addBlockedBy = canAdd ? undefined : addHintId;
    /** Releasing a preset gives up the admins' bounds at once, so it is confirmed first. */
    const [confirmRelease, setConfirmRelease] = useState(false);

    // A template passed in from the setup screen fixes the source; otherwise a new group can still start from one.
    const fromSetupTemplate = template != null;
    const { data: templates = [] } = useCategoryGroupTemplates();
    const showTemplateSelect = isCreate && !fromSetupTemplate && templates.length > 0;

    // Existing values (edit mode) are loaded and searched on the server, page by page as the list scrolls, so the editor
    // stays complete and quick for groups with many categories.
    const { data: serverValues, fetchNextPage, hasNextPage, isFetchingNextPage } = useCategoryGroupValuesInfinite(group?.id, valueQuery, !isCreate && open);

    const applyTemplate = (tpl: CategoryGroupTemplateDetail | undefined) => {
        setTemplateId(tpl?.id);
        setName(tpl?.name ?? '');
        setRequired(tpl?.required ?? false);
        setPendingValues(
            (tpl?.values ?? []).map((v) => ({ value: v.value ?? '', parent: v.parent ?? undefined, bookable: v.bookable ?? true, hidden: v.hidden ?? false }))
        );
    };

    useEffect(() => {
        if (open) {
            if (template) {
                applyTemplate(template);
            } else {
                setTemplateId(undefined);
                setName(group?.name ?? '');
                setRequired(group?.required ?? false);
                setPendingValues([]);
            }
            setBommelIds(group?.bommelIds ?? []);
            setPresetState(
                group
                    ? { preset: group.preset, presetSource: group.presetSource, extensionRule: group.extensionRule, presetVerbandName: group.presetVerbandName }
                    : undefined
            );
            setValueInput('');
            setValueQuery('');
            setAddUnder(undefined);
            setWizardOpen(false);
        }
    }, [open, group, template]);

    // The plus next to a category is the way to add a subcategory (under some rules the only one): typing goes there next
    useEffect(() => {
        if (addUnder) {
            valueInputRef.current?.focus();
        }
    }, [addUnder]);

    const handleTemplateSelect = async (value: string) => {
        if (value === NO_TEMPLATE) {
            applyTemplate(undefined);
            return;
        }
        try {
            applyTemplate(await apiService.orgService.getCategoryGroupTemplate(Number(value)));
        } catch {
            showError(t('categoryGroups.toast.error'));
        }
    };

    // From a template the bommel choice is the one decision left to make, so it is required (as in the design).
    const canSave = name.trim().length > 0 && (templateId == null || bommelIds.length > 0);

    const addValue = () => {
        const value = valueInput.trim();
        if (!value || !canAdd) {
            return;
        }
        if (isCreate) {
            if (!pendingValues.some((v) => v.value === value)) {
                setPendingValues((prev) => [...prev, { value, parent: addUnder?.value, bookable: true, hidden: false }]);
            }
        } else {
            addValuesMutation.mutate(
                { id: group.id as number, values: [value], parentId: addUnder?.id },
                { onError: (e) => showError(t(categoryErrorKey(e))) }
            );
        }
        setValueInput('');
    };

    const patchPending = (value: string, patch: Partial<PendingCategory>) =>
        setPendingValues((prev) => prev.map((v) => (v.value === value ? { ...v, ...patch } : v)));

    /** Saves a changed category. A mandatory group refuses to lose its last category that can be chosen. */
    const updateServerValue = (item: CategoryGroupValueResponse, patch: { parentId?: number; bookable?: boolean; hidden?: boolean }, name?: string) => {
        const body = new CategoryGroupValueUpdateRequest({
            parentId: 'parentId' in patch ? patch.parentId : item.parentId,
            bookable: patch.bookable ?? item.bookable,
            hidden: patch.hidden ?? item.hidden,
            value: name,
        });
        updateValueMutation.mutate(
            { id: group?.id as number, valueId: item.id as number, body },
            { onError: (e) => showError(t(categoryErrorKey(e, name ? 'categoryGroups.toast.error' : 'categoryGroups.toast.lastSelectable'))) }
        );
    };

    /** Presets the group with a rule, or releases it. */
    const changePreset = (preset: boolean, extensionRule?: ExtensionRule) =>
        setPresetMutation.mutate(
            { id: group?.id as number, preset, extensionRule },
            {
                onSuccess: (saved) =>
                    setPresetState({
                        preset: saved.preset,
                        presetSource: saved.presetSource,
                        extensionRule: saved.extensionRule,
                        presetVerbandName: saved.presetVerbandName,
                    }),
                onError: (e) => showError(t(categoryErrorKey(e))),
            }
        );

    const doSave = async (reopenAffectedTransactions: boolean) => {
        setSaving(true);
        try {
            if (isCreate) {
                await createMutation.mutateAsync(
                    new CategoryGroupCreateRequest({
                        name: name.trim(),
                        required,
                        bommelIds,
                        values: pendingValues.map((v) => new CategoryValueEntry(v)),
                        reopenAffectedTransactions,
                        templateId,
                    })
                );
                showSuccess(t('categoryGroups.toast.created'));
            } else {
                await updateMutation.mutateAsync({
                    id: group.id as number,
                    body: new CategoryGroupUpdateRequest({ name: name.trim(), required, bommelIds, reopenAffectedTransactions }),
                });
                showSuccess(t('categoryGroups.toast.updated'));
            }
            setWizardOpen(false);
            onSaved();
            onClose();
        } catch (e) {
            showError(t(categoryErrorKey(e)));
        } finally {
            setSaving(false);
        }
    };

    const handleSave = async () => {
        if (!canSave || saving) {
            return;
        }
        // When the group would be mandatory for bommels that already carry confirmed transactions, offer the re-draft wizard first.
        if (required && bommelIds.length > 0) {
            try {
                const impact = await apiService.orgService.reopenImpact(new ReopenImpactRequest({ id: group?.id, required, bommelIds }));
                if ((impact.affectedCount ?? 0) > 0) {
                    setWizardCount(impact.affectedCount as number);
                    setWizardOpen(true);
                    return;
                }
            } catch {
                // if the preview fails, fall through to a normal save
            }
        }
        await doSave(false);
    };

    const title = fromSetupTemplate
        ? t('categoryGroups.modal.templateTitle')
        : isCreate
          ? t('categoryGroups.modal.createTitle')
          : t('categoryGroups.modal.editTitle');
    const subtitle = fromSetupTemplate ? t('categoryGroups.modal.templateSubtitle') : t('categoryGroups.modal.subtitle');

    const serverItems = serverValues?.pages.flatMap((page) => page.items ?? []) ?? [];
    const serverTotal = serverValues?.pages[0]?.total ?? 0;
    // A new group is searched here: a match keeps its parent, so it still shows where it belongs
    const pendingQuery = valueQuery.trim().toLowerCase();
    const pendingMatches = (v: PendingCategory) => v.value.toLowerCase().includes(pendingQuery);
    const orderedPending = inTreeOrder(pendingValues).filter(
        (v) => !pendingQuery || pendingMatches(v) || pendingValues.some((c) => c.parent === v.value && pendingMatches(c))
    );
    const valueRows: CategoryRow[] = isCreate
        ? orderedPending.map((v) => ({ ...v, parentHidden: false, childCount: pendingValues.filter((c) => c.parent === v.value).length }))
        : serverItems.map((item) => ({
              value: item.value ?? '',
              parent: item.parentValue ?? undefined,
              bookable: item.bookable ?? true,
              hidden: item.hidden ?? false,
              parentHidden: item.parentHidden ?? false,
              childCount: item.childCount ?? 0,
              preset: item.preset ?? false,
          }));
    // All categories of the group, whatever the search shows
    const categoryCount = isCreate ? pendingValues.length : valueQuery.trim() ? (group?.valueCount ?? serverTotal) : serverTotal;
    const showSearch = categoryCount > VALUE_SEARCH_THRESHOLD || valueQuery.length > 0;
    const serverItem = (row: CategoryRow) => serverItems.find((item) => item.value === row.value) as CategoryGroupValueResponse;

    return (
        <>
            <Dialog open={open} onOpenChange={(o) => !o && onClose()}>
                {/* Header and footer across the full width; between them the settings on the left and the categories on the
                    right, over the whole height. Only the category list scrolls, so long lists get the room and the buttons
                    stay in view. Below md everything is one column that scrolls as a whole. */}
                <DialogContent
                    // The dialog's own focus handling would put the cursor in the name and select all of it. The name field
                    // focuses itself (without selecting) when a new group is typed in; otherwise the dialog takes the focus.
                    onOpenAutoFocus={(event) => {
                        event.preventDefault();
                        if (!(isCreate && !fromSetupTemplate)) (event.currentTarget as HTMLElement).focus();
                    }}
                    className="flex max-h-[90vh] max-w-[1040px] flex-col gap-0 overflow-hidden rounded-[20px] border-none p-0 shadow-[var(--shadow-lg)] md:h-[min(860px,90vh)]"
                >
                    <DialogHeader className="shrink-0 px-7 pr-16 pt-[26px]">
                        <DialogTitle className="text-[21px] font-extrabold leading-tight">{title}</DialogTitle>
                        <DialogDescription className="text-sm text-[var(--muted)]">{subtitle}</DialogDescription>
                    </DialogHeader>

                    <div className="grid min-h-0 flex-1 grid-cols-1 overflow-y-auto md:grid-cols-[320px_minmax(0,1fr)] md:grid-rows-[minmax(0,1fr)] md:overflow-hidden">
                        <div className="flex flex-col gap-4 px-7 pb-5 pt-5 md:overflow-y-auto md:border-r md:border-[var(--border-soft)]">
                            {showTemplateSelect && (
                                <Select
                                    label={t('categoryGroups.modal.fromTemplate')}
                                    value={templateId != null ? String(templateId) : NO_TEMPLATE}
                                    onValueChanged={handleTemplateSelect}
                                    items={[
                                        { label: t('categoryGroups.modal.noTemplate'), value: NO_TEMPLATE },
                                        ...templates.map((tpl) => ({ label: tpl.name ?? '', value: String(tpl.id) })),
                                    ]}
                                />
                            )}

                            {rules.bound && (
                                <div
                                    id={lockedNoticeId}
                                    className="flex items-start gap-2 rounded-xl bg-[var(--accent-surface)] px-3.5 py-2.5 text-[13px] leading-snug text-purple-700"
                                >
                                    <Lock size={15} className="mt-px shrink-0" aria-hidden="true" />
                                    {t(
                                        rules.fromVerband ? 'categoryGroups.preset.groupLockedVerband' : 'categoryGroups.preset.groupLocked',
                                        verbandTextOptions(rules)
                                    )}
                                </div>
                            )}

                            <div className="flex flex-col gap-3">
                                <Field label={t('categoryGroups.modal.name')}>
                                    <BaseInput
                                        autoFocus={isCreate && !fromSetupTemplate}
                                        readOnly={rules.bound}
                                        aria-describedby={lockedBy}
                                        value={name}
                                        onChange={(e) => setName(e.target.value)}
                                        placeholder={t('categoryGroups.modal.namePlaceholder')}
                                    />
                                </Field>
                                <div className="flex items-center gap-3">
                                    <BaseSwitch
                                        id="category-group-required"
                                        checked={required}
                                        aria-disabled={rules.bound || undefined}
                                        aria-describedby={lockedBy}
                                        className="aria-disabled:cursor-not-allowed aria-disabled:opacity-50"
                                        onCheckedChange={rules.bound ? undefined : setRequired}
                                    />
                                    <label
                                        htmlFor="category-group-required"
                                        className="flex items-center gap-1.5 text-[14.5px] font-bold text-[var(--font-color)]"
                                    >
                                        {t('categoryGroups.modal.required')}
                                    </label>
                                    <InfoTooltip
                                        content={t('categoryGroups.modal.requiredHint')}
                                        label={t('categoryGroups.modal.requiredHint')}
                                        className="-ml-1.5"
                                    />
                                </div>
                            </div>

                            <Field label={t('categoryGroups.modal.bommel')} info={t('categoryGroups.modal.bommelHint')}>
                                <BommelMultiSelector value={bommelIds} onChange={setBommelIds} disabled={rules.bound} describedBy={lockedBy} />
                            </Field>

                            {rules.canPreset && (
                                <div className="flex flex-col gap-3 border-t border-[var(--border-soft)] pt-4">
                                    <div className="flex items-center gap-3">
                                        <BaseSwitch
                                            id="category-group-preset"
                                            checked={!!presetState?.preset}
                                            disabled={setPresetMutation.isPending}
                                            onCheckedChange={(checked) => (checked ? changePreset(true, DEFAULT_RULE) : setConfirmRelease(true))}
                                        />
                                        <label htmlFor="category-group-preset" className="text-[14.5px] font-bold text-[var(--font-color)]">
                                            {t('categoryGroups.preset.toggle')}
                                        </label>
                                        <InfoTooltip
                                            content={t('categoryGroups.preset.toggleHint')}
                                            label={t('categoryGroups.preset.toggleHint')}
                                            className="-ml-1.5"
                                        />
                                    </div>
                                    {presetState?.preset && (
                                        <Select
                                            label={t('categoryGroups.preset.rule')}
                                            value={presetState.extensionRule ?? DEFAULT_RULE}
                                            disabled={setPresetMutation.isPending}
                                            onValueChanged={(rule) => rule !== presetState.extensionRule && changePreset(true, rule as ExtensionRule)}
                                            items={EXTENSION_RULES.map((rule) => ({
                                                value: rule,
                                                label: t(`categoryGroups.preset.rules.${rule}`),
                                                description: t(`categoryGroups.preset.ruleHints.${rule}`),
                                            }))}
                                        />
                                    )}
                                </div>
                            )}
                        </div>

                        <section className="flex min-h-[360px] flex-col px-7 pb-4 pt-5 md:min-h-0">
                            {/* Heading with the number of categories, and the search right next to it */}
                            <div className="mb-2 flex flex-wrap items-center gap-x-3 gap-y-2">
                                <div className="flex items-center gap-2 text-[14.5px] font-bold text-[var(--font-color)]">
                                    {t('categoryGroups.modal.values')}
                                    {categoryCount > 0 && (
                                        <span className="rounded-full bg-[var(--surface-track)] px-2 py-0.5 text-[12px] font-bold tabular-nums text-[var(--muted)]">
                                            {categoryCount}
                                        </span>
                                    )}
                                </div>
                                {showSearch && (
                                    <div className="relative w-full sm:ml-auto sm:w-64">
                                        <Search
                                            size={15}
                                            className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-[var(--ink-faint)]"
                                            aria-hidden="true"
                                        />
                                        <BaseInput
                                            value={valueQuery}
                                            onChange={(e) => setValueQuery(e.target.value)}
                                            placeholder={t('categoryGroups.modal.searchValues')}
                                            aria-label={t('categoryGroups.modal.searchValues')}
                                            className="h-9 pl-9"
                                        />
                                    </div>
                                )}
                            </div>
                            {childrenOnly && (
                                <div className="mb-2">
                                    <CategoryValueCombobox
                                        groupId={group?.id as number}
                                        value={addUnder?.value}
                                        forFilter
                                        topLevelOnly
                                        // Opens inside the dialog, so it has to sit above it
                                        contentClassName="z-[110]"
                                        placeholder={t('categoryGroups.modal.chooseParent')}
                                        onChange={(value) => !value && setAddUnder(undefined)}
                                        onPick={(item) => setAddUnder({ id: item.id, value: item.value ?? '' })}
                                    />
                                </div>
                            )}
                            {addUnder && !childrenOnly && (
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
                            {rules.bound && !canAdd && (
                                <div id={addHintId} className="mb-2 text-[13px] leading-snug text-[var(--muted)]">
                                    {t(rules.canAddChild ? 'categoryGroups.preset.addChildrenOnly' : 'categoryGroups.preset.addNone')}
                                </div>
                            )}
                            {(rules.canAddTopLevel || rules.canAddChild) && (
                                <div className="flex gap-2.5">
                                    <BaseInput
                                        ref={valueInputRef}
                                        readOnly={!canAdd}
                                        aria-describedby={addBlockedBy}
                                        value={valueInput}
                                        onChange={(e) => setValueInput(e.target.value)}
                                        onKeyDown={(e) => {
                                            if (e.key === 'Enter') {
                                                e.preventDefault();
                                                addValue();
                                            }
                                        }}
                                        placeholder={t(childrenOnly ? 'categoryGroups.modal.subcategoryPlaceholder' : 'categoryGroups.modal.valuePlaceholder')}
                                        className="flex-1"
                                    />
                                    <Button
                                        variant="tonal"
                                        size="sm"
                                        className={cn('h-10', !canAdd && 'cursor-not-allowed opacity-50')}
                                        aria-disabled={!canAdd || undefined}
                                        aria-describedby={addBlockedBy}
                                        onClick={addValue}
                                    >
                                        <Plus />
                                        {t('categoryGroups.modal.addValue')}
                                    </Button>
                                </div>
                            )}

                            <div className="mt-2.5 flex min-h-0 flex-1 flex-col">
                                {valueRows.length > 0 ? (
                                    <CategoryValueList
                                        className="flex-1"
                                        rows={valueRows}
                                        groupId={group?.id}
                                        rules={rules}
                                        onRename={
                                            isCreate
                                                ? undefined
                                                : (row, name) => updateServerValue(serverItem(row), {}, name)
                                        }
                                        onTogglePreset={
                                            rules.canPreset && presetState?.preset
                                                ? (row) =>
                                                      setValuePresetMutation.mutate(
                                                          { id: group?.id as number, valueId: serverItem(row).id as number, preset: !row.preset },
                                                          { onError: (e) => showError(t(categoryErrorKey(e))) }
                                                      )
                                                : undefined
                                        }
                                        expandAll={valueQuery.trim().length > 0}
                                        hasMore={!isCreate && hasNextPage}
                                        loadingMore={isFetchingNextPage}
                                        onLoadMore={() => !isFetchingNextPage && fetchNextPage()}
                                        parentOptions={pendingValues.filter((v) => v.parent == null).map((v) => ({ value: v.value }))}
                                        onMove={(row, parent) =>
                                            isCreate
                                                ? patchPending(row.value, { parent: parent?.value })
                                                : updateServerValue(serverItem(row), { parentId: parent?.id })
                                        }
                                        onToggleBookable={(row) =>
                                            isCreate
                                                ? patchPending(row.value, { bookable: !row.bookable })
                                                : updateServerValue(serverItem(row), { bookable: !row.bookable })
                                        }
                                        onToggleHidden={(row) =>
                                            isCreate
                                                ? patchPending(row.value, { hidden: !row.hidden })
                                                : updateServerValue(serverItem(row), { hidden: !row.hidden })
                                        }
                                        onAddChild={(row) => setAddUnder({ id: isCreate ? undefined : serverItem(row).id, value: row.value })}
                                        onRemove={(row) =>
                                            isCreate
                                                ? setPendingValues((prev) => withoutCategory(prev, row.value))
                                                : deleteValueMutation.mutate(
                                                      { id: group.id as number, valueId: serverItem(row).id as number },
                                                      { onError: (e) => showError(t(categoryErrorKey(e))) }
                                                  )
                                        }
                                    />
                                ) : (
                                    <div className="text-[13px] text-[var(--ink-faint)]">
                                        {valueQuery.trim() ? t('categoryGroups.fields.noValues') : t('categoryGroups.modal.noValues')}
                                    </div>
                                )}
                            </div>
                        </section>
                    </div>

                    <div className="flex shrink-0 justify-end gap-2.5 border-t border-[var(--border-soft)] px-7 py-4">
                        {/* A preset group has nothing to save here: its categories change right away, the rest is fixed */}
                        <Button variant="outline" size="sm" className="h-10" onClick={onClose}>
                            {rules.bound ? t('common.close') : t('common.cancel')}
                        </Button>
                        {!rules.bound && (
                            <Button size="sm" className="h-10" disabled={!canSave || saving} onClick={handleSave}>
                                <Check />
                                {t('common.save')}
                            </Button>
                        )}
                    </div>
                </DialogContent>
            </Dialog>

            <ConfirmDialog
                open={confirmRelease}
                onOpenChange={setConfirmRelease}
                title={t('categoryGroups.preset.releaseTitle')}
                description={t('categoryGroups.preset.releaseDescription')}
                confirmLabel={t('categoryGroups.preset.releaseConfirm')}
                onConfirm={() => {
                    setConfirmRelease(false);
                    changePreset(false);
                }}
            />

            <ReopenAffectedTransactionsDialog
                open={wizardOpen}
                count={wizardCount}
                groupName={name.trim()}
                onReopen={() => doSave(true)}
                onKeep={() => doSave(false)}
                onCancel={() => setWizardOpen(false)}
            />
        </>
    );
};

/** Field label (with an optional info tooltip) above its control. */
const Field: FC<{ label: string; info?: string; children: ReactNode }> = ({ label, info, children }) => (
    <div>
        <div className="mb-2 flex items-center gap-1.5 text-[14.5px] font-bold text-[var(--font-color)]">
            {label}
            {info && <InfoTooltip content={info} label={info} />}
        </div>
        {children}
    </div>
);

export default CategoryGroupModal;
