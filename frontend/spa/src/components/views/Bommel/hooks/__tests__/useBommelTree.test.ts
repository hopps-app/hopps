import { Bommel, Organization, TreeSearchBommel } from '@hopps/api-client';
import { act, renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { useBommelTree } from '../useBommelTree';

import apiService from '@/services/ApiService';
import { useStore } from '@/store/store';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            bommelsAll: vi.fn(),
            root: vi.fn(),
            bommelPUT: vi.fn(),
        },
    },
}));

vi.mock('@/hooks/use-toast', () => ({
    useToast: () => ({ showError: vi.fn(), showSuccess: vi.fn() }),
}));

const ROOT = 10;
const FUSSBALL = 11;
const HANDBALL = 12;
const OWNER = 7;
const TRAINER = 8;

function treeSearchBommel(data: object): TreeSearchBommel {
    return TreeSearchBommel.fromJS({ bommel: data });
}

const BOMMELS = [
    treeSearchBommel({ id: ROOT, name: 'root', emoji: 'house', responsibleMember: { id: OWNER, firstName: 'Olga', lastName: 'Owner' } }),
    treeSearchBommel({
        id: FUSSBALL,
        name: 'Fußball',
        emoji: 'soccer',
        parent: { id: ROOT },
        responsibleMember: { id: TRAINER, firstName: 'Tina', lastName: 'Trainer' },
    }),
    treeSearchBommel({ id: HANDBALL, name: 'Handball', emoji: 'handball', parent: { id: ROOT } }),
];

/** The JSON body of the last PUT of the given bommel, as it goes over the wire. */
function lastPutBody(bommelId: number) {
    const call = vi
        .mocked(apiService.orgService.bommelPUT)
        .mock.calls.filter(([id]) => id === bommelId)
        .at(-1);
    expect(call).toBeDefined();
    return JSON.parse(JSON.stringify(call![1]));
}

async function renderLoadedTree() {
    const { result } = renderHook(() => useBommelTree());
    await waitFor(() => expect(result.current.tree).toHaveLength(BOMMELS.length));
    return result;
}

describe('useBommelTree', () => {
    beforeEach(() => {
        vi.mocked(apiService.orgService.bommelsAll).mockResolvedValue(BOMMELS);
        vi.mocked(apiService.orgService.root).mockResolvedValue(Bommel.fromJS({ id: ROOT }));
        vi.mocked(apiService.orgService.bommelPUT).mockResolvedValue(new Bommel());
        useStore.setState({ organization: new Organization({ id: 1, name: 'Grünes Herz e.V.' } as Organization) });
    });

    afterEach(() => {
        vi.clearAllMocks();
        useStore.setState({ organization: null });
    });

    it('keeps the responsible person when a bommel is renamed', async () => {
        const result = await renderLoadedTree();
        const fussball = result.current.tree.find((node) => node.id === FUSSBALL)!;

        await act(async () => {
            await result.current.updateTreeNode({ ...fussball, text: 'Fußball Herren' });
        });

        const body = lastPutBody(FUSSBALL);
        expect(body.name).toBe('Fußball Herren');
        expect(body.responsibleMember?.id).toBe(TRAINER);
    });

    it('keeps the owner as responsible person when the root emoji changes', async () => {
        const result = await renderLoadedTree();
        const root = result.current.tree.find((node) => node.id === ROOT)!;

        await act(async () => {
            await result.current.updateTreeNode({ ...root, data: { ...root.data, emoji: 'star2' } });
        });

        const body = lastPutBody(ROOT);
        expect(body.emoji).toBe('star2');
        expect(body.responsibleMember?.id).toBe(OWNER);
    });

    it('sends no responsible person for a bommel without one', async () => {
        const result = await renderLoadedTree();
        const handball = result.current.tree.find((node) => node.id === HANDBALL)!;

        await act(async () => {
            await result.current.updateTreeNode({ ...handball, text: 'Handball Damen' });
        });

        expect(lastPutBody(HANDBALL).responsibleMember).toBeUndefined();
    });
});
