import { describe, expect, it } from 'vitest';
import { TransportError, type StreamEvent } from '../ChatTransport';
import { createMockTransport, type MockScenario } from '../MockTransport';

const last = <T>(list: T[]) => list[list.length - 1];

async function collect(stream: AsyncIterable<StreamEvent>): Promise<StreamEvent[]> {
    const all: StreamEvent[] = [];
    for await (const event of stream) {
        all.push(event);
    }
    return all;
}

function mock(scenario: MockScenario) {
    return createMockTransport({ scenario: () => scenario, chunkDelay: 0 });
}

const send = (scenario: MockScenario, explain = false) => mock(scenario).sendMessage({ id: 'c' }, { text: 'Frage', explain }, new AbortController().signal);

describe('mock transport', () => {
    it('answers a FAQ question with a stored answer, and with an explanation when asked to explain', async () => {
        const faq = await collect(send('faq'));
        expect(last(faq)).toEqual({ type: 'done', kind: 'FAQ', faqId: 'was-ist-ein-bommel' });

        const explained = await collect(send('faq', true));
        expect(last(explained)).toMatchObject({ type: 'done', kind: 'EXPLAIN' });
    });

    it('answers unknown questions with the matching kind', async () => {
        expect(last(await collect(send('unknown')))).toMatchObject({ kind: 'UNKNOWN' });
    });

    it('breaks the connection in the middle of an answer', async () => {
        const received: StreamEvent[] = [];
        await expect(
            (async () => {
                for await (const event of send('lost')) {
                    received.push(event);
                }
            })()
        ).rejects.toMatchObject({ status: 0 });
        expect(received.length).toBeGreaterThan(0);
    });

    it.each([401, 429, 503])('fails with %i', async status => {
        await expect(collect(send(String(status) as MockScenario))).rejects.toEqual(expect.objectContaining({ status }));
        expect(new TransportError(status)).toBeInstanceOf(Error);
    });
});
