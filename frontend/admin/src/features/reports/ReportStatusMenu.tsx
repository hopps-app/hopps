import { Check, ChevronDown } from 'lucide-react';
import { useTranslation } from 'react-i18next';

import { STATUS_TONE } from './style';
import { REPORT_STATUSES, type ReportStatus } from './types';

import DropdownMenu from '@/components/ui/DropdownMenu';

type ReportStatusMenuProps = {
    status: ReportStatus;
    /** The title of the report, for the screen reader. */
    reportTitle: string;
    disabled?: boolean;
    onChange: (status: ReportStatus) => void;
};

/** The status of a report as a button that opens the three statuses. */
export default function ReportStatusMenu({ status, reportTitle, disabled, onChange }: ReportStatusMenuProps) {
    const { t } = useTranslation();

    const items = REPORT_STATUSES.map((candidate) => ({
        title: t(`reports.status.${candidate}`),
        icon: candidate === status ? <Check size={15} /> : <span className="inline-block w-[15px]" />,
        onClick: () => candidate !== status && onChange(candidate),
    }));

    return (
        <DropdownMenu items={items} align="end">
            <button
                type="button"
                disabled={disabled}
                aria-label={t('reports.statusOf', { title: reportTitle })}
                className={`badge badge--${STATUS_TONE[status]} gap-1.5 pl-3 pr-2.5 py-[7px] text-[13px] cursor-pointer disabled:opacity-60 disabled:cursor-default`}
            >
                {t(`reports.status.${status}`)}
                <ChevronDown size={14} aria-hidden="true" />
            </button>
        </DropdownMenu>
    );
}
