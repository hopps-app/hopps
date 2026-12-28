import { useMutation } from '@tanstack/react-query';
import { Sparkles } from 'lucide-react';
import { useTranslation } from 'react-i18next';

import { SectionCard } from '@/components/common/SectionCard';
import Switch from '@/components/ui/Switch';
import { useToast } from '@/hooks/use-toast';
import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

/**
 * Hoppler for the whole organization. Saved on its own as soon as the switch is flipped: it is not part of the form
 * with the organization details, which only owners may change.
 */
export function AssistantSection() {
    const { t } = useTranslation();
    const { toast } = useToast();
    const organization = useStore((state) => state.organization);
    const setOrganization = useStore((state) => state.setOrganization);
    const enabled = organization?.hopplerEnabled !== false;

    const save = useMutation({
        mutationFn: (hopplerEnabled: boolean) => apiService.orgService.assistant({ hopplerEnabled }),
        onSuccess: (updated) => setOrganization(updated),
        onError: () => toast({ title: t('organization.details.assistant.saveError'), variant: 'error' }),
    });

    return (
        <SectionCard
            icon={<Sparkles size={19} aria-hidden="true" />}
            title={t('organization.details.assistant.title')}
            note={t('organization.details.assistant.note')}
        >
            <div className="flex flex-col gap-0.5">
                <Switch
                    label={t('organization.details.assistant.label')}
                    checked={enabled}
                    onCheckedChange={(checked) => save.mutate(checked)}
                    disabled={save.isPending}
                    data-testid="hoppler-enabled"
                />
                <p className="pl-[46px] text-[13px] leading-snug text-[#6B6B76] dark:text-[#A0A0AC]">{t('organization.details.assistant.hint')}</p>
            </div>
        </SectionCard>
    );
}
