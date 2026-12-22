import { createContext, useContext } from 'react';
import { useStore } from 'zustand';
import type { ChatController } from '../chat/chatController';
import type { WidgetState, WidgetStore } from '../store/widgetStore';

export interface WidgetContextValue {
    store: WidgetStore;
    controller: ChatController;
    /** The shadow root the widget lives in, for focus handling. */
    shadowRoot: ShadowRoot;
    /** Fires a DOM event on the widget element, e.g. `hoppler:report-submitted`. */
    emit(name: string, detail: unknown): void;
}

export const WidgetContext = createContext<WidgetContextValue | null>(null);

export function useWidget(): WidgetContextValue {
    const value = useContext(WidgetContext);
    if (!value) {
        throw new Error('useWidget needs a WidgetContext');
    }
    return value;
}

export function useWidgetState<T>(selector: (state: WidgetState) => T): T {
    return useStore(useWidget().store, selector);
}
