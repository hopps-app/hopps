import { CategoryGroupExport, ExtensionRule, VerbandCategoryGroupImportRequest, VerbandCategoryGroupResponse } from '@hopps/api-client';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { DEFAULT_RULE, EXTENSION_RULES, ReopenImpact, reopenImpact, verbandPresetErrorKey } from './verbandPresets';

import CategoryGroupFileDrop from '@/components/CategoryGroups/CategoryGroupFileDrop';
import Button from '@/components/ui/Button';
import { ConfirmDialog } from '@/components/ui/ConfirmDialog';
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from '@/components/ui/Dialog';
import Select from '@/components/ui/Select';
import { useImportVerbandPreset } from '@/hooks/queries/useVerband';
import { useToast } from '@/hooks/use-toast';

type VerbandPresetImportDialogProps = {
    slug: string;
    open: boolean;
    /** The presets that apply to the association, to tell whether the file extends one of them */
    groups: VerbandCategoryGroupResponse[];
    onClose: () => void;
};

/**
 * Imports the export file of a category group into an association. A new preset needs its extension rule and is
 * copied into every organization below. A file from a preset that applies here (also exported from an organization's
 * copy) extends that preset instead, so nothing has to be chosen then.
 */
export function VerbandPresetImportDialog({ slug, open, groups, onClose }: VerbandPresetImportDialogProps) {
    const { t } = useTranslation();
    const { showSuccess, showError } = useToast();
    const importMutation = useImportVerbandPreset(slug);

    const [file, setFile] = useState<CategoryGroupExport | null>(null);
    const [invalid, setInvalid] = useState(false);
    const [rule, setRule] = useState<ExtensionRule>(DEFAULT_RULE);
    const [reopen, setReopen] = useState<ReopenImpact | null>(null);

    useEffect(() => {
        if (open) {
            setFile(null);
            setInvalid(false);
            setRule(DEFAULT_RULE);
            setReopen(null);
        }
    }, [open]);

    const existing = file?.sourceKey ? groups.find((g) => g.sourceKey === file.sourceKey) : undefined;
    const canImport = file != null && !importMutation.isPending;

    const doImport = async (confirmReopen: boolean) => {
        if (!file) {
            return;
        }
        try {
            const result = await importMutation.mutateAsync(new VerbandCategoryGroupImportRequest({ file, extensionRule: rule, confirmReopen }));
            showSuccess(result.created ? t('verband.presets.import.created') : t('categoryGroups.import.extended', { count: result.addedValues ?? 0 }));
            onClose();
        } catch (error) {
            // Nothing was saved: the server asks first when confirmed transactions would become drafts
            const impact = confirmReopen ? undefined : reopenImpact(error);
            if (impact) {
                setReopen(impact);
            } else {
                showError(t(verbandPresetErrorKey(error)));
            }
        }
    };

    return (
        <>
            <Dialog open={open} onOpenChange={(isOpen) => !isOpen && onClose()}>
                <DialogContent className="max-h-[86vh] max-w-[520px] gap-0 overflow-y-auto rounded-[20px] border-none px-7 py-[26px] shadow-[var(--shadow-lg)]">
                    <DialogHeader className="pr-10">
                        <DialogTitle className="text-[21px] font-extrabold leading-tight">{t('verband.presets.import.title')}</DialogTitle>
                        <DialogDescription className="text-sm text-[var(--muted)]">{t('verband.presets.import.subtitle')}</DialogDescription>
                    </DialogHeader>

                    <div className="mt-5 flex flex-col gap-4">
                        <CategoryGroupFileDrop
                            file={file}
                            invalid={invalid}
                            onFile={(parsed) => {
                                setFile(parsed);
                                setInvalid(parsed == null);
                            }}
                        />

                        {file && existing && (
                            <p className="text-[13.5px] text-[var(--muted)]">{t('categoryGroups.import.extendsExisting', { group: existing.name ?? '' })}</p>
                        )}

                        {file && !existing && (
                            <Select
                                label={t('categoryGroups.preset.rule')}
                                value={rule}
                                onValueChanged={(next) => setRule(next as ExtensionRule)}
                                items={EXTENSION_RULES.map((option) => ({
                                    value: option,
                                    label: t(`categoryGroups.preset.rules.${option}`),
                                    description: t(`verband.presets.ruleHints.${option}`),
                                }))}
                            />
                        )}
                    </div>

                    <div className="mt-6 flex justify-end gap-2.5">
                        <Button variant="outline" size="sm" className="h-10" onClick={onClose}>
                            {t('common.cancel')}
                        </Button>
                        <Button size="sm" className="h-10" disabled={!canImport} onClick={() => doImport(false)}>
                            {t('categoryGroups.import.submit')}
                        </Button>
                    </div>
                </DialogContent>
            </Dialog>

            <ConfirmDialog
                open={reopen != null}
                onOpenChange={(isOpen) => !isOpen && setReopen(null)}
                title={t('verband.presets.reopen.title')}
                description={t('verband.presets.reopen.description', {
                    count: reopen?.affectedCount ?? 0,
                    organizations: t('verband.presets.reopen.organizations', { count: reopen?.organizationCount ?? 0 }),
                    group: file?.name?.trim() ?? '',
                })}
                confirmLabel={t('verband.presets.reopen.confirm')}
                onConfirm={() => {
                    setReopen(null);
                    void doImport(true);
                }}
            />
        </>
    );
}

export default VerbandPresetImportDialog;
