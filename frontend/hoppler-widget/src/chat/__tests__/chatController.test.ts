import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createWidgetStore } from '../../store/widgetStore';
import { TransportError, type ChatTransport, type ReportDraft, type StreamEvent } from '../../transport/ChatTransport';
import { createChatController } from '../chatController';

const noStorage = { get: () => null, set: () => {}, remove: () => {} };

function setup(
    // eslint-disable-next-line require-yield
    sendMessage: ChatTransport['sendMessage'] = async function* () {},
    startConversation: ChatTransport['startConversation'] = async () => ({ id: 'c-1', token: 't' }),
    submitReport: ChatTransport['submitReport'] = async () => ({ id: 'r-1' }),
    forwardQuestion: ChatTransport['forwardQuestion'] = async () => ({ id: 'q-1' })
) {
    const store = createWidgetStore(noStorage);
    let counter = 0;
    const uploaded: string[] = [];
    const transport: ChatTransport = {
        getContext: async () => ({ anonymous: true }),
        startConversation,
        sendMessage,
        submitReport,
        forwardQuestion,
        uploadAttachment: async (_conversation, file) => {
            uploaded.push(file.name);
            return { id: `a-${uploaded.length}` };
        },
        deleteAttachment: async () => {},
    };
    const controller = createChatController({ store, transport, newId: () => `id-${++counter}` });
    return { store, controller, uploaded };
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

    describe('reports', () => {
        const draft: ReportDraft = { type: 'BUG', topic: 'RECEIPTS', title: 'Upload geht nicht', description: 'Nichts passiert.', attachmentIds: [] };

        it('sends every message of a report in its mode and keeps the choices of the question', async () => {
            const seen: Array<string | undefined> = [];
            const { store, controller } = setup(async function* (_conversation, input) {
                seen.push(input.mode);
                yield { type: 'chunk', text: 'Wie oft?' } as const;
                yield { type: 'done', kind: 'REPORT_QUESTION', choices: ['Immer', 'Manchmal'] } as const;
            });

            controller.startReport('BUG', 'Ich möchte einen Bug melden.');
            await settle();
            controller.send('Immer');
            await settle();

            expect(seen).toEqual(['BUG', 'BUG']);
            expect(store.getState().mode).toBe('BUG');
            expect(store.getState().blocks.find(block => block.kind === 'answer')).toMatchObject({ answer: { kind: 'REPORT_QUESTION', choices: ['Immer', 'Manchmal'] } });
            // The report starts with a line in the conversation.
            expect(store.getState().blocks[0]).toMatchObject({ kind: 'reportStart', mode: 'BUG' });
        });

        it('shows the draft as a block and a newer draft closes the older one', async () => {
            const { store, controller } = setup(async function* () {
                yield { type: 'done', kind: 'REPORT_DRAFT', report: draft } as const;
            });

            controller.startReport('BUG', 'Bug');
            await settle();
            controller.send('Noch etwas');
            await settle();

            const reports = store.getState().blocks.filter(block => block.kind === 'report');
            expect(reports.map(block => block.status)).toEqual(['closed', 'draft']);
        });

        it('sends the draft once, then leaves report mode', async () => {
            const sent: unknown[] = [];
            const { store, controller } = setup(
                async function* () {
                    yield { type: 'done', kind: 'REPORT_DRAFT', report: draft } as const;
                },
                async () => ({ id: 'c-1', token: 't' }),
                async (conversation, report, meta) => {
                    sent.push({ conversation: conversation.id, report, meta });
                    return { id: 'r-1' };
                }
            );
            controller.startReport('BUG', 'Bug');
            await settle();
            const block = store.getState().blocks.find(b => b.kind === 'report')!;

            await controller.submitReport(block.id);
            await controller.submitReport(block.id);

            expect(sent).toEqual([{ conversation: 'c-1', report: draft, meta: { route: expect.any(String) } }]);
            expect(store.getState().blocks.find(b => b.kind === 'report')).toMatchObject({ status: 'sent' });
            expect(store.getState().mode).toBeNull();
        });

        it('keeps the draft when sending fails, so it can be sent again', async () => {
            let attempts = 0;
            const { store, controller } = setup(
                async function* () {
                    yield { type: 'done', kind: 'REPORT_DRAFT', report: draft } as const;
                },
                async () => ({ id: 'c-1', token: 't' }),
                async () => {
                    if (++attempts === 1) {
                        throw new TransportError(0);
                    }
                    return { id: 'r-1' };
                }
            );
            controller.startReport('BUG', 'Bug');
            await settle();
            const block = store.getState().blocks.find(b => b.kind === 'report')!;

            await controller.submitReport(block.id);
            expect(store.getState().blocks.find(b => b.kind === 'report')).toMatchObject({ status: 'failed' });
            expect(store.getState().mode).toBe('BUG');

            await controller.submitReport(block.id);
            expect(store.getState().blocks.find(b => b.kind === 'report')).toMatchObject({ status: 'sent' });
        });

        it('leaves report mode and closes the open draft on cancel', async () => {
            const { store, controller } = setup(async function* () {
                yield { type: 'done', kind: 'REPORT_DRAFT', report: draft } as const;
            });
            controller.startReport('BUG', 'Bug');
            await settle();

            controller.cancelReport();

            expect(store.getState().mode).toBeNull();
            expect(store.getState().blocks.find(b => b.kind === 'report')).toMatchObject({ status: 'closed' });
        });
    });

    describe('the offer to report', () => {
        it('keeps the suggested kind on the answer', async () => {
            const { store, controller } = setup(() => events({ type: 'chunk', text: 'Das lässt sich prüfen.' }, { type: 'done', kind: 'REPORT_SUGGESTION', suggest: 'BUG' }));

            controller.send('Der Upload geht nicht');
            await settle();

            expect(store.getState().blocks.find(b => b.kind === 'answer')).toMatchObject({ status: 'done', answer: { kind: 'REPORT_SUGGESTION', suggest: 'BUG' } });
        });

        it('starts the report in the suggested kind, or leaves the question as it is', async () => {
            const { store, controller } = setup(() => events({ type: 'done', kind: 'REPORT_SUGGESTION', suggest: 'FEATURE' }));
            controller.send('Ich wünsche mir einen Export');
            await settle();

            controller.declineReport('Nein, nur eine Frage');

            expect(store.getState().mode).toBeNull();
            expect(store.getState().blocks.filter(b => b.kind === 'answer')).toHaveLength(1);
            expect(store.getState().blocks[store.getState().blocks.length - 1]).toMatchObject({ kind: 'user', text: 'Nein, nur eine Frage' });

            controller.startReport('FEATURE', 'Ja, melden');
            expect(store.getState().mode).toBe('FEATURE');
            expect(store.getState().blocks.some(b => b.kind === 'reportStart')).toBe(true);
        });
    });

    it('loads the context again after a reset, so the greeting comes back', async () => {
        const { store, controller } = setup(() => events({ type: 'done', kind: 'FAQ' }));
        await controller.loadContext();
        expect(store.getState().context).not.toBeNull();

        controller.reset();
        expect(store.getState().context).toBeNull();
        await settle();

        expect(store.getState().context).toEqual({ anonymous: true });
    });

    describe('screenshots', () => {
        const draft: ReportDraft = { type: 'BUG', topic: 'RECEIPTS', title: 'Upload geht nicht', description: 'Nichts passiert.', attachmentIds: [] };

        beforeEach(() => {
            URL.createObjectURL = vi.fn(() => 'blob:preview');
            URL.revokeObjectURL = vi.fn();
        });
        const image = (name = 'a.png', type = 'image/png', size = 10) => new File([new Uint8Array(size)], name, { type });

        it('uploads an image, shows its preview and removes it again', async () => {
            const { store, controller, uploaded } = setup();

            expect(await controller.addScreenshot(image())).toBeNull();
            expect(uploaded).toEqual(['a.png']);
            expect(store.getState().screenshots).toMatchObject([{ id: 'a-1', status: 'ready' }]);

            await controller.removeScreenshot(store.getState().screenshots[0].key);
            expect(store.getState().screenshots).toEqual([]);
        });

        it('refuses a wrong type, a large file and a fourth image before uploading', async () => {
            const { controller, uploaded } = setup();

            expect(await controller.addScreenshot(image('a.gif', 'image/gif'))).toBe('type');
            expect(await controller.addScreenshot(image('big.png', 'image/png', 5 * 1024 * 1024 + 1))).toBe('size');
            for (const name of ['1.png', '2.png', '3.png']) {
                expect(await controller.addScreenshot(image(name))).toBeNull();
            }
            expect(await controller.addScreenshot(image('4.png'))).toBe('limit');
            expect(uploaded).toEqual(['1.png', '2.png', '3.png']);
        });

        it('answers the offer with the drop zone, and finishing it sends the answer in the report mode', async () => {
            const seen: Array<[string, string | undefined]> = [];
            const { store, controller } = setup(async function* (_conversation, input) {
                seen.push([input.text, input.mode]);
                yield { type: 'done', kind: 'REPORT_DRAFT', report: draft } as const;
            });
            store.getState().setMode('BUG');

            controller.openScreenshots('Ja, Screenshot anhängen');
            expect(store.getState().screenshotsOpen).toBe(true);
            await controller.addScreenshot(image());
            controller.finishScreenshots('Screenshot angehängt.');
            await settle();

            expect(seen).toEqual([['Screenshot angehängt.', 'BUG']]);
            expect(store.getState()).toMatchObject({ screenshotsOpen: false, screenshots: [] });
        });
    });

    describe('forwarding the question of an unknown answer', () => {
        async function unknownAnswer(forwardQuestion?: ChatTransport['forwardQuestion'], kind: 'UNKNOWN' | 'EXPLAIN' = 'UNKNOWN') {
            const setupResult = setup(
                () => events({ type: 'chunk', text: 'Dazu habe ich keine Information.' }, { type: 'done', kind }),
                async () => ({ id: 'c-1', token: 't' }),
                async () => ({ id: 'r-1' }),
                forwardQuestion
            );
            setupResult.controller.send('Gibt es eine DATEV-Schnittstelle?');
            await settle();
            const answer = setupResult.store.getState().blocks.find(b => b.kind === 'answer')!;
            return { ...setupResult, answer };
        }

        it('marks the answer as forwarded and tells the person', async () => {
            const forwarded: string[] = [];
            const { store, controller, answer } = await unknownAnswer(async conversation => {
                forwarded.push(conversation.id);
                return { id: 'q-1' };
            });
            await controller.loadContext();

            await controller.forwardQuestion(answer.id);
            await controller.forwardQuestion(answer.id);

            expect(forwarded).toEqual(['c-1']);
            expect(store.getState().blocks.find(b => b.id === answer.id)).toMatchObject({ forward: 'sent' });
            expect(store.getState().blocks.filter(b => b.kind === 'notice')).toMatchObject([{ notice: 'questionForwardedVisitor' }]);
        });

        it('keeps the offer when passing it on fails, so it can be tried again', async () => {
            let attempts = 0;
            const { store, controller, answer } = await unknownAnswer(async () => {
                if (++attempts === 1) {
                    throw new TransportError(0);
                }
                return { id: 'q-1' };
            });

            await controller.forwardQuestion(answer.id);
            expect(store.getState().blocks.find(b => b.id === answer.id)).toMatchObject({ forward: 'failed' });
            expect(store.getState().blocks.some(b => b.kind === 'notice')).toBe(false);

            await controller.forwardQuestion(answer.id);
            expect(store.getState().blocks.find(b => b.id === answer.id)).toMatchObject({ forward: 'sent' });
        });

        it('counts a question the team already has as passed on', async () => {
            const { store, controller, answer } = await unknownAnswer(async () => {
                throw new TransportError(409, 'ALREADY_FORWARDED');
            });

            await controller.forwardQuestion(answer.id);

            expect(store.getState().blocks.find(b => b.id === answer.id)).toMatchObject({ forward: 'sent' });
        });

        it('forwards only the question of an unknown answer', async () => {
            let calls = 0;
            const { store, controller, answer } = await unknownAnswer(async () => {
                calls++;
                return { id: 'q-1' };
            }, 'EXPLAIN');

            await controller.forwardQuestion(answer.id);

            expect(calls).toBe(0);
            expect(store.getState().blocks.some(b => b.kind === 'notice')).toBe(false);
        });
    });
});

describe('probe', () => {
    function probing(getContext: ChatTransport['getContext']) {
        const store = createWidgetStore(noStorage);
        const transport: ChatTransport = {
            getContext,
            startConversation: async () => ({ id: 'c-1' }),
            sendMessage: async function* () {},
            submitReport: async () => ({ id: 'r-1' }),
            forwardQuestion: async () => ({ id: 'q-1' }),
            uploadAttachment: async () => ({ id: 'a-1' }),
            deleteAttachment: async () => {},
        };
        return { store, controller: createChatController({ store, transport }) };
    }

    it('marks the service as available when it answers, and does not touch the greeting context', async () => {
        const { store, controller } = probing(async () => ({ anonymous: false }));

        expect(await controller.probe()).toBe(true);
        expect(store.getState().available).toBe(true);
        expect(store.getState().context).toBeNull();
    });

    it('marks the service as unavailable when its model does not answer', async () => {
        const { store, controller } = probing(async () => ({ anonymous: false, answersAvailable: false }));

        expect(await controller.probe()).toBe(false);
        expect(store.getState().available).toBe(false);
    });

    it.each([0, 500, 503])('marks the service as unavailable on status %i', async status => {
        const { store, controller } = probing(async () => {
            throw new TransportError(status);
        });

        expect(await controller.probe()).toBe(false);
        expect(store.getState().available).toBe(false);
    });

    it.each([401, 429])('keeps the service available on status %i, it is there', async status => {
        const { controller } = probing(async () => {
            throw new TransportError(status);
        });

        expect(await controller.probe()).toBe(true);
    });
});
