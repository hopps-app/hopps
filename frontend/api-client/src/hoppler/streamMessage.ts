/**
 * Streams the answer of Hoppler to one message: `POST /chat/conversations/{id}/messages` answers with
 * `text/event-stream`, which NSwag cannot generate a client for. Same base URL and HTTP client (token provider) as the
 * generated client; the backend is still only reached through this package.
 *
 * Events on the wire: text chunks as default events (`data: <chunk>`), and a final `event: done` whose data is JSON.
 */

/** What the person wants Hoppler to do with the message. */
export type HopplerMode = 'ASK' | 'FEATURE' | 'BUG' | 'COMPLAINT';

export interface StreamMessageOptions {
    /** Base URL of the chatbot service, as given to the generated client. */
    baseUrl: string;
    conversationId: string;
    text: string;
    mode?: HopplerMode;
    /** Asks for a longer explanation of the same question instead of the stored FAQ answer; only with mode `ASK`. */
    explain?: boolean;
    /** Conversation token of an anonymous caller, sent as header `X-Hoppler-Conversation`. */
    conversationToken?: string;
    /** HTTP client with the token provider, e.g. the `AuthenticatedHttpClient`. Defaults to `fetch`. */
    http?: { fetch(url: RequestInfo, init?: RequestInit): Promise<Response> };
    signal?: AbortSignal;
}

/** Last event of an answer. Further fields depend on `kind` (e.g. `faqId`, or the report of a report conversation). */
export interface HopplerDone {
    kind: string;
    faqId?: string;
    [key: string]: unknown;
}

export type HopplerStreamEvent = { type: 'text'; text: string } | { type: 'done'; done: HopplerDone };

/** The service answered with an error status; `code` is set when the body carries one (e.g. HOPPLER_BUDGET_EXHAUSTED). */
export class HopplerStreamError extends Error {
    constructor(
        public readonly status: number,
        public readonly code?: string
    ) {
        super(code ? `Hoppler answered ${status} (${code})` : `Hoppler answered ${status}`);
        this.name = 'HopplerStreamError';
    }
}

export async function* streamMessage(options: StreamMessageOptions): AsyncGenerator<HopplerStreamEvent> {
    const { baseUrl, conversationId, text, mode, explain, conversationToken, signal } = options;
    const http = options.http ?? { fetch: (url: RequestInfo, init?: RequestInit) => fetch(url, init) };

    const url = `${baseUrl.replace(/\/+$/, '')}/chat/conversations/${encodeURIComponent(conversationId)}/messages`;
    const response = await http.fetch(url, {
        method: 'POST',
        headers: {
            'Content-Type': 'application/json',
            Accept: 'text/event-stream',
            ...(conversationToken && { 'X-Hoppler-Conversation': conversationToken }),
        },
        body: JSON.stringify({ text, mode, explain }),
        signal,
    });

    if (!response.ok) {
        throw new HopplerStreamError(response.status, await readErrorCode(response));
    }
    if (!response.body) {
        throw new HopplerStreamError(response.status);
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    try {
        for (;;) {
            const { done, value } = await reader.read();
            if (done) {
                break;
            }
            buffer += decoder.decode(value, { stream: true });
            let end: number;
            while ((end = findEventEnd(buffer)) !== -1) {
                const event = parseEvent(buffer.slice(0, end));
                buffer = buffer.slice(end).replace(/^(\r\n|\n|\r)+/, '');
                if (event) {
                    yield event;
                }
            }
        }
        const rest = parseEvent(buffer + decoder.decode());
        if (rest) {
            yield rest;
        }
    } finally {
        reader.releaseLock();
    }
}

/** Index of the blank line that ends the first complete event, or -1. */
function findEventEnd(buffer: string): number {
    const match = /(\r\n\r\n|\n\n|\r\r)/.exec(buffer);
    return match ? match.index : -1;
}

function parseEvent(raw: string): HopplerStreamEvent | undefined {
    let name = 'message';
    const data: string[] = [];
    for (const line of raw.split(/\r\n|\n|\r/)) {
        if (line === '' || line.startsWith(':')) {
            continue;
        }
        const colon = line.indexOf(':');
        const field = colon === -1 ? line : line.slice(0, colon);
        const value = colon === -1 ? '' : line.slice(colon + 1).replace(/^ /, '');
        if (field === 'event') {
            name = value;
        } else if (field === 'data') {
            data.push(value);
        }
    }
    if (data.length === 0) {
        return undefined;
    }
    const payload = data.join('\n');
    if (name === 'done') {
        return { type: 'done', done: JSON.parse(payload) as HopplerDone };
    }
    return { type: 'text', text: payload };
}

async function readErrorCode(response: Response): Promise<string | undefined> {
    try {
        const body = await response.json();
        return typeof body?.code === 'string' ? body.code : undefined;
    } catch {
        return undefined;
    }
}
