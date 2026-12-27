import { ArrowUp } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import type { ReportBlock } from '../../chat/blocks';
import { Avatar } from '../Avatar';
import { Chip } from '../Chip';
import { useWidget } from '../WidgetContext';

/** The draft of a report to check. A closed draft is not shown. */
export function ReportCard({ block }: { block: ReportBlock }) {
    const { t } = useTranslation();
    const { controller, shadowRoot } = useWidget();
    const { draft, status } = block;

    if (status === 'closed') {
        return null;
    }
    // After sending the card stays as it was, only the buttons are out of use so it cannot be sent twice.
    const locked = status === 'sending' || status === 'sent';

    return (
        <div className="flex items-start gap-2">
            <Avatar size="small" />
            <section
                aria-label={t('report.draft.heading')}
                className="max-w-[86%] min-w-0 rounded-[14px] rounded-tl-[5px] border border-line-2 bg-surface px-3 py-[9px] text-[0.875rem] leading-normal [overflow-wrap:anywhere]"
            >
                <h3 className="m-0 text-[0.8438rem] font-extrabold">{t('report.draft.heading')}</h3>
                <p className="m-0 mt-2 text-[0.75rem] font-semibold text-ink-2">
                    {t(`report.type.${draft.type}`)} · {t(`topic.${draft.topic}`)}
                </p>
                <p className="m-0 mt-1 font-semibold">{draft.title}</p>
                <p className="m-0 mt-0.5 text-[0.8125rem] leading-[1.4] whitespace-pre-line text-ink-2">{draft.description}</p>
                {draft.attachmentIds.length > 0 && <p className="m-0 mt-1 text-[0.7812rem] text-ink-2">{t('report.screenshots', { count: draft.attachmentIds.length })}</p>}

                {status === 'failed' && (
                    <p className="m-0 mt-2 text-neg-ink" role="alert">
                        {t('report.sentError')}
                    </p>
                )}
                <div className="mt-[9px] flex items-center gap-1">
                    <Chip tone="quiet" disabled={locked} onClick={() => controller.cancelReport()}>
                        {t('report.draft.discard')}
                    </Chip>
                    <Chip tone="quiet" disabled={locked} onClick={() => shadowRoot.querySelector<HTMLTextAreaElement>('textarea')?.focus()}>
                        {t('report.draft.edit')}
                    </Chip>
                    <Chip tone="pp" disabled={locked} icon={<ArrowUp aria-hidden="true" size={15} />} className="ml-auto" onClick={() => void controller.submitReport(block.id)}>
                        {t('report.draft.send')}
                    </Chip>
                </div>
            </section>
        </div>
    );
}
