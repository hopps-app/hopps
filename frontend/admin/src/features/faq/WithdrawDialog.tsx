import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

import Button from '@/components/ui/Button';

type WithdrawDialogProps = {
    busy: boolean;
    onConfirm: () => void;
    onClose: () => void;
};

/** Asks before an entry is withdrawn. Shown above the drawer of the entry. */
export default function WithdrawDialog({ busy, onConfirm, onClose }: WithdrawDialogProps) {
    const { t } = useTranslation();

    useEffect(() => {
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && !busy && onClose();
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [onClose, busy]);

    return (
        <>
            <div className="scrim" style={{ zIndex: 170 }} onClick={() => !busy && onClose()} />
            <div className="modal p-6" style={{ zIndex: 180 }} role="alertdialog" aria-modal="true" aria-label={t('faq.drawer.withdrawDialog.title')}>
                <h2 className="text-[19px] font-extrabold text-ink">{t('faq.drawer.withdrawDialog.title')}</h2>
                <p className="mt-2 text-[14px] leading-relaxed text-ink-2">{t('faq.drawer.withdrawDialog.text')}</p>
                <div className="mt-6 flex items-center justify-end gap-2.5">
                    <Button variant="outline" className="px-4" disabled={busy} onClick={onClose}>
                        {t('common.cancel')}
                    </Button>
                    <Button variant="destructive" className="px-4" disabled={busy} onClick={onConfirm}>
                        {t('faq.drawer.withdraw')}
                    </Button>
                </div>
            </div>
        </>
    );
}
