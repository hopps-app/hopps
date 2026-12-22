import { describe, expect, it } from 'vitest';
import { createWidgetStore } from '../../store/widgetStore';
import { TransportError, type ChatTransport, type StreamEvent } from '../../transport/ChatTransport';
import { createChatController } from '../chatController';

const noStorage = { get: () => null, set: () => {}, remove: () => {} };

function setup(sendMessage: ChatTransport['sendMessage'], startConversation: ChatTransport['startConversation'] = async () => ({ id: 'c-1', token: 't' })) {
    const store = createWidgetStore(noStorage);
    let counter = 0;
    const transport: ChatTransport = { getContext: async () => ({ anonymous: true }), startConversation, sendMessage };
    const controller = createChatController({ store, transport, explainText: () => 'Ausführlicher erklären', newId: () => `id-${++counter}` });
    return { store, controller };
}

async function* events(...list: Array<StreamEvent | Error>): AsyncGenerator<StreamEvent> {
    for (const item of list) {
        if (item instanceof Error) {
            throw item;
        }
        yield item;
    }
}

const settle = () => new Promise(resolve => setTimeout(resolve, 0));

describe('chat controller', () => {
    it('streams the answer into one bubble and starts the conversation once', async () => {
        let started = 0;
        const { store, controller } = setup(
            () => events({ type: 'chunk', text: 'Ein ' }, { type: 'chunk', text: 'Bommel' }, { type: 'done', kind: 'FAQ', faqId: 'bommel' }),
            async () => ({ id: `c-${++started}` })
        );

        controller.send('Was ist ein Bommel?');
        await settle();
        controller.send('Und noch eine?');
        await settle();

        const blocks = store.getState().blocks;
        expect(blocks.map(b => b.kind)).toEqual(['user', 'answer', 'user', 'answer']);
        expect(blocks[1]).toMatchObject({ text: 'Ein Bommel', status: 'done', answer: { kind: 'FAQ', faqId: 'bommel' } });
        expect(started).toBe(1);
    });

    it('ignores empty text, too long text and a second message while answering', async () => {
        let release: () => void = () => {};
        const gate = new Promise<void>(resolve => (release = resolve));
        const { store, controller } = setup(async function* () {
            await gate;
            yield { type: 'done', kind: 'EXPLAIN' } as const;
        });

        controller.send('   ');
        controller.send('x'.repeat(2001));
        expect(store.getState().blocks).toHaveLength(0);

        controller.send('Erste');
        controller.send('Zweite');
        expect(store.getState().blocks).toHaveLength(2);
        release();
        await settle();
    });

    it('asks for the explanation with the same question and the explain flag, once', async () => {
        const requests: unknown[] = [];
        const { store, controller } = setup(async function* (_c, input) {
            requests.push(input);
            yield { type: 'chunk', text: 'Text' } as const;
            yield { type: 'done', kind: 'FAQ' } as const;
        });

        controller.send('Was ist ein Bommel?');
        await settle();
        controller.explain('id-1');
        await settle();
        controller.explain('id-1');
        await settle();

        expect(requests).toEqual([
            { text: 'Was ist ein Bommel?', mode: 'ASK' },
            { text: 'Was ist ein Bommel?', mode: 'ASK', explain: true },
        ]);
        expect(store.getState().blocks.filter(b => b.kind === 'user').map(b => b.text)).toEqual(['Was ist ein Bommel?', 'Ausführlicher erklären']);
    });

    it('keeps the partial text of a lost answer and retries in the same bubble', async () => {
        let attempt = 0;
        const { store, controller } = setup(() => (++attempt === 1 ? events({ type: 'chunk', text: 'Ein hal' }, new TransportError(0)) : events({ type: 'chunk', text: 'Ganz' }, { type: 'done', kind: 'EXPLAIN' })));

        controller.send('Frage');
        await settle();
        expect(store.getState().blocks[1]).toMatchObject({ status: 'failed', failure: 'network', text: 'Ein hal' });

        controller.retry('id-1');
        await settle();

        expect(store.getState().blocks).toHaveLength(2);
        expect(store.getState().blocks[1]).toMatchObject({ status: 'done', text: 'Ganz' });
    });

    it.each([
        [401, 'sessionExpired'],
        [429, 'rateLimited'],
        [503, 'answersOff'],
        [500, 'network'],
    ])('maps status %i to %s', async (status, failure) => {
        const { store, controller } = setup(() => events(new TransportError(status)));

        controller.send('Frage');
        await settle();

        expect(store.getState().blocks[1]).toMatchObject({ status: 'failed', failure });
    });

    it('treats a stream that ends without done as a lost connection', async () => {
        const { store, controller } = setup(() => events({ type: 'chunk', text: 'Halb' }));

        controller.send('Frage');
        await settle();

        expect(store.getState().blocks[1]).toMatchObject({ status: 'failed', failure: 'network' });
    });

    it('starts a new conversation once when the stored one is unknown to the service', async () => {
        const used: string[] = [];
        let started = 0;
        const { store, controller } = setup(
            (conversation) => {
                used.push(conversation.id);
                return conversation.id === 'old' ? events(new TransportError(404)) : events({ type: 'chunk', text: 'Ok' }, { type: 'done', kind: 'EXPLAIN' });
            },
            async () => ({ id: `new-${++started}` })
        );
        store.getState().setConversation({ id: 'old' });

        controller.send('Frage');
        await settle();

        expect(used).toEqual(['old', 'new-1']);
        expect(store.getState().blocks[1]).toMatchObject({ status: 'done', text: 'Ok' });
    });

    it('forgets everything on reset', async () => {
        const { store, controller } = setup(() => events({ type: 'done', kind: 'EXPLAIN' }));
        controller.send('Frage');
        await settle();

        controller.reset();

        expect(store.getState()).toMatchObject({ blocks: [], conversation: null });
    });
});
