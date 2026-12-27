import type { ReportStatus, ReportType } from './types';

/** Badge tone of a report type, matching the colors of the stripe in the list. */
export const TYPE_TONE: Record<ReportType, 'neg' | 'purple' | 'warn' | 'neutral'> = {
    BUG: 'neg',
    FEATURE: 'purple',
    COMPLAINT: 'warn',
    QUESTION: 'neutral',
};

/** The color of the stripe at the left edge of a report in the list. */
export const TYPE_STRIPE: Record<ReportType, string> = {
    BUG: 'var(--neg)',
    FEATURE: 'var(--pp)',
    COMPLAINT: 'var(--warn)',
    QUESTION: 'var(--ink-3)',
};

export const STATUS_TONE: Record<ReportStatus, 'purple' | 'warn' | 'pos'> = {
    NEW: 'purple',
    IN_PROGRESS: 'warn',
    DONE: 'pos',
};
