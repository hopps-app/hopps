import { Check, ChevronDown, Plus, RotateCcw, Search } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';

import Button from '@/components/ui/Button';
import DropdownMenu from '@/components/ui/DropdownMenu';
import { useToast } from '@/components/ui/useToast';
import { fetchFaq } from '@/features/faq/api';
import FaqDrawer from '@/features/faq/FaqDrawer';
import type { FaqChannel, FaqEntry, FaqFilters, Topic } from '@/features/faq/types';
import { FAQ_CHANNELS, TOPICS } from '@/features/faq/types';

/** The FAQ of Hoppler: the team reads, writes, changes and withdraws entries. The chat answers with them word for word. */
export default function FaqView() {
    const { t } = useTranslation();
    const [filters, setFilters] = useState<FaqFilters>({ active: true });
    const [search, setSearch] = useState('');
    const [entries, setEntries] = useState<FaqEntry[] | null>(null);
    const [failed, setFailed] = useState(false);
    // The entry in the drawer: an id, 'new' for a blank one, null for none
    const [open, setOpen] = useState<string | 'new' | null>(null);
    // A question to add as a variant to the entry that is opened, from the hints about similar entries
    const [addVariant, setAddVariant] = useState<string | null>(null);
    const show = (id: string | 'new' | null, variant: string | null = null) => {
        setAddVariant(variant);
        setOpen(id);
    };
    const [version, setVersion] = useState(0);
    const reload = useCallback(() => setVersion((v) => v + 1), []);
    const notify = useToast();
    const afterChange = () => {
        reload();
        notify(t('common.saved'));
    };

    // The search waits for a pause in typing, so each key does not ask the backend.
    useEffect(() => {
        const trimmed = search.trim();
        if (trimmed === (filters.q ?? '')) return;
        const timer = setTimeout(() => setFilters((current) => ({ ...current, q: trimmed || undefined })), 300);
        return () => clearTimeout(timer);
    }, [search, filters.q]);

    useEffect(() => {
        let cancelled = false;
        fetchFaq(filters)
            .then((loaded) => {
                if (cancelled) return;
                setEntries(loaded);
                setFailed(false);
            })
            .catch((e) => {
                console.error('Failed to load the FAQ:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, [filters, version]);

    const opened = useMemo(() => (open && open !== 'new' ? (entries?.find((entry) => entry.id === open) ?? null) : null), [open, entries]);
    const set = (patch: Partial<FaqFilters>) => setFilters((current) => ({ ...current, ...patch }));
    const changed = filters.topic !== undefined || filters.channel !== undefined || filters.q !== undefined || filters.active !== true;
    // The channel is not asked of the service, the entries carry it. An entry without a choice counts for every channel.
    const shown = filters.channel ? entries?.filter((entry) => reaches(entry, filters.channel!)) : entries;

    const topicItem = (topic: Topic | undefined, title: string) => ({
        title,
        icon: filters.topic === topic ? <Check size={15} /> : <span className="inline-block w-[15px]" />,
        onClick: () => set({ topic }),
    });
    const topicItems = [topicItem(undefined, t('faq.filter.allTopics')), ...TOPICS.map((topic) => topicItem(topic, t(`reports.topics.${topic}`)))];

    const channelItem = (channel: FaqChannel | undefined, title: string) => ({
        title,
        icon: filters.channel === channel ? <Check size={15} /> : <span className="inline-block w-[15px]" />,
        onClick: () => set({ channel }),
    });
    const channelItems = [
        channelItem(undefined, t('faq.filter.allChannels')),
        ...FAQ_CHANNELS.map((channel) => channelItem(channel, t(`faq.channel.${channel}`))),
    ];

    const statusTabs: { value: boolean | undefined; label: string }[] = [
        { value: true, label: t('faq.filter.active') },
        { value: false, label: t('faq.filter.withdrawn') },
        { value: undefined, label: t('faq.filter.all') },
    ];

    return (
        <div className="fade-up pb-10">
            <div className="mb-[22px] flex items-start justify-between gap-4 flex-wrap">
                <div>
                    <h1 className="text-[27px] font-extrabold text-ink">{t('faq.title')}</h1>
                    <p className="text-[14.5px] text-ink-2 mt-[5px]">{t('faq.subtitle')}</p>
                </div>
                <Button className="h-[42px] gap-2 rounded-[10px] px-5 text-[14.5px] font-bold" onClick={() => show('new')}>
                    <Plus />
                    {t('faq.new')}
                </Button>
            </div>

            {/* Toolbar */}
            <div className="flex items-center gap-2.5 mb-3.5 flex-wrap">
                <div className="relative flex-1 min-w-[220px]">
                    <Search size={17} className="absolute left-3 top-1/2 -translate-y-1/2 text-ink-3 pointer-events-none" />
                    <input
                        className="input input--prefix"
                        type="search"
                        aria-label={t('faq.filter.searchLabel')}
                        placeholder={t('faq.filter.searchPlaceholder')}
                        value={search}
                        onChange={(e) => setSearch(e.target.value)}
                    />
                </div>
                <DropdownMenu items={topicItems} align="end">
                    <button type="button" className={`chip ${filters.topic ? 'chip--on' : ''} gap-1.5`} aria-label={t('faq.filter.topic')}>
                        {filters.topic ? t(`reports.topics.${filters.topic}`) : t('faq.filter.allTopics')}
                        <ChevronDown size={14} aria-hidden="true" />
                    </button>
                </DropdownMenu>
                <DropdownMenu items={channelItems} align="end">
                    <button type="button" className={`chip ${filters.channel ? 'chip--on' : ''} gap-1.5`} aria-label={t('faq.filter.channel')}>
                        {filters.channel ? t(`faq.channel.${filters.channel}`) : t('faq.filter.allChannels')}
                        <ChevronDown size={14} aria-hidden="true" />
                    </button>
                </DropdownMenu>
                <div className="seg" role="group" aria-label={t('faq.filter.status')}>
                    {statusTabs.map((tab) => (
                        <button key={tab.label} type="button" className={filters.active === tab.value ? 'on' : ''} onClick={() => set({ active: tab.value })}>
                            {tab.label}
                        </button>
                    ))}
                </div>
                {changed && (
                    <button
                        type="button"
                        className="inline-flex items-center gap-1.5 text-[13px] font-bold text-pp-ink hover:underline cursor-pointer"
                        onClick={() => {
                            setSearch('');
                            setFilters({ active: true });
                        }}
                    >
                        <RotateCcw size={14} aria-hidden="true" />
                        {t('faq.filter.reset')}
                    </button>
                )}
            </div>

            {failed ? (
                <div className="card card--flat p-10 text-center">
                    <p className="text-[13.5px] text-neg-ink">{t('faq.loadError')}</p>
                </div>
            ) : !shown ? (
                <div className="flex justify-center py-16">
                    <span className="spinner" />
                </div>
            ) : shown.length === 0 ? (
                <div className="card card--flat px-6 py-14 text-center flex flex-col items-center gap-2">
                    <Search size={30} className="text-ink-3" strokeWidth={1.7} />
                    <p className="text-[15px] font-bold text-ink">{t('faq.list.empty')}</p>
                </div>
            ) : (
                <div className="card overflow-hidden">
                    {/* Header row lives inside the same card as the data, on the white of the card. */}
                    <div className="grid items-center px-5 py-3.5" style={{ gridTemplateColumns: GRID, gap: 24, borderBottom: '1px solid var(--line)' }}>
                        <ColumnLabel>{t('faq.columns.question')}</ColumnLabel>
                        <ColumnLabel center>{t('faq.columns.topic')}</ColumnLabel>
                        <ColumnLabel center>{t('faq.columns.channels')}</ColumnLabel>
                        <ColumnLabel center>{t('faq.columns.variants')}</ColumnLabel>
                        <ColumnLabel center>{t('faq.columns.status')}</ColumnLabel>
                    </div>
                    {shown.map((entry, i) => (
                        <div
                            key={entry.id}
                            className="trow"
                            style={{ gridTemplateColumns: GRID, gap: 24, borderBottom: i < shown.length - 1 ? '1px solid var(--line)' : 'none' }}
                            onClick={() => show(entry.id)}
                        >
                            <div className="min-w-0">
                                <div className="truncate text-[14px] font-bold text-ink">{entry.question}</div>
                                <div className="mt-0.5 text-[12.5px] text-ink-2 line-clamp-2">{entry.answerDe}</div>
                            </div>
                            <span className="text-center">
                                <span className="badge badge--neutral text-[11.5px] px-[9px] py-[3px]">{t(`reports.topics.${entry.topic}`)}</span>
                            </span>
                            <span className="flex flex-wrap items-center justify-center gap-1">
                                {(entry.channels.length > 0 ? entry.channels : FAQ_CHANNELS).map((channel) => (
                                    <span key={channel} className="badge badge--neutral text-[11.5px] px-[9px] py-[3px]">
                                        {t(`faq.channel.${channel}`)}
                                    </span>
                                ))}
                            </span>
                            <span className="tnum text-center text-[13.5px] text-ink-2">{entry.variants.length}</span>
                            <span className="text-center">
                                <span className={`badge ${entry.active ? 'badge--pos' : 'badge--warn'} text-[11.5px] px-[9px] py-[3px]`}>
                                    {entry.active ? t('faq.list.active') : t('faq.list.withdrawn')}
                                </span>
                            </span>
                        </div>
                    ))}
                </div>
            )}

            {open && (open === 'new' || opened) && (
                <FaqDrawer
                    key={`${open}|${addVariant ?? ''}`}
                    entry={opened}
                    onClose={() => show(null)}
                    onChanged={afterChange}
                    onOpenEntry={show}
                    addVariant={addVariant}
                />
            )}
        </div>
    );
}

/** Question, topic, channel, variants, status. */
const GRID = 'minmax(0,1fr) 150px 150px 150px 150px';

function ColumnLabel({ children, center }: { children: string; center?: boolean }) {
    return <span className={`uppercase tracking-wider text-xs font-bold text-ink-2 ${center ? 'text-center' : ''}`}>{children}</span>;
}

/** Whether the chat of the channel answers with the entry: it names the channel or names none. */
function reaches(entry: FaqEntry, channel: FaqChannel): boolean {
    return entry.channels.length === 0 || entry.channels.includes(channel);
}
