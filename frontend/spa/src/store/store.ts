import { Organization, User } from '@hopps/api-client';
import { create } from 'zustand';
import { devtools } from 'zustand/middleware';

import type { InstanceInfo } from '@/services/instance/instanceService';

type AuthState = {
    isAuthenticated: boolean;
    isInitialized: boolean;
    user: User | null;
    organization: Organization | null;
    organizationError: boolean;
    /**
     * Slug of the association overview a person lands on who belongs to no organization but manages associations; null
     * otherwise. While set, the app shows only association pages and asks nothing that needs an organization.
     */
    associationHome: string | null;
    /** Installation facts (tenancy mode, pending setup); null until loaded, see useInstance() for the fallback. */
    instance: InstanceInfo | null;
    identityProviderReachable: boolean | null;
    backendReachable: boolean | null;
};

type Actions = {
    setIsAuthenticated: (value: boolean) => void;
    setIsInitialized: (value: boolean) => void;
    setUser: (user: User | null) => void;
    setOrganization: (organisation: Organization | null) => void;
    setOrganizationError: (error: boolean) => void;
    setAssociationHome: (slug: string | null) => void;
    setInstance: (instance: InstanceInfo | null) => void;
    setIdentityProviderReachable: (value: boolean | null) => void;
    setBackendReachable: (value: boolean | null) => void;
};

export const useStore = create<AuthState & Actions>()(
    devtools((set) => ({
        isAuthenticated: false,
        isInitialized: false,
        user: null,
        organization: null,
        organizationError: false,
        associationHome: null,
        instance: null,
        identityProviderReachable: null,
        backendReachable: null,
        setIsAuthenticated: (value: boolean) => set({ isAuthenticated: value }),
        setIsInitialized: (value: boolean) => set({ isInitialized: value }),
        setUser: (user: User | null) => set({ user }),
        setOrganization: (organization: Organization | null) => set({ organization }),
        setOrganizationError: (organizationError: boolean) => set({ organizationError }),
        setAssociationHome: (associationHome: string | null) => set({ associationHome }),
        setInstance: (instance: InstanceInfo | null) => set({ instance }),
        setIdentityProviderReachable: (value: boolean | null) => set({ identityProviderReachable: value }),
        setBackendReachable: (value: boolean | null) => set({ backendReachable: value }),
    }))
);
