import { act, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { PeriodField } from '../../components/PeriodField';
import { PERIOD_STORAGE_KEY, usePeriod } from '../usePeriod';

vi.mock('@/hooks/queries/useTransactions', () => ({ useTransactions: () => ({ data: [] }) }));

const thisYear = new Date().getFullYear();

/** The period field wired to the stored period, as on the bommel page. */
function Page() {
    const [period, setPeriod] = usePeriod();
    return <PeriodField period={period} onChange={setPeriod} />;
}

describe('usePeriod (issue #990)', () => {
    beforeEach(() => localStorage.clear());
    afterEach(() => localStorage.clear());

    it('starts on the current year when nothing was saved', () => {
        const { result } = renderHook(() => usePeriod());
        expect(result.current[0]).toEqual({ kind: 'year', year: thisYear });
    });

    it.each([
        ['all years', { kind: 'all' as const }],
        ['an earlier year', { kind: 'year' as const, year: 2023 }],
        ['a free range', { kind: 'custom' as const, startDate: '2025-07-01', endDate: '2026-06-30' }],
    ])('keeps %s after the page is closed and opened again', (_, choice) => {
        const first = renderHook(() => usePeriod());
        act(() => first.result.current[1](choice));
        first.unmount();

        const reopened = renderHook(() => usePeriod());
        expect(reopened.result.current[0]).toEqual(choice);
    });

    it('falls back to the current year when the saved value cannot be read', () => {
        localStorage.setItem(PERIOD_STORAGE_KEY, '{"kind":"custom","startDate":"2026-12-31","endDate":"2026-01-01"}');
        const { result } = renderHook(() => usePeriod());
        expect(result.current[0]).toEqual({ kind: 'year', year: thisYear });
    });

    it('restores a free range typed into the period field', () => {
        localStorage.setItem(PERIOD_STORAGE_KEY, JSON.stringify({ kind: 'custom', startDate: '2025-07-01', endDate: '2026-06-30' }));
        const first = render(<Page />);
        const [from, to] = first.container.querySelectorAll<HTMLInputElement>('input[type="date"]');
        fireEvent.change(from, { target: { value: '2024-07-01' } });
        fireEvent.change(to, { target: { value: '2025-06-30' } });
        first.unmount();

        const reopened = render(<Page />);
        const [fromAgain, toAgain] = reopened.container.querySelectorAll<HTMLInputElement>('input[type="date"]');
        expect(fromAgain.value).toBe('2024-07-01');
        expect(toAgain.value).toBe('2025-06-30');
    });

    it('shows "all years" in the period field after reopening', () => {
        localStorage.setItem(PERIOD_STORAGE_KEY, JSON.stringify({ kind: 'all' }));
        render(<Page />);
        expect(screen.getByRole('combobox')).toHaveTextContent('All years');
    });
});
