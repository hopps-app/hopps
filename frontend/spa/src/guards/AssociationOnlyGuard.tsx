import { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';

import { useStore } from '@/store/store.ts';

/** Pages a person without organization can use: the association overviews with their presets, and the app settings. */
const WITHOUT_ORGANIZATION = /^\/(verband\/[^/]+(\/vorgaben)?|settings)\/?$/;

/**
 * A manager of an association who belongs to no organization (see App.tsx) works only in the association overviews.
 * Every other page needs an organization and would only collect 403s, so it leads to the association they landed on.
 * Once they open an organization of the association, the app reloads into it and this guard stays out of the way.
 */
const AssociationOnlyGuard: React.FC<{ children: ReactNode }> = ({ children }) => {
    const associationHome = useStore((state) => state.associationHome);
    const { pathname } = useLocation();

    if (associationHome && !WITHOUT_ORGANIZATION.test(pathname)) {
        return <Navigate to={`/verband/${encodeURIComponent(associationHome)}`} replace />;
    }
    return <>{children}</>;
};

export default AssociationOnlyGuard;
