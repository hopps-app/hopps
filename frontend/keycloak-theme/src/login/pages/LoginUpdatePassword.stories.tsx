import type { Meta, StoryObj } from "@storybook/react";
import { createKcPageStory } from "../KcPageStory";

const { KcPageStory } = createKcPageStory({ pageId: "login-update-password.ftl" });

const meta = {
    title: "login/login-update-password.ftl",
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

export const German: Story = {
    render: () => (
        <KcPageStory
            kcContext={{ isAppInitiatedAction: true, locale: { currentLanguageTag: "de" } }}
        />
    )
};
