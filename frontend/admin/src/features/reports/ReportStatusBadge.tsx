import { useTranslation } from 'react-i18next';

import { STATUS_TONE } from './style';
import type { ReportStatus } from './types';

export default function ReportStatusBadge({ status }: { status: ReportStatus }) {
    const { t } = useTranslation();
    return <span className={`badge badge--${STATUS_TONE[status]}`}>{t(`reports.status.${status}`)}</span>;
}
