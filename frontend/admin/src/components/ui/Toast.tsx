import { Check, X } from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

import { ToastContext } from './useToast';
import type { Notify } from './useToast';

/** How long a message stays when nobody closes it. */
const SHOWN_MS = 5000;

/** Gives the app a way to tell the person that something worked: a message at the top that goes away by itself. */
export function ToastProvider({ children }: { children: ReactNode }) {
    const { t } = useTranslation();
    const [toast, setToast] = useState<{ id: number; message: string } | null>(null);
    const counter = useRef(0);

    const notify = useCallback<Notify>((message) => setToast({ id: ++counter.current, message }), []);

    useEffect(() => {
        if (!toast) return;
        const timer = setTimeout(() => setToast(null), SHOWN_MS);
        return () => clearTimeout(timer);
    }, [toast]);

    const value = useMemo(() => notify, [notify]);

    return (
        <ToastContext.Provider value={value}>
            {children}
            <div className="pointer-events-none fixed inset-x-0 top-6 z-[300] flex justify-center px-4">
                {toast && (
                    <div
                        key={toast.id}
                        role="status"
                        className="fade-up pointer-events-auto flex max-w-[480px] items-center gap-3 rounded-[12px] border border-line bg-surface py-3 pl-3.5 pr-2.5 shadow-lg"
                    >
                        <span className="grid h-7 w-7 shrink-0 place-items-center rounded-full bg-pos-bg text-pos-ink">
                            <Check size={15} strokeWidth={2.5} aria-hidden="true" />
                        </span>
                        <span className="text-[14px] font-semibold text-ink">{toast.message}</span>
                        <button
                            type="button"
                            className="grid h-7 w-7 shrink-0 place-items-center rounded-[8px] text-ink-3 transition-colors hover:bg-surface-3 hover:text-ink"
                            aria-label={t('common.close')}
                            onClick={() => setToast(null)}
                        >
                            <X size={15} aria-hidden="true" />
                        </button>
                    </div>
                )}
            </div>
        </ToastContext.Provider>
    );
}
