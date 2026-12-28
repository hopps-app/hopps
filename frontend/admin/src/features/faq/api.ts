import { Hoppler } from '@hopps/api-client';

import type { FaqChange, FaqEntry, FaqFilters, FaqInput, FaqSnapshot, SimilarFaq } from './types';
import { FaqRejected } from './types';

import { hopplerClient } from '@/services/apiClient';

/**
 * Adapter between the generated Hoppler client and the view types of the FAQ editor: dates become ISO strings, a
 * missing English answer becomes null, and a rejected entry becomes a {@link FaqRejected} with the problems.
 */

export function mapEntry(entry: Hoppler.FaqEntryResponse): FaqEntry {
    return {
        id: entry.id,
        topic: entry.topic,
        question: entry.question,
        variants: entry.variants,
        channels: entry.channels,
        answerDe: entry.answerDe,
        answerEn: entry.answerEn ?? null,
        active: entry.active,
        updatedAt: new Date(entry.updatedAt).toISOString(),
        updatedBy: entry.updatedBy,
    };
}

/** The history keeps an entry as JSON text; text that is not valid JSON is shown as no state. */
export function parseSnapshot(json: string | undefined): FaqSnapshot | null {
    if (!json) return null;
    try {
        const parsed: unknown = JSON.parse(json);
        return parsed && typeof parsed === 'object' ? (parsed as FaqSnapshot) : null;
    } catch {
        return null;
    }
}

export function mapChange(change: Hoppler.FaqChangeResponse): FaqChange {
    return {
        action: change.action,
        changedBy: change.changedBy,
        changedAt: new Date(change.changedAt).toISOString(),
        before: parseSnapshot(change.before),
        after: parseSnapshot(change.after),
    };
}

export function mapSimilar(match: Hoppler.SimilarFaqResponse): SimilarFaq {
    return { id: match.id, topic: match.topic, question: match.question, phrase: match.phrase, score: match.score };
}

function toRequest(input: FaqInput, withId: boolean): Hoppler.FaqEntryRequest {
    return new Hoppler.FaqEntryRequest({
        id: withId ? input.id?.trim() || undefined : undefined,
        topic: input.topic,
        question: input.question.trim(),
        variants: input.variants.map((variant) => variant.trim()).filter(Boolean),
        channels: input.channels,
        answerDe: input.answerDe.trim(),
        answerEn: input.answerEn.trim() || undefined,
    });
}

/** Turns a 400 of the service into the problems it names; any other error stays as it is. */
async function rejectedAsProblems<T>(call: Promise<T>): Promise<T> {
    try {
        return await call;
    } catch (e) {
        if (e instanceof Hoppler.ApiException && e.status === 400) {
            const problems: unknown = e.result?.problems;
            if (Array.isArray(problems) && problems.length > 0) throw new FaqRejected(problems.map(String));
        }
        throw e;
    }
}

export async function fetchFaq(filters: FaqFilters): Promise<FaqEntry[]> {
    const entries = await hopplerClient.listFaq(filters.active, filters.q?.trim() || undefined, filters.topic);
    // Newest change first, so a saved or created entry shows at the top; entries from the same moment by question
    return entries.map(mapEntry).sort((a, b) => b.updatedAt.localeCompare(a.updatedAt) || a.question.localeCompare(b.question));
}

export async function createFaq(input: FaqInput): Promise<FaqEntry> {
    return mapEntry(await rejectedAsProblems(hopplerClient.createFaq(toRequest(input, true))));
}

export async function updateFaq(id: string, input: FaqInput): Promise<FaqEntry> {
    return mapEntry(await rejectedAsProblems(hopplerClient.updateFaq(id, toRequest(input, false))));
}

export async function withdrawFaq(id: string): Promise<FaqEntry> {
    return mapEntry(await hopplerClient.withdrawFaq(id));
}

export async function restoreFaq(id: string): Promise<FaqEntry> {
    return mapEntry(await rejectedAsProblems(hopplerClient.restoreFaq(id)));
}

export async function fetchFaqHistory(id: string): Promise<FaqChange[]> {
    return (await hopplerClient.getFaqHistory(id)).map(mapChange);
}

/** Entries that ask almost the same as the text. `exclude` leaves out the entry being edited. */
export async function fetchSimilarFaq(text: string, exclude?: string): Promise<SimilarFaq[]> {
    return (await hopplerClient.findSimilarFaq(exclude, text)).map(mapSimilar);
}
