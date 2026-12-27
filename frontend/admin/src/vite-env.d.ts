/// <reference types="vite/client" />

interface ImportMetaEnv {
    readonly VITE_KEYCLOAK_URL: string;
    readonly VITE_KEYCLOAK_REALM: string;
    readonly VITE_KEYCLOAK_CLIENT_ID: string;
    /** Realm role required to access the admin app. */
    readonly VITE_ADMIN_REALM_ROLE?: string;
    /** Base URL of the org service backend. */
    readonly VITE_API_ORG_URL: string;
    /** Base URL of the Hoppler chatbot service (reports and questions). Empty hides the menu entry "Meldungen". */
    readonly VITE_HOPPLER_API_URL?: string;
    /** Base URL of the member-facing SPA, opened after impersonating a member. */
    readonly VITE_SPA_URL?: string;
}

interface ImportMeta {
    readonly env: ImportMetaEnv;
}
