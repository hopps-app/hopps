/* eslint-disable react-refresh/only-export-components */
import { createContext, useContext } from 'react';

/** What the areas of the organization settings share with the page around them. */
export interface OrganizationSettingsState {
    /** Saves the form of the organization; the areas with fields also submit it by Enter. */
    submit: (event?: React.BaseSyntheticEvent) => Promise<void>;
    /** True while the form is saving or when the person may only look at the details. */
    readOnly: boolean;
    pendingLogo: File | null;
    selectLogo: (file: File) => void;
    logoVersion: number;
}

export const OrganizationSettingsContext = createContext<OrganizationSettingsState | null>(null);

export function useOrganizationSettings(): OrganizationSettingsState {
    const state = useContext(OrganizationSettingsContext);
    if (!state) {
        throw new Error('useOrganizationSettings needs an OrganizationSettingsContext');
    }
    return state;
}
