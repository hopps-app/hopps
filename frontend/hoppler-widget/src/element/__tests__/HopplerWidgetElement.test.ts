import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { act, waitFor } from '@testing-library/react';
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
        expect(element.shadowRoot!.textContent).toContain('Fehler melden');
        expect(launcher(element)).toBeNull();

        await act(async () => element.close());
        await waitFor(() => expect(dialog(element)).toBeNull());
    });

    it('does not show a launcher in the DOM of the host page', async () => {
        mount();
        await waitFor(() => expect(document.querySelector('hoppler-widget')!.shadowRoot!.querySelector('button')).not.toBeNull());
        expect(document.querySelector('hoppler-widget')!.querySelector('button')).toBeNull();
    });
});
