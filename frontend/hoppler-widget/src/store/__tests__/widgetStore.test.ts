import { describe, expect, it } from 'vitest';
import type { SafeStorage } from '../../lib/safeStorage';
import { CHAT_KEY, createWidgetStore } from '../widgetStore';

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

const question = { kind: 'user', id: 'u-1', text: 'Hallo' } as const;
const answer = { kind: 'answer', id: 'a-1', text: 'Hi', status: 'done', request: { text: 'Hallo' } } as const;

describe('widget store', () => {
    it('keeps conversation and messages in session storage so a reload keeps the chat', () => {
        const session = memoryStorage();
        const store = createWidgetStore(session);
        store.getState().setConversation({ id: 'c-1', token: 'tok' });
        store.getState().addBlocks(question, answer);

        const reloaded = createWidgetStore(session).getState();
        expect(reloaded.conversation).toEqual({ id: 'c-1', token: 'tok' });
        expect(reloaded.blocks).toEqual([question, answer]);
    });

    it('marks an answer that was streaming at reload as failed, so it can be retried', () => {
        const session = memoryStorage();
        const store = createWidgetStore(session);
        store.getState().setConversation({ id: 'c-1' });
        store.getState().addBlocks(question, { ...answer, status: 'streaming', text: 'Ha' });

        const [, restored] = createWidgetStore(session).getState().blocks;
        expect(restored).toMatchObject({ status: 'failed', failure: 'network', text: 'Ha' });
    });

    it('forgets everything when the conversation is cleared', () => {
        const session = memoryStorage();
        const store = createWidgetStore(session);
        store.getState().setConversation({ id: 'c-1' });
        store.getState().addBlocks(question);
        store.getState().clearConversation();

        expect(session.data[CHAT_KEY]).toBeUndefined();
        expect(store.getState()).toMatchObject({ conversation: null, blocks: [], draft: '' });
    });

    it('ignores broken stored data', () => {
        expect(createWidgetStore(memoryStorage({ [CHAT_KEY]: '{not json' })).getState().blocks).toEqual([]);
        expect(createWidgetStore(memoryStorage({ [CHAT_KEY]: '{"conversation":{"id":42},"blocks":"x"}' })).getState()).toMatchObject({ conversation: null, blocks: [] });
    });

    it('updates an answer in place, with a value or from the previous one', () => {
        const store = createWidgetStore(memoryStorage());
        store.getState().addBlocks(question, { ...answer, status: 'streaming', text: '' });
        store.getState().updateAnswer('a-1', current => ({ text: current.text + 'Ha' }));
        store.getState().updateAnswer('a-1', current => ({ text: current.text + 'llo' }));
        store.getState().updateAnswer('a-1', { status: 'done' });

        expect(store.getState().blocks[1]).toMatchObject({ text: 'Hallo', status: 'done' });
    });

    it('opens in report mode and keeps it while the panel is closed and opened again', () => {
        const store = createWidgetStore(memoryStorage());
        store.getState().openPanel('BUG');
        expect(store.getState()).toMatchObject({ open: true, mode: 'BUG' });

        store.getState().closePanel();
        expect(store.getState()).toMatchObject({ open: false, mode: 'BUG' });
        store.getState().openPanel();
        expect(store.getState()).toMatchObject({ open: true, mode: 'BUG' });

        store.getState().setMode(null);
        expect(store.getState().mode).toBeNull();
    });
});
