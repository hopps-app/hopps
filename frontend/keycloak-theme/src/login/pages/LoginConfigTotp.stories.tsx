import type { Meta, StoryObj } from "@storybook/react";
import { createKcPageStory } from "../KcPageStory";

const { KcPageStory } = createKcPageStory({ pageId: "login-config-totp.ftl" });

const meta = {
    title: "login/login-config-totp.ftl",
    component: KcPageStory
} satisfies Meta<typeof KcPageStory>;

export default meta;

type Story = StoryObj<typeof meta>;

export const Default: Story = {
    render: () => <KcPageStory />
};

/** Opened from the app (required action), so a "Cancel" button is shown. */
export const WithCancelButton: Story = {
    render: () => <KcPageStory kcContext={{ isAppInitiatedAction: true }} />
};

/** German, with the app list Keycloak 26 sends (message keys, not names). */
export const German: Story = {
    render: () => (
        <KcPageStory
            kcContext={{
                isAppInitiatedAction: true,
                locale: { currentLanguageTag: "de" },
                totp: {
                    supportedApplications: [
                        "totpAppMicrosoftAuthenticatorName",
                        "totpAppGoogleName",
                        "totpAppFreeOTPName"
                    ]
                }
            }}
        />
    )
};

/** "QR code can't be scanned" view with the secret key and settings. */
export const GermanManual: Story = {
    render: () => (
        <KcPageStory
            kcContext={{ mode: "manual", locale: { currentLanguageTag: "de" } }}
        />
    )
};
