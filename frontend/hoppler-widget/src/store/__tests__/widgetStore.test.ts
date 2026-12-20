import { describe, expect, it } from 'vitest';
import type { SafeStorage } from '../../lib/safeStorage';
import { CONVERSATION_KEY, createWidgetStore } from '../widgetStore';

function memoryStorage(initial: Record<string, string> = {}): SafeStorage & { data: Record<string, string> } {
    const data = { ...initial };
    return {
        data,
        get: key => data[key] ?? null,
        set: (key, value) => {
            data[key] = value;
        },
        remove: key => {
            delete data[key];
        },
    };
}

describe('widget store', () => {
    it('keeps the conversation in session storage so a reload keeps the chat', () => {
        const session = memoryStorage();
        createWidgetStore(session).getState().setConversation({ id: 'c-1', token: 'tok' });

        expect(JSON.parse(session.data[CONVERSATION_KEY])).toEqual({ id: 'c-1', token: 'tok' });
        expect(createWidgetStore(session).getState().conversation).toEqual({ id: 'c-1', token: 'tok' });
    });

    it('forgets the conversation when it is cleared', () => {
        const session = memoryStorage();
        const store = createWidgetStore(session);
        store.getState().setConversation({ id: 'c-1' });
        store.getState().setConversation(null);

        expect(session.data[CONVERSATION_KEY]).toBeUndefined();
    });

    it('ignores broken stored data', () => {
        expect(createWidgetStore(memoryStorage({ [CONVERSATION_KEY]: '{not json' })).getState().conversation).toBeNull();
        expect(createWidgetStore(memoryStorage({ [CONVERSATION_KEY]: '{"id":42}' })).getState().conversation).toBeNull();
    });

    it('does not store messages or uploads', () => {
        const session = memoryStorage();
        const store = createWidgetStore(session);
        store.getState().addMessage({ id: 'm-1', role: 'user', text: 'Hallo' });
        store.getState().setUpload({ id: 'u-1', name: 'a.png', status: 'uploading' });

        expect(session.data).toEqual({});
    });

    it('updates an upload in place', () => {
        const store = createWidgetStore(memoryStorage());
        store.getState().setUpload({ id: 'u-1', name: 'a.png', status: 'uploading' });
        store.getState().setUpload({ id: 'u-1', name: 'a.png', status: 'done' });

        expect(store.getState().uploads).toEqual([{ id: 'u-1', name: 'a.png', status: 'done' }]);
    });

    it('opens in report mode and leaves it on close', () => {
        const store = createWidgetStore(memoryStorage());
        store.getState().openPanel('BUG');
        expect(store.getState()).toMatchObject({ open: true, mode: 'BUG' });

        store.getState().closePanel();
        expect(store.getState()).toMatchObject({ open: false, mode: null });
    });
});
