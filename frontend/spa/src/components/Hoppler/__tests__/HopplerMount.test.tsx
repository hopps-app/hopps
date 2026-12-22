import { act, render, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import i18n from '@/i18n';
import { HopplerMount } from '../HopplerMount';

vi.mock('@hopps/hoppler-widget', () => ({}));
vi.mock('@/services/auth/auth.service', () => ({
    default: {
        isAuthenticated: vi.fn(() => true),
        refreshToken: vi.fn(async () => true),
        getAuthToken: vi.fn(() => 'token-1'),
    },
}));

const configure = vi.fn();
const reset = vi.fn();

class FakeWidget extends HTMLElement {
    configure = configure;
    reset = reset;
}

const widget = () => document.querySelector<FakeWidget>('hoppler-widget');

describe('HopplerMount', () => {
    beforeEach(() => {
        if (!customElements.get('hoppler-widget')) {
            customElements.define('hoppler-widget', FakeWidget);
        }
        configure.mockClear();
        reset.mockClear();
        document.documentElement.classList.remove('dark');
    });

    afterEach(() => {
        vi.unstubAllEnvs();
        document.body.replaceChildren();
    });

    it('renders nothing and loads nothing when VITE_HOPPLER_URL is not set', async () => {
        vi.stubEnv('VITE_HOPPLER_URL', 'VITE_HOPPLER_URL_VALUE');
        const onActiveChange = vi.fn();

        const { container } = render(<HopplerMount onActiveChange={onActiveChange} />);

        expect(container).toBeEmptyDOMElement();
        expect(widget()).toBeNull();
        expect(onActiveChange).not.toHaveBeenCalled();
    });

    it('puts the widget on the page with the chatbot address, the app channel and the language', async () => {
        vi.stubEnv('VITE_HOPPLER_URL', '/chatbot/');
        const onActiveChange = vi.fn();
        await i18n.changeLanguage('de');

        render(<HopplerMount onActiveChange={onActiveChange} />);

        await waitFor(() => expect(widget()).not.toBeNull());
        expect(widget()).toHaveAttribute('api-url', '/chatbot');
        expect(widget()).toHaveAttribute('channel', 'app');
        expect(widget()).toHaveAttribute('lang', 'de');
        expect(widget()).toHaveAttribute('theme', 'light');
        expect(onActiveChange).toHaveBeenCalledWith(true);
    });

    it('hands the widget the access token of the logged in person', async () => {
        vi.stubEnv('VITE_HOPPLER_URL', '/chatbot');
        render(<HopplerMount />);
        await waitFor(() => expect(configure).toHaveBeenCalled());

        const { getToken, getRoute, clientMeta } = configure.mock.calls[0][0];

        expect(await getToken()).toBe('token-1');
        expect(getRoute()).toBe(location.pathname);
        expect(Object.keys(clientMeta()).sort()).toEqual(['route', 'userAgent', 'viewport']);
    });

    it('gives every language except German the English widget, and follows language and theme changes', async () => {
        vi.stubEnv('VITE_HOPPLER_URL', '/chatbot');
        await i18n.changeLanguage('de');
        render(<HopplerMount />);
        await waitFor(() => expect(widget()).not.toBeNull());

        await act(async () => {
            await i18n.changeLanguage('uk');
        });
        expect(widget()).toHaveAttribute('lang', 'en');

        await act(async () => {
            document.documentElement.classList.add('dark');
        });
        await waitFor(() => expect(widget()).toHaveAttribute('theme', 'dark'));
        await i18n.changeLanguage('de');
    });

    it('forgets the conversation and removes the widget when it leaves the page', async () => {
        vi.stubEnv('VITE_HOPPLER_URL', '/chatbot');
        const onActiveChange = vi.fn();
        const { unmount } = render(<HopplerMount onActiveChange={onActiveChange} />);
        await waitFor(() => expect(widget()).not.toBeNull());

        unmount();

        expect(reset).toHaveBeenCalled();
        expect(widget()).toBeNull();
        expect(onActiveChange).toHaveBeenLastCalledWith(false);
    });
});
