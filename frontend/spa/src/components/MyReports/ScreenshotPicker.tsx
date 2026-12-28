import { Loader2, Upload, X } from 'lucide-react';
import { useDropzone } from 'react-dropzone';
import { useTranslation } from 'react-i18next';

import { Label } from '@/components/ui/Label';
import { cn } from '@/lib/utils';

export interface Screenshot {
    key: string;
    previewUrl: string;
    /** Set once the upload is done. */
    id?: string;
}

const ACCEPT = { 'image/png': ['.png'], 'image/jpeg': ['.jpg', '.jpeg'], 'image/webp': ['.webp'] };

interface ScreenshotPickerProps {
    screenshots: Screenshot[];
    max: number;
    onAdd: (accepted: File[], rejected: number) => void;
    onRemove: (shot: Screenshot) => void;
}

/** A full-width drop field while there is room for more screenshots, and a tile with a preview for each one added. */
export function ScreenshotPicker({ screenshots, max, onAdd, onRemove }: ScreenshotPickerProps) {
    const { t } = useTranslation();
    const full = screenshots.length >= max;
    const { getRootProps, getInputProps, isDragActive } = useDropzone({
        accept: ACCEPT,
        disabled: full,
        onDrop: (accepted, rejected) => onAdd(accepted, rejected.length),
    });

    return (
        <div className="flex flex-col gap-2">
            <Label>{t('myReports.create.screenshots')}</Label>
            {!full && (
                <div
                    {...getRootProps()}
                    className={cn(
                        'flex h-24 w-full cursor-pointer items-center justify-center gap-2.5 rounded-xl border-2 border-dashed bg-white text-sm font-medium transition-colors dark:bg-[var(--purple-50)]',
                        isDragActive
                            ? 'border-primary bg-primary/5 text-primary'
                            : 'border-gray-200 text-muted-foreground hover:border-primary/40 hover:text-primary dark:border-gray-700'
                    )}
                >
                    <input {...getInputProps()} aria-label={t('myReports.create.screenshotsChoose')} />
                    <Upload size={18} aria-hidden="true" />
                    {t('myReports.create.screenshotsAdd')}
                </div>
            )}
            {screenshots.length > 0 && (
                <ul className="m-0 grid list-none grid-cols-3 gap-2 p-0">
                    {screenshots.map((shot, index) => (
                        <li key={shot.key} className="relative aspect-[4/3] overflow-hidden rounded-xl border border-border-soft bg-muted">
                            <img src={shot.previewUrl} alt={t('myReports.create.screenshotAlt', { n: index + 1 })} className="h-full w-full object-cover" />
                            {shot.id ? (
                                <button
                                    type="button"
                                    aria-label={t('myReports.create.screenshotRemove')}
                                    onClick={() => onRemove(shot)}
                                    className="absolute right-1.5 top-1.5 grid h-6 w-6 place-items-center rounded-full bg-background/90 text-muted-foreground shadow-sm transition-colors hover:text-foreground"
                                >
                                    <X size={14} aria-hidden="true" />
                                </button>
                            ) : (
                                <span className="absolute inset-0 grid place-items-center bg-background/60">
                                    <Loader2 className="h-5 w-5 animate-spin text-primary" aria-hidden="true" />
                                </span>
                            )}
                        </li>
                    ))}
                </ul>
            )}
        </div>
    );
}
