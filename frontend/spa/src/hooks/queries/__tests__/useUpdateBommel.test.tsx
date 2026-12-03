import { Bommel } from '@hopps/api-client';
import { QueryClientProvider } from '@tanstack/react-query';
import { act, renderHook } from '@testing-library/react';
import { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { useUpdateBommel } from '../useBommels';

import apiService from '@/services/ApiService';
import { createTestQueryClient } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            bommelPUT: vi.fn(),
        },
    },
}));

vi.mock('@/hooks/use-toast', () => ({
    useToast: () => ({ showError: vi.fn(), showSuccess: vi.fn() }),
}));

function wrapper({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={createTestQueryClient()}>{children}</QueryClientProvider>;
}

function lastPutBody() {
    const call = vi.mocked(apiService.orgService.bommelPUT).mock.calls.at(-1);
    expect(call).toBeDefined();
    return JSON.parse(JSON.stringify(call![1]));
}

describe('useUpdateBommel', () => {
    afterEach(() => {
        vi.clearAllMocks();
    });

    it('sends the current responsible person along with the new name', async () => {
        vi.mocked(apiService.orgService.bommelPUT).mockResolvedValue(new Bommel());
        const { result } = renderHook(() => useUpdateBommel(), { wrapper });

        await act(async () => {
            await result.current.mutateAsync({ id: 11, data: { name: 'Fußball Herren', responsibleMemberId: 8 } });
        });

        const body = lastPutBody();
        expect(body.name).toBe('Fußball Herren');
        expect(body.responsibleMember).toEqual({ id: 8 });
    });

    it('sends no responsible person when the bommel has none', async () => {
        vi.mocked(apiService.orgService.bommelPUT).mockResolvedValue(new Bommel());
        const { result } = renderHook(() => useUpdateBommel(), { wrapper });

        await act(async () => {
            await result.current.mutateAsync({ id: 12, data: { name: 'Handball', responsibleMemberId: undefined } });
        });

        expect(lastPutBody().responsibleMember).toBeUndefined();
    });
});
