import { afterEach, describe, expect, it } from 'vitest';

import { organizationSelection } from '../organizationSelection';

describe('organizationSelection', () => {
    afterEach(() => {
        sessionStorage.clear();
        localStorage.clear();
    });

    it('stores, reads and clears the selected slug', () => {
        organizationSelection.set('buehnefrei-ev');
        expect(organizationSelection.get()).toBe('buehnefrei-ev');
        organizationSelection.clear();
        expect(organizationSelection.get()).toBeUndefined();
    });

    it('keeps the slug per tab in sessionStorage, not in localStorage shared by all tabs', () => {
        organizationSelection.set('gruenes-herz-ev');
        expect(sessionStorage.getItem('hopps.organization')).toBe('gruenes-herz-ev');
        expect(localStorage.getItem('hopps.organization')).toBeNull();
    });

    it('reads nothing while no organization was selected in this tab', () => {
        // A slug left in localStorage (e.g. by an older version) must not leak into a tab.
        localStorage.setItem('hopps.organization', 'weg');
        expect(organizationSelection.get()).toBeUndefined();
    });
});
