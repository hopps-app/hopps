import { RotateCcw } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { AnswerBlock } from '../../chat/blocks';
import { Avatar } from '../Avatar';
import { Chip } from '../Chip';
import { Markdown } from '../Markdown';
import { useWidget } from '../WidgetContext';

/** Whether FAQ answers offer "Ausführlicher erklären". The flow works end to end, the button is off for now. */
const OFFER_EXPLAIN = false;

/** The answer of Hoppler in all its states: thinking, streaming, done, and the ways it can fail. */
export function AnswerBubble({ block }: { block: AnswerBlock }) {
    const { t } = useTranslation();
    const { controller } = useWidget();
    const thinking = block.status === 'streaming' && block.text === '';
    const failure = block.status === 'failed' ? block.failure : undefined;

    return (
        <div className="flex items-start gap-2">
            <Avatar size="small" />
            <div className="max-w-[86%] min-w-0 rounded-[14px] rounded-tl-[5px] border border-line bg-surface-2 px-3 py-[9px] text-[14px] leading-normal [overflow-wrap:anywhere]">
                <span className="sr-only">{t('message.from.hoppler')}: </span>
                {thinking ? (
                    <span className="inline-flex items-center gap-2 text-[13.5px] text-ink-2">
                        <span aria-hidden="true" className="size-3.5 animate-spin rounded-full border-[2.5px] border-pp-tint2 border-t-pp" />
                        {t('message.thinking')}
                    </span>
                ) : (
                    block.text && <Markdown>{block.text}</Markdown>
                )}

                {OFFER_EXPLAIN && block.status === 'done' && block.answer?.kind === 'FAQ' && !block.explained && (
                    <div className="mt-[9px] flex flex-wrap gap-1.5">
                        <Chip onClick={() => controller.explain(block.id)}>{t('message.explain')}</Chip>
                    </div>
                )}

                {failure && <Failure block={block} reason={failure} />}
            </div>
        </div>
    );
}

function Failure({ block, reason }: { block: AnswerBlock; reason: NonNullable<AnswerBlock['failure']> }) {
    const { t } = useTranslation();
    const { controller } = useWidget();
    const text = { network: t('message.error'), sessionExpired: t('message.sessionExpired'), rateLimited: t('message.rateLimited'), answersOff: t('fallback.text') }[reason];

    return (
        <div className={block.text ? 'mt-2' : ''} role="status">
            <p>{text}</p>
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
