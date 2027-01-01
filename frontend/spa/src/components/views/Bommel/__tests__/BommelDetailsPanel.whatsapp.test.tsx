import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { BommelDetailsPanel } from '../components/BommelDetailsPanel';

import { DEFAULT_INSTANCE } from '@/services/instance/instanceService';
import { useStore } from '@/store/store';

vi.mock('react-i18next', () => ({ useTranslation: () => ({ t: (key: string) => key, i18n: { language: 'de' } }) }));
vi.mock('../components/UploadLinkSection', () => ({ UploadLinkSection: () => <div>upload link</div> }));
vi.mock('../components/WhatsAppInviteSection', () => ({ WhatsAppInviteSection: () => <div>whatsapp section</div> }));
vi.mock('@/hooks/use-currency', () => ({ useCurrency: () => ({ format: String }) }));
vi.mock('@/hooks/queries/useCategoryGroups', () => ({
    useApplicableCategoryGroups: () => ({ data: [] }),
    useCategoryGroupValues: () => ({ data: [] }),
}));
vi.mock('@/hooks/queries/useDocuments', () => ({ useDocuments: () => ({ data: [] }) }));
vi.mock('@/hooks/queries/useTransactions', () => ({
    useTransactionAggregate: () => ({ data: undefined }),
    useTransactions: () => ({ data: [] }),
}));

function renderPanel() {
    const noop = () => {};
    render(
        <MemoryRouter>
            <BommelDetailsPanel
                node={{ id: 24, parent: 23, text: 'Kiosk', data: {} } as never}
                scopeIds={[24]}
                includesSubBommel={false}
                bommelNames={new Map([[24, 'Kiosk']])}
                demo={false}
                periodLabel="2026"
                onClose={noop}
                onOpenTransaction={noop}
                onOpenReceipt={noop}
                onShowTransactions={noop}
                onShowAllReceipts={noop}
            />
        </MemoryRouter>
    );
}

describe('BommelDetailsPanel: WhatsApp section', () => {
    afterEach(() => useStore.setState({ instance: null }));

    it('is hidden by default', () => {
        renderPanel();
        expect(screen.getByText('upload link')).toBeInTheDocument();
        expect(screen.queryByText('whatsapp section')).not.toBeInTheDocument();
    });

    it('is shown when the operator switched WhatsApp on', () => {
        useStore.setState({ instance: { ...DEFAULT_INSTANCE, whatsAppEnabled: true } });
        renderPanel();
        expect(screen.getByText('whatsapp section')).toBeInTheDocument();
    });
});
