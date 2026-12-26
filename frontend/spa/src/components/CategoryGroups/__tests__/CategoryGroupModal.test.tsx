import { CategoryGroupResponse, Permission } from '@hopps/api-client';
import { screen, waitFor, within } from '@testing-library/react';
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
            valuesDELETE: vi.fn().mockResolvedValue(undefined),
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
        // locked fields cannot be edited and carry the reason
        const name = screen.getByDisplayValue('Kostenstelle');
        expect(name).toHaveAttribute('readonly');
        expect(name).toHaveAccessibleDescription(/only whoever presets it changes/i);
        const required = screen.getByRole('switch', { name: /required/i });
        expect(required).toHaveAttribute('aria-disabled', 'true');
        expect(required).toHaveAccessibleDescription(/only whoever presets it changes/i);
        await userEvent.click(required);
        expect(required).not.toBeChecked();
        expect(screen.getByPlaceholderText(/search bommels/i)).toHaveAccessibleDescription(/only whoever presets it changes/i);
        // new categories only below a top-level one: no button for the top level, the plus on a category does it
        expect(screen.queryByRole('button', { name: /^add$/i })).not.toBeInTheDocument();
        expect(screen.getByText(/only as a subcategory/i)).toBeInTheDocument();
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

    it('asks before the owner releases a preset group', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        vi.mocked(apiService.orgService.setCategoryGroupPreset).mockResolvedValue(
            group() as Awaited<ReturnType<typeof apiService.orgService.setCategoryGroupPreset>>
        );
        renderModal(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        const toggle = await screen.findByRole('switch', { name: /set as preset/i });
        expect(toggle).toBeChecked();
        await userEvent.click(toggle);

        expect(await screen.findByText(/release the preset\?/i)).toBeInTheDocument();
        expect(apiService.orgService.setCategoryGroupPreset).not.toHaveBeenCalled();
        await userEvent.click(screen.getByRole('button', { name: /^release preset$/i }));

        await waitFor(() => expect(apiService.orgService.setCategoryGroupPreset).toHaveBeenCalled());
        const [id, body] = vi.mocked(apiService.orgService.setCategoryGroupPreset).mock.calls[0];
        expect(id).toBe(7);
        expect(body).toMatchObject({ preset: false });
        expect(await screen.findByRole('switch', { name: /set as preset/i })).not.toBeChecked();
    });

    it('keeps the preset when the release is canceled', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        renderModal(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        await userEvent.click(await screen.findByRole('switch', { name: /set as preset/i }));
        await userEvent.click(await screen.findByRole('button', { name: /^cancel$/i, hidden: false }));

        expect(apiService.orgService.setCategoryGroupPreset).not.toHaveBeenCalled();
        expect(screen.getByRole('switch', { name: /set as preset/i })).toBeChecked();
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
        expect(screen.getByDisplayValue('Kostenstelle')).toHaveAttribute('readonly');
        expect(screen.getByDisplayValue('Kostenstelle')).toHaveAccessibleDescription(/only the association changes/i);
        expect(screen.queryByRole('button', { name: /^add$/i })).not.toBeInTheDocument();
        expect(screen.getByText(/cannot be extended/i)).toBeInTheDocument();
    });
    it('names the association that presets the group in the lock notice', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(OWNER);
        renderModal(group({ preset: true, presetSource: 'VERBAND', presetVerbandName: 'Landesverband Beispiel', extensionRule: 'FREE' }));

        expect(await screen.findByText(/this group is preset by landesverband beispiel/i)).toBeInTheDocument();
        expect(screen.getByDisplayValue('Kostenstelle')).toHaveAccessibleDescription(/only landesverband beispiel changes/i);
        expect(await screen.findByRole('img', { name: /sport is preset by landesverband beispiel/i })).toBeInTheDocument();
    });

    it('moves the focus to the input when a subcategory is to be added, so typing goes there', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(ADMIN);
        renderModal(group({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }));

        await userEvent.click(await screen.findByRole('button', { name: /add subcategory to sport/i }));

        const input = screen.getByPlaceholderText(/name of the subcategory/i);
        expect(input).toHaveFocus();
        await userEvent.keyboard('Fußball');
        expect(input).toHaveValue('Fußball');
    });

    it('asks before a saved category is deleted, and deletes only after confirming', async () => {
        vi.mocked(apiService.orgService.getMyPermissions).mockResolvedValue(ADMIN);
        vi.mocked(apiService.orgService.valuesDELETE).mockClear();
        vi.mocked(apiService.orgService.valuesGET).mockResolvedValue({
            items: [{ id: 2, value: 'Eigenes', preset: false, bookable: true, hidden: false, childCount: 3 }],
            total: 1,
        } as Awaited<ReturnType<typeof apiService.orgService.valuesGET>>);
        renderModal(group());

        await userEvent.click(await screen.findByRole('button', { name: /remove eigenes/i }));

        const dialog = await screen.findByRole('dialog', { name: /delete “eigenes”\?/i });
        expect(within(dialog).getByText(/3 subcategories move up to the top level/i)).toBeInTheDocument();
        expect(apiService.orgService.valuesDELETE).not.toHaveBeenCalled();

        await userEvent.click(within(dialog).getByRole('button', { name: /cancel/i }));
        expect(apiService.orgService.valuesDELETE).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', { name: /remove eigenes/i }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: /delete “eigenes”\?/i })).getByRole('button', { name: /^delete$/i }));
        await waitFor(() => expect(apiService.orgService.valuesDELETE).toHaveBeenCalledWith(7, 2));
    });
});
