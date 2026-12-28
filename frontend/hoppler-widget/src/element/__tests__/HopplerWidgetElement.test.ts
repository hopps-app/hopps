import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, waitFor } from '@testing-library/react';
import { createMockTransport, type MockScenario } from '../../transport/MockTransport';
import { HopplerWidgetElement, defineHopplerWidget } from '../HopplerWidgetElement';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

function mount(attributes: Record<string, string> = {}): HopplerWidgetElement {
    const element = document.createElement('hoppler-widget') as HopplerWidgetElement;
    // In the app the launcher waits for the service to answer, which these tests have none for.
    element.setAttribute('channel', 'website');
    Object.entries(attributes).forEach(([name, value]) => element.setAttribute(name, value));
    document.body.appendChild(element);
    return element;
}

const launcher = (element: HopplerWidgetElement) => element.shadowRoot!.querySelector<HTMLButtonElement>('[data-hoppler-launcher]');
const dialog = (element: HopplerWidgetElement) => element.shadowRoot!.querySelector('[role="dialog"]');

describe('<hoppler-widget>', () => {
    beforeAll(() => defineHopplerWidget());
    afterEach(() => {
        document.body.replaceChildren();
        sessionStorage.clear();
        localStorage.clear();
    });

    it('renders a launcher in its shadow root, with the styles next to it', async () => {
        const element = mount({ lang: 'de' });

        await waitFor(() => expect(launcher(element)).toHaveAttribute('aria-label', 'Hoppler öffnen'));
        expect(element.shadowRoot!.querySelector('style')).not.toBeNull();
        expect(document.body.querySelector('button')).toBeNull();
    });

    it('shows the Hoppler image on the launcher and in the panel header', async () => {
        const element = mount();
        await waitFor(() => expect(launcher(element)).not.toBeNull());
        expect(launcher(element)!.querySelector('img')).not.toBeNull();
        expect(launcher(element)!.querySelector('[data-hoppler-ai-badge]')).toBeNull();

        await act(async () => element.open());

        await waitFor(() => expect(dialog(element)!.querySelector('[data-hoppler-avatar]')).not.toBeNull());
        expect(dialog(element)!.querySelector('[data-hoppler-ai-badge]')).toBeNull();
    });

    it('opens the panel from the launcher and closes it with Escape, focus going back to the launcher', async () => {
        const element = mount();
        await waitFor(() => expect(launcher(element)).not.toBeNull());

        await act(async () => launcher(element)!.click());
        await waitFor(() => expect(dialog(element)).not.toBeNull());
        expect(launcher(element)).toBeNull();

        await act(async () => {
            dialog(element)!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
        });
        await waitFor(() => expect(dialog(element)).toBeNull());
        await waitFor(() => expect(element.shadowRoot!.activeElement).toBe(launcher(element)));
    });

    it('follows the lang attribute', async () => {
        const element = mount({ lang: 'de' });
        await waitFor(() => expect(launcher(element)).toHaveAttribute('aria-label', 'Hoppler öffnen'));

        await act(async () => element.setAttribute('lang', 'en'));

        await waitFor(() => expect(launcher(element)).toHaveAttribute('aria-label', 'Open Hoppler'));
    });

    it('hides its launcher when the host opens it itself', async () => {
        const element = mount({ launcher: 'false' });

        await act(async () => element.open({ type: 'BUG' }));

        await waitFor(() => expect(dialog(element)).not.toBeNull());
        expect(launcher(element)).toBeNull();

        await act(async () => element.close());
        await waitFor(() => expect(dialog(element)).toBeNull());
    });

    describe('chat', () => {
        const textbox = (element: HopplerWidgetElement) => element.shadowRoot!.querySelector<HTMLTextAreaElement>('textarea')!;
        const text = (element: HopplerWidgetElement) => element.shadowRoot!.textContent ?? '';

        async function openWith(scenario: MockScenario, attributes: Record<string, string> = {}) {
            const element = mount({ channel: 'app', ...attributes });
            element.useTransport(createMockTransport({ scenario: () => scenario, chunkDelay: 0 }));
            await act(async () => element.open());
            return element;
        }

        async function type(element: HopplerWidgetElement, value: string) {
            await act(async () => {
                const field = textbox(element);
                Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, 'value')!.set!.call(field, value);
                field.dispatchEvent(new Event('input', { bubbles: true }));
            });
        }

        it('greets by name and offers three starter questions', async () => {
            const element = await openWith('faq', { lang: 'de' });

            await waitFor(() => expect(text(element)).toContain('Hi Markus'));
            expect(element.shadowRoot!.querySelectorAll('[data-hoppler-starters] button')).toHaveLength(3);
        });

        it('offers a card for every kind of report and runs a bug report to the sent notice', async () => {
            const element = await openWith('faq', { lang: 'de' });
            await waitFor(() => expect(text(element)).toContain('Beschwerde'));

            const tile = Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('[data-hoppler-welcome] button')).find(b => b.textContent === 'Bug')!;
            await act(async () => tile.click());
            await waitFor(() => expect(text(element)).toContain('Wie oft passiert das?'));
            // While the options are open the text field is folded away and out of use; "Etwas anderes" brings it back.
            expect(element.shadowRoot!.querySelector('textarea')!.closest('[inert]')).not.toBeNull();
            await act(async () => Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('button')).find(b => b.textContent === 'Etwas anderes …')!.click());
            expect(element.shadowRoot!.querySelector('textarea')!.closest('[inert]')).toBeNull();
            await act(async () => Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('button')).find(b => b.textContent === 'Manchmal')!.click());

            // The screenshot is offered before the draft; without one the draft follows.
            await waitFor(() => expect(text(element)).toContain('Soll einer angehängt werden?'));
            await act(async () => Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('button')).find(b => b.textContent === 'Nein, ohne Screenshot')!.click());

            await waitFor(() => expect(text(element)).toContain('Entwurf der Meldung'));
            // The options stay as a record: the chosen one is marked, the others cannot be tapped any more.
            expect(element.shadowRoot!.querySelector('textarea')!.closest('[inert]')).toBeNull();
            const options = Array.from(element.shadowRoot!.querySelector('ul[aria-label]')!.querySelectorAll<HTMLButtonElement>('button'));
            expect(options.map(b => [b.textContent, b.disabled, b.getAttribute('aria-pressed')])).toEqual([
                ['Immer', true, 'false'],
                ['Manchmal', true, 'true'],
                ['Nur einmal', true, 'false'],
            ]);
            expect(text(element)).toContain('Beleg lässt sich nicht hochladen');
            await act(async () => Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('button')).find(b => b.textContent === 'Senden')!.click());

            await waitFor(() => expect(text(element)).toContain('Danke, das hopps-Team hat die Meldung erhalten.'));
        });

        it('replaces the text field with a drop zone when a screenshot is wanted', async () => {
            const element = await openWith('faq', { lang: 'de' });
            await waitFor(() => expect(text(element)).toContain('Beschwerde'));
            const click = async (label: string) =>
                act(async () => Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('button')).find(b => b.textContent === label)!.click());

            await click('Bug');
            await waitFor(() => expect(text(element)).toContain('Wie oft passiert das?'));
            await click('Manchmal');
            await waitFor(() => expect(text(element)).toContain('Soll einer angehängt werden?'));
            await click('Ja, Screenshot anhängen');

            expect(text(element)).toContain('Screenshot hierher ziehen oder auswählen');
            expect(element.shadowRoot!.querySelector('textarea')).toBeNull();

            await click('Ohne Screenshot weiter');
            await waitFor(() => expect(text(element)).toContain('Entwurf der Meldung'));
            expect(text(element)).not.toContain('Screenshot hierher ziehen');
        });

        it('streams an answer into the list and empties the text field', async () => {
            const element = await openWith('faq');
            await type(element, 'Was ist ein Bommel?');

            await act(async () => element.shadowRoot!.querySelector<HTMLButtonElement>('button[aria-label="Senden"]')!.click());

            await waitFor(() => expect(text(element)).toContain('Teil der Vereinsstruktur'));
            expect(textbox(element).value).toBe('');
        });

        it('copies a question and an answer as plain text', async () => {
            const writeText = vi.fn(async () => {});
            Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
            const element = await openWith('faq');
            await type(element, 'Was ist ein Bommel?');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(element.shadowRoot!.querySelectorAll('[data-hoppler-copy]')).toHaveLength(2));
            const [questionCopy, answerCopy] = Array.from(element.shadowRoot!.querySelectorAll<HTMLButtonElement>('[data-hoppler-copy]'));

            await act(async () => questionCopy.click());
            await act(async () => answerCopy.click());

            expect(writeText).toHaveBeenNthCalledWith(1, 'Was ist ein Bommel?');
            expect(writeText).toHaveBeenNthCalledWith(2, expect.stringContaining('**Bommel** ist ein Teil der Vereinsstruktur'));
            await waitFor(() => expect(answerCopy).toHaveAttribute('aria-label', 'Kopiert'));
        });

        it('offers to report a problem and declines without asking the model again', async () => {
            const element = await openWith('suggest');
            await type(element, 'Der Upload geht nicht');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(text(element)).toContain('Soll das als Bug gemeldet werden?'));

            const no = Array.from(element.shadowRoot!.querySelectorAll('button')).find(b => b.textContent?.includes('Nein, nur eine Frage'))!;
            await act(async () => no.click());

            expect(text(element)).toContain('Nein, nur eine Frage');
            expect(textbox(element).closest('[inert]')).toBeNull();
        });

        it('leaves out the common questions when opened without them, and brings them back from the launcher', async () => {
            const element = await openWith('explain');
            expect(text(element)).toContain('Häufige Fragen');

            await act(async () => element.close());
            await act(async () => element.open({ starters: false }));
            expect(text(element)).not.toContain('Häufige Fragen');
            expect(text(element)).not.toContain('Oder dem Team melden');
            expect(text(element)).toContain('Bug');

            await act(async () => element.close());
            await act(async () => element.open());
            expect(text(element)).toContain('Häufige Fragen');
        });

        it('sends with Enter, but not with Shift+Enter', async () => {
            const element = await openWith('unknown');
            await type(element, 'Wetter?');

            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, bubbles: true })));
            expect(text(element)).not.toContain('Eigene Nachricht');

            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(text(element)).toContain('Das hopps-Team kann weiterhelfen'));
        });

        it('keeps the partial text of a lost answer and retries without a second question bubble', async () => {
            let scenario: MockScenario = 'lost';
            const element = mount();
            element.useTransport(createMockTransport({ scenario: () => scenario, chunkDelay: 0 }));
            await act(async () => element.open());
            await type(element, 'Frage');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));

            await waitFor(() => expect(text(element)).toContain('Die Antwort ist nicht angekommen.'));
            scenario = 'explain';
            await act(async () => Array.from(element.shadowRoot!.querySelectorAll('button')).find(b => b.textContent === 'Erneut versuchen')!.click());

            await waitFor(() => expect(text(element)).toContain('Mehr dazu steht auf'));
            expect(text(element)).not.toContain('Die Antwort ist nicht angekommen.');
            expect(element.shadowRoot!.querySelectorAll('[data-hoppler-user]')).toHaveLength(1);
        });

        it.each([
            ['503', 'Antworten sind gerade nicht möglich'],
            ['429', 'zu viele Nachrichten'],
            ['401', 'Sitzung ist abgelaufen'],
        ] as const)('shows the %s notice', async (scenario, expected) => {
            const element = await openWith(scenario);
            await type(element, 'Frage');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));

            await waitFor(() => expect(text(element)).toContain(expected));
        });

        it('follows the language and the theme attribute', async () => {
            const element = await openWith('faq', { lang: 'en' });
            await waitFor(() => expect(text(element)).toContain('Hi Markus, I’m Hoppler'));

            await act(async () => element.setAttribute('lang', 'de'));
            await waitFor(() => expect(text(element)).toContain('ich bin Hoppler'));
            await act(async () => element.setAttribute('theme', 'dark'));
            expect(element.getAttribute('theme')).toBe('dark');
        });

        it('starts a new conversation with the plus button', async () => {
            const element = await openWith('unknown');
            await type(element, 'Wetter?');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(text(element)).toContain('Eigene Nachricht'));

            await act(async () => element.shadowRoot!.querySelector<HTMLButtonElement>('button[aria-label="Neues Gespräch"]')!.click());

            await waitFor(() => expect(text(element)).not.toContain('Eigene Nachricht'));
        });

        it('makes no network request with the mock transport', async () => {
            const fetchSpy = vi.spyOn(globalThis, 'fetch');
            const element = await openWith('faq', { channel: 'website' });
            await type(element, 'Frage');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(text(element)).toContain('Teil der Vereinsstruktur'));

            expect(fetchSpy).not.toHaveBeenCalled();
            fetchSpy.mockRestore();
        });
    });

    describe('focus', () => {
        const originalMatchMedia = window.matchMedia;
        afterEach(() => {
            window.matchMedia = originalMatchMedia;
        });

        const asPhone = () => {
            window.matchMedia = ((query: string) => ({
                matches: query.includes('max-width: 767px'),
                media: query,
                addEventListener: () => {},
                removeEventListener: () => {},
            })) as unknown as typeof window.matchMedia;
        };
        const tab = (element: HopplerWidgetElement, shiftKey = false) =>
            act(async () => {
                dialog(element)!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', shiftKey, bubbles: true }));
            });
        const buttons = (element: HopplerWidgetElement) => Array.from(dialog(element)!.querySelectorAll<HTMLElement>('button:not([disabled]), a[href], textarea'));

        it('stays inside the full screen panel on a phone when tabbing past the ends', async () => {
            asPhone();
            const element = mount();
            await act(async () => element.open());
            await waitFor(() => expect(dialog(element)).toHaveAttribute('aria-modal', 'true'));
            const focusable = buttons(element);

            focusable[focusable.length - 1].focus();
            await tab(element);
            expect(element.shadowRoot!.activeElement).toBe(focusable[0]);

            focusable[0].focus();
            await tab(element, true);
            expect(element.shadowRoot!.activeElement).toBe(focusable[focusable.length - 1]);
        });

        it('leaves the focus alone on desktop, where the panel is not modal', async () => {
            const element = mount();
            await act(async () => element.open());
            await waitFor(() => expect(dialog(element)).not.toBeNull());
            expect(dialog(element)).not.toHaveAttribute('aria-modal');

            const event = new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true });
            buttons(element)[buttons(element).length - 1].focus();
            await act(async () => {
                dialog(element)!.dispatchEvent(event);
            });

            expect(event.defaultPrevented).toBe(false);
        });

        it('keeps Escape from reaching the host page', async () => {
            const element = mount();
            const onWindow = vi.fn();
            window.addEventListener('keydown', onWindow);
            await act(async () => element.open());
            await waitFor(() => expect(dialog(element)).not.toBeNull());

            await act(async () => {
                dialog(element)!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, composed: true }));
            });
            window.removeEventListener('keydown', onWindow);

            await waitFor(() => expect(dialog(element)).toBeNull());
            expect(onWindow).not.toHaveBeenCalled();
        });
    });

    it('does not show a launcher in the DOM of the host page', async () => {
        mount();
        await waitFor(() => expect(document.querySelector('hoppler-widget')!.shadowRoot!.querySelector('button')).not.toBeNull());
        expect(document.querySelector('hoppler-widget')!.querySelector('button')).toBeNull();
    });
});
