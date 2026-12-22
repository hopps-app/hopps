import type { WidgetStore } from '../store/widgetStore';
import { TransportError, type ChatTransport, type Conversation } from '../transport/ChatTransport';
import type { AnswerBlock, FailureReason } from './blocks';

export const MAX_MESSAGE_CHARS = 2000;

export interface ChatController {
    /** Sends a question. Ignored while an answer is streaming or when the text is empty. */
    send(text: string): void;
    /** "Ausführlicher erklären": the same question again, answered as an explanation. */
    explain(answerId: string): void;
    /** Asks again after a failed answer, in the same bubble. */
    retry(answerId: string): void;
    /** Loads what is known about the person, for the greeting. */
    loadContext(): Promise<void>;
    /** Stops a running answer. */
    abort(): void;
    /** Ends the conversation and forgets what was shown. */
    reset(): void;
}

interface Dependencies {
    store: WidgetStore;
    transport: ChatTransport;
    /** Text of the "Ausführlicher erklären" message the person sees as their own bubble. */
    explainText: () => string;
    newId?: () => string;
}

/** The chat logic without any UI: sends messages, streams answers into the store and maps errors to what is shown. */
export function createChatController({ store, transport, explainText, newId = () => crypto.randomUUID() }: Dependencies): ChatController {
    let running: AbortController | null = null;

    const isBusy = () => store.getState().blocks.some(block => block.kind === 'answer' && block.status === 'streaming');

    async function ensureConversation(fresh = false): Promise<Conversation> {
        const existing = store.getState().conversation;
        if (existing && !fresh) {
            return existing;
        }
        const { channel, language, config } = store.getState();
        const conversation = await transport.startConversation({ channel, lang: language, organizationSlug: config.getOrganizationSlug?.() });
        store.getState().setConversation(conversation);
        return conversation;
    }

    async function run(answerId: string) {
        const block = store.getState().blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
        if (!block) {
            return;
        }
        const controller = new AbortController();
        running = controller;
        store.getState().updateAnswer(answerId, { text: '', status: 'streaming', failure: undefined, answer: undefined });

        try {
            let finished = false;
            // A stored conversation can be gone (e.g. the service forgot it): start a new one once.
            for (let attempt = 0; attempt < 2 && !finished; attempt++) {
                try {
                    const conversation = await ensureConversation(attempt > 0);
                    for await (const event of transport.sendMessage(conversation, block.request, controller.signal)) {
                        if (event.type === 'chunk') {
                            store.getState().updateAnswer(answerId, current => ({ text: current.text + event.text }));
                        } else {
                            store.getState().updateAnswer(answerId, { status: 'done', answer: { kind: event.kind, faqId: event.faqId } });
                            finished = true;
                        }
                    }
                    if (!finished) {
                        throw new TransportError(0);
                    }
                } catch (error) {
                    if (attempt === 0 && error instanceof TransportError && error.status === 404 && store.getState().conversation) {
                        store.getState().setConversation(null);
                        continue;
                    }
                    throw error;
                }
            }
        } catch (error) {
            if (controller.signal.aborted) {
                return;
            }
            store.getState().updateAnswer(answerId, { status: 'failed', failure: failureOf(error) });
        } finally {
            if (running === controller) {
                running = null;
            }
        }
    }

    function ask(displayText: string, request: AnswerBlock['request']) {
        const answerId = newId();
        store.getState().addBlocks({ kind: 'user', id: newId(), text: displayText }, { kind: 'answer', id: answerId, text: '', status: 'streaming', request });
        void run(answerId);
    }

    return {
        send(text) {
            const trimmed = text.trim();
            if (!trimmed || trimmed.length > MAX_MESSAGE_CHARS || isBusy()) {
                return;
            }
            store.getState().setDraft('');
            ask(trimmed, { text: trimmed, mode: 'ASK' });
        },

        explain(answerId) {
            const { blocks } = store.getState();
            const answer = blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
            if (!answer || answer.explained || isBusy()) {
                return;
            }
            store.getState().updateAnswer(answerId, { explained: true });
            ask(explainText(), { text: answer.request.text, mode: 'ASK', explain: true });
        },

        retry(answerId) {
            const answer = store.getState().blocks.find((b): b is AnswerBlock => b.kind === 'answer' && b.id === answerId);
            if (answer?.status === 'failed' && !isBusy()) {
                void run(answerId);
            }
        },

        async loadContext() {
            if (store.getState().context) {
                return;
            }
            try {
                store.getState().setContext(await transport.getContext());
            } catch {
                // The greeting works without a name.
                store.getState().setContext({ anonymous: true });
            }
        },

        abort() {
            running?.abort();
            running = null;
        },

        reset() {
            running?.abort();
            running = null;
            store.getState().clearConversation();
        },
    };
}

function failureOf(error: unknown): FailureReason {
    if (error instanceof TransportError) {
        switch (error.status) {
            case 401:
                return 'sessionExpired';
            case 429:
                return 'rateLimited';
            case 503:
                return 'answersOff';
        }
    }
    return 'network';
}
