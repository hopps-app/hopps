import { describe, expect, it } from 'vitest';

import { roleSelectItems } from '../roles';

import i18n from '@/i18n';

const t = i18n.t.bind(i18n);

describe('roleSelectItems', () => {
    it('offers the owner role in an organization without association', () => {
        expect(roleSelectItems(t, true).map((item) => item.value)).toEqual(['OWNER', 'ADMIN', 'TREASURER', 'VIEWER']);
    });

    it('leaves the owner role out in an organization of an association, whose managers act as its owners', () => {
        expect(roleSelectItems(t, true, undefined, { ownerAssignable: false }).map((item) => item.value)).toEqual(['ADMIN', 'TREASURER', 'VIEWER']);
    });

    it('keeps a role a member holds already, so the field does not go empty', () => {
        expect(roleSelectItems(t, true, 'OWNER', { ownerAssignable: false }).map((item) => item.value)).toEqual(['OWNER', 'ADMIN', 'TREASURER', 'VIEWER']);
    });
});
