import { CategoryGroupExport } from '@hopps/api-client';
import { FileJson, FileUp } from 'lucide-react';
import { FC } from 'react';
import { useDropzone } from 'react-dropzone';
import { useTranslation } from 'react-i18next';

import { parseCategoryGroupFile } from './categoryValues';

import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { cn } from '@/lib/utils';

/** Same light purple tile as the icons of the receipt upload */
const ICON_TILE = 'bg-[var(--accent-surface)] dark:bg-[var(--accent-surface-strong)]';

type CategoryGroupFileDropProps = {
    /** The file read so far, if any */
    file: CategoryGroupExport | null;
    /** Whether the last dropped or chosen file could not be read */
    invalid: boolean;
    /** Called with the parsed file, or with null when it cannot be imported */
    onFile: (file: CategoryGroupExport | null) => void;
};

/**
 * Drop zone for the export file of a category group, used by the imports of an organization and of an association.
 * Shows the chosen file once there is one; dropping or choosing another one replaces it.
 */
const CategoryGroupFileDrop: FC<CategoryGroupFileDropProps> = ({ file, invalid, onFile }) => {
    const { t } = useTranslation();

    const readFile = async (selected: File | undefined) => {
        if (!selected) {
            return;
        }
        onFile(parseCategoryGroupFile(await selected.text()));
    };

    // Dropped or chosen, like the receipt upload. Anything that is not a single .json file is rejected right away.
    const { getRootProps, getInputProps, isDragActive } = useDropzone({
        accept: { 'application/json': ['.json'] },
        multiple: false,
        onDropAccepted: (files) => readFile(files[0]),
        onDropRejected: () => onFile(null),
    });

    return (
        <>
            {file ? (
                <div
                    {...getRootProps()}
                    className={cn(
                        'flex cursor-pointer items-center gap-3 rounded-[14px] border-2 border-dashed py-2.5 pl-3.5 pr-3 transition-all',
                        isDragActive
                            ? 'border-primary bg-[var(--accent-surface)]'
                            : 'border-border-soft hover:border-[var(--purple-300)] hover:bg-[var(--surface-sunken)]'
                    )}
                >
                    <input {...getInputProps()} aria-label={t('categoryGroups.import.chooseFile')} />
                    <span className={cn('flex h-[34px] w-[34px] flex-shrink-0 items-center justify-center rounded-[10px]', ICON_TILE)}>
                        <FileJson size={17} className="text-purple-700" />
                    </span>
                    <span className="min-w-0 flex-1">
                        {isDragActive ? (
                            <span className="block truncate text-[14px] font-bold text-foreground">{t('categoryGroups.import.dropzoneActive')}</span>
                        ) : (
                            <>
                                <span className="block truncate text-[14.5px] font-extrabold text-[var(--font-color)]">{file.name}</span>
                                <span className="block text-[13px] text-[var(--muted)]">
                                    {t('categoryGroups.card.valueCount', { count: file.values?.length ?? 0 })}
                                </span>
                            </>
                        )}
                    </span>
                    <BaseButton type="button" variant="tonal" size="sm" className="font-bold">
                        {t('categoryGroups.import.replaceFile')}
                    </BaseButton>
                </div>
            ) : (
                <div
                    {...getRootProps()}
                    className={cn(
                        'flex cursor-pointer flex-col items-center justify-center gap-3 rounded-[14px] border-2 border-dashed px-6 py-8 transition-all',
                        isDragActive
                            ? 'border-primary bg-[var(--accent-surface)]'
                            : 'border-border-soft hover:border-[var(--purple-300)] hover:bg-[var(--surface-sunken)]'
                    )}
                >
                    <input {...getInputProps()} aria-label={t('categoryGroups.import.chooseFile')} />
                    <div
                        className={cn(
                            'flex h-14 w-14 items-center justify-center rounded-full',
                            isDragActive ? 'bg-[var(--accent-surface-strong)]' : ICON_TILE
                        )}
                    >
                        <FileUp size={26} className="text-purple-700" />
                    </div>
                    <div className="text-center">
                        <p className="text-[15px] font-bold text-foreground">
                            {isDragActive ? t('categoryGroups.import.dropzoneActive') : t('categoryGroups.import.dropzone')}
                        </p>
                        <p className="mt-1 text-[13px] text-[var(--ink-faint)]">{t('categoryGroups.import.dropzoneHint')}</p>
                    </div>
                </div>
            )}

            {invalid && <p className="text-[13px] font-semibold text-[var(--negative)]">{t('categoryGroups.import.invalidFile')}</p>}
        </>
    );
};

export default CategoryGroupFileDrop;
