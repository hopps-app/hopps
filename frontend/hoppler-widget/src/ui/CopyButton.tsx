import { Check, Copy } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

/**
 * Copies a message to the clipboard. Sits under the bubble, shows on hover and keyboard focus of the message (always
 * on touch screens, which have no hover), and turns into a check mark for a moment afterwards.
 */
export function CopyButton({ text, align }: { text: string; align: 'start' | 'end' }) {
    const { t } = useTranslation();
    const [copied, setCopied] = useState(false);
    const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

    useEffect(() => () => clearTimeout(timer.current), []);

    const copy = async () => {
        try {
            await navigator.clipboard.writeText(text);
        } catch {
            // No clipboard permission, e.g. in an iframe: the old way still works from a click.
            const field = document.createElement('textarea');
            field.value = text;
            field.style.position = 'fixed';
            field.style.opacity = '0';
            document.body.appendChild(field);
            field.select();
            document.execCommand('copy');
            field.remove();
        }
        setCopied(true);
        clearTimeout(timer.current);
        timer.current = setTimeout(() => setCopied(false), 1600);
    };

    const label = copied ? t('message.copied') : t('message.copy');

    return (
        <div className={`flex h-6 ${align === 'end' ? 'justify-end' : 'justify-start'}`}>
            <button
                type="button"
                data-hoppler-copy=""
                aria-label={label}
                title={label}
                onClick={() => void copy()}
                className="grid size-6 cursor-pointer place-items-center rounded-md border-0 bg-transparent text-ink-2 opacity-0 transition-opacity group-focus-within:opacity-100 group-hover:opacity-100 hover:bg-surface-3 hover:text-ink focus-visible:opacity-100 focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none [@media(hover:none)]:opacity-100"
            >
                {copied ? <Check aria-hidden="true" size={14} /> : <Copy aria-hidden="true" size={14} />}
                <span role="status" className="sr-only">
                    {copied ? label : ''}
                </span>
            </button>
        </div>
    );
}
