import type { ReportMode } from '../store/types';
import type { AnswerKind, ReportDraft, SendInput } from '../transport/ChatTransport';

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
    answer?: { kind: AnswerKind; faqId?: string; choices?: string[]; suggest?: ReportMode };
    failure?: FailureReason;
    /** Where passing this unknown answer's question on to the team stands; unset before the person asked. */
    forward?: 'sending' | 'failed' | 'sent';
    /** What is sent (again) for this answer, so a retry needs no second bubble. */
    request: SendInput;
}

/**
 * A report in the conversation: first the draft to check, then, once sent, the confirmation. `closed` is a draft that
 * was replaced by a newer one or discarded.
 */
export interface ReportBlock {
    kind: 'report';
    id: string;
    draft: ReportDraft;
    status: 'draft' | 'sending' | 'failed' | 'sent' | 'closed';
}

/** A short message of Hoppler that is no answer to a question, e.g. that the report was passed on. */
export interface NoticeBlock {
    kind: 'notice';
    id: string;
    notice: 'reportSent' | 'questionForwarded' | 'questionForwardedVisitor';
}

/** The line in the conversation where a report starts, so it is clear from here on what the messages are for. */
export interface ReportStartBlock {
    kind: 'reportStart';
    id: string;
    mode: ReportMode;
}

/** Everything the message list shows, in order, each with its own renderer in `ui/blocks`. */
export type ChatBlock = UserBlock | AnswerBlock | ReportBlock | NoticeBlock | ReportStartBlock;
