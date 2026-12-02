import { CategoryGroupResponse, Permission } from '@hopps/api-client';
import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import CategoryGroupModal from '../CategoryGroupModal';

import apiService from '@/services/ApiService';
import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getMyPermissions: vi.fn(),
            listCategoryGroupTemplates: vi.fn().mockResolvedValue([]),
            valuesGET: vi.fn(),
            setCategoryGroupPreset: vi.fn(),
            setCategoryGroupValuePreset: vi.fn(),
            valuesPOST: vi.fn(),
        },
    },
}));

const ADMIN: Permission[] = ['VIEW_BOOKKEEPING', 'EDIT_BOOKKEEPING', 'MANAGE_CATEGORIES'];
const OWNER: Permission[] = [...ADMIN, 'MANAGE_CATEGORY_PRESETS'];

const group = (patch: Partial<CategoryGroupResponse> = {}) =>
    ({ id: 7, name: 'Kostenstelle', required: false, bommelIds: [], valueCount: 2, preset: false, extensionRule: 'FREE', ...patch }) as CategoryGroupResponse;

function renderModal(g: CategoryGroupResponse) {
    renderWithProviders(<CategoryGroupModal open group={g} onClose={vi.fn()} onSaved={vi.fn()} />);
}

describe('CategoryGroupModal – presets', () => {
    beforeEach(() => {
        vi.mocked(apiService.orgService.valuesGET).mockResolvedValue({
            items: [
                { id: 1, value: 'Sport', preset: true, bookable: true, hidden: false, childCount: 0 },
                { id: 2, value: 'Eigenes', preset: false, bookable: true, hidden: false, childCount: 0 },
            ],
            total: 2,
        } as Awaited<ReturnType<typeof apiService.orgService.valuesGET>>);
        vi.mocked(apiService.orgService.setCategoryGroupPreset).mockReset();
        vi.mocked(apiService.orgService.setCategoryGroupValuePreset).mockReset();
    });

    it('offers no preset switch to an admin, and locks name, required flag and bommels of a preset group', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(ADMIN);
        renderModal(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        expect(await screen.findByText('Sport')).toBeInTheDocument();
        expect(screen.queryByRole('switch', { name: /set as preset/i })).not.toBeInTheDocument();
        expect(screen.getByDisplayValue('Kostenstelle')).toBeDisabled();
        expect(screen.getByRole('switch', { name: /required/i })).toBeDisabled();
        expect(screen.getByText(/only whoever presets it changes/i)).toBeInTheDocument();
        // new categories only below a top-level one
        expect(screen.getByRole('button', { name: /^add$/i })).toBeDisabled();
        expect(screen.getByText(/only as subcategories/i)).toBeInTheDocument();
    });

    it('lets the owner preset a group with an extension rule', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        vi.mocked(apiService.orgService.setCategoryGroupPreset).mockResolvedValue(
            group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }) as Awaited<
                ReturnType<typeof apiService.orgService.setCategoryGroupPreset>
            >
        );
        renderModal(group());

        const toggle = await screen.findByRole('switch', { name: /set as preset/i });
        expect(toggle).not.toBeChecked();
        expect(screen.getByDisplayValue('Kostenstelle')).toBeEnabled();
        await userEvent.click(toggle);

        await waitFor(() => expect(apiService.orgService.setCategoryGroupPreset).toHaveBeenCalled());
        const [id, body] = vi.mocked(apiService.orgService.setCategoryGroupPreset).mock.calls[0];
        expect(id).toBe(7);
        expect(body).toMatchObject({ preset: true, extensionRule: 'CHILDREN_ONLY' });
        expect(await screen.findByRole('switch', { name: /set as preset/i })).toBeChecked();
        expect(screen.getByText(/extension rule/i)).toBeInTheDocument();
    });

    it('lets the owner mark a category of a preset group as preset', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        vi.mocked(apiService.orgService.setCategoryGroupValuePreset).mockResolvedValue(
            {} as Awaited<ReturnType<typeof apiService.orgService.setCategoryGroupValuePreset>>
        );
        renderModal(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        await userEvent.click(await screen.findByRole('button', { name: /preset eigenes/i }));

        await waitFor(() => expect(apiService.orgService.setCategoryGroupValuePreset).toHaveBeenCalled());
        const [id, valueId, body] = vi.mocked(apiService.orgService.setCategoryGroupValuePreset).mock.calls[0];
        expect([id, valueId]).toEqual([7, 2]);
        expect(body).toMatchObject({ preset: true });
    });

    it('never lets the owner change a group the association presets', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        renderModal(group({ preset: true, presetSource: 'VERBAND', extensionRule: 'NONE' }));

        expect(await screen.findByText('Sport')).toBeInTheDocument();
        expect(screen.queryByRole('switch', { name: /set as preset/i })).not.toBeInTheDocument();
        expect(screen.getByDisplayValue('Kostenstelle')).toBeDisabled();
        expect(screen.queryByRole('button', { name: /^add$/i })).not.toBeInTheDocument();
        expect(screen.getByText(/cannot be extended/i)).toBeInTheDocument();
    });
});
