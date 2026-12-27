import { Bommel, Organization } from '@hopps/api-client';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { cacheBommelChoice, getCachedBommelId, getLastBommelId } from '../InvoiceUploadFormBommelSelector';

import { useBommelsStore } from '@/store/bommels/bommelsStore';
import { useStore } from '@/store/store';

function actIn(id: number, slug: string) {
    useStore.setState({ organization: { id, slug } as Organization });
}

function loadTree(organizationId: number, bommelIds: number[]) {
    useBommelsStore.setState({
        organizationId,
        isLoading: false,
        allBommels: bommelIds.map((id) => ({ id, name: `Bommel ${id}` }) as Bommel),
    });
}

describe('remembered bommel choice', () => {
    beforeEach(() => {
        actIn(1, 'gruenes-herz-ev');
    });

    afterEach(() => {
        localStorage.clear();
        useStore.setState({ organization: null });
        useBommelsStore.setState({ organizationId: null, allBommels: [], isLoading: false });
    });

    it('returns the last pick of the current organization', () => {
        cacheBommelChoice(17);
        expect(getCachedBommelId()).toBe(17);
        expect(getLastBommelId()).toBe(17);
    });

    it('does not carry a pick over into another organization', () => {
        cacheBommelChoice(17);

        actIn(2, 'buehnefrei-ev');
        expect(getCachedBommelId()).toBeUndefined();
        expect(getLastBommelId()).toBeNull();

        cacheBommelChoice(42);
        actIn(1, 'gruenes-herz-ev');
        expect(getLastBommelId()).toBe(17);
    });

    it('remembers a cleared field per organization', () => {
        cacheBommelChoice(null);
        expect(getCachedBommelId()).toBeNull();

        actIn(2, 'buehnefrei-ev');
        expect(getCachedBommelId()).toBeUndefined();
    });

    it('drops a pick that is not in the loaded tree of the current organization', () => {
        cacheBommelChoice(17);
        loadTree(1, [3, 4]);

        expect(getCachedBommelId()).toBeUndefined();
        expect(getLastBommelId()).toBeNull();
    });

    it('keeps a pick that is in the loaded tree', () => {
        cacheBommelChoice(4);
        loadTree(1, [3, 4]);

        expect(getLastBommelId()).toBe(4);
    });

    it('ignores the old browser-wide key', () => {
        localStorage.setItem('hopps.lastBommelId', '17');
        expect(getCachedBommelId()).toBeUndefined();
    });

    it('remembers nothing while the organization is unknown', () => {
        useStore.setState({ organization: null });
        cacheBommelChoice(17);
        expect(getCachedBommelId()).toBeUndefined();

        actIn(1, 'gruenes-herz-ev');
        expect(getCachedBommelId()).toBeUndefined();
    });
});
