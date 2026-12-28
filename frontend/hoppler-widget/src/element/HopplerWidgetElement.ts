import { createElement } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { I18nextProvider } from 'react-i18next';
import type { i18n as I18n } from 'i18next';
import css from '../styles/widget.css?inline';
import { createI18n } from '../i18n/createI18n';
import { DEFAULT_PRIVACY_URL, isAvailable } from '../store/widgetStore';
import { createChatController, type ChatController } from '../chat/chatController';
import { createWidgetStore, type HopplerChannel, type HopplerLanguage, type HopplerTheme, type ReportMode, type WidgetConfig } from '../store/widgetStore';
import { createApiClientTransport } from '../transport/ApiClientTransport';
import type { ChatTransport } from '../transport/ChatTransport';
import { App } from '../ui/App';
import { WidgetContext } from '../ui/WidgetContext';

export const TAG_NAME = 'hoppler-widget';

const AVAILABILITY_RECHECK_MS = 60_000;

/**
 * `<hoppler-widget channel="app" lang="de" api-url="https://..." launcher="true">`: the Hoppler assistant as a web
 * component. It renders into a shadow root, so the styles of the host page and of the widget never touch each other.
 */
export class HopplerWidgetElement extends HTMLElement {
    static observedAttributes = ['channel', 'lang', 'api-url', 'launcher', 'theme', 'privacy-url'];

    private readonly store = createWidgetStore();
    private readonly shadow = this.attachShadow({ mode: 'open' });
    private i18n: I18n = createI18n('de');
    private root?: Root;
    private transport: ChatTransport = createApiClientTransport(() => this.store.getState());
    private controller: ChatController = this.createController();
    private recheck?: ReturnType<typeof setInterval>;
    private unsubscribe?: () => void;

    connectedCallback() {
        this.syncAttributes();
        if (this.root) {
            return;
        }
        const style = document.createElement('style');
        style.textContent = css;
        const container = document.createElement('div');
        this.shadow.replaceChildren(style, container);

        this.root = createRoot(container);
        this.root.render(this.tree());
        this.watchAvailability();
    }

    disconnectedCallback() {
        this.root?.unmount();
        this.root = undefined;
        this.unsubscribe?.();
        this.unsubscribe = undefined;
        clearInterval(this.recheck);
        this.recheck = undefined;
    }

    /** `false` until the service has answered (in the app) or while it cannot be reached, so a host shows its own help button only when there is something to open. */
    get available(): boolean {
        return isAvailable(this.store.getState());
    }

    attributeChangedCallback() {
        this.syncAttributes();
    }

    /** Gives the widget what only the host knows: the access token of the logged-in user and extra report facts. */
    configure(config: WidgetConfig) {
        this.store.getState().configure(config);
    }

    /** Replaces how the widget talks to the service, e.g. with a mock in the playground. Call before the first message. */
    useTransport(transport: ChatTransport) {
        this.controller.abort();
        this.transport = transport;
        this.controller = this.createController();
        this.rerender();
        // The check before ran against the old transport.
        if (this.unsubscribe) {
            void this.controller.probe();
        }
    }

    /** Ends the conversation and forgets everything shown, e.g. on logout. */
    reset() {
        this.controller.reset();
    }

    /** Opens the panel, optionally directly in report mode, and optionally without the common questions in the welcome. */
    open(options?: { type?: ReportMode; starters?: boolean }) {
        this.store.getState().openPanel(options?.type, { hideStarters: options?.starters === false });
        if (options?.type) {
            this.controller.startReport(options.type, this.i18n.t(`report.opening.${options.type}`));
        }
    }

    close() {
        this.store.getState().closePanel();
    }

    /**
     * In the app the widget asks once whether the service answers, before anyone opens it. While it does not, the widget
     * checks again every minute and tells the host through `hoppler-availability`. The website checks nothing before the
     * chat is opened.
     */
    private watchAvailability() {
        if (this.store.getState().channel !== 'app' || this.unsubscribe) {
            return;
        }
        this.unsubscribe = this.store.subscribe((state, previous) => {
            if (isAvailable(state) !== isAvailable(previous)) {
                this.emit('hoppler-availability', { available: isAvailable(state) });
            }
        });
        const check = () => void this.controller.probe();
        check();
        this.recheck = setInterval(() => {
            if (this.store.getState().available === false) {
                check();
            }
        }, AVAILABILITY_RECHECK_MS);
    }

    private createController(): ChatController {
        return createChatController({ store: this.store, transport: this.transport });
    }

    private rerender() {
        if (this.root) {
            this.root.render(this.tree());
        }
    }

    private tree() {
        return createElement(
            WidgetContext.Provider,
            { value: { store: this.store, controller: this.controller, shadowRoot: this.shadow, emit: (name, detail) => this.emit(name, detail) } },
            createElement(I18nextProvider, { i18n: this.i18n }, createElement(App))
        );
    }

    private syncAttributes() {
        const language = parseLanguage(this.getAttribute('lang'));
        this.store.getState().setSettings({
            channel: parseChannel(this.getAttribute('channel')),
            language,
            apiUrl: (this.getAttribute('api-url') ?? '').replace(/\/+$/, ''),
            launcher: this.getAttribute('launcher') !== 'false',
            theme: parseTheme(this.getAttribute('theme')),
            privacyUrl: this.getAttribute('privacy-url') || DEFAULT_PRIVACY_URL,
        });
        if (this.i18n.language !== language) {
            void this.i18n.changeLanguage(language);
        }
    }

    private emit(name: string, detail: unknown) {
        this.dispatchEvent(new CustomEvent(name, { detail, bubbles: true, composed: true }));
    }
}

function parseChannel(value: string | null): HopplerChannel {
    return value === 'website' ? 'website' : 'app';
}

function parseTheme(value: string | null): HopplerTheme {
    return value === 'dark' ? 'dark' : 'light';
}

function parseLanguage(value: string | null): HopplerLanguage {
    return value?.toLowerCase().startsWith('en') ? 'en' : 'de';
}

export function defineHopplerWidget() {
    if (!customElements.get(TAG_NAME)) {
        customElements.define(TAG_NAME, HopplerWidgetElement);
    }
}
