import { useEffect, useState } from 'react';

import { fetchReportCounts } from './api';
import type { ReportCounts } from './types';

/** How often the counts are asked again, besides when the window gets the focus. */
const REFRESH_MS = 60_000;

/** What waits for the team, kept current: refreshed every minute and when the person comes back to the window. */
export function useReportCounts(enabled: boolean): ReportCounts | null {
    const [counts, setCounts] = useState<ReportCounts | null>(null);

    useEffect(() => {
        if (!enabled) return;
        let cancelled = false;
        const load = () =>
            fetchReportCounts()
                .then((loaded) => !cancelled && setCounts(loaded))
                .catch((e) => console.error('Failed to load the report counts:', e));
        load();
        const timer = setInterval(load, REFRESH_MS);
        window.addEventListener('focus', load);
        return () => {
            cancelled = true;
            clearInterval(timer);
            window.removeEventListener('focus', load);
        };
    }, [enabled]);

    return counts;
}
