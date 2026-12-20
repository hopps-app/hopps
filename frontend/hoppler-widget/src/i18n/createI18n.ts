import i18next, { type i18n } from 'i18next';
import de from '../locales/de.json';
import en from '../locales/en.json';
import type { HopplerLanguage } from '../store/widgetStore';

/** The widget's own i18next instance, never the one of the host page. */
export function createI18n(language: HopplerLanguage): i18n {
    const instance = i18next.createInstance();
    void instance.init({
        lng: language,
        fallbackLng: 'de',
        resources: { de: { translation: de }, en: { translation: en } },
        // Keys are flat strings with dots, e.g. "panel.title".
        keySeparator: false,
        interpolation: { escapeValue: false },
        initAsync: false,
    });
    return instance;
}
