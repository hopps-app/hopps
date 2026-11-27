import { render } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';

type Hook = typeof import('../use-unsaved-changes-warning');

/** Fires the event the browser sends before it leaves the page; prevented means the browser asks. */
function browserWouldAsk(): boolean {
    const event = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
}

describe('useUnsavedChangesWarning – leaving the page', () => {
    let hook: Hook;

    beforeEach(async () => {
        // allowLeavingPage() holds until the page is gone; a fresh module stands in for the next page load.
        vi.resetModules();
        hook = await import('../use-unsaved-changes-warning');
    });

    function DirtyForm() {
        hook.useUnsavedChangesWarning(true);
        return null;
    }

    it('lets the browser ask before it leaves a form with unsaved changes', () => {
        const { unmount } = render(<DirtyForm />);

        expect(browserWouldAsk()).toBe(true);
        unmount();
    });

    it('does not ask again once the app asked and the user agreed to leave', () => {
        const { unmount } = render(<DirtyForm />);

        hook.allowLeavingPage();

        expect(browserWouldAsk()).toBe(false);
        unmount();
    });
});
