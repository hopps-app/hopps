import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/Dialog';

/** Frame of the association dialogs, in the style of the member dialogs: icon tile, title, description, body. */
export function VerbandDialog({
    open,
    onClose,
    icon,
    title,
    description,
    children,
    className = 'max-w-[460px]',
}: {
    open: boolean;
    onClose: () => void;
    icon: ReactNode;
    title: string;
    description: string;
    children: ReactNode;
    className?: string;
}) {
    return (
        <Dialog open={open} onOpenChange={(isOpen) => !isOpen && onClose()}>
            <DialogContent
                className={`${className} gap-0 rounded-[18px] border-[#E9E9EE] p-0 dark:border-[var(--border-soft)] dark:bg-[var(--background-secondary)]`}
            >
                <DialogHeader className="flex-row items-center gap-[13px] space-y-0 px-6 pt-6 pr-14 text-left">
                    <div className="grid h-10 w-10 flex-shrink-0 place-items-center rounded-[12px] bg-[#F3EAFB] text-[#7E3FB4] dark:bg-[#33204A] dark:text-[#C9A6E6]">
                        {icon}
                    </div>
                    <div className="flex flex-col gap-[3px]">
                        <DialogTitle className="text-[17px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{title}</DialogTitle>
                        <DialogDescription className="text-[13.5px] text-[#6B6B76] dark:text-[#A0A0AC]">{description}</DialogDescription>
                    </div>
                </DialogHeader>
                {children}
            </DialogContent>
        </Dialog>
    );
}

/** Cancel and submit at the bottom of an association dialog. */
export function VerbandDialogFooter({ submitLabel, submitting, onCancel }: { submitLabel: string; submitting: boolean; onCancel: () => void }) {
    const { t } = useTranslation();
    return (
        <div className="flex justify-end gap-2.5 border-t border-[#E9E9EE] px-6 py-4 dark:border-[var(--border-soft)]">
            <button
                type="button"
                onClick={onCancel}
                disabled={submitting}
                className="inline-flex items-center rounded-[var(--btn-radius)] px-4 py-[9px] text-[13.5px] font-bold text-[#6B6B76] transition-colors hover:bg-[#F1F1F4] hover:text-[#1B1B1F] dark:text-[#A0A0AC] dark:hover:bg-[var(--surface-track)] dark:hover:text-[#F2F2F5] disabled:cursor-not-allowed disabled:opacity-50"
            >
                {t('common.cancel')}
            </button>
            <button
                type="submit"
                disabled={submitting}
                className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] bg-[#9955CC] px-5 py-[10px] text-[14px] font-bold text-white shadow-[0_1px_2px_rgba(120,60,180,0.25)] transition-colors hover:bg-[#7E3FB4] dark:shadow-none dark:hover:bg-[#AE73DC] disabled:cursor-not-allowed disabled:opacity-50"
            >
                {submitLabel}
            </button>
        </div>
    );
}

/** An error below the fields of an association dialog. */
export function VerbandDialogError({ message }: { message: string | null }) {
    if (!message) return null;
    return (
        <p role="alert" className="text-[13px] text-[var(--negative)]">
            {message}
        </p>
    );
}
