import { Check, ChevronDown, History, RotateCcw, Trash2, X } from 'lucide-react';
import type { ReactNode } from 'react';
import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { createFaq, restoreFaq, updateFaq, withdrawFaq } from './api';
import FaqHistory from './FaqHistory';
import QuestionInput from './QuestionInput';
import type { FaqChannel, FaqEntry, FaqInput, Topic } from './types';
import { FAQ_CHANNELS, FaqRejected, TOPICS } from './types';
import WithdrawDialog from './WithdrawDialog';

import Button from '@/components/ui/Button';
import DropdownMenu from '@/components/ui/DropdownMenu';

type FaqDrawerProps = {
    /** The entry to edit, null to write a new one. */
    entry: FaqEntry | null;
    onClose: () => void;
    /** Called after the entry was created, changed, withdrawn or restored, so the list can reload and tell the person. */
    onChanged: () => void;
    /** Opens another entry and offers the typed question there as a variant, for the hints about similar ones. */
    onOpenEntry: (id: string, variant: string) => void;
    /** A question to add to the variants of this entry, not saved yet. */
    addVariant?: string | null;
    /** For a new entry: the question and variants it starts with, e.g. from a forwarded question. */
    draft?: { question: string; variants: string[] };
    /** Called with the entry after it was saved, before the drawer closes. Not for withdrawing or restoring. */
    onSaved?: (entry: FaqEntry) => void | Promise<void>;
};

/** Length of the slide of the drawer in milliseconds, the same as `duration-300`. */
const SLIDE_MS = 300;

/** Footer buttons of the SPA drawers: 42 px high, 14.5 px bold text. */
const FOOTER_BUTTON = 'h-[42px] gap-2 rounded-[10px] px-5 text-[14.5px] font-bold';

function toInput(entry: FaqEntry | null, draft?: FaqDrawerProps['draft']): FaqInput {
    return {
        topic: entry?.topic ?? 'OTHER',
        question: entry?.question ?? draft?.question ?? '',
        variants: entry?.variants ?? draft?.variants ?? [],
        channels: entry?.channels ?? [],
        answerDe: entry?.answerDe ?? '',
        answerEn: entry?.answerEn ?? '',
    };
}

/** Side drawer to write or change one FAQ entry, with its history and the hints about similar entries. */
export default function FaqDrawer({ entry, onClose, onChanged, onOpenEntry, addVariant, draft, onSaved }: FaqDrawerProps) {
    const { t } = useTranslation();
    const [form, setForm] = useState<FaqInput>(() => toInput(entry, draft));
    // One variant per line in the text field
    const [variantsText, setVariantsText] = useState(() => {
        const variants = entry?.variants ?? draft?.variants ?? [];
        const extra = addVariant?.trim();
        return (extra && !variants.includes(extra) ? [...variants, extra] : variants).join('\n');
    });
    const variantAdded = !!addVariant?.trim() && !(entry?.variants ?? []).includes(addVariant.trim());
    // The drawer slides in after it is mounted and slides out before it is removed, like the drawers of the SPA
    const [entered, setEntered] = useState(false);
    const [leaving, setLeaving] = useState(false);
    const [busy, setBusy] = useState(false);
    const [problems, setProblems] = useState<string[]>([]);
    const [failed, setFailed] = useState(false);
    const [confirmWithdraw, setConfirmWithdraw] = useState(false);
    const [historyVersion, setHistoryVersion] = useState(0);

    const isNew = entry === null;
    const set = (patch: Partial<FaqInput>) => setForm((current) => ({ ...current, ...patch }));
    const canSave = form.question.trim() !== '' && form.answerDe.trim() !== '';

    useEffect(() => {
        const frame = requestAnimationFrame(() => setEntered(true));
        return () => cancelAnimationFrame(frame);
    }, []);

    const leave = useCallback(() => {
        setLeaving(true);
        setEntered(false);
        setTimeout(onClose, SLIDE_MS);
    }, [onClose]);

    useEffect(() => {
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && !busy && !leaving && !confirmWithdraw && leave();
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [leave, busy, leaving, confirmWithdraw]);

    const run = async (action: () => Promise<unknown>, closeAfter: boolean) => {
        setBusy(true);
        setProblems([]);
        setFailed(false);
        try {
            await action();
            onChanged();
            if (closeAfter) leave();
            else setHistoryVersion((v) => v + 1);
        } catch (e) {
            if (e instanceof FaqRejected) {
                setProblems(e.problems);
            } else {
                console.error('Failed to save the FAQ entry:', e);
                setFailed(true);
            }
        } finally {
            setBusy(false);
            setConfirmWithdraw(false);
        }
    };

    const input = (): FaqInput => ({ ...form, variants: variantsText.split('\n') });
    const save = () =>
        run(async () => {
            const saved = await (isNew ? createFaq(input()) : updateFaq(entry.id, input()));
            await onSaved?.(saved);
        }, true);

    const toggleChannel = (channel: FaqChannel) =>
        set({ channels: form.channels.includes(channel) ? form.channels.filter((c) => c !== channel) : [...form.channels, channel] });

    return (
        <>
            <div className={`scrim transition-opacity duration-300 ${entered ? 'opacity-100' : 'opacity-0'}`} onClick={() => !busy && !leaving && leave()} />
            <aside
                className={`drawer animate-none transition-transform duration-300 ease-out ${entered ? 'translate-x-0' : 'translate-x-full'}`}
                role="dialog"
                aria-modal="true"
                aria-label={isNew ? t('faq.drawer.titleNew') : entry.question}
            >
                <div className="sticky top-0 z-10 flex items-center justify-between border-b border-line px-6 py-5 [background:var(--bg)]">
                    <div className="eyebrow">{isNew ? t('faq.drawer.titleNew') : t('faq.drawer.titleEdit')}</div>
                    <button
                        type="button"
                        className="grid h-10 w-10 place-items-center rounded-[10px] border border-line bg-surface text-ink-2 transition-colors hover:border-line-2 hover:text-ink"
                        aria-label={t('common.close')}
                        title={t('common.close')}
                        disabled={busy || leaving}
                        onClick={leave}
                    >
                        <X size={18} />
                    </button>
                </div>

                <div className="flex-1 p-6">
                    {entry && !entry.active && (
                        <p className="mb-4 rounded-[var(--r-sm)] bg-warn-bg px-3.5 py-2.5 text-[13.5px] font-semibold text-warn-ink">
                            {t('faq.drawer.withdrawnNote')}
                        </p>
                    )}

                    <Field label={t('faq.drawer.topic')}>
                        <DropdownMenu
                            align="start"
                            items={TOPICS.map((topic: Topic) => ({
                                title: t(`reports.topics.${topic}`),
                                icon: form.topic === topic ? <Check size={15} /> : <span className="inline-block w-[15px]" />,
                                onClick: () => set({ topic }),
                            }))}
                        >
                            <button
                                type="button"
                                className="input flex w-full cursor-pointer items-center justify-between text-left"
                                aria-label={t('faq.drawer.topic')}
                            >
                                {t(`reports.topics.${form.topic}`)}
                                <ChevronDown size={16} className="text-ink-3" aria-hidden="true" />
                            </button>
                        </DropdownMenu>
                    </Field>

                    <Field label={t('faq.drawer.question')}>
                        <QuestionInput
                            value={form.question}
                            onChange={(question) => set({ question })}
                            exclude={entry?.id}
                            suggest={isNew || form.question !== entry.question}
                            onPick={(id) => onOpenEntry(id, form.question)}
                        />
                    </Field>

                    <Field label={t('faq.drawer.variants')} hint={t('faq.drawer.variantsHint')}>
                        {variantAdded && <p className="mb-1.5 text-[12.5px] font-semibold text-pp-ink">{t('faq.drawer.variantAdded')}</p>}
                        <textarea className="input" rows={4} value={variantsText} onChange={(e) => setVariantsText(e.target.value)} />
                    </Field>

                    <Field label={t('faq.drawer.answerDe')} hint={t('faq.drawer.answerHint')}>
                        <textarea className="input" rows={6} value={form.answerDe} onChange={(e) => set({ answerDe: e.target.value })} />
                    </Field>

                    <Field label={t('faq.drawer.channels')} hint={t('faq.drawer.channelsHint')}>
                        <div className="flex flex-wrap gap-2" role="group" aria-label={t('faq.drawer.channels')}>
                            {FAQ_CHANNELS.map((channel) => (
                                <button
                                    key={channel}
                                    type="button"
                                    className={`chip ${form.channels.includes(channel) ? 'chip--on' : ''}`}
                                    onClick={() => toggleChannel(channel)}
                                >
                                    {t(`faq.channel.${channel}`)}
                                </button>
                            ))}
                        </div>
                    </Field>

                    {entry && (
                        <section className="mt-8">
                            <div className="eyebrow mb-[11px] flex items-center gap-[7px]">
                                <History size={14} />
                                {t('faq.drawer.history')}
                            </div>
                            <FaqHistory entryId={entry.id} version={historyVersion} />
                        </section>
                    )}
                </div>

                <div className="sticky bottom-0 px-6 py-4" style={{ background: 'var(--bg)', borderTop: '1px solid var(--line)' }}>
                    {problems.length > 0 && (
                        <ul role="alert" className="mb-3 list-disc pl-5 text-[13px] text-neg-ink">
                            {problems.map((problem) => (
                                <li key={problem}>{problem}</li>
                            ))}
                        </ul>
                    )}
                    {failed && (
                        <p role="alert" className="mb-3 text-[13px] text-neg-ink">
                            {t('faq.drawer.saveError')}
                        </p>
                    )}
                    <div className="flex items-center gap-2.5">
                        {entry &&
                            (entry.active ? (
                                <Button
                                    variant="ghost"
                                    className={`${FOOTER_BUTTON} px-4 text-neg-ink hover:bg-neg-bg hover:text-neg-ink`}
                                    disabled={busy || leaving}
                                    onClick={() => setConfirmWithdraw(true)}
                                >
                                    <Trash2 />
                                    {t('faq.drawer.withdraw')}
                                </Button>
                            ) : (
                                <Button
                                    variant="ghost"
                                    className={`${FOOTER_BUTTON} px-4`}
                                    disabled={busy}
                                    onClick={() => run(() => restoreFaq(entry.id), true)}
                                >
                                    <RotateCcw />
                                    {t('faq.drawer.restore')}
                                </Button>
                            ))}
                        <div className="flex-1" />
                        <Button
                            variant="ghost"
                            className={`${FOOTER_BUTTON} border border-line text-ink hover:bg-surface`}
                            disabled={busy || leaving}
                            onClick={leave}
                        >
                            {t('common.cancel')}
                        </Button>
                        <Button className={FOOTER_BUTTON} disabled={busy || leaving || !canSave} onClick={save}>
                            {isNew ? t('faq.drawer.create') : t('faq.drawer.save')}
                        </Button>
                    </div>
                </div>
            </aside>
            {confirmWithdraw && entry && (
                <WithdrawDialog busy={busy} onConfirm={() => run(() => withdrawFaq(entry.id), true)} onClose={() => setConfirmWithdraw(false)} />
            )}
        </>
    );
}

function Field({ label, hint, children }: { label: string; hint?: string; children: ReactNode }) {
    return (
        <div className="mb-5">
            <div className="mb-1.5 text-[13.5px] font-bold text-ink">{label}</div>
            {hint && <p className="mb-1.5 text-[12.5px] text-ink-2">{hint}</p>}
            {children}
        </div>
    );
}
