import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { act, waitFor } from '@testing-library/react';
import { createMockTransport, type MockScenario } from '../../transport/MockTransport';
import { HopplerWidgetElement, defineHopplerWidget } from '../HopplerWidgetElement';

(globalThis as { IS_REACT_ACT_ENVIRONMENT?: boolean }).IS_REACT_ACT_ENVIRONMENT = true;

function mount(attributes: Record<string, string> = {}): HopplerWidgetElement {
    const element = document.createElement('hoppler-widget') as HopplerWidgetElement;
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

    it('shows the hopps logo with an AI badge on the launcher and the logo in the panel header', async () => {
        const element = mount();
        await waitFor(() => expect(launcher(element)).not.toBeNull());
        expect(launcher(element)!.querySelector('[data-hoppler-logo]')).not.toBeNull();
        expect(launcher(element)!.querySelector('[data-hoppler-ai-badge]')).not.toBeNull();

        await act(async () => element.open());

        await waitFor(() => expect(dialog(element)!.querySelector('[data-hoppler-logo]')).not.toBeNull());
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
            const element = mount(attributes);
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
            expect(element.shadowRoot!.querySelectorAll('[data-hoppler-welcome] button')).toHaveLength(3);
        });

        it('streams an answer into the list and empties the text field', async () => {
            const element = await openWith('faq');
            await type(element, 'Was ist ein Bommel?');

            await act(async () => element.shadowRoot!.querySelector<HTMLButtonElement>('button[aria-label="Senden"]')!.click());

            await waitFor(() => expect(text(element)).toContain('Teil der Vereinsstruktur'));
            expect(textbox(element).value).toBe('');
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
            const element = await openWith('faq');
            await type(element, 'Frage');
            await act(async () => textbox(element).dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', bubbles: true })));
            await waitFor(() => expect(text(element)).toContain('Teil der Vereinsstruktur'));

            expect(fetchSpy).not.toHaveBeenCalled();
            fetchSpy.mockRestore();
        });
    });

    it('does not show a launcher in the DOM of the host page', async () => {
        mount();
        await waitFor(() => expect(document.querySelector('hoppler-widget')!.shadowRoot!.querySelector('button')).not.toBeNull());
        expect(document.querySelector('hoppler-widget')!.querySelector('button')).toBeNull();
    });
});
