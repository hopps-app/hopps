import { ImageIcon, Upload } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { CARD } from '@/components/Organization/layout';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

/**
 * Vereinslogo card. Picking a file only stages it — the preview switches to the chosen file and the form becomes
 * dirty; the upload itself happens when the user saves.
 */
export function LogoCard({
    pendingFile,
    onFileSelected,
    version,
    disabled,
}: {
    pendingFile: File | null;
    onFileSelected: (file: File) => void;
    /** Bumped after a save so a replaced logo is re-fetched even though hasLogo stayed true. */
    version: number;
    disabled: boolean;
}) {
    const { t } = useTranslation();
    const organization = useStore((state) => state.organization);
    const inputRef = useRef<HTMLInputElement>(null);
    const [storedUrl, setStoredUrl] = useState<string | null>(null);

    const hasLogo = !!organization?.hasLogo;

    // A staged file is previewed straight from disk, so nothing is uploaded before the user saves.
    const pendingUrl = useMemo(() => (pendingFile ? URL.createObjectURL(pendingFile) : null), [pendingFile]);
    useEffect(() => {
        return () => {
            if (pendingUrl) URL.revokeObjectURL(pendingUrl);
        };
    }, [pendingUrl]);

    useEffect(() => {
        if (!hasLogo || pendingFile) return;

        let objectUrl: string | null = null;
        let cancelled = false;

        apiService.orgService
            .logoGET()
            .then((res) => {
                if (cancelled) return;
                objectUrl = URL.createObjectURL(res.data);
                setStoredUrl(objectUrl);
            })
            .catch(() => {
                // 404 = the key is on the organization but the object is gone; fall back to the placeholder.
                if (!cancelled) setStoredUrl(null);
            });

        return () => {
            cancelled = true;
            if (objectUrl) URL.revokeObjectURL(objectUrl);
            // Drop the revoked URL so a replaced logo isn't rendered from a dead object URL.
            setStoredUrl(null);
        };
    }, [hasLogo, pendingFile, version]);

    const previewUrl = pendingUrl ?? storedUrl;

    function handleChange(event: React.ChangeEvent<HTMLInputElement>) {
        const file = event.target.files?.[0];
        // Reset the input so picking the same file again still fires a change event.
        event.target.value = '';
        if (file) onFileSelected(file);
    }

    return (
        <section className={`${CARD} px-6 py-5 flex flex-wrap items-center gap-[18px]`}>
            <div className="w-[58px] h-[58px] rounded-[16px] bg-[#F3EAFB] text-[#7E3FB4] dark:bg-[#33204A] dark:text-[#C9A6E6] grid place-items-center flex-shrink-0 overflow-hidden">
                {previewUrl ? (
                    <img src={previewUrl} alt={t('organization.details.logo.alt')} className="w-full h-full object-contain" />
                ) : (
                    <ImageIcon size={26} aria-hidden="true" />
                )}
            </div>
            <div className="flex flex-col gap-1 min-w-0">
                <span className="text-[15px] font-extrabold tracking-[-0.01em] text-[#1B1B1F] dark:text-[#F2F2F5]">{t('organization.details.logo.title')}</span>
                <span className="text-[13.5px] text-[#6B6B76] dark:text-[#A0A0AC]">
                    {pendingFile ? t('organization.details.logo.pending', { name: pendingFile.name }) : t('organization.details.logo.note')}
                </span>
            </div>
            <div className="flex-1" />
            <input
                ref={inputRef}
                type="file"
                accept="image/png,image/jpeg,image/svg+xml,.png,.jpg,.jpeg,.svg"
                className="hidden"
                onChange={handleChange}
                aria-hidden="true"
                tabIndex={-1}
            />
            <button
                type="button"
                onClick={() => inputRef.current?.click()}
                disabled={disabled}
                className="inline-flex items-center gap-2 rounded-[var(--btn-radius)] border border-[#E0E0E6] bg-white px-4 py-2 text-[13.5px] font-bold text-[#1B1B1F] hover:border-[#9A9AA3] dark:border-[var(--border-strong)] dark:bg-[var(--surface-track)] dark:text-[#F2F2F5] dark:hover:border-[#5A5A66] transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
            >
                <Upload size={16} />
                {hasLogo || pendingFile ? t('organization.details.logo.replace') : t('organization.details.logo.upload')}
            </button>
        </section>
    );
}
