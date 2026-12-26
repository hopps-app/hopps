import { RefreshCw } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router-dom';

import Button from '@/components/ui/Button';
import connectivityService from '@/services/ConnectivityService';
import { useStore } from '@/store/store';

/**
 * Shown on every screen of the default layout once a request got no answer from the server. Any answered request
 * clears it again; "Retry" checks the server right away.
 */
export function ServerUnreachableBanner() {
    const { t } = useTranslation();
    const { pathname } = useLocation();
    const backendReachable = useStore((state) => state.backendReachable);
    const setBackendReachable = useStore((state) => state.setBackendReachable);
    const [checking, setChecking] = useState(false);

    // The landing page has its own connectivity notice
    if (backendReachable !== false || pathname === '/') return null;

    const retry = async () => {
        setChecking(true);
        try {
            setBackendReachable(await connectivityService.checkBackend());
        } finally {
            setChecking(false);
        }
    };

    return (
        <div role="alert" className="mt-4 mb-2 p-3 bg-yellow-50 border border-yellow-300 rounded-lg flex flex-wrap items-center gap-3">
            <div className="flex-1 min-w-[240px]">
                <p className="text-sm font-medium text-yellow-800">{t('connectivity.serverDown.title')}</p>
                <p className="text-sm text-yellow-700">{t('connectivity.serverDown.description')}</p>
            </div>
            <Button variant="outline" onClick={retry} disabled={checking} data-testid="server-unreachable-retry">
                <RefreshCw className={checking ? 'h-4 w-4 animate-spin' : 'h-4 w-4'} />
                {checking ? t('connectivity.serverDown.retrying') : t('connectivity.serverDown.retry')}
            </Button>
        </div>
    );
}

export default ServerUnreachableBanner;
