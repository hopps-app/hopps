import { CategoryGroupResponse, Permission } from '@hopps/api-client';
import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import CategoryGroupCard from '../CategoryGroupCard';

import apiService from '@/services/ApiService';
import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyPermissions: vi.fn(),
            valuesGET: vi.fn().mockResolvedValue({ items: [{ id: 1, value: 'Sport', preset: true, childCount: 0 }], total: 1 }),
        },
    },
}));

const ADMIN: Permission[] = ['VIEW_BOOKKEEPING', 'EDIT_BOOKKEEPING', 'MANAGE_CATEGORIES'];
const OWNER: Permission[] = [...ADMIN, 'MANAGE_CATEGORY_PRESETS'];

const group = (patch: Partial<CategoryGroupResponse> = {}) =>
    ({ id: 7, name: 'Kostenstelle', required: false, bommelIds: [], valueCount: 1, preset: false, extensionRule: 'FREE', ...patch }) as CategoryGroupResponse;

function renderCard(g: CategoryGroupResponse) {
    renderWithProviders(<CategoryGroupCard group={g} rootId={1} onEdit={vi.fn()} onExport={vi.fn()} onDelete={vi.fn()} />);
}

describe('CategoryGroupCard', () => {
    beforeEach(() => vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(ADMIN));

    it('shows no lock on a group that is no preset, and admins may delete it', async () => {
        renderCard(group());

        expect(await screen.findByRole('button', { name: /delete/i })).toBeEnabled();
        expect(screen.queryByRole('img', { name: /preset/i })).not.toBeInTheDocument();
    });

    it('marks a preset group with a lock and keeps admins from deleting it', async () => {
        renderCard(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        expect(await screen.findByRole('button', { name: /edit/i })).toBeInTheDocument();
        expect(screen.getByRole('img', { name: /kostenstelle is preset/i })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /delete/i })).toBeDisabled();
    });

    it('lets the owner delete a group they preset', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        renderCard(group({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }));

        expect(await screen.findByRole('button', { name: /delete/i })).toBeEnabled();
    });

    it('keeps even the owner from deleting a group the association presets, and offers no additions when none are allowed', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        renderCard(group({ preset: true, presetSource: 'VERBAND', extensionRule: 'NONE' }));

        expect(await screen.findByRole('button', { name: /delete/i })).toBeDisabled();
        expect(screen.getByRole('img', { name: /preset by the association/i })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^category$/i })).not.toBeInTheDocument();
    });
});
