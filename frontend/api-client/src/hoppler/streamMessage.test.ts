import { describe, expect, it, vi } from 'vitest';
import { HopplerStreamError, streamMessage } from './streamMessage';

function sse(chunks: string[]): Response {
    const encoder = new TextEncoder();
    const body = new ReadableStream<Uint8Array>({
        start(controller) {
            chunks.forEach(chunk => controller.enqueue(encoder.encode(chunk)));
            controller.close();
        },
    });
    return new Response(body, { status: 200, headers: { 'Content-Type': 'text/event-stream' } });
}

async function collect(options: Parameters<typeof streamMessage>[0]) {
    const events = [];
    for await (const event of streamMessage(options)) {
        events.push(event);
    }
    return events;
}

const base = { baseUrl: 'https://chat.example.org/', conversationId: 'c-1', text: 'Wie lade ich ein?' };

describe('streamMessage', () => {
    it('yields text chunks and the final done event', async () => {
        const http = { fetch: vi.fn().mockResolvedValue(sse(['data: Hallo \n\ndata: Welt\n\n', 'event: done\ndata: {"kind":"FAQ","faqId":"f1"}\n\n'])) };

        const events = await collect({ ...base, http });

        expect(events).toEqual([
            { type: 'text', text: 'Hallo ' },
            { type: 'text', text: 'Welt' },
            { type: 'done', done: { kind: 'FAQ', faqId: 'f1' } },
        ]);
    });

    it('puts events together that arrive in pieces', async () => {
        const http = { fetch: vi.fn().mockResolvedValue(sse(['da', 'ta: Ha', 'llo\n', '\nevent: done\ndata: {"kind":"EXPLAIN"}', '\n\n'])) };

        const events = await collect({ ...base, http });

        expect(events).toEqual([
            { type: 'text', text: 'Hallo' },
            { type: 'done', done: { kind: 'EXPLAIN' } },
        ]);
    });

    it('sends the message with mode and conversation token to the conversation URL', async () => {
        const http = { fetch: vi.fn().mockResolvedValue(sse([])) };

        await collect({ ...base, http, mode: 'ASK', explain: true, conversationToken: 'tok' });

        const [url, init] = http.fetch.mock.calls[0];
        expect(url).toBe('https://chat.example.org/chat/conversations/c-1/messages');
        expect(init.method).toBe('POST');
        expect(init.headers['X-Hoppler-Conversation']).toBe('tok');
        expect(JSON.parse(init.body)).toEqual({ text: 'Wie lade ich ein?', mode: 'ASK', explain: true });
    });

    it('does not send a conversation header for logged-in callers', async () => {
        const http = { fetch: vi.fn().mockResolvedValue(sse([])) };

        await collect({ ...base, http });

        expect(http.fetch.mock.calls[0][1].headers).not.toHaveProperty('X-Hoppler-Conversation');
    });

    it('throws with status and code when the service answers with an error', async () => {
        const failure = new Response(JSON.stringify({ code: 'HOPPLER_BUDGET_EXHAUSTED' }), { status: 503 });
        const http = { fetch: vi.fn().mockResolvedValue(failure) };

        const error = await collect({ ...base, http }).catch(e => e);

        expect(error).toBeInstanceOf(HopplerStreamError);
        expect(error.status).toBe(503);
        expect(error.code).toBe('HOPPLER_BUDGET_EXHAUSTED');
    });
});
