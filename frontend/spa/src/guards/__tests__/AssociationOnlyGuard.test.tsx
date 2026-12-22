import { useLocation } from 'react-router-dom';
import { afterEach, describe, expect, it } from 'vitest';

import AssociationOnlyGuard from '../AssociationOnlyGuard';

import { useStore } from '@/store/store';
import { renderWithProviders, screen } from '@/test/test-utils';

function CurrentPath() {
    return <span data-testid="path">{useLocation().pathname}</span>;
}

function renderAt(path: string) {
    window.history.replaceState(null, '', path);
    renderWithProviders(
        <>
            <AssociationOnlyGuard>
                <span data-testid="page" />
            </AssociationOnlyGuard>
            <CurrentPath />
        </>
    );
}

describe('AssociationOnlyGuard', () => {
    afterEach(() => {
        useStore.setState({ associationHome: null });
    });

    it('leads a person without organization from an organization page to their association overview', () => {
        useStore.setState({ associationHome: 'landesverband-beispiel' });
        renderAt('/dashboard');

        // There the page renders: the guard wraps the layout, which shows the association overview.
        expect(screen.getByTestId('path')).toHaveTextContent('/verband/landesverband-beispiel');
    });

    it('lets such a person open any association overview', () => {
        useStore.setState({ associationHome: 'landesverband-beispiel' });
        renderAt('/verband/bezirk-nord');

        expect(screen.getByTestId('path')).toHaveTextContent('/verband/bezirk-nord');
        expect(screen.getByTestId('page')).toBeInTheDocument();
    });

    it('lets such a person maintain the category presets of an association', () => {
        useStore.setState({ associationHome: 'landesverband-beispiel' });
        renderAt('/verband/bezirk-nord/vorgaben');

        expect(screen.getByTestId('path')).toHaveTextContent('/verband/bezirk-nord/vorgaben');
        expect(screen.getByTestId('page')).toBeInTheDocument();
    });

    it('lets such a person change the app settings, which need no organization', () => {
        useStore.setState({ associationHome: 'landesverband-beispiel' });
        renderAt('/settings');

        expect(screen.getByTestId('page')).toBeInTheDocument();
    });

    it('stays out of the way while the person works in an organization', () => {
        renderAt('/dashboard');

        expect(screen.getByTestId('path')).toHaveTextContent('/dashboard');
        expect(screen.getByTestId('page')).toBeInTheDocument();
    });
});
