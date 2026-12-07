import { ReactNode } from 'react';
import { Navigate } from 'react-router-dom';

import { useInstance } from '@/hooks/use-instance';

interface SetupGuardProps {
    children: ReactNode;
}

/**
 * Wraps the organization registration page. On the hosted SaaS it is always open; on a single-tenant installation it
 * is the one-time initial setup and disappears once the organization exists, or right away when the setup is reserved
 * for the configured owner account (who does it after logging in). The backend refuses the request anyway, this just
 * keeps people from landing on a form that cannot be submitted.
 */
const SetupGuard: React.FC<SetupGuardProps> = ({ children }) => {
    const { tenancy, setupRequired, setupRestricted } = useInstance();

    if (tenancy === 'single' && (!setupRequired || setupRestricted)) {
        return <Navigate to="/" replace />;
    }

    return <>{children}</>;
};

export default SetupGuard;
