import { LISTED_TYPES, REPORT_STATUSES, TOPICS, type ReportFilters, type ReportStatus, type ReportType, type Topic } from './types';

/** The days the overview covers, and what a click on a matrix cell takes over into the list. */
export const OVERVIEW_DAYS = 7;

const MAX_DAYS = 3650;

/** The first of the last {@code days} days (today included) as a day like 2026-12-20, in UTC like the backend. */
export function dayBefore(days: number, now: Date): string {
    const start = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate()));
    start.setUTCDate(start.getUTCDate() - (days - 1));
    return start.toISOString().slice(0, 10);
}

function oneOf<T extends string>(value: string | null, allowed: readonly T[]): T | undefined {
    return allowed.find((candidate) => candidate === value);
}

/** Reads the filters and the page from the address. Values that are not valid are left out. */
export function parseFilters(params: URLSearchParams): { filters: ReportFilters; page: number } {
    const filters: ReportFilters = {};
    const status = oneOf<ReportStatus>(params.get('status'), REPORT_STATUSES);
    if (status) filters.status = status;
    const type = oneOf<ReportType>(params.get('type'), [...LISTED_TYPES, 'QUESTION']);
    if (type) filters.type = type;
    const topic = oneOf<Topic>(params.get('topic'), TOPICS);
    if (topic) filters.topic = topic;
    const org = params.get('org')?.trim();
    if (org) filters.org = org;
    const days = Number(params.get('days'));
    if (Number.isInteger(days) && days >= 1 && days <= MAX_DAYS) filters.days = days;

    // The address counts pages from 1, the backend from 0.
    const page = Number(params.get('page'));
    return { filters, page: Number.isInteger(page) && page >= 1 ? page - 1 : 0 };
}

/** Writes the filters and the page to the address. Empty filters and the first page leave no trace. */
export function serializeFilters(filters: ReportFilters, page: number): URLSearchParams {
    const params = new URLSearchParams();
    if (filters.status) params.set('status', filters.status);
    if (filters.type) params.set('type', filters.type);
    if (filters.topic) params.set('topic', filters.topic);
    if (filters.org?.trim()) params.set('org', filters.org.trim());
    if (filters.days) params.set('days', String(filters.days));
    if (page > 0) params.set('page', String(page + 1));
    return params;
}

export function hasFilters(filters: ReportFilters): boolean {
    return Object.values(filters).some((value) => value !== undefined && value !== '');
}

/** The query the backend takes for the filters. */
export function toQuery(filters: ReportFilters, now: Date) {
    return {
        status: filters.status,
        type: filters.type,
        topic: filters.topic,
        org: filters.org?.trim() || undefined,
        from: filters.days ? dayBefore(filters.days, now) : undefined,
    };
}
