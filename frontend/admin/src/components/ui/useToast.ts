import { createContext, useContext } from 'react';

export type Notify = (message: string) => void;

export const ToastContext = createContext<Notify | null>(null);

/** `const notify = useToast(); notify('Saved')` shows a message. Only works below a `ToastProvider`. */
export function useToast(): Notify {
    const notify = useContext(ToastContext);
    if (!notify) throw new Error('useToast needs a ToastProvider');
    return notify;
}
