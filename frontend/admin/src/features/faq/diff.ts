import type { FaqSnapshot } from './types';

/** The fields of an entry a person can change, named as the keys `faq.fields.*` of the translations. */
export type FaqField = 'topic' | 'question' | 'variants' | 'channels' | 'answerDe' | 'answerEn';

function same(a: unknown, b: unknown): boolean {
    return JSON.stringify(a ?? null) === JSON.stringify(b ?? null);
}

/** Which fields differ between two states of an entry. Nothing is compared when one state is missing. */
export function changedFields(before: FaqSnapshot | null, after: FaqSnapshot | null): FaqField[] {
    if (!before || !after) return [];
    const fields: FaqField[] = [];
    if (!same(before.topic, after.topic)) fields.push('topic');
    if (!same(before.question, after.question)) fields.push('question');
    if (!same(before.variants, after.variants)) fields.push('variants');
    if (!same([...(before.channels ?? [])].sort(), [...(after.channels ?? [])].sort())) fields.push('channels');
    if (!same(before.answer?.de, after.answer?.de)) fields.push('answerDe');
    if (!same(before.answer?.en, after.answer?.en)) fields.push('answerEn');
    return fields;
}
