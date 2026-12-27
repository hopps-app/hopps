import { useTranslation } from 'react-i18next';
import type { UserBlock } from '../../chat/blocks';
import { CopyButton } from '../CopyButton';

export function UserBubble({ block }: { block: UserBlock }) {
    const { t } = useTranslation();
    return (
        <div data-hoppler-user="" className="group flex justify-end">
            <div className="max-w-[86%] min-w-0">
                <div className="rounded-[14px] rounded-tr-[5px] bg-pp px-3 py-[9px] text-[0.875rem] leading-normal font-medium [overflow-wrap:anywhere] whitespace-pre-wrap text-on-pp">
                    <span className="sr-only">{t('message.from.person')}: </span>
                    {block.text}
                </div>
                <CopyButton text={block.text} align="end" />
            </div>
        </div>
    );
}
