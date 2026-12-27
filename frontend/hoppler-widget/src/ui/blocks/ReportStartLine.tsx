import { useTranslation } from 'react-i18next';
import type { ReportStartBlock } from '../../chat/blocks';
import { useWidget, useWidgetState } from '../WidgetContext';

/**
 * A thin line with the kind of the report where it starts. While that report is still open, the line also offers to
 * stop it: the messages then go to Hoppler's normal answers again.
 */
export function ReportStartLine({ block }: { block: ReportStartBlock }) {
    const { t } = useTranslation();
    const { controller } = useWidget();
    const current = useWidgetState(s => s.mode !== null && [...s.blocks].reverse().find(b => b.kind === 'reportStart')?.id === block.id);

    return (
        <div role="separator" aria-label={t(`report.start.${block.mode}`)} className="flex items-center gap-2.5 py-1 text-[12px] font-semibold text-ink-2">
            <span aria-hidden="true" className="h-px flex-1 bg-line-2" />
            <span>{t(`report.start.${block.mode}`)}</span>
            {current && (
                <button
                    type="button"
                    onClick={() => controller.cancelReport()}
                    className="cursor-pointer border-0 bg-transparent p-0 text-[12px] font-semibold text-ink-2 underline hover:text-ink focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none"
                >
                    {t('report.mode.cancel')}
                </button>
            )}
            <span aria-hidden="true" className="h-px flex-1 bg-line-2" />
        </div>
    );
}
