import { afterEach, describe, expect, it } from 'vitest';

import { organizationSelection } from '../organizationSelection';

describe('organizationSelection', () => {
    afterEach(() => {
        localStorage.clear();
    });

    it('stores, reads and clears the selected slug', () => {
        organizationSelection.set('buehnefrei-ev');
        expect(organizationSelection.get()).toBe('buehnefrei-ev');
        organizationSelection.clear();
        expect(organizationSelection.get()).toBeUndefined();
    });

    it('keeps the slug under hopps.organization, so it survives a reload', () => {
        organizationSelection.set('gruenes-herz-ev');
        expect(localStorage.getItem('hopps.organization')).toBe('gruenes-herz-ev');
    });

    it('reads nothing while no organization was selected', () => {
        expect(organizationSelection.get()).toBeUndefined();
    });
});
