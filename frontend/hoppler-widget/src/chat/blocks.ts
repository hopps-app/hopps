import type { AnswerKind, SendInput } from '../transport/ChatTransport';

/** Why an answer failed; the text shown to the person follows from it. */
export type FailureReason = 'network' | 'sessionExpired' | 'rateLimited' | 'answersOff';

/** A message of the person. */
export interface UserBlock {
    kind: 'user';
    id: string;
    text: string;
}

/** The answer of Hoppler to one message, from the first chunk to the end. */
export interface AnswerBlock {
    kind: 'answer';
    id: string;
    text: string;
    status: 'streaming' | 'done' | 'failed';
    /** Set once the answer is complete. */
    answer?: { kind: AnswerKind; faqId?: string };
    failure?: FailureReason;
    /** What is sent (again) for this answer, so a retry needs no second bubble. */
    request: SendInput;
    /** The "Ausführlicher erklären" button was used for this answer. */
    explained?: boolean;
}

/**
 * Everything the message list shows, in order. Report drafts and the "sent" confirmation join this union with the
 * report feature, each with its own renderer in `ui/blocks`.
 */
export type ChatBlock = UserBlock | AnswerBlock;
