import { useTranslation } from 'react-i18next';
import type { NoticeBlock } from '../../chat/blocks';
import { Avatar } from '../Avatar';

/** The text of each notice, as a key of the locale files. */
const TEXTS = { reportSent: 'report.sent', questionForwarded: 'forward.sent', questionForwardedVisitor: 'forward.sentVisitor' } as const;

/** A short, neutral message of Hoppler: just the fact, e.g. that the report was passed on. */
export function NoticeBubble({ block }: { block: NoticeBlock }) {
    const { t } = useTranslation();

    return (
        <div className="flex items-start gap-2">
            <Avatar size="small" />
            <div className="max-w-[86%] min-w-0 rounded-[14px] rounded-tl-[5px] bg-surface-2 px-3 py-[9px] text-[0.875rem] leading-normal">
                <span className="sr-only">{t('message.from.hoppler')}: </span>
                {t(TEXTS[block.notice])}
            </div>
        </div>
    );
}
