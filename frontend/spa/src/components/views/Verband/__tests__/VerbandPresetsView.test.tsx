import { ApiException, VerbandCategoryGroupImportResponse, type VerbandCategoryGroupResponse, type VerbandOverviewResponse } from '@hopps/api-client';
import { QueryClientProvider } from '@tanstack/react-query';
import { I18nextProvider } from 'react-i18next';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { VerbandPresetsView } from '../VerbandPresetsView';

import i18n from '@/i18n';
import apiService from '@/services/ApiService';
import { createTestQueryClient, render, screen, userEvent, waitFor, within } from '@/test/test-utils';

const toast = vi.fn();

vi.mock('@/hooks/use-toast', () => ({
    toast: (...args: unknown[]) => toast(...args),
    useToast: () => ({
        toast,
        showSuccess: (title: string) => toast({ title, variant: 'success' }),
        showError: (title: string) => toast({ title, variant: 'error' }),
    }),
}));

vi.mock('@/services/ApiService', () => ({
    default: {
        orgService: {
            getVerband: vi.fn(),
            getVerbandCategoryGroups: vi.fn(),
            createVerbandCategoryGroup: vi.fn(),
            updateVerbandCategoryGroup: vi.fn(),
            withdrawVerbandCategoryGroup: vi.fn(),
            addVerbandCategoryValues: vi.fn(),
            updateVerbandCategoryValue: vi.fn(),
            withdrawVerbandCategoryValue: vi.fn(),
            importVerbandCategoryGroup: vi.fn(),
        },
    },
}));

const SLUG = 'landesverband-beispiel';

const OVERVIEW = { slug: SLUG, name: 'Landesverband Beispiel', unterverbaende: [], vereine: [], canManage: true } as unknown as VerbandOverviewResponse;

/** The association's own preset: everything can be changed here. */
const OWN = {
    id: 11,
    name: 'Kostenstellen',
    required: false,
    extensionRule: 'CHILDREN_ONLY',
    inherited: false,
    verband: { slug: SLUG, name: 'Landesverband Beispiel' },
    sourceKey: 'kostenstellen-key',
    values: [
        { id: 101, value: 'Jugend', bookable: false, sortIndex: 0, inherited: false },
        { id: 102, value: 'U12', parentId: 101, parentValue: 'Jugend', bookable: true, sortIndex: 1, inherited: false },
        { id: 103, value: 'Verwaltung', bookable: true, sortIndex: 2, inherited: false },
    ],
} as unknown as VerbandCategoryGroupResponse;

/** A preset from the association above: only additions within its rule and a stricter rule. */
const INHERITED = {
    id: 21,
    name: 'Sportarten',
    required: true,
    extensionRule: 'CHILDREN_ONLY',
    inheritedExtensionRule: 'CHILDREN_ONLY',
    inherited: true,
    verband: { slug: 'deutscher-verband', name: 'Deutscher Verband' },
    values: [
        { id: 201, value: 'Fußball', bookable: true, sortIndex: 0, inherited: true },
        { id: 202, value: 'Jugendfußball', parentId: 201, parentValue: 'Fußball', bookable: true, sortIndex: 1, inherited: false },
    ],
} as unknown as VerbandCategoryGroupResponse;

function conflict(body: object) {
    return new ApiException('Conflict', 409, JSON.stringify(body), {}, null);
}

function CurrentPath() {
    return <span data-testid="path">{useLocation().pathname}</span>;
}

function renderView() {
    return render(
        <QueryClientProvider client={createTestQueryClient()}>
            <I18nextProvider i18n={i18n}>
                <MemoryRouter initialEntries={[`/verband/${SLUG}/vorgaben`]}>
                    <Routes>
                        <Route path="/verband/:slug/vorgaben" element={<VerbandPresetsView />} />
                        <Route path="/verband/:slug" element={<span>overview</span>} />
                    </Routes>
                    <CurrentPath />
                </MemoryRouter>
            </I18nextProvider>
        </QueryClientProvider>
    );
}

/** An export file as the browser hands it over. */
function exportFile(content: object) {
    return new File([JSON.stringify({ formatVersion: 1, required: false, values: [], ...content })], 'kategorien.json', { type: 'application/json' });
}

async function openImport() {
    renderView();
    await userEvent.click(await screen.findByRole('button', { name: /^import$/i }));
    return screen.findByRole('dialog');
}

async function openEditor(name: string) {
    renderView();
    await userEvent.click(await screen.findByRole('button', { name: new RegExp(`^edit ${name}$`, 'i') }));
    return screen.findByRole('dialog');
}

describe('VerbandPresetsView', () => {
    beforeEach(() => {
        vi.mocked(apiService.orgService.getVerband).mockReset().mockResolvedValue(OVERVIEW);
        vi.mocked(apiService.orgService.getVerbandCategoryGroups).mockReset().mockResolvedValue([OWN, INHERITED]);
        vi.mocked(apiService.orgService.createVerbandCategoryGroup).mockReset().mockResolvedValue(OWN);
        vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mockReset().mockResolvedValue(OWN);
        vi.mocked(apiService.orgService.withdrawVerbandCategoryGroup).mockReset().mockResolvedValue(undefined);
        vi.mocked(apiService.orgService.addVerbandCategoryValues).mockReset().mockResolvedValue(OWN);
        vi.mocked(apiService.orgService.updateVerbandCategoryValue).mockReset().mockResolvedValue(OWN);
        vi.mocked(apiService.orgService.withdrawVerbandCategoryValue).mockReset().mockResolvedValue(undefined);
        vi.mocked(apiService.orgService.importVerbandCategoryGroup)
            .mockReset()
            .mockResolvedValue(new VerbandCategoryGroupImportResponse({ group: OWN, created: true, addedValues: 3 }));
        toast.mockReset();
        // Radix Select needs these, which jsdom does not have
        Element.prototype.hasPointerCapture = () => false;
        Element.prototype.setPointerCapture = () => {};
        Element.prototype.releasePointerCapture = () => {};
        Element.prototype.scrollIntoView = () => {};
    });

    it('lists its own presets and those from the associations above', async () => {
        renderView();

        const own = (await screen.findByRole('heading', { name: 'Kostenstellen' })).closest('article') as HTMLElement;
        expect(apiService.orgService.getVerbandCategoryGroups).toHaveBeenCalledWith(SLUG);
        expect(own).toHaveTextContent(/subcategories only/i);
        expect(own).toHaveTextContent('Jugend');
        expect(own).toHaveTextContent('Verwaltung');
        expect(within(own).getByRole('button', { name: /withdraw kostenstellen/i })).toBeInTheDocument();
        expect(within(own).queryByText(/preset by/i)).not.toBeInTheDocument();

        const inherited = screen.getByRole('heading', { name: 'Sportarten' }).closest('article') as HTMLElement;
        expect(inherited).toHaveTextContent(/preset by deutscher verband/i);
        expect(inherited).toHaveTextContent(/required/i);
        expect(within(inherited).getByRole('img', { name: /sportarten is preset by deutscher verband/i })).toBeInTheDocument();
        expect(within(inherited).getByRole('button', { name: /edit sportarten/i })).toBeInTheDocument();
    });

    it('nests the presets from above under their section heading', async () => {
        renderView();

        expect(await screen.findByRole('heading', { level: 1, name: /category presets/i })).toBeInTheDocument();
        expect(screen.getByRole('heading', { level: 2, name: 'Kostenstellen' })).toBeInTheDocument();
        expect(screen.getByRole('heading', { level: 2, name: /from the associations above/i })).toBeInTheDocument();
        expect(screen.getByRole('heading', { level: 3, name: 'Sportarten' })).toBeInTheDocument();
    });

    it('explains why a preset from above cannot be withdrawn here', async () => {
        renderView();

        const inherited = (await screen.findByRole('heading', { name: 'Sportarten' })).closest('article') as HTMLElement;
        const withdraw = within(inherited).getByRole('button', { name: /withdraw sportarten/i });
        expect(withdraw).toHaveAttribute('aria-disabled', 'true');
        expect(withdraw).toHaveAccessibleDescription(/only deutscher verband can withdraw/i);

        await userEvent.click(withdraw);
        expect(screen.queryByText(/stays in the organizations as their own group/i)).not.toBeInTheDocument();
        expect(apiService.orgService.withdrawVerbandCategoryGroup).not.toHaveBeenCalled();
    });

    it('leads back to the association', async () => {
        renderView();

        await userEvent.click(await screen.findByRole('button', { name: /landesverband beispiel/i }));

        expect(screen.getByTestId('path')).toHaveTextContent(`/verband/${SLUG}`);
    });

    it('says so when the association is not managed by the user', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.mocked(apiService.orgService.getVerband).mockRejectedValue(new ApiException('Not Found', 404, '', {}, null));
        vi.mocked(apiService.orgService.getVerbandCategoryGroups).mockRejectedValue(new ApiException('Not Found', 404, '', {}, null));
        renderView();

        expect(await screen.findByText(/association was not found/i)).toBeInTheDocument();
    });

    it('creates a preset with its rule and categories on two levels', async () => {
        renderView();
        await userEvent.click(await screen.findByRole('button', { name: /create preset/i }));
        const dialog = await screen.findByRole('dialog');

        await userEvent.type(within(dialog).getByLabelText(/group name/i), 'Projekte');
        await userEvent.click(within(dialog).getByRole('button', { name: /^add$/i }));
        await userEvent.type(within(dialog).getByPlaceholderText(/add category/i), 'Jugend{Enter}');
        await userEvent.click(within(dialog).getByRole('button', { name: /add subcategory to jugend/i }));
        await userEvent.type(within(dialog).getByPlaceholderText(/name of the subcategory/i), 'U12{Enter}');
        await userEvent.click(within(dialog).getByRole('combobox', { name: /extension rule/i }));
        await userEvent.click(await screen.findByRole('option', { name: /free additions/i }));
        await userEvent.click(within(dialog).getByRole('button', { name: /^save$/i }));

        await waitFor(() => expect(apiService.orgService.createVerbandCategoryGroup).toHaveBeenCalled());
        const [slug, body] = vi.mocked(apiService.orgService.createVerbandCategoryGroup).mock.calls[0];
        expect(slug).toBe(SLUG);
        expect(body).toMatchObject({ name: 'Projekte', required: false, extensionRule: 'FREE', confirmReopen: false });
        expect(body.values).toEqual([
            expect.objectContaining({ value: 'Jugend', parent: undefined }),
            expect.objectContaining({ value: 'U12', parent: 'Jugend' }),
        ]);
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        await waitFor(() => expect(apiService.orgService.getVerbandCategoryGroups).toHaveBeenCalledTimes(2));
        expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success' }));
    });

    it('says so when a new preset gets the same category twice', async () => {
        renderView();
        await userEvent.click(await screen.findByRole('button', { name: /create preset/i }));
        const dialog = await screen.findByRole('dialog');

        await userEvent.click(within(dialog).getByRole('button', { name: /^add$/i }));
        const input = within(dialog).getByPlaceholderText(/add category/i);
        await userEvent.type(input, 'Jugend{Enter}');
        await userEvent.type(input, 'Jugend{Enter}');

        expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error', title: expect.stringMatching(/"Jugend" is already in this preset/i) }));
        expect(input).toHaveValue('Jugend');
        expect(within(dialog).getAllByText('Jugend')).toHaveLength(1);
    });

    it('says so when a saved preset gets a category it has already', async () => {
        const dialog = await openEditor('Kostenstellen');

        await userEvent.click(within(dialog).getByRole('button', { name: /^add$/i }));
        await userEvent.type(within(dialog).getByPlaceholderText(/add category/i), 'Verwaltung{Enter}');

        expect(toast).toHaveBeenCalledWith(
            expect.objectContaining({ variant: 'error', title: expect.stringMatching(/"Verwaltung" is already in this preset/i) })
        );
        expect(apiService.orgService.addVerbandCategoryValues).not.toHaveBeenCalled();
    });

    it('shows how many confirmed transactions in how many organizations become drafts before a preset turns mandatory', async () => {
        vi.mocked(apiService.orgService.updateVerbandCategoryGroup)
            .mockRejectedValueOnce(conflict({ code: 'REOPEN_CONFIRMATION_REQUIRED', affectedCount: 12, organizationCount: 3 }))
            .mockResolvedValueOnce({ ...OWN, required: true } as VerbandCategoryGroupResponse);
        const dialog = await openEditor('Kostenstellen');

        await userEvent.click(within(dialog).getByRole('switch', { name: /required/i }));
        await userEvent.click(within(dialog).getByRole('button', { name: /^save$/i }));

        expect(await screen.findByText(/12 confirmed transactions in 3 organizations/i)).toBeInTheDocument();
        expect(apiService.orgService.updateVerbandCategoryGroup).toHaveBeenCalledTimes(1);
        expect(vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mock.calls[0][2]).toMatchObject({ required: true, confirmReopen: false });
        await userEvent.click(screen.getByRole('button', { name: /save and reset to draft/i }));

        await waitFor(() => expect(apiService.orgService.updateVerbandCategoryGroup).toHaveBeenCalledTimes(2));
        const [id, slug, body] = vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mock.calls[1];
        expect([id, slug]).toEqual([11, SLUG]);
        expect(body).toMatchObject({ name: 'Kostenstellen', required: true, extensionRule: 'CHILDREN_ONLY', confirmReopen: true });
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    });

    it('saves nothing when the reset to draft is canceled', async () => {
        vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mockRejectedValue(
            conflict({ code: 'REOPEN_CONFIRMATION_REQUIRED', affectedCount: 1, organizationCount: 1 })
        );
        const dialog = await openEditor('Kostenstellen');

        await userEvent.click(within(dialog).getByRole('switch', { name: /required/i }));
        await userEvent.click(within(dialog).getByRole('button', { name: /^save$/i }));
        expect(await screen.findByText(/1 confirmed transaction in 1 organization /i)).toBeInTheDocument();
        await userEvent.click(screen.getAllByRole('button', { name: /^cancel$/i }).at(-1) as HTMLElement);

        expect(apiService.orgService.updateVerbandCategoryGroup).toHaveBeenCalledTimes(1);
        expect(screen.getByRole('dialog')).toBeInTheDocument();
    });

    it('changes the categories of its own preset right away', async () => {
        const dialog = await openEditor('Kostenstellen');

        await userEvent.click(within(dialog).getByRole('button', { name: /^add$/i }));
        await userEvent.type(within(dialog).getByPlaceholderText(/add category/i), 'Senioren{Enter}');
        await waitFor(() => expect(apiService.orgService.addVerbandCategoryValues).toHaveBeenCalled());
        const [id, slug, body] = vi.mocked(apiService.orgService.addVerbandCategoryValues).mock.calls[0];
        expect([id, slug]).toEqual([11, SLUG]);
        expect(body).toMatchObject({ values: ['Senioren'], parentId: undefined });

        await userEvent.click(within(dialog).getByRole('button', { name: /keep verwaltung as a collection only/i }));
        await waitFor(() => expect(apiService.orgService.updateVerbandCategoryValue).toHaveBeenCalled());
        const [, , valueId, valueBody] = vi.mocked(apiService.orgService.updateVerbandCategoryValue).mock.calls[0];
        expect(valueId).toBe(103);
        expect(valueBody).toMatchObject({ bookable: false, parentId: undefined });

        // organizations hide categories themselves; the association withdraws them
        expect(within(dialog).queryByRole('button', { name: /hide verwaltung/i })).not.toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('button', { name: /withdraw verwaltung/i }));
        expect(await screen.findByText(/stays in the organizations as their own, hidden category/i)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /^withdraw$/i }));

        await waitFor(() => expect(apiService.orgService.withdrawVerbandCategoryValue).toHaveBeenCalledWith(11, SLUG, 103));
    });

    it('extends a preset from above only within its rule and makes the rule only stricter', async () => {
        vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mockResolvedValue(INHERITED);
        const dialog = await openEditor('Sportarten');

        expect(within(dialog).getByText(/deutscher verband sets this group/i)).toBeInTheDocument();
        expect(within(dialog).getByDisplayValue('Sportarten')).toHaveAttribute('readonly');
        expect(within(dialog).getByRole('switch', { name: /required/i })).toHaveAttribute('aria-disabled', 'true');
        // the category from above is locked, the own one below it can be withdrawn
        expect(within(dialog).getByRole('img', { name: /fußball is preset by deutscher verband/i })).toBeInTheDocument();
        expect(within(dialog).queryByRole('button', { name: /withdraw fußball/i })).not.toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: /withdraw jugendfußball/i })).toBeInTheDocument();
        // only subcategories may be added
        expect(within(dialog).queryByRole('button', { name: /^add$/i })).not.toBeInTheDocument();
        expect(within(dialog).getByText(/only as a subcategory/i)).toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: /add subcategory to fußball/i })).toBeInTheDocument();

        await userEvent.click(within(dialog).getByRole('combobox', { name: /extension rule/i }));
        expect(await screen.findByRole('option', { name: /free additions/i })).toHaveAttribute('aria-disabled', 'true');
        await userEvent.click(screen.getByRole('option', { name: /no additions/i }));
        await userEvent.click(within(dialog).getByRole('button', { name: /^save$/i }));

        await waitFor(() => expect(apiService.orgService.updateVerbandCategoryGroup).toHaveBeenCalled());
        const [id, , body] = vi.mocked(apiService.orgService.updateVerbandCategoryGroup).mock.calls[0];
        expect(id).toBe(21);
        expect(body).toMatchObject({ name: 'Sportarten', required: true, extensionRule: 'NONE', confirmReopen: false });
    });

    it('moves the focus to the input when a subcategory is to be added to a preset from above', async () => {
        const dialog = await openEditor('Sportarten');

        await userEvent.click(within(dialog).getByRole('button', { name: /add subcategory to fußball/i }));

        expect(within(dialog).getByPlaceholderText(/name of the subcategory/i)).toHaveFocus();
    });

    it('withdraws its own preset after confirming', async () => {
        renderView();

        await userEvent.click(await screen.findByRole('button', { name: /withdraw kostenstellen/i }));
        expect(await screen.findByText(/stays in the organizations as their own group/i)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /^withdraw$/i }));

        await waitFor(() => expect(apiService.orgService.withdrawVerbandCategoryGroup).toHaveBeenCalledWith(11, SLUG));
        await waitFor(() => expect(apiService.orgService.getVerbandCategoryGroups).toHaveBeenCalledTimes(2));
    });

    it('explains a name that a preset above or below has already', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.mocked(apiService.orgService.createVerbandCategoryGroup).mockRejectedValue(conflict({ code: 'PRESET_NAME_TAKEN' }));
        renderView();
        await userEvent.click(await screen.findByRole('button', { name: /create preset/i }));
        const dialog = await screen.findByRole('dialog');

        await userEvent.type(within(dialog).getByLabelText(/group name/i), 'Sportarten');
        await userEvent.click(within(dialog).getByRole('button', { name: /^save$/i }));

        await waitFor(() =>
            expect(toast).toHaveBeenCalledWith(
                expect.objectContaining({ variant: 'error', title: expect.stringMatching(/already has a preset of this name/i) })
            )
        );
        expect(screen.getByRole('dialog')).toBeInTheDocument();
    });

    it('imports an export file as a new preset with the chosen rule', async () => {
        const dialog = await openImport();

        const file = { name: 'Projekte', sourceKey: 'fremd', values: [{ value: 'Jugend' }, { value: 'U12', parent: 'Jugend' }] };
        await userEvent.upload(within(dialog).getByLabelText(/choose file/i), exportFile(file));
        expect(await within(dialog).findByText('Projekte')).toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('combobox', { name: /extension rule/i }));
        await userEvent.click(await screen.findByRole('option', { name: /free additions/i }));
        await userEvent.click(within(dialog).getByRole('button', { name: /^import$/i }));

        await waitFor(() => expect(apiService.orgService.importVerbandCategoryGroup).toHaveBeenCalled());
        const [slug, body] = vi.mocked(apiService.orgService.importVerbandCategoryGroup).mock.calls[0];
        expect(slug).toBe(SLUG);
        expect(body).toMatchObject({ extensionRule: 'FREE', confirmReopen: false });
        expect(body.file).toMatchObject({ name: 'Projekte', sourceKey: 'fremd' });
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success', title: expect.stringMatching(/preset imported/i) }));
    });

    it('extends the preset a file comes from without asking for a rule', async () => {
        vi.mocked(apiService.orgService.importVerbandCategoryGroup).mockResolvedValue(
            new VerbandCategoryGroupImportResponse({ group: OWN, created: false, addedValues: 2 })
        );
        const dialog = await openImport();

        await userEvent.upload(within(dialog).getByLabelText(/choose file/i), exportFile({ name: 'Kostenstellen', sourceKey: 'kostenstellen-key' }));

        expect(await within(dialog).findByText(/already exists as “Kostenstellen”/i)).toBeInTheDocument();
        expect(within(dialog).queryByRole('combobox', { name: /extension rule/i })).not.toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('button', { name: /^import$/i }));

        await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'success', title: '2 categories added' })));
    });

    it('rejects a file that is no export of a category group', async () => {
        const dialog = await openImport();

        await userEvent.upload(within(dialog).getByLabelText(/choose file/i), new File(['{"foo":1}'], 'other.json', { type: 'application/json' }));

        expect(await within(dialog).findByText(/cannot be imported/i)).toBeInTheDocument();
        expect(within(dialog).getByRole('button', { name: /^import$/i })).toBeDisabled();
    });

    it('asks before an imported mandatory preset resets confirmed transactions to draft', async () => {
        vi.mocked(apiService.orgService.importVerbandCategoryGroup).mockRejectedValueOnce(
            conflict({ code: 'REOPEN_CONFIRMATION_REQUIRED', affectedCount: 4, organizationCount: 2 })
        );
        const dialog = await openImport();

        await userEvent.upload(within(dialog).getByLabelText(/choose file/i), exportFile({ name: 'Pflicht', required: true }));
        await userEvent.click(await within(dialog).findByRole('button', { name: /^import$/i }));

        expect(await screen.findByText(/4 confirmed transactions in 2 organizations/i)).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /save and reset to draft/i }));

        await waitFor(() => expect(apiService.orgService.importVerbandCategoryGroup).toHaveBeenCalledTimes(2));
        expect(vi.mocked(apiService.orgService.importVerbandCategoryGroup).mock.calls[1][1]).toMatchObject({ confirmReopen: true });
    });

    it('explains a name that a preset above or below has already when importing', async () => {
        vi.mocked(apiService.orgService.importVerbandCategoryGroup).mockRejectedValueOnce(conflict({ code: 'PRESET_NAME_TAKEN' }));
        const dialog = await openImport();

        await userEvent.upload(within(dialog).getByLabelText(/choose file/i), exportFile({ name: 'Sportarten' }));
        await userEvent.click(await within(dialog).findByRole('button', { name: /^import$/i }));

        await waitFor(() => expect(toast).toHaveBeenCalledWith(expect.objectContaining({ variant: 'error' })));
        expect(screen.getByRole('dialog')).toBeInTheDocument();
    });
});
