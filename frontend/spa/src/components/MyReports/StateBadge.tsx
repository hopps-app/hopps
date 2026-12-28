import type { Hoppler } from '@hopps/api-client';
import { useTranslation } from 'react-i18next';

import { Badge, type BadgeTone } from '@/components/Transactions/StatusBadge';

type ReportState = 'NEW' | 'IN_PROGRESS' | 'DONE' | 'ANSWERED';

const STATE_TONE: Record<ReportState, BadgeTone> = { NEW: 'info', IN_PROGRESS: 'purple', DONE: 'pos', ANSWERED: 'pos' };

/** What the person sees as the state: a question the team answered counts as answered, whatever its status. */
export function StateBadge({ status, answered }: { status: Hoppler.ReportStatus; answered: boolean }) {
    const { t } = useTranslation();
    const state: ReportState = answered ? 'ANSWERED' : status;
    return <Badge tone={STATE_TONE[state]}>{t(`myReports.status.${state}`)}</Badge>;
}
