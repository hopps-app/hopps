import { BookOpen, FilePlus, MessageCircleReply, PencilLine, UserRound } from 'lucide-react';
import type { ReactNode } from 'react';
import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';

import { answerReport } from './api';
import type { ReportDetail } from './types';

import Button from '@/components/ui/Button';
import { useToast } from '@/components/ui/useToast';
import { fetchFaq, fetchSimilarFaq } from '@/features/faq/api';
import FaqDrawer from '@/features/faq/FaqDrawer';
import type { FaqEntry, SimilarFaq } from '@/features/faq/types';

type Way = 'use' | 'extend' | 'new' | 'text';

type AnswerPanelProps = {
    report: ReportDetail;
    /** Called with the report as it is after it was answered. */
    onAnswered: (report: ReportDetail) => void;
    /** Tells the drawer that a FAQ drawer is open on top of it, so Escape and the backdrop leave it alone. */
    onNested: (open: boolean) => void;
};

/** The longest text the service takes as an answer. */
const MAX_TEXT = 5000;

/**
 * How the team answers a forwarded question: by an existing FAQ entry, by extending one, by a new entry for everyone,
 * or by a text only for this person. The original question never changes, the FAQ entries do only where the team saves.
 */
export default function AnswerPanel({ report, onAnswered, onNested }: AnswerPanelProps) {
    const { t } = useTranslation();
    const notify = useToast();
    const [open, setOpen] = useState(false);
    const [way, setWay] = useState<Way | null>(null);
    const [similar, setSimilar] = useState<SimilarFaq[] | null>(null);
    const [text, setText] = useState('');
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState<string | null>(null);
    // The entry in the FAQ drawer: one to extend, or a blank one for 'new'; null for none
    const [editing, setEditing] = useState<{ entry: FaqEntry | null; variant: string | null } | null>(null);
    const [entries, setEntries] = useState<FaqEntry[]>([]);

    // The original is what the person typed, the title is the rewording the similarity search uses
    const original = report.description;
    const wording = report.title;

    useEffect(() => {
        onNested(open || editing !== null);
        return () => onNested(false);
    }, [open, editing, onNested]);

    // Escape closes the dialog, unless the FAQ drawer is on top of it
    useEffect(() => {
        if (!open || editing || busy) return;
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setOpen(false);
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [open, editing, busy]);

    useEffect(() => {
        if (way !== 'use' && way !== 'extend') return;
        let cancelled = false;
        fetchSimilarFaq(wording)
            .then((found) => !cancelled && setSimilar(found))
            .catch((e) => {
                console.error('Failed to find similar FAQ entries:', e);
                if (!cancelled) setSimilar([]);
            });
        return () => {
            cancelled = true;
        };
    }, [way, wording]);

    const answer = async (given: { faqEntryId: string } | { text: string }) => {
        setBusy(true);
        setError(null);
        try {
            const answered = await answerReport(report.id, given);
            notify(t('reports.answer.done'));
            setOpen(false);
            onAnswered(answered);
        } catch (e) {
            console.error('Failed to answer the question:', e);
            setError(t('reports.answer.error'));
        } finally {
            setBusy(false);
        }
    };

    const extend = async (id: string) => {
        setError(null);
        try {
            const all = await fetchFaq({ active: true });
            setEntries(all);
            const entry = all.find((candidate) => candidate.id === id);
            if (!entry) throw new Error('FAQ entry not found');
            setEditing({ entry, variant: original });
        } catch (e) {
            console.error('Failed to load the FAQ entry:', e);
            setError(t('reports.answer.error'));
        }
    };

    // The list of entries is loaded when it is first needed: the way 'new' has not asked for it yet
    const openOther = async (id: string, variant: string) => {
        try {
            const all = entries.length > 0 ? entries : await fetchFaq({ active: true });
            setEntries(all);
            const entry = all.find((candidate) => candidate.id === id);
            if (entry) setEditing({ entry, variant });
        } catch (e) {
            console.error('Failed to load the FAQ entry:', e);
            setError(t('reports.answer.error'));
        }
    };

    const ways: { way: Way; icon: ReactNode }[] = [
        { way: 'use', icon: <BookOpen size={16} /> },
        { way: 'extend', icon: <PencilLine size={16} /> },
        { way: 'new', icon: <FilePlus size={16} /> },
        { way: 'text', icon: <UserRound size={16} /> },
    ];

    const choose = (next: Way) => {
        setWay(next);
        setSimilar(null);
        setError(null);
        if (next === 'new') setEditing({ entry: null, variant: null });
    };

    return (
        <>
            {!report.answer && (
                <Button className="h-[42px] gap-2 rounded-[10px] px-5 text-[14.5px] font-bold" variant="tonal" onClick={() => setOpen(true)}>
                    <MessageCircleReply />
                    {t('reports.answer.start')}
                </Button>
            )}
            {open &&
                !editing &&
                createPortal(
                    <>
                        <div className="scrim" style={{ zIndex: 170 }} onClick={() => !busy && setOpen(false)} />
                        <div
                            className="modal max-h-[85vh] overflow-y-auto p-6"
                            style={{ zIndex: 180 }}
                            role="dialog"
                            aria-modal="true"
                            aria-label={t('reports.answer.title')}
                        >
                            <h2 className="mb-1 text-[19px] font-extrabold text-ink">{t('reports.answer.title')}</h2>
                            <p className="mb-3 text-[13.5px] text-ink-2">{t('reports.answer.how')}</p>
                            <div className="flex flex-col gap-2" role="radiogroup" aria-label={t('reports.answer.how')}>
                                {ways.map((item) => (
                                    <button
                                        key={item.way}
                                        type="button"
                                        role="radio"
                                        aria-checked={way === item.way}
                                        disabled={busy}
                                        onClick={() => choose(item.way)}
                                        className={`flex w-full cursor-pointer items-start gap-3 rounded-[10px] border px-3.5 py-3 text-left transition-colors ${
                                            way === item.way ? 'border-pp bg-pp-tint' : 'border-line bg-surface hover:border-line-2'
                                        }`}
                                    >
                                        <span className="mt-0.5 text-ink-2">{item.icon}</span>
                                        <span className="min-w-0">
                                            <span className="block text-[14px] font-bold text-ink">{t(`reports.answer.way.${item.way}.title`)}</span>
                                            <span className="block text-[13px] text-ink-2">{t(`reports.answer.way.${item.way}.hint`)}</span>
                                        </span>
                                    </button>
                                ))}
                            </div>

                            {(way === 'use' || way === 'extend') && (
                                <div className="mt-4">
                                    {similar === null ? (
                                        <div className="flex justify-center py-4">
                                            <span className="spinner" />
                                        </div>
                                    ) : similar.length === 0 ? (
                                        <p className="text-[13.5px] text-ink-2">{t('reports.answer.noSimilar')}</p>
                                    ) : (
                                        <ul className="m-0 flex list-none flex-col gap-2 p-0">
                                            {similar.map((entry) => (
                                                <li key={entry.id}>
                                                    <button
                                                        type="button"
                                                        disabled={busy}
                                                        onClick={() => (way === 'use' ? answer({ faqEntryId: entry.id }) : extend(entry.id))}
                                                        className="flex w-full cursor-pointer items-center justify-between gap-3 rounded-[10px] border border-line bg-surface px-3.5 py-2.5 text-left hover:border-pp hover:bg-pp-tint"
                                                    >
                                                        <span className="min-w-0 text-[14px] font-semibold text-ink">{entry.question}</span>
                                                        <span className="shrink-0 text-[12.5px] text-ink-2">{t(`reports.topics.${entry.topic}`)}</span>
                                                    </button>
                                                </li>
                                            ))}
                                        </ul>
                                    )}
                                </div>
                            )}

                            {way === 'text' && (
                                <div className="mt-4">
                                    <label className="mb-1.5 block text-[13.5px] font-bold text-ink" htmlFor="answer-text">
                                        {t('reports.answer.textLabel')}
                                    </label>
                                    <textarea
                                        id="answer-text"
                                        className="input"
                                        rows={5}
                                        maxLength={MAX_TEXT}
                                        value={text}
                                        onChange={(e) => setText(e.target.value)}
                                    />
                                </div>
                            )}

                            {error && (
                                <p role="alert" className="mt-3 text-[13px] text-neg-ink">
                                    {error}
                                </p>
                            )}

                            <div className="mt-6 flex items-center justify-end gap-2.5">
                                <Button variant="outline" className="px-4" disabled={busy} onClick={() => setOpen(false)}>
                                    {t('common.cancel')}
                                </Button>
                                {way === 'text' && (
                                    <Button className="px-4" disabled={busy || text.trim() === ''} onClick={() => answer({ text: text.trim() })}>
                                        {t('reports.answer.send')}
                                    </Button>
                                )}
                            </div>
                        </div>
                    </>,
                    document.body
                )}

            {editing &&
                createPortal(
                    <FaqDrawer
                        key={`${editing.entry?.id ?? 'new'}|${editing.variant ?? ''}`}
                        entry={editing.entry}
                        draft={editing.entry ? undefined : { question: wording, variants: wording === original ? [] : [original] }}
                        addVariant={editing.variant}
                        onClose={() => {
                            setEditing(null);
                            if (way === 'new') setWay(null);
                        }}
                        onChanged={() => {}}
                        onOpenEntry={openOther}
                        onSaved={(saved) => answer({ faqEntryId: saved.id })}
                    />,
                    document.body
                )}
        </>
    );
}
