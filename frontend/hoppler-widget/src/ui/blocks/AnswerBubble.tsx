import { Check, PenLine, RotateCcw, Send } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { AnswerBlock } from '../../chat/blocks';
import { Avatar } from '../Avatar';
import { Chip } from '../Chip';
import { CopyButton } from '../CopyButton';
import { Markdown } from '../Markdown';
import { useWidget, useWidgetState } from '../WidgetContext';

/** The answer of Hoppler in all its states: thinking, streaming, done, and the ways it can fail. */
export function AnswerBubble({ block }: { block: AnswerBlock }) {
    const { t } = useTranslation();
    const thinking = block.status === 'streaming' && block.text === '';
    const failure = block.status === 'failed' ? block.failure : undefined;
    // The text of the message that followed this answer: it tells which option was chosen, if any.
    const reply = useWidgetState(s => {
        const next = s.blocks[s.blocks.findIndex(b => b.id === block.id) + 1];
        return next?.kind === 'user' ? next.text : undefined;
    });
    const { controller } = useWidget();
    const isLast = useWidgetState(s => s.blocks[s.blocks.length - 1]?.id === block.id);
    // The offer of a screenshot has two fixed answers of its own, everything else comes with the answer.
    const offer = block.status === 'done' && block.answer?.kind === 'REPORT_SCREENSHOT';
    // The suggestion to report what the person described has two fixed answers as well.
    const suggestion = block.status === 'done' && block.answer?.kind === 'REPORT_SUGGESTION' ? block.answer.suggest : undefined;
    const fixed = offer || !!suggestion;
    // Hoppler did not know: the question can go to the team, from the last answer only and once
    const canForward = block.status === 'done' && block.answer?.kind === 'UNKNOWN' && isLast && block.forward !== 'sent';
    const choices = offer
        ? [t('report.screenshot.yes'), t('report.screenshot.no')]
        : suggestion
          ? [t('report.suggest.yes'), t('report.suggest.no')]
          : block.status === 'done'
            ? block.answer?.choices
            : undefined;

    function pick(choice: string) {
        if (suggestion) {
            // "Yes" starts the report in the kind Hoppler suggested; the conversation so far is its first answer
            return choice === choices?.[0] ? controller.startReport(suggestion, choice) : controller.declineReport(choice);
        }
        return offer && choice === choices?.[0] ? controller.openScreenshots(choice) : controller.send(choice);
    }

    // The draft comes without text of its own: the card is the answer.
    if (block.status === 'done' && !block.text && !offer && !choices?.length) {
        return null;
    }

    return (
        <div className="group flex items-start gap-2">
            <Avatar size="small" />
            <div className="max-w-[86%] min-w-0">
            <div className="rounded-[14px] rounded-tl-[5px] bg-surface-2 px-3 py-[9px] text-[0.875rem] leading-normal [overflow-wrap:anywhere]">
                <span className="sr-only">{t('message.from.hoppler')}: </span>
                {thinking ? (
                    <span className="text-[0.8438rem] text-ink-2">{t('message.thinking')}</span>
                ) : (
                    block.text && <Markdown>{block.text}</Markdown>
                )}

                {offer && <p className={`m-0 ${block.text ? 'mt-1.5' : ''}`}>{t('report.screenshot.offer')}</p>}
                {suggestion && <p className={`m-0 ${block.text ? 'mt-1.5' : ''}`}>{t(`report.suggest.offer.${suggestion}`)}</p>}
                {failure && <Failure block={block} reason={failure} />}
                {canForward && (
                    <div className="mt-[9px]">
                        <button
                            type="button"
                            disabled={block.forward === 'sending'}
                            onClick={() => controller.forwardQuestion(block.id)}
                            className="flex w-full cursor-pointer items-center justify-center gap-2 rounded-[10px] border border-transparent bg-pp-tint px-3 py-2.5 max-md:min-h-11 text-[0.8438rem] leading-[1.35] font-semibold text-pp-ink hover:brightness-95 focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none disabled:cursor-default disabled:opacity-50"
                        >
                            <Send aria-hidden="true" size={16} className="flex-none" />
                            {t('forward.button')}
                        </button>
                        {block.forward === 'failed' && (
                            <p role="status" className="m-0 mt-1.5 text-[0.8125rem] text-neg-ink">
                                {t('forward.error')}
                            </p>
                        )}
                    </div>
                )}
                {choices && choices.length > 0 && <Choices choices={choices} open={isLast} chosen={reply} fixed={fixed} onPick={pick} />}
            </div>
            {block.status === 'done' && block.text && <CopyButton text={block.text} align="start" />}
            </div>
        </div>
    );
}

function Failure({ block, reason }: { block: AnswerBlock; reason: NonNullable<AnswerBlock['failure']> }) {
    const { t } = useTranslation();
    const { controller, store, emit } = useWidget();
    const channel = useWidgetState(s => s.channel);
    const text = { network: t('message.error'), sessionExpired: t('message.sessionExpired'), rateLimited: t('message.rateLimited'), answersOff: t('fallback.text') }[reason];

    return (
        <div className={block.text ? 'mt-2' : ''} role="status">
            <p>{text}</p>
            {reason === 'answersOff' && channel === 'app' && (
                <div className="mt-[9px]">
                    <button
                        type="button"
                        onClick={() => {
                            // The host opens its own report form; the widget has none.
                            emit('hoppler-fallback', {});
                            store.getState().closePanel();
                        }}
                        className="flex w-full cursor-pointer items-center justify-center gap-2 rounded-[10px] border border-transparent bg-pp-tint px-3 py-2.5 max-md:min-h-11 text-[0.8438rem] leading-[1.35] font-semibold text-pp-ink hover:brightness-95 focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none"
                    >
                        <PenLine aria-hidden="true" size={16} className="flex-none" />
                        {t('fallback.chip')}
                    </button>
                </div>
            )}
            {reason === 'network' && (
                <div className="mt-[9px] flex flex-wrap gap-1.5">
                    <Chip icon={<RotateCcw aria-hidden="true" size={14} />} onClick={() => controller.retry(block.id)}>
                        {t('message.retry')}
                    </Chip>
                </div>
            )}
        </div>
    );
}

/**
 * The options of a question in report mode, inside the answer. While the question is the last message, a tap sends the
 * option. Afterwards they stay as a record: the chosen one is filled and checked, the others are faded and disabled.
 */
function Choices({ choices, open, chosen, fixed, onPick }: { choices: string[]; open: boolean; chosen?: string; fixed: boolean; onPick: (choice: string) => void }) {
    const { t } = useTranslation();
    const { store } = useWidget();
    const freeAnswer = useWidgetState(s => s.freeAnswer);
    const answered = !open;

    return (
        <ul data-hoppler-choices="" aria-label={t('report.choices')} className={`m-0 mt-2.5 flex list-none flex-col gap-1.5 p-0 ${open ? 'hpl-choices' : ''}`}>
            {choices.map(choice => {
                const selected = answered && choice === chosen;
                return (
                    <li key={choice}>
                        <button
                            type="button"
                            disabled={answered}
                            aria-pressed={answered ? selected : undefined}
                            onClick={() => onPick(choice)}
                            className={`flex w-full items-center gap-2 rounded-[10px] border px-3 py-2 text-left max-md:min-h-11 text-[0.8438rem] leading-[1.35] font-semibold focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none ${
                                selected
                                    ? 'border-pp bg-pp-tint text-pp-ink'
                                    : answered
                                      ? 'border-pp/80 bg-surface text-pp-ink opacity-50'
                                      : 'cursor-pointer border-pp/80 bg-surface text-pp-ink hover:bg-pp-tint active:bg-pp-tint'
                            }`}
                        >
                            <span className="min-w-0 flex-1">{choice}</span>
                            {selected && <Check aria-hidden="true" size={16} className="flex-none" />}
                        </button>
                    </li>
                );
            })}
            {open && !freeAnswer && !fixed && (
                <li>
                    <button
                        type="button"
                        onClick={() => store.getState().setFreeAnswer(true)}
                        className="w-full cursor-pointer rounded-[10px] border border-dashed border-ink-2/80 bg-transparent px-3 py-2 text-left max-md:min-h-11 text-[0.8438rem] leading-[1.35] text-ink-2 hover:border-pp hover:text-pp-ink focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none"
                    >
                        {t('report.other')}
                    </button>
                </li>
            )}
        </ul>
    );
}
