import { currentYearPeriod, parsePeriod, type Period } from '../period';

import { usePersistedState } from '@/hooks/usePersistedState';

/** Storage key of the period on the bommel page. */
export const PERIOD_STORAGE_KEY = 'hopps.bommel.period';

/**
 * The period the amounts on the bommel page cover. The last choice (a year, all years or a free range) is kept in
 * localStorage, so it survives a reload and navigating away (issue #990). Without a saved choice, or with one that
 * cannot be read, it is the current year.
 */
export function usePeriod(): [Period, (period: Period) => void] {
    const [stored, setPeriod] = usePersistedState<Period>(PERIOD_STORAGE_KEY, currentYearPeriod());
    return [parsePeriod(stored), setPeriod];
}
