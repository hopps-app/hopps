import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import CategoryValueList, { CategoryRow } from '../CategoryValueList';
import { presetRules } from '../presetRules';

import { renderWithProviders } from '@/test/test-utils';

vi.mock('@/services/ApiService', () => ({ default: { orgService: { valuesGET: vi.fn().mockResolvedValue({ items: [], total: 0 }) } } }));

const row = (value: string, patch: Partial<CategoryRow> = {}): CategoryRow => ({
    value,
    bookable: true,
    hidden: false,
    parentHidden: false,
    childCount: 0,
    preset: false,
    ...patch,
});

const ROWS = [
    row('Sport', { preset: true, childCount: 1 }),
    row('Fußball', { parent: 'Sport', preset: true }),
    row('Eigenes', { childCount: 1 }),
    row('Kind', { parent: 'Eigenes' }),
];

function renderList(rules: ReturnType<typeof presetRules>, extra: Partial<Parameters<typeof CategoryValueList>[0]> = {}) {
    const handlers = {
        onMove: vi.fn(),
        onToggleBookable: vi.fn(),
        onToggleHidden: vi.fn(),
        onAddChild: vi.fn(),
        onRemove: vi.fn(),
    };
    renderWithProviders(<CategoryValueList rows={ROWS} groupId={1} rules={rules} {...handlers} {...extra} />);
    return handlers;
}

describe('CategoryValueList with a preset group', () => {
    it('marks preset categories with a lock and offers only hiding on them to an admin', async () => {
        const handlers = renderList(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }, false));

        expect(screen.getByRole('img', { name: /sport is preset/i })).toBeInTheDocument();
        expect(screen.getByRole('img', { name: /fußball is preset/i })).toBeInTheDocument();
        expect(screen.queryByRole('img', { name: /eigenes is preset/i })).not.toBeInTheDocument();

        expect(screen.queryByRole('button', { name: /remove sport/i })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /assign fußball to a parent/i })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /keep sport as a collection/i })).not.toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: /hide sport/i }));
        expect(handlers.onToggleHidden).toHaveBeenCalledWith(expect.objectContaining({ value: 'Sport' }));

        // own subcategories below a preset category are allowed by the rule
        expect(screen.getByRole('button', { name: /add subcategory to sport/i })).toBeInTheDocument();
        // an own subcategory can be deleted, an own parent not: its children would become top-level categories
        expect(screen.getByRole('button', { name: /remove kind/i })).toBeEnabled();
        // refused, but focusable, with the reason for keyboard and screen reader users
        const removeParent = screen.getByRole('button', { name: /remove eigenes/i });
        expect(removeParent).toHaveAttribute('aria-disabled', 'true');
        expect(removeParent).toHaveAccessibleDescription(/would become top-level categories/i);
        removeParent.focus();
        expect(removeParent).toHaveFocus();
        await userEvent.click(removeParent);
        expect(handlers.onRemove).not.toHaveBeenCalled();
    });

    it('offers no additions when nothing may be added, and says why an own category cannot move', async () => {
        const handlers = renderList(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'NONE' }, false));

        expect(screen.queryByRole('button', { name: /add subcategory/i })).not.toBeInTheDocument();
        const move = screen.getByRole('button', { name: /assign kind to a parent/i });
        expect(move).toHaveAttribute('aria-disabled', 'true');
        expect(move).toHaveAccessibleDescription(/does not allow moving own categories/i);
        await userEvent.click(move);
        expect(handlers.onMove).not.toHaveBeenCalled();
    });

    it('names the association in the lock of a category it presets', () => {
        renderList(presetRules({ preset: true, presetSource: 'VERBAND', extensionRule: 'FREE' }, true));

        expect(screen.getByRole('img', { name: /sport is preset by the association/i })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /preset sport/i })).not.toBeInTheDocument();
    });

    it('lets whoever presets the group mark and release categories, and change everything', async () => {
        const onTogglePreset = vi.fn();
        renderList(presetRules({ preset: true, presetSource: 'OWNER', extensionRule: 'CHILDREN_ONLY' }, true), { onTogglePreset });

        expect(screen.getByRole('button', { name: /remove sport/i })).toBeEnabled();
        expect(screen.getByRole('button', { name: /remove eigenes/i })).toBeEnabled();
        const release = screen.getByRole('button', { name: /release the preset of sport/i });
        expect(release).toHaveAttribute('aria-pressed', 'true');
        await userEvent.click(screen.getByRole('button', { name: /preset eigenes/i }));
        expect(onTogglePreset).toHaveBeenCalledWith(expect.objectContaining({ value: 'Eigenes' }));
    });
});
