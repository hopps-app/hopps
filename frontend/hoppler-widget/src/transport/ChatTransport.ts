import type { HopplerChannel, HopplerLanguage, ReportMode } from '../store/types';

/** What a message is meant for. Reports (FEATURE, BUG, COMPLAINT) follow with the report feature. */
export type Mode = 'ASK' | 'FEATURE' | 'BUG' | 'COMPLAINT';

/**
 * How Hoppler answered: a stored FAQ answer, an explanation, "I do not know", or in report mode a question, the offer
 * to attach a screenshot, or the draft.
 */
export type AnswerKind = 'FAQ' | 'EXPLAIN' | 'UNKNOWN' | 'REPORT_SUGGESTION' | 'REPORT_QUESTION' | 'REPORT_SCREENSHOT' | 'REPORT_DRAFT';

export type ReportType = ReportMode | 'QUESTION';

/** The report the person checks before it is sent. Nothing of it is stored yet. */
export interface ReportDraft {
    type: ReportType;
    topic: string;
    title: string;
    description: string;
    attachmentIds: string[];
}

export type StreamEvent = { type: 'chunk'; text: string } | { type: 'done'; kind: AnswerKind; faqId?: string; choices?: string[]; report?: ReportDraft; suggest?: ReportMode };

export interface ChatContext {
    anonymous: boolean;
    displayName?: string;
    organizationName?: string;
    /** The kinds of reports the person can start. */
    reportKinds?: ReportMode[];
    /** False when the language model does not answer, so the widget stays away. Missing counts as available. */
    answersAvailable?: boolean;
}

export interface Conversation {
    id: string;
    /** Proof of ownership for anonymous callers. */
    token?: string;
}

export interface SendInput {
    text: string;
    mode?: Mode;
}

/**
 * Everything the widget needs from the backend. The UI and the controller only know this interface, so the widget runs
 * with a mock in the playground and with the API client in the apps.
 */
export interface ChatTransport {
    getContext(): Promise<ChatContext>;
    startConversation(input: { channel: HopplerChannel; lang: HopplerLanguage; organizationSlug?: string }): Promise<Conversation>;
    sendMessage(conversation: Conversation, input: SendInput, signal: AbortSignal): AsyncIterable<StreamEvent>;
    /** Sends the confirmed draft to the team. */
    submitReport(conversation: Conversation, draft: ReportDraft, clientMeta: Record<string, string>): Promise<{ id: string }>;
    /** Passes the question Hoppler could not answer on to the team. Only right after an answer of kind UNKNOWN, once. */
    forwardQuestion(conversation: Conversation): Promise<{ id: string }>;
    /** Uploads a screenshot; it belongs to the conversation until a report is sent. */
    uploadAttachment(conversation: Conversation, file: File): Promise<{ id: string }>;
    /** Removes a screenshot that no report has taken yet. */
    deleteAttachment(conversation: Conversation, id: string): Promise<void>;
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
