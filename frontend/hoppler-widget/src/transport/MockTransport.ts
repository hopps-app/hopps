import { TransportError, type ChatContext, type ChatTransport, type Conversation, type SendInput, type StreamEvent } from './ChatTransport';

/** What the next answer of the mock looks like; the playground switches between them. */
export type MockScenario = 'faq' | 'explain' | 'unknown' | 'suggest' | 'slow' | 'lost' | '401' | '429' | '503';

const REPORT_QUESTION = 'Wie oft passiert das?';
const REPORT_OFFER_TEXT = 'Danke.';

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
    let reportMessages = 0;

    return {
        async getContext() {
            return options.context ?? { anonymous: false, displayName: 'Markus', organizationName: 'Testverein', reportKinds: ['BUG', 'FEATURE', 'COMPLAINT'] };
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
            if (input.mode && input.mode !== 'ASK' && current !== '401' && current !== '429' && current !== '503') {
                yield* reportAnswer(input, ++reportMessages, signal);
                return;
            }
            if (current === '401') {
                throw new TransportError(401);
            }
            if (current === '429') {
                throw new TransportError(429);
            }
            if (current === '503') {
                throw new TransportError(503, 'HOPPLER_BUDGET_EXHAUSTED');
            }

            const faq = current === 'faq';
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
            if (current === 'suggest') {
                yield { type: 'done', kind: 'REPORT_SUGGESTION', suggest: 'BUG' };
                return;
            }
            yield { type: 'done', kind: faq ? 'FAQ' : current === 'unknown' ? 'UNKNOWN' : 'EXPLAIN', faqId: faq ? 'was-ist-ein-bommel' : undefined };
        },

        async submitReport() {
            await new Promise(resolve => setTimeout(resolve, 400));
            return { id: crypto.randomUUID() };
        },

        async forwardQuestion() {
            await new Promise(resolve => setTimeout(resolve, 400));
            return { id: crypto.randomUUID() };
        },

        async uploadAttachment() {
            await new Promise(resolve => setTimeout(resolve, 400));
            return { id: crypto.randomUUID() };
        },

        async deleteAttachment() {},
    };
}

/** The first message of a report gets a question with choices, the second the offer of a screenshot, the third the draft. */
async function* reportAnswer(input: SendInput, count: number, signal: AbortSignal): AsyncGenerator<StreamEvent> {
    await wait(300, signal);
    if (count >= 3) {
        // The draft has no text of its own, the card says what it is.
        yield {
            type: 'done',
            kind: 'REPORT_DRAFT',
            report: { type: input.mode as 'BUG', topic: 'RECEIPTS', title: 'Beleg lässt sich nicht hochladen', description: 'Beim Hochladen eines PDF passiert nichts.', attachmentIds: [] },
        };
        return;
    }
    yield { type: 'chunk', text: count === 2 ? REPORT_OFFER_TEXT : REPORT_QUESTION };
    yield count === 2 ? { type: 'done', kind: 'REPORT_SCREENSHOT' } : { type: 'done', kind: 'REPORT_QUESTION', choices: ['Immer', 'Manchmal', 'Nur einmal'] };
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
