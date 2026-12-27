import type { HopplerWidgetElement } from '@hopps/hoppler-widget';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { registerHopplerWidget } from '@/lib/hopplerHost';
import { HelpButton } from '../HelpButton';

describe('HelpButton', () => {
    afterEach(() => act(() => registerHopplerWidget(null)));

    it('is not rendered while the assistant is off', () => {
        const { container } = render(<HelpButton />);

        expect(container).toBeEmptyDOMElement();
    });

    it('opens the assistant and tells the drawer to close', () => {
        const open = vi.fn();
        const onOpen = vi.fn();
        render(<HelpButton onOpen={onOpen} />);

        act(() => registerHopplerWidget({ open } as unknown as HopplerWidgetElement));
        fireEvent.click(screen.getByRole('button', { name: /help|hilfe/i }));

        expect(open).toHaveBeenCalledWith({ starters: false });
        expect(onOpen).toHaveBeenCalledOnce();
    });

    it('disappears again when the widget is removed', () => {
        render(<HelpButton />);
        act(() => registerHopplerWidget({ open: vi.fn() } as unknown as HopplerWidgetElement));
        expect(screen.getByRole('button')).toBeInTheDocument();

        act(() => registerHopplerWidget(null));

        expect(screen.queryByRole('button')).toBeNull();
    });
});
