import { X } from 'lucide-react';
import { useTranslation } from 'react-i18next';

/** The small bubble next to the launcher that points at Hoppler once per browser. */
export function Teaser({ onDismiss, onOpen }: { onDismiss: () => void; onOpen: () => void }) {
    const { t } = useTranslation();
    return (
        <div className="hpl-in fixed right-[calc(96px+env(safe-area-inset-right))] bottom-[calc(34px+env(safe-area-inset-bottom))] z-(--hpl-z) hidden items-center gap-2 rounded-[14px] rounded-br-[4px] border border-line bg-surface py-[9px] pr-3 pl-3.5 text-[13.5px] font-semibold text-ink shadow-widget md:flex">
            <button type="button" onClick={onOpen} className="cursor-pointer border-0 bg-transparent p-0 font-[inherit] text-[inherit] text-ink focus-visible:outline-none">
                {t('teaser.text')}
            </button>
            <button
                type="button"
                aria-label={t('teaser.dismiss')}
                onClick={onDismiss}
                className="grid cursor-pointer place-items-center rounded-md border-0 bg-transparent p-0.5 text-ink-2 hover:text-ink focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none"
            >
                <X aria-hidden="true" size={14} />
            </button>
        </div>
    );
}
