import type { Topic } from '@/features/reports/types';

export type { Topic };
export { TOPICS } from '@/features/reports/types';

/** Where an entry is offered. An entry without channels is offered everywhere. */
export type FaqChannel = 'APP' | 'WEBSITE';

export const FAQ_CHANNELS: FaqChannel[] = ['APP', 'WEBSITE'];

export type FaqAction = 'IMPORT' | 'CREATE' | 'UPDATE' | 'WITHDRAW' | 'RESTORE';

/** A FAQ entry as the list and the editor show it. */
export type FaqEntry = {
    id: string;
    topic: Topic;
    question: string;
    variants: string[];
    channels: FaqChannel[];
    answerDe: string;
    answerEn: string | null;
    active: boolean;
    /** ISO-8601. */
    updatedAt: string;
    updatedBy: string;
};

/** What the editor sends. The id is only used when creating and is optional: without one the service makes it. */
export type FaqInput = {
    id?: string;
    topic: Topic;
    question: string;
    variants: string[];
    channels: FaqChannel[];
    answerDe: string;
    answerEn: string;
};

/** One step in the history of an entry. */
export type FaqChange = {
    action: FaqAction;
    changedBy: string;
    /** ISO-8601. */
    changedAt: string;
    /** The entry before the change, null for a new one. */
    before: FaqSnapshot | null;
    after: FaqSnapshot | null;
};

/** An entry as the history stores it. */
export type FaqSnapshot = {
    topic?: string;
    question?: string;
    variants?: string[];
    channels?: string[];
    answer?: Record<string, string>;
};

/** An entry that asks almost the same as a typed question. */
export type SimilarFaq = {
    id: string;
    topic: Topic;
    question: string;
    /** The question or variant that came closest. */
    phrase: string;
    /** Cosine similarity, 0 to 1. */
    score: number;
};

export type FaqFilters = {
    topic?: Topic;
    /** Only entries the chat of this channel answers with. Filtered in the view, the service does not know it. */
    channel?: FaqChannel;
    /** true for the active entries, false for the withdrawn ones. */
    active?: boolean;
    q?: string;
};

/** The entry did not pass the rules: what the service names, to show in the editor. */
export class FaqRejected extends Error {
    constructor(public readonly problems: string[]) {
        super(problems.join('; '));
        this.name = 'FaqRejected';
    }
}
