import { ReportType, SubmitReportRequest, Topic } from '@hopps/api-client';
import { useQueryClient } from '@tanstack/react-query';
import { Send } from 'lucide-react';
import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { myReportKeys } from '@/hooks/queries/useMyReports';
import { ScreenshotPicker, type Screenshot } from '@/components/MyReports/ScreenshotPicker';
import { Eyebrow } from '@/components/Transactions/Eyebrow';
import { FONT } from '@/components/Transactions/layout';
import { CloseButton } from '@/components/ui/CloseButton';
import { Label } from '@/components/ui/Label';
import Select from '@/components/ui/Select';
import TextField from '@/components/ui/TextField';
import { BaseButton } from '@/components/ui/shadecn/BaseButton';
import { BaseTextarea } from '@/components/ui/shadecn/BaseTextarea';
import { useToast } from '@/hooks/use-toast';
import { closeReportDrawer, useReportDrawerOpen } from '@/lib/hopplerHost';
import { cn } from '@/lib/utils';
import apiService from '@/services/ApiService';

const TYPES = ['BUG', 'FEATURE', 'COMPLAINT'] as const;
const TOPICS = ['RECEIPTS', 'TRANSACTIONS', 'BANK_ACCOUNTS', 'CATEGORIES', 'BOMMEL', 'MEMBERS', 'LOGIN', 'REPORTS', 'SETUP', 'OTHER'] as const;
const TITLE_MAX = 140;
const SCREENSHOTS_MAX = 3;
const SCREENSHOT_BYTES_MAX = 5 * 1024 * 1024;
const DESCRIPTION_MAX = 5000;

/**
 * The plain report form in a drawer, for when the assistant cannot answer: type, topic, title and description. The
 * widget opens it instead of its own form, and the help button opens it while the assistant does not answer.
 */
export function CreateReportDrawer() {
    const { t } = useTranslation();
    const { toast } = useToast();
    const queryClient = useQueryClient();
    const open = useReportDrawerOpen();
    const [type, setType] = useState<string>('BUG');
    const [topic, setTopic] = useState<string>('OTHER');
    // `null` until the person writes a title of their own; until then the field shows the suggestion.
    const [ownTitle, setOwnTitle] = useState<string | null>(null);
    const [description, setDescription] = useState('');
    const [sending, setSending] = useState(false);
    const [screenshots, setScreenshots] = useState<Screenshot[]>([]);
    const uploading = screenshots.some((shot) => !shot.id);
    // Without a title of their own the report is named after its type and topic, e.g. "Bug: Receipts".
    const suggestedTitle = `${t(`myReports.type.${type}`)}: ${t(`myReports.topic.${topic}`)}`;
    const title = ownTitle ?? suggestedTitle;
    const valid = description.trim().length > 0 && !uploading;

    useEffect(() => {
        if (!open) {
            return;
        }
        const onKey = (event: KeyboardEvent) => {
            if (event.key === 'Escape') closeReportDrawer();
        };
        window.addEventListener('keydown', onKey);
        return () => window.removeEventListener('keydown', onKey);
    }, [open]);

    const addScreenshots = async (files: File[]) => {
        let held = screenshots.length;
        for (const file of files) {
            if (held >= SCREENSHOTS_MAX) {
                toast({ title: t('myReports.create.screenshotErrors.limit'), variant: 'error' });
                break;
            }
            if (file.size > SCREENSHOT_BYTES_MAX) {
                toast({ title: t('myReports.create.screenshotErrors.size'), variant: 'error' });
                continue;
            }
            held += 1;
            const shot: Screenshot = { key: crypto.randomUUID(), previewUrl: URL.createObjectURL(file) };
            setScreenshots((current) => [...current, shot]);
            try {
                const created = await apiService.orgService.uploadReportAttachment({ data: file, fileName: file.name });
                setScreenshots((current) => current.map((s) => (s.key === shot.key ? { ...s, id: created.id } : s)));
            } catch {
                held -= 1;
                URL.revokeObjectURL(shot.previewUrl);
                setScreenshots((current) => current.filter((s) => s.key !== shot.key));
                toast({ title: t('myReports.create.screenshotErrors.failed'), variant: 'error' });
            }
        }
    };

    const removeScreenshot = (shot: Screenshot) => {
        setScreenshots((current) => current.filter((s) => s.key !== shot.key));
        URL.revokeObjectURL(shot.previewUrl);
        if (shot.id) {
            // The service removes screenshots that no report took after a day, so a failure here does no harm.
            void apiService.orgService.deleteReportAttachment(shot.id).catch(() => undefined);
        }
    };

    const onDrop = (accepted: File[], rejected: number) => {
        if (rejected > 0) {
            toast({ title: t('myReports.create.screenshotErrors.type'), variant: 'error' });
        }
        void addScreenshots(accepted);
    };

    const submit = async () => {
        if (!valid || sending) {
            return;
        }
        setSending(true);
        try {
            await apiService.orgService.submitReport(
                new SubmitReportRequest({
                    type: type as ReportType,
                    topic: topic as Topic,
                    title: title.trim() || suggestedTitle,
                    description: description.trim(),
                    clientMeta: { route: location.pathname },
                    attachmentIds: screenshots.map((shot) => shot.id!),
                })
            );
            toast({ title: t('myReports.create.sent'), variant: 'success' });
            await queryClient.invalidateQueries({ queryKey: myReportKeys.all });
            setOwnTitle(null);
            setDescription('');
            screenshots.forEach((shot) => URL.revokeObjectURL(shot.previewUrl));
            setScreenshots([]);
            closeReportDrawer();
        } catch {
            // The text stays so the person can try again.
            toast({ title: t('myReports.create.error'), variant: 'error' });
        } finally {
            setSending(false);
        }
    };

    return (
        <>
            <div
                className={cn(
                    'fixed inset-0 z-40 bg-[rgba(18,17,24,0.42)] backdrop-blur-[2px] transition-opacity duration-300',
                    open ? 'opacity-100' : 'pointer-events-none opacity-0'
                )}
                onClick={closeReportDrawer}
            />
            <div
                role="dialog"
                aria-modal="true"
                aria-label={t('myReports.create.title')}
                aria-hidden={!open}
                className={cn(
                    'fixed top-0 right-0 z-50 flex h-full flex-col transition-transform duration-300 ease-out',
                    open ? 'translate-x-0' : 'translate-x-full'
                )}
                style={{ width: 'var(--drawer-w)', maxWidth: '94vw', background: 'var(--drawer-bg)', boxShadow: 'var(--shadow-lg)', fontFamily: FONT }}
            >
                <div className="border-b border-border-soft px-6 py-5">
                    <div className="flex items-center justify-between">
                        <Eyebrow>{t('myReports.create.title')}</Eyebrow>
                        <CloseButton onClick={closeReportDrawer} className="border-0 bg-background hover:bg-hover-effect" />
                    </div>
                    <p className="m-0 -mt-1 pr-10 text-[12.5px] leading-snug text-muted-foreground">{t('myReports.create.intro')}</p>
                </div>

                <div className="flex flex-1 flex-col gap-4 overflow-y-auto p-6">
                    <Select
                        label={t('myReports.columns.type')}
                        value={type}
                        onValueChanged={setType}
                        items={TYPES.map((value) => ({ value, label: t(`myReports.type.${value}`) }))}
                    />
                    <Select
                        label={t('myReports.create.topic')}
                        value={topic}
                        onValueChanged={setTopic}
                        openDownwards
                        items={TOPICS.map((value) => ({ value, label: t(`myReports.topic.${value}`) }))}
                    />
                    <TextField label={t('myReports.create.reportTitle')} value={title} maxLength={TITLE_MAX} onValueChange={setOwnTitle} />
                    <div className="flex flex-col gap-2">
                        <Label htmlFor="new-report-description">{t('myReports.description')}</Label>
                        <BaseTextarea
                            id="new-report-description"
                            rows={4}
                            placeholder={t('myReports.create.descriptionPlaceholder')}
                            maxLength={DESCRIPTION_MAX}
                            value={description}
                            onChange={(event) => setDescription(event.target.value)}
                        />
                    </div>
                    <ScreenshotPicker screenshots={screenshots} max={SCREENSHOTS_MAX} onAdd={onDrop} onRemove={removeScreenshot} />
                </div>

                <div className="flex justify-end gap-2 border-t border-border-soft px-6 py-4">
                    <BaseButton variant="outline" onClick={closeReportDrawer}>
                        {t('common.cancel')}
                    </BaseButton>
                    <BaseButton disabled={!valid || sending} onClick={() => void submit()}>
                        <Send size={16} aria-hidden="true" className="mr-2" />
                        {t('myReports.create.send')}
                    </BaseButton>
                </div>
            </div>
        </>
    );
}
