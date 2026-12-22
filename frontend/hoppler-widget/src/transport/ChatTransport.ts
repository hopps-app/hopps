import type { HopplerChannel, HopplerLanguage } from '../store/types';

/** What a message is meant for. Reports (FEATURE, BUG, COMPLAINT) follow with the report feature. */
export type Mode = 'ASK' | 'FEATURE' | 'BUG' | 'COMPLAINT';

/** How Hoppler answered: a stored FAQ answer, an explanation, or "I do not know". */
export type AnswerKind = 'FAQ' | 'EXPLAIN' | 'UNKNOWN';

export type StreamEvent = { type: 'chunk'; text: string } | { type: 'done'; kind: AnswerKind; faqId?: string };

export interface ChatContext {
    anonymous: boolean;
    displayName?: string;
    organizationName?: string;
}

export interface Conversation {
    id: string;
    /** Proof of ownership for anonymous callers. */
    token?: string;
}

export interface SendInput {
    text: string;
    mode?: Mode;
    /** Asks for a longer explanation instead of the stored FAQ answer. */
    explain?: boolean;
}

/**
 * Everything the widget needs from the backend. The UI and the controller only know this interface, so the widget runs
 * with a mock in the playground and with the API client in the apps.
 */
export interface ChatTransport {
    getContext(): Promise<ChatContext>;
    startConversation(input: { channel: HopplerChannel; lang: HopplerLanguage; organizationSlug?: string }): Promise<Conversation>;
    sendMessage(conversation: Conversation, input: SendInput, signal: AbortSignal): AsyncIterable<StreamEvent>;
}

/** The service answered with an error status, or the connection broke (`status` 0). */
export class TransportError extends Error {
    constructor(
        public readonly status: number,
        public readonly code?: string
    ) {
        super(code ? `Hoppler answered ${status} (${code})` : `Hoppler answered ${status}`);
        this.name = 'TransportError';
    }
}
