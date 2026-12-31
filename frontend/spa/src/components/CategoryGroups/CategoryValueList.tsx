import { CheckIcon } from '@radix-ui/react-icons';
import { Check, ChevronRight, CornerDownRight, Eye, EyeOff, FolderInput, Layers, Loader2, Lock, LockOpen, Pencil, Plus, X } from 'lucide-react';
import { FC, Fragment, ReactNode, useCallback, useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import LoadMoreSentinel from './LoadMoreSentinel';
import LockedAction from './LockedAction';
import PresetLock from './PresetLock';
import { PresetRules, presetRules, rowActions, verbandTextOptions } from './presetRules';

import { Command, CommandEmpty, CommandGroup, CommandInput, CommandItem, CommandList } from '@/components/ui/Command';
import { BaseInput } from '@/components/ui/shadecn/BaseInput';
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/shadecn/Popover';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/shadecn/Tooltip';
import { useCategoryGroupValuesInfinite } from '@/hooks/queries/useCategoryGroups';
import { cn } from '@/lib/utils';

/** One category in the list, whether it is already saved or still part of a new group. */
export type CategoryRow = {
    value: string;
    /** Name of the parent, undefined on the top level. */
    parent?: string;
    bookable: boolean;
    hidden: boolean;
    /** Hidden through its parent. */
    parentHidden: boolean;
    childCount: number;
    /** Preset by the owner or the association; a new group has none. */
    preset?: boolean;
};

/** A category that can take children. The id is only known for saved categories. */
export type ParentOption = { id?: number; value: string };

type CategoryValueListProps = {
    rows: CategoryRow[];
    /** Candidates for a parent while a new group is built. Saved groups search them on the server instead. */
    parentOptions?: ParentOption[];
    /** The saved group the rows belong to. */
    groupId?: number;
    /** Open every category with subcategories, e.g. while searching, where the matches are what counts. */
    expandAll?: boolean;
    /** More rows exist than are shown; called when the end of the list scrolls into view. */
    hasMore?: boolean;
    loadingMore?: boolean;
    onLoadMore?: () => void;
    className?: string;
    onMove: (row: CategoryRow, parent: ParentOption | null) => void;
    onToggleBookable: (row: CategoryRow) => void;
    /** Hides or shows a category; without it the list offers no hiding (an association's presets). */
    onToggleHidden?: (row: CategoryRow) => void;
    /** Adds a subcategory with the given name under the category; the list asks for the name in a field under its row. */
    onAddChild: (row: CategoryRow, name: string) => boolean | void;
    /** A field for a new top-level category is open at the top of the list; the list closes it through `onCloseAddTopLevel`. */
    addingTopLevel?: boolean;
    onAddTopLevel?: (name: string) => boolean | void;
    onCloseAddTopLevel?: () => void;
    onRemove: (row: CategoryRow) => void;
    /** Gives a category another name; without it the list offers no renaming (new groups, an association's presets). */
    onRename?: (row: CategoryRow, name: string) => void;
    /** What is preset in the group and what the user may do about it; omitted, everything is allowed. */
    rules?: PresetRules;
    /** Marks or releases a category as preset; offered only to whoever presets the group. */
    onTogglePreset?: (row: CategoryRow) => void;
    /**
     * `association`: the list edits an association's preset. Removing withdraws a category together with its
     * subcategories (so it is never blocked by the rule), and the categories from an association above are explained
     * as such. Default `organization`.
     */
    level?: 'organization' | 'association';
};

/** Rules of a group that is no preset (or still being created). */
const FREE_RULES = presetRules(undefined, false);

/** With more rows than this, categories with subcategories start collapsed, so the list opens as an overview. */
const COLLAPSE_ABOVE = 30;

/** A short label in a tooltip that shows quickly, also on keyboard focus: the row buttons are icons only. */
const RowTip: FC<{ label: string; children: ReactNode }> = ({ label, children }) => (
    <Tooltip>
        <TooltipTrigger asChild>{children}</TooltipTrigger>
        {/* Portalled: the list scrolls and would clip it, and it has to sit above the group dialog. To the left of the
                icon and without pointer events, so it never covers the icons of the rows above or below. */}
        <TooltipContent side="left" className="pointer-events-none z-[120] rounded-[10px] bg-[#1B1B1F] px-3 py-1.5 text-[12.5px] font-medium text-white">
            {label}
        </TooltipContent>
    </Tooltip>
);

/**
 * A name being typed in a row: Enter saves, Esc cancels, and visible buttons do the same for touch screens, which have
 * neither. The buttons keep the focus on the input (mouse down is cancelled), so tapping one does not first close the
 * edit through the blur.
 */
const NameEditor: FC<{
    initialValue?: string;
    label: string;
    placeholder?: string;
    /** Called with the trimmed name, which can be empty. Returning false keeps the text, e.g. for a name that is taken. */
    onSubmit: (name: string) => boolean | void;
    onCancel: () => void;
    selectOnFocus?: boolean;
    /** Empties the field after a name was submitted, for adding several in a row. */
    clearOnSubmit?: boolean;
}> = ({ initialValue = '', label, placeholder, onSubmit, onCancel, selectOnFocus, clearOnSubmit }) => {
    const { t } = useTranslation();
    const [value, setValue] = useState(initialValue);
    const submit = () => {
        const name = value.trim();
        const accepted = onSubmit(name);
        if (clearOnSubmit && name && accepted !== false) setValue('');
    };
    return (
        <>
            <BaseInput
                autoFocus
                value={value}
                maxLength={255}
                placeholder={placeholder}
                aria-label={label}
                className="h-8 min-w-0 flex-1 rounded-lg px-2 text-[13.5px] font-semibold"
                onChange={(e) => setValue(e.target.value)}
                onFocus={selectOnFocus ? (e) => e.currentTarget.select() : undefined}
                onBlur={onCancel}
                onKeyDown={(e) => {
                    if (e.key === 'Enter') {
                        e.preventDefault();
                        submit();
                    } else if (e.key === 'Escape') {
                        // Closes only the edit, not the dialog around it
                        e.stopPropagation();
                        onCancel();
                    }
                }}
            />
            <RowTip label={t('categoryGroups.values.tip.saveRename')}>
                <button
                    type="button"
                    className={cn(rowButton, 'text-[var(--font-color)]')}
                    aria-label={t('categoryGroups.values.tip.saveRename')}
                    onMouseDown={(e) => e.preventDefault()}
                    onClick={submit}
                >
                    <Check size={15} />
                </button>
            </RowTip>
            <RowTip label={t('categoryGroups.values.tip.cancelRename')}>
                <button
                    type="button"
                    className={rowButton}
                    aria-label={t('categoryGroups.values.tip.cancelRename')}
                    onMouseDown={(e) => e.preventDefault()}
                    onClick={onCancel}
                >
                    <X size={15} />
                </button>
            </RowTip>
        </>
    );
};

const rowButton =
    'grid h-7 w-7 place-items-center rounded-lg text-[var(--ink-faint)] transition-colors hover:bg-[var(--surface-track)] hover:text-[var(--font-color)]';

/**
 * The categories of a group as a two-level list: each one can be moved, hidden, turned into a collection or removed.
 * Categories with subcategories fold open and closed. The row actions show on hover or keyboard focus (always on touch
 * screens), so a long list stays readable. Fills the height it is given and scrolls on its own.
 */
const CategoryValueList: FC<CategoryValueListProps> = ({
    rows,
    parentOptions,
    groupId,
    expandAll,
    hasMore,
    loadingMore,
    onLoadMore,
    className,
    onMove,
    onToggleBookable,
    onToggleHidden,
    onAddChild,
    onRemove,
    addingTopLevel,
    onAddTopLevel,
    onCloseAddTopLevel,
    onRename,
    rules = FREE_RULES,
    onTogglePreset,
    level = 'organization',
}) => {
    const { t } = useTranslation();
    // Only what the user toggled is stored; everything else follows the default for the list's size
    const [toggled, setToggled] = useState<Map<string, boolean>>(() => new Map());
    const startCollapsed = rows.length > COLLAPSE_ABOVE;
    const isOpen = (value: string) => expandAll || (toggled.get(value) ?? !startCollapsed);
    const setOpen = (value: string, open: boolean) => setToggled((prev) => new Map(prev).set(value, open));

    // Load the next page once the end of the list comes into view
    const listRef = useRef<HTMLUListElement>(null);
    const endRef = useRef<HTMLLIElement>(null);
    useEffect(() => {
        const end = endRef.current;
        if (!hasMore || !onLoadMore || !end) return;
        const observer = new IntersectionObserver((entries) => entries.some((e) => e.isIntersecting) && onLoadMore(), {
            root: listRef.current,
            rootMargin: '120px',
        });
        observer.observe(end);
        return () => observer.disconnect();
    }, [hasMore, onLoadMore, rows.length]);

    // The category whose name is being edited, and the one a subcategory is being added under. The text being typed lives in
    // the editor itself, so typing renders that one field and not the whole list.
    const [renaming, setRenaming] = useState<CategoryRow | null>(null);
    const [adding, setAdding] = useState<CategoryRow | null>(null);
    useEffect(() => {
        if (addingTopLevel && listRef.current) listRef.current.scrollTop = 0;
    }, [addingTopLevel]);

    const visible = rows.filter((row) => row.parent == null || isOpen(row.parent));

    return (
        <TooltipProvider delayDuration={100} disableHoverableContent>
            <ul
                ref={listRef}
                className={cn('flex min-h-0 flex-col gap-0.5 overflow-y-auto overflow-x-hidden rounded-xl border border-[var(--border-soft)] p-1', className)}
            >
                {addingTopLevel && (
                    <li className="flex items-center gap-1.5 rounded-lg bg-[var(--surface-sunken)] py-[3px] pl-1 pr-1">
                        <span className="w-6 shrink-0" aria-hidden="true" />
                        <NameEditor
                            clearOnSubmit
                            label={t('categoryGroups.modal.valuePlaceholder')}
                            placeholder={t('categoryGroups.modal.valuePlaceholder')}
                            onSubmit={(name) => (name ? onAddTopLevel?.(name) : false)}
                            onCancel={() => onCloseAddTopLevel?.()}
                        />
                    </li>
                )}
                {visible.map((row) => {
                    const isChild = row.parent != null;
                    const hidden = row.hidden || row.parentHidden;
                    const foldable = !isChild && row.childCount > 0;
                    const open = foldable && isOpen(row.value);
                    const actions = actionsAtLevel(rules, row, level);
                    const presetToggle = onTogglePreset && rules.canPreset;
                    // The field for a new subcategory sits right under its parent, in view; the new one joins the others below
                    const addingHere = adding != null && adding.value === row.value;
                    return (
                        <Fragment key={row.value}>
                            <li
                                className={cn(
                                    'group flex items-center gap-1.5 rounded-lg py-[3px] pr-1 hover:bg-[var(--surface-sunken)] focus-within:bg-[var(--surface-sunken)]',
                                    isChild ? 'pl-7' : 'pl-1'
                                )}
                            >
                                {isChild ? (
                                    <CornerDownRight size={14} className="shrink-0 text-[var(--ink-faint)]" aria-hidden="true" />
                                ) : foldable ? (
                                    <button
                                        type="button"
                                        className={cn(rowButton, 'h-6 w-6')}
                                        aria-expanded={open}
                                        aria-label={t(open ? 'categoryGroups.values.collapse' : 'categoryGroups.values.expand', { name: row.value })}
                                        onClick={() => setOpen(row.value, !open)}
                                    >
                                        <ChevronRight size={15} className={cn('transition-transform duration-150', open && 'rotate-90')} />
                                    </button>
                                ) : (
                                    <span className="w-6 shrink-0" aria-hidden="true" />
                                )}
                                {renaming?.value === row.value ? (
                                    <NameEditor
                                        initialValue={row.value}
                                        label={t('categoryGroups.values.renameLabel', { name: row.value })}
                                        onSubmit={(name) => {
                                            if (name && name !== row.value) onRename?.(row, name);
                                            setRenaming(null);
                                        }}
                                        onCancel={() => setRenaming(null)}
                                        selectOnFocus
                                    />
                                ) : (
                                    <span
                                        className={cn(
                                            'min-w-0 flex-1 truncate text-[13.5px] text-[var(--font-color)]',
                                            isChild ? 'font-semibold' : 'font-bold',
                                            hidden && 'opacity-50'
                                        )}
                                        title={row.value}
                                    >
                                        {row.value}
                                        {foldable && <span className="ml-1.5 text-[12px] font-semibold text-[var(--ink-faint)]">{row.childCount}</span>}
                                    </span>
                                )}
                                {actions.locked && (
                                    <PresetLock
                                        label={t(rules.fromVerband ? 'categoryGroups.preset.lockedVerband' : 'categoryGroups.preset.locked', {
                                            name: row.value,
                                            ...verbandTextOptions(rules),
                                        })}
                                        hint={t(
                                            level === 'association'
                                                ? 'verband.presets.valueHint'
                                                : rules.fromVerband
                                                  ? 'categoryGroups.preset.valueHintVerband'
                                                  : 'categoryGroups.preset.valueHint',
                                            { verband: rules.verbandName, ...verbandTextOptions(rules) }
                                        )}
                                    />
                                )}
                                {!row.bookable && <Badge hint={t('categoryGroups.values.collectionHint')}>{t('categoryGroups.values.collection')}</Badge>}
                                {hidden && <Badge hint={t('categoryGroups.values.hiddenHint')}>{t('categoryGroups.values.hidden')}</Badge>}

                                {/* Out of the way until the row is hovered or focused; touch screens have no hover, so there they stay */}
                                <div
                                    className={cn(
                                        'flex shrink-0 items-center transition-opacity',
                                        renaming?.value === row.value && 'hidden',
                                        // The plus is the way to add under a rule that allows nothing else: it stays in sight
                                        !(rules.bound && !rules.canAddTopLevel && rules.canAddChild) &&
                                            'opacity-0 group-hover:opacity-100 group-focus-within:opacity-100 [@media(hover:none)]:opacity-100'
                                    )}
                                >
                                    {actions.addChild && (
                                        <RowTip label={t('categoryGroups.values.tip.addChild')}>
                                            <button
                                                type="button"
                                                className={rowButton}
                                                aria-label={t('categoryGroups.values.addChild', { name: row.value })}
                                                onClick={() => {
                                                    // Also without subcategories yet, so the first one is visible once it is added
                                                    setOpen(row.value, true);
                                                    setRenaming(null);
                                                    setAdding(row);
                                                }}
                                            >
                                                <Plus size={15} />
                                            </button>
                                        </RowTip>
                                    )}
                                    {onRename && actions.rename && (
                                        <RowTip label={t('categoryGroups.values.tip.rename')}>
                                            <button
                                                type="button"
                                                className={rowButton}
                                                aria-label={t('categoryGroups.values.rename', { name: row.value })}
                                                onClick={() => setRenaming(row)}
                                            >
                                                <Pencil size={15} />
                                            </button>
                                        </RowTip>
                                    )}
                                    {!isChild && actions.changeBookable && (
                                        <RowTip label={t(row.bookable ? 'categoryGroups.values.tip.makeCollection' : 'categoryGroups.values.tip.makeBookable')}>
                                            <button
                                                type="button"
                                                className={cn(rowButton, !row.bookable && 'text-purple-700')}
                                                aria-pressed={!row.bookable}
                                                aria-label={t(row.bookable ? 'categoryGroups.values.makeCollection' : 'categoryGroups.values.makeBookable', {
                                                    name: row.value,
                                                })}
                                                onClick={() => onToggleBookable(row)}
                                            >
                                                <Layers size={15} />
                                            </button>
                                        </RowTip>
                                    )}
                                    {row.childCount === 0 &&
                                        !actions.locked &&
                                        (actions.move ? (
                                            <ParentPicker
                                                row={row}
                                                groupId={groupId}
                                                options={parentOptions}
                                                allowTopLevel={actions.moveToTopLevel}
                                                onPick={(parent) => onMove(row, parent)}
                                            />
                                        ) : (
                                            <LockedAction
                                                className={rowButton}
                                                label={t('categoryGroups.values.move', { name: row.value })}
                                                reason={t('categoryGroups.preset.moveNone')}
                                            >
                                                <FolderInput size={15} />
                                            </LockedAction>
                                        ))}
                                    {onToggleHidden && (
                                        <RowTip label={t(row.hidden ? 'categoryGroups.values.tip.show' : 'categoryGroups.values.tip.hide')}>
                                            <button
                                                type="button"
                                                className={rowButton}
                                                aria-pressed={row.hidden}
                                                aria-label={t(row.hidden ? 'categoryGroups.values.show' : 'categoryGroups.values.hide', { name: row.value })}
                                                onClick={() => onToggleHidden(row)}
                                            >
                                                {row.hidden ? <EyeOff size={15} /> : <Eye size={15} />}
                                            </button>
                                        </RowTip>
                                    )}
                                    {actions.remove && (
                                        <RowTip label={t(level === 'association' ? 'categoryGroups.values.tip.withdraw' : 'categoryGroups.values.tip.remove')}>
                                            <button
                                                type="button"
                                                className={cn(rowButton, 'hover:text-[var(--negative)]')}
                                                aria-label={t(level === 'association' ? 'verband.presets.withdrawValue' : 'categoryGroups.modal.remove', {
                                                    name: row.value,
                                                })}
                                                onClick={() => onRemove(row)}
                                            >
                                                <X size={15} />
                                            </button>
                                        </RowTip>
                                    )}
                                    {actions.removeBlocked && (
                                        <LockedAction
                                            className={rowButton}
                                            label={t('categoryGroups.modal.remove', { name: row.value })}
                                            reason={t('categoryGroups.preset.removeBlocked')}
                                        >
                                            <X size={15} />
                                        </LockedAction>
                                    )}
                                </div>
                                {/* Always in view for whoever presets the group, so the preset categories show at a glance */}
                                {presetToggle && (
                                    <button
                                        type="button"
                                        className={cn(rowButton, row.preset && 'text-purple-700')}
                                        aria-pressed={!!row.preset}
                                        aria-label={t(row.preset ? 'categoryGroups.preset.releaseValue' : 'categoryGroups.preset.markValue', {
                                            name: row.value,
                                        })}
                                        title={t(row.preset ? 'categoryGroups.preset.releaseValue' : 'categoryGroups.preset.markValue', { name: row.value })}
                                        onClick={() => onTogglePreset(row)}
                                    >
                                        {row.preset ? <Lock size={15} /> : <LockOpen size={15} />}
                                    </button>
                                )}
                            </li>
                            {addingHere && (
                                <li className="flex items-center gap-1.5 rounded-lg py-[3px] pl-7 pr-1 bg-[var(--surface-sunken)]">
                                    <CornerDownRight size={14} className="shrink-0 text-[var(--ink-faint)]" aria-hidden="true" />
                                    <NameEditor
                                        clearOnSubmit
                                        label={t('categoryGroups.values.addChildLabel', { name: row.value })}
                                        placeholder={t('categoryGroups.modal.subcategoryPlaceholder')}
                                        onSubmit={(name) => (name ? onAddChild(row, name) : false)}
                                        onCancel={() => setAdding(null)}
                                    />
                                </li>
                            )}
                        </Fragment>
                    );
                })}
                {hasMore && (
                    <li ref={endRef} className="flex items-center justify-center gap-2 py-2 text-[12.5px] font-semibold text-[var(--ink-faint)]">
                        {loadingMore && <Loader2 size={14} className="animate-spin" aria-hidden="true" />}
                        {t('categoryGroups.values.loadingMore')}
                    </li>
                )}
            </ul>
        </TooltipProvider>
    );
};

/**
 * The row's actions in an organization or an association; an association withdraws a category with its subcategories,
 * so removing is never blocked there.
 */
function actionsAtLevel(rules: PresetRules, row: CategoryRow, level: 'organization' | 'association') {
    const actions = rowActions(rules, row);
    return level === 'association' ? { ...actions, remove: !actions.locked, removeBlocked: false } : actions;
}

const Badge: FC<{ hint: string; children: ReactNode }> = ({ hint, children }) => (
    <TooltipProvider delayDuration={100}>
        <Tooltip>
            <TooltipTrigger asChild>
                <span
                    tabIndex={0}
                    className="shrink-0 cursor-help rounded-[var(--r-sm)] bg-[var(--surface-track)] px-1.5 py-0.5 text-[11px] font-bold text-[var(--muted)]"
                >
                    {children}
                </span>
            </TooltipTrigger>
            {/* Portalled: the list scrolls and would clip it, and it has to sit above the group dialog. */}
            <TooltipContent
                side="top"
                className="z-[120] max-w-[280px] rounded-[10px] bg-[#1B1B1F] px-3.5 py-2.5 text-[12.5px] font-medium leading-snug text-white"
            >
                {hint}
            </TooltipContent>
        </Tooltip>
    </TooltipProvider>
);

type ParentPickerProps = {
    row: CategoryRow;
    groupId?: number;
    options?: ParentOption[];
    /** The top level is offered as a place; a preset group's extension rule can rule it out. */
    allowTopLevel: boolean;
    onPick: (parent: ParentOption | null) => void;
};

/** Popover to move a category under a top-level category or back to the top level. */
const ParentPicker: FC<ParentPickerProps> = ({ row, groupId, options, allowTopLevel, onPick }) => {
    const { t } = useTranslation();
    const [open, setOpen] = useState(false);
    const [query, setQuery] = useState('');

    const { data, hasNextPage, isFetchingNextPage, fetchNextPage } = useCategoryGroupValuesInfinite(groupId, query, open && groupId != null, {
        topLevel: true,
    });
    const loadMore = useCallback(() => {
        if (!isFetchingNextPage) void fetchNextPage();
    }, [isFetchingNextPage, fetchNextPage]);
    const q = query.trim().toLowerCase();
    const candidates: ParentOption[] = (
        groupId != null
            ? (data?.pages.flatMap((page) => page.items ?? []) ?? []).map((item) => ({ id: item.id, value: item.value ?? '' }))
            : (options ?? []).filter((o) => o.value.toLowerCase().includes(q))
    ).filter((o) => o.value !== row.value);

    const pick = (parent: ParentOption | null) => {
        onPick(parent);
        setOpen(false);
    };

    return (
        <Popover open={open} onOpenChange={setOpen} modal>
            <RowTip label={t('categoryGroups.values.tip.move')}>
                <PopoverTrigger asChild>
                    <button type="button" className={rowButton} aria-label={t('categoryGroups.values.move', { name: row.value })}>
                        <FolderInput size={15} />
                    </button>
                </PopoverTrigger>
            </RowTip>
            {/* Opens inside the group dialog, so it has to sit above it. */}
            <PopoverContent align="end" sideOffset={4} className="z-[110] w-64 rounded-2xl border-border-soft p-2 shadow-card-hover">
                <Command shouldFilter={false}>
                    <CommandInput placeholder={t('common.search')} className="h-9 py-0" value={query} onValueChange={setQuery} />
                    <CommandList className="max-h-[220px]">
                        <CommandEmpty>{t('categoryGroups.fields.noValues')}</CommandEmpty>
                        <CommandGroup className="p-0">
                            <CommandItem
                                value="__top-level"
                                disabled={!allowTopLevel}
                                className="rounded-[10px] px-2.5 py-2 text-sm font-medium"
                                onSelect={() => pick(null)}
                            >
                                <span className="min-w-0">
                                    <span className="block truncate">{t('categoryGroups.values.topLevel')}</span>
                                    {/* Disabled options are skipped by the arrow keys, so the reason is part of the visible text */}
                                    {!allowTopLevel && (
                                        <span className="block text-[12px] font-normal text-[var(--muted)]">{t('categoryGroups.preset.topLevelBlocked')}</span>
                                    )}
                                </span>
                                <CheckIcon className={cn('ml-auto h-4 w-4', row.parent == null ? 'opacity-100' : 'opacity-0')} aria-hidden="true" />
                            </CommandItem>
                            {candidates.map((option) => (
                                <CommandItem
                                    key={option.value}
                                    value={option.value}
                                    className="rounded-[10px] px-2.5 py-2 text-sm font-medium"
                                    onSelect={() => pick(option)}
                                >
                                    <span className="truncate">{option.value}</span>
                                    <CheckIcon
                                        className={cn('ml-auto h-4 w-4', row.parent === option.value ? 'opacity-100' : 'opacity-0')}
                                        aria-hidden="true"
                                    />
                                </CommandItem>
                            ))}
                        </CommandGroup>
                        {groupId != null && hasNextPage && <LoadMoreSentinel onVisible={loadMore} />}
                    </CommandList>
                </Command>
            </PopoverContent>
        </Popover>
    );
};

export default CategoryValueList;
