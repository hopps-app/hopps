import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

import Button from '@/components/ui/Button';

type DialogProps = {
    title: string;
    /** Explains what the action does, below the title. */
    text?: string;
    busy: boolean;
    /** Shown next to the buttons when the action failed. */
    error: string | null;
    submitLabel: string;
    canSubmit: boolean;
    onSubmit: () => void;
    onClose: () => void;
    children: React.ReactNode;
};

/** A modal form of the associations feature: title, fields, an error line, cancel and submit. Escape closes it. */
export default function Dialog({ title, text, busy, error, submitLabel, canSubmit, onSubmit, onClose, children }: DialogProps) {
    const { t } = useTranslation();

    useEffect(() => {
        const onKey = (e: KeyboardEvent) => e.key === 'Escape' && !busy && onClose();
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [onClose, busy]);

    return (
        <>
            <div className="scrim" onClick={() => !busy && onClose()} />
            <div className="modal p-6" role="dialog" aria-modal="true" aria-label={title}>
                <form
                    onSubmit={(e) => {
                        e.preventDefault();
                        if (canSubmit && !busy) onSubmit();
                    }}
                >
                    <h2 className="text-[19px] font-extrabold text-ink">{title}</h2>
                    {text && <p className="text-[14px] text-ink-2 mt-2 leading-relaxed">{text}</p>}
                    <div className="flex flex-col gap-4 mt-5">{children}</div>
                    {error && <p className="text-[13px] text-neg-ink mt-4">{error}</p>}
                    <div className="flex items-center justify-end gap-2.5 mt-6">
                        <Button type="button" variant="outline" className="px-4" disabled={busy} onClick={onClose}>
                            {t('common.cancel')}
                        </Button>
                        <Button type="submit" className="px-4" disabled={!canSubmit || busy}>
                            {submitLabel}
                        </Button>
                    </div>
                </form>
            </div>
        </>
    );
}

/** A labelled form field. */
export function Field({ label, hint, children }: { label: string; hint?: string; children: React.ReactNode }) {
    return (
        <label className="block">
            <span className="block text-[13px] font-semibold text-ink mb-1.5">{label}</span>
            {children}
            {hint && <span className="block text-[12px] text-ink-2 mt-1.5">{hint}</span>}
        </label>
    );
}
