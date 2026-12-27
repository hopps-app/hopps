import { ArrowUp, Loader2, Upload, X } from 'lucide-react';
import { useEffect, useRef, useState, type DragEvent, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { MAX_SCREENSHOTS, SCREENSHOT_TYPES, type ScreenshotError } from '../chat/chatController';
import { Chip } from './Chip';
import { useWidget, useWidgetState } from './WidgetContext';

/**
 * Replaces the text field while the person adds screenshots: drop, paste or pick the image. Each image shows a preview
 * with a button to remove it. Without images the way on is "without screenshot", with images "continue".
 */
export function DropZone() {
    const { t } = useTranslation();
    const { controller, shadowRoot } = useWidget();
    const screenshots = useWidgetState(s => s.screenshots);
    const [error, setError] = useState<ScreenshotError | null>(null);
    const [over, setOver] = useState(false);
    const rootRef = useRef<HTMLDivElement>(null);
    const inputRef = useRef<HTMLInputElement>(null);
    const uploading = screenshots.some(shot => shot.status === 'uploading');
    const full = screenshots.length >= MAX_SCREENSHOTS;
    // What the eye sees in the previews, as text for screen readers.
    const status = uploading ? t('report.screenshot.uploading') : screenshots.length > 0 ? t('report.screenshot.added', { count: screenshots.length }) : '';

    const add = async (files: File[]) => {
        setError(null);
        for (const file of files.slice(0, MAX_SCREENSHOTS)) {
            const failure = await controller.addScreenshot(file);
            if (failure) {
                setError(failure);
                break;
            }
        }
    };

    // An image from the clipboard counts wherever the focus is, as long as the drop zone is open.
    useEffect(() => {
        const onPaste = (event: ClipboardEvent) => {
            const files = Array.from(event.clipboardData?.files ?? []).filter(file => SCREENSHOT_TYPES.includes(file.type));
            if (files.length > 0) {
                event.preventDefault();
                void add(files);
            }
        };
        document.addEventListener('paste', onPaste);
        rootRef.current?.focus();
        return () => document.removeEventListener('paste', onPaste);
        // The handler only uses the controller, which does not change.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    const onDrop = (event: DragEvent<HTMLDivElement>) => {
        event.preventDefault();
        setOver(false);
        void add(Array.from(event.dataTransfer.files));
    };

    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        // Escape goes back to the text field and does not close the panel.
        if (event.key === 'Escape') {
            event.stopPropagation();
            controller.closeScreenshots();
            // The text field returns with the next render.
            setTimeout(() => shadowRoot.querySelector<HTMLTextAreaElement>('textarea')?.focus(), 0);
        }
    };

    return (
        <div ref={rootRef} tabIndex={-1} onKeyDown={onKeyDown} className="px-3.5 pt-3 pb-1.5 outline-none">
            <div className="rounded-xl border border-pp bg-surface p-2 ring-3 ring-pp-tint">
                <div
                    onDragOver={event => {
                        event.preventDefault();
                        setOver(true);
                    }}
                    onDragLeave={() => setOver(false)}
                    onDrop={onDrop}
                    className={`rounded-[10px] border border-dashed ${over ? 'border-pp bg-pp-tint' : 'border-pp/80 bg-surface-2'}`}
                >
                    <button
                        type="button"
                        disabled={full}
                        onClick={() => inputRef.current?.click()}
                        className="flex w-full cursor-pointer flex-col items-center gap-1.5 rounded-[10px] border-0 bg-transparent px-3 py-3.5 text-center text-ink focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none disabled:cursor-default disabled:opacity-50"
                    >
                        <Upload aria-hidden="true" size={20} className="text-pp-ink" />
                        <span className="text-[0.8125rem] font-bold">{t('report.screenshot.drop')}</span>
                    </button>
                    <input
                        ref={inputRef}
                        type="file"
                        hidden
                        multiple
                        accept={SCREENSHOT_TYPES.join(',')}
                        onChange={event => {
                            void add(Array.from(event.target.files ?? []));
                            event.target.value = '';
                        }}
                    />
                </div>

                <p role="status" className="sr-only">
                    {status}
                </p>

                {screenshots.length > 0 && (
                    <ul className="m-0 mt-2 flex list-none gap-2 p-0">
                        {screenshots.map((shot, index) => (
                            <li key={shot.key} className="relative size-11 flex-none">
                                <img src={shot.previewUrl} alt={t('report.screenshot.preview', { n: index + 1, total: screenshots.length })} className={`size-full rounded-lg border border-line-2 object-cover ${shot.status === 'uploading' ? 'opacity-50' : ''}`} />
                                {shot.status === 'uploading' ? (
                                    <Loader2 aria-hidden="true" size={14} className="hpl-busy absolute inset-0 m-auto text-pp-ink" />
                                ) : (
                                    <button
                                        type="button"
                                        aria-label={t('report.screenshot.remove')}
                                        onClick={() => void controller.removeScreenshot(shot.key)}
                                        className="absolute -top-1.5 -right-1.5 grid size-[18px] cursor-pointer before:absolute before:-inset-3.5 before:content-[''] place-items-center rounded-full border border-line-2 bg-surface p-0 text-ink-2 hover:text-ink focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none"
                                    >
                                        <X aria-hidden="true" size={10} />
                                    </button>
                                )}
                            </li>
                        ))}
                    </ul>
                )}

                {error && (
                    <p role="alert" className="m-0 mt-2 text-[0.7812rem] text-neg-ink">
                        {t(`report.screenshot.error.${error}`)}
                    </p>
                )}

                <div className="mt-2 flex items-center justify-between gap-2">
                    {screenshots.length === 0 ? (
                        <Chip tone="quiet" onClick={() => controller.finishScreenshots(t('report.screenshot.skipped'))}>
                            {t('report.screenshot.without')}
                        </Chip>
                    ) : (
                        <span />
                    )}
                    {screenshots.length > 0 && (
                        <Chip tone="pp" disabled={uploading} icon={<ArrowUp aria-hidden="true" size={15} />} onClick={() => controller.finishScreenshots(t('report.screenshot.attached'))}>
                            {t('report.screenshot.continue')}
                        </Chip>
                    )}
                </div>
            </div>
        </div>
    );
}
