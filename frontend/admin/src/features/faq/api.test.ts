import { Hoppler } from '@hopps/api-client';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { createFaq, fetchSimilarFaq, mapChange, mapEntry, parseSnapshot, updateFaq } from './api';
import { FaqRejected } from './types';
import type { FaqInput } from './types';

const client = vi.hoisted(() => ({
    listFaq: vi.fn(),
    createFaq: vi.fn(),
    updateFaq: vi.fn(),
    withdrawFaq: vi.fn(),
    restoreFaq: vi.fn(),
    getFaqHistory: vi.fn(),
    findSimilarFaq: vi.fn(),
}));

vi.mock('@/services/apiClient', () => ({ hopplerClient: client }));

const input: FaqInput = {
    id: ' kosten ',
    topic: 'OTHER',
    question: ' Was kostet hopps? ',
    variants: [' Ist hopps kostenlos? ', '  ', 'Gibt es hopps umsonst?'],
    channels: ['APP'],
    answerDe: ' Antwort. ',
    answerEn: '  ',
};

describe('faq api', () => {
    beforeEach(() => vi.clearAllMocks());

    it('maps an entry with dates as ISO strings and a missing English answer as null', () => {
        const entry = mapEntry({
            id: 'kosten',
            topic: 'OTHER',
            question: 'Was kostet hopps?',
            variants: [],
            channels: [],
            answerDe: 'Antwort',
            active: true,
            createdAt: new Date('2026-12-01T10:00:00Z'),
            updatedAt: new Date('2026-12-02T10:00:00Z'),
            updatedBy: 'team@hopps.app',
        } as unknown as Hoppler.FaqEntryResponse);
        expect(entry.answerEn).toBeNull();
        expect(entry.updatedAt).toBe('2026-12-02T10:00:00.000Z');
    });

    it('reads the states of the history and ignores text that is no JSON', () => {
        expect(parseSnapshot('{"question":"Frage"}')).toEqual({ question: 'Frage' });
        expect(parseSnapshot('kaputt')).toBeNull();
        expect(parseSnapshot(undefined)).toBeNull();
        const change = mapChange({
            action: 'UPDATE',
            changedBy: 'a@b.c',
            changedAt: new Date('2026-12-02T10:00:00Z'),
            before: '{"question":"alt"}',
            after: '{"question":"neu"}',
        } as Hoppler.FaqChangeResponse);
        expect(change.before?.question).toBe('alt');
        expect(change.after?.question).toBe('neu');
    });

    it('sends trimmed text, no empty variants, the id only when creating and no empty English answer', async () => {
        client.createFaq.mockResolvedValue({ ...input, createdAt: new Date(), updatedAt: new Date(), updatedBy: 'x', active: true });
        client.updateFaq.mockResolvedValue({ ...input, createdAt: new Date(), updatedAt: new Date(), updatedBy: 'x', active: true });

        await createFaq(input);
        const created = client.createFaq.mock.calls[0][0];
        expect(created.id).toBe('kosten');
        expect(created.question).toBe('Was kostet hopps?');
        expect(created.variants).toEqual(['Ist hopps kostenlos?', 'Gibt es hopps umsonst?']);
        expect(created.answerEn).toBeUndefined();

        await updateFaq('kosten', input);
        expect(client.updateFaq.mock.calls[0][0]).toBe('kosten');
        expect(client.updateFaq.mock.calls[0][1].id).toBeUndefined();
    });

    it('sends no id when none is given, so the service makes one', async () => {
        client.createFaq.mockResolvedValue({ ...input, createdAt: new Date(), updatedAt: new Date(), updatedBy: 'x', active: true });
        await createFaq({ ...input, id: undefined });
        await createFaq({ ...input, id: '  ' });
        expect(client.createFaq.mock.calls[0][0].id).toBeUndefined();
        expect(client.createFaq.mock.calls[1][0].id).toBeUndefined();
    });

    it('turns a 400 with problems into a FaqRejected', async () => {
        const result = { message: 'x', problems: ['The question is missing', 'A variant is empty'] };
        client.createFaq.mockRejectedValue(new Hoppler.ApiException('bad', 400, '', {}, result));

        const error = await createFaq(input).catch((e: unknown) => e);
        expect(error).toBeInstanceOf(FaqRejected);
        expect((error as FaqRejected).problems).toEqual(['The question is missing', 'A variant is empty']);
    });

    it('lets other errors through', async () => {
        const failure = new Hoppler.ApiException('down', 500, '', {}, null);
        client.updateFaq.mockRejectedValue(failure);
        await expect(updateFaq('kosten', input)).rejects.toBe(failure);
    });

    it('asks for similar entries with the text and the entry to leave out', async () => {
        client.findSimilarFaq.mockResolvedValue([{ id: 'kosten', topic: 'OTHER', question: 'Was kostet hopps?', phrase: 'Ist hopps kostenlos?', score: 0.83 }]);
        const found = await fetchSimilarFaq('Gibt es hopps kostenlos?', 'neu');
        expect(client.findSimilarFaq).toHaveBeenCalledWith('neu', 'Gibt es hopps kostenlos?');
        expect(found[0].score).toBe(0.83);
    });
});
