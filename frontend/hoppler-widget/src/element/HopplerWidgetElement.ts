import { createElement } from 'react';
import { createRoot, type Root } from 'react-dom/client';
import { I18nextProvider } from 'react-i18next';
import type { i18n as I18n } from 'i18next';
import css from '../styles/widget.css?inline';
import { createI18n } from '../i18n/createI18n';
import { createWidgetStore, type HopplerChannel, type HopplerLanguage, type ReportMode, type WidgetConfig } from '../store/widgetStore';
import { App } from '../ui/App';
import { WidgetContext } from '../ui/WidgetContext';

export const TAG_NAME = 'hoppler-widget';

/**
 * `<hoppler-widget channel="app" lang="de" api-url="https://..." launcher="true">`: the Hoppler assistant as a web
 * component. It renders into a shadow root, so the styles of the host page and of the widget never touch each other.
 */
export class HopplerWidgetElement extends HTMLElement {
    static observedAttributes = ['channel', 'lang', 'api-url', 'launcher'];

    private readonly store = createWidgetStore();
    private readonly shadow = this.attachShadow({ mode: 'open' });
    private i18n: I18n = createI18n('de');
    private root?: Root;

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
        this.root.render(
            createElement(
                WidgetContext.Provider,
                { value: { store: this.store, shadowRoot: this.shadow, emit: (name, detail) => this.emit(name, detail) } },
                createElement(I18nextProvider, { i18n: this.i18n }, createElement(App))
            )
        );
    }

    disconnectedCallback() {
        this.root?.unmount();
        this.root = undefined;
    }

    attributeChangedCallback() {
        this.syncAttributes();
    }

    /** Gives the widget what only the host knows: the access token of the logged-in user and extra report facts. */
    configure(config: WidgetConfig) {
        this.store.getState().configure(config);
    }

    /** Opens the panel, optionally directly in report mode. */
    open(options?: { type?: ReportMode }) {
        this.store.getState().openPanel(options?.type);
    }

    close() {
        this.store.getState().closePanel();
    }

    private syncAttributes() {
        const language = parseLanguage(this.getAttribute('lang'));
        this.store.getState().setSettings({
            channel: parseChannel(this.getAttribute('channel')),
            language,
            apiUrl: (this.getAttribute('api-url') ?? '').replace(/\/+$/, ''),
            launcher: this.getAttribute('launcher') !== 'false',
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

function parseLanguage(value: string | null): HopplerLanguage {
    return value?.toLowerCase().startsWith('en') ? 'en' : 'de';
}

export function defineHopplerWidget() {
    if (!customElements.get(TAG_NAME)) {
        customElements.define(TAG_NAME, HopplerWidgetElement);
    }
}
