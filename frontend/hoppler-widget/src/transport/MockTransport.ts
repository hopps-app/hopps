import { TransportError, type ChatContext, type ChatTransport, type Conversation, type SendInput, type StreamEvent } from './ChatTransport';

/** What the next answer of the mock looks like; the playground switches between them. */
export type MockScenario = 'faq' | 'explain' | 'unknown' | 'slow' | 'lost' | '401' | '429' | '503';

export interface MockOptions {
    scenario?: () => MockScenario;
    /** Pause between two chunks, in milliseconds. */
    chunkDelay?: number;
    context?: ChatContext;
}

const FAQ_ANSWER = 'Ein **Bommel** ist ein Teil der Vereinsstruktur, zum Beispiel eine Abteilung, ein Projekt oder eine Veranstaltung. Jeder Bommel hat seinen eigenen Saldo aus Einnahmen und Ausgaben.';
const EXPLANATION = [
    'Ein Bommel ist ein **Baustein der Vereinsstruktur**:',
    '',
    '- Er kann eine Abteilung, ein Projekt oder eine Veranstaltung sein.',
    '- Bommel lassen sich beliebig tief verschachteln.',
    '- Jeder Bommel zeigt seinen eigenen Saldo.',
    '',
    'Mehr dazu steht auf [hopps.app](https://hopps.app).',
].join('\n');
const UNKNOWN = 'Dazu gibt es in den Anleitungen keine Antwort. Das hopps-Team kann weiterhelfen.';

/** A transport without a backend: streams canned answers in small chunks, and can fail on demand. */
export function createMockTransport(options: MockOptions = {}): ChatTransport {
    const delay = options.chunkDelay ?? 25;
    const scenario = () => options.scenario?.() ?? 'faq';

    return {
        async getContext() {
            return options.context ?? { anonymous: false, displayName: 'Markus', organizationName: 'Testverein' };
        },

        async startConversation() {
            const current = scenario();
            if (current === '503') {
                throw new TransportError(503, 'HOPPLER_LLM_UNAVAILABLE');
            }
            return { id: crypto.randomUUID(), token: 'mock-token' } satisfies Conversation;
        },

        async *sendMessage(_conversation: Conversation, input: SendInput, signal: AbortSignal): AsyncGenerator<StreamEvent> {
            const current = scenario();
            if (current === '401') {
                throw new TransportError(401);
            }
            if (current === '429') {
                throw new TransportError(429);
            }
            if (current === '503') {
                throw new TransportError(503, 'HOPPLER_BUDGET_EXHAUSTED');
            }

            const faq = current === 'faq' && !input.explain;
            const text = faq ? FAQ_ANSWER : current === 'unknown' ? UNKNOWN : EXPLANATION;
            const chunks = text.match(/\S+\s*/g) ?? [text];
            const pause = current === 'slow' ? 400 : delay;

            await wait(current === 'slow' ? 1500 : 200, signal);
            for (let i = 0; i < chunks.length; i++) {
                if (current === 'lost' && i === Math.floor(chunks.length / 2)) {
                    throw new TransportError(0);
                }
                yield { type: 'chunk', text: chunks[i] };
                await wait(pause, signal);
            }
            yield { type: 'done', kind: faq ? 'FAQ' : current === 'unknown' ? 'UNKNOWN' : 'EXPLAIN', faqId: faq ? 'was-ist-ein-bommel' : undefined };
        },
    };
}

function wait(milliseconds: number, signal: AbortSignal): Promise<void> {
    return new Promise((resolve, reject) => {
        if (signal.aborted) {
            reject(new DOMException('Aborted', 'AbortError'));
            return;
        }
        const timer = setTimeout(resolve, milliseconds);
        signal.addEventListener(
            'abort',
            () => {
                clearTimeout(timer);
                reject(new DOMException('Aborted', 'AbortError'));
            },
            { once: true }
        );
    });
}
