import { Hoppler } from '@hopps/api-client';
import { beforeEach, describe, expect, it, vi } from 'vitest';

const orgClient = vi.hoisted(() => ({
    listReports: vi.fn(),
    summarizeReports: vi.fn(),
    getReport: vi.fn(),
    updateReportStatus: vi.fn(),
    deleteReport: vi.fn(),
    getReportAttachment: vi.fn(),
    countOpenReports: vi.fn(),
}));

const client = vi.hoisted(() => ({
    listReports: vi.fn(),
    summarizeReports: vi.fn(),
    getReport: vi.fn(),
    updateReportStatus: vi.fn(),
    deleteReport: vi.fn(),
    countOpenReports: vi.fn(),
    getQuestionStats: vi.fn(),
    listQuestions: vi.fn(),
}));

vi.mock('@/services/apiClient', () => ({ apiClient: orgClient, hopplerClient: client, hopplerEnabled: true }));

import {
    changeReportStatus,
    fetchAttachment,
    fetchOpenQuestions,
    fetchQuestionStats,
    fetchReport,
    fetchReportCounts,
    fetchReports,
    fetchSummary,
    mapDetail,
    mapItem,
    mapSummary,
    removeReport,
} from './api';

const NOW = new Date('2026-12-27T10:00:00Z');

function item(overrides: Partial<Hoppler.IAdminReportItem> = {}): Hoppler.AdminReportItem {
    return new Hoppler.AdminReportItem({
        id: 'r1',
        type: 'BUG',
        topic: 'RECEIPTS',
        status: 'NEW',
        source: 'LOGIN',
        title: 'Upload geht nicht',
        description: 'Nichts passiert',
        attachmentCount: 2,
        createdAt: new Date('2026-12-26T08:00:00Z'),
        ...overrides,
    });
}

beforeEach(() => vi.resetAllMocks());

describe('mapItem', () => {
    it('turns missing contact data into null and the date into an ISO string', () => {
        const mapped = mapItem(item());

        expect(mapped.reporterName).toBeNull();
        expect(mapped.reporterOrgName).toBeNull();
        expect(mapped.reporterEmail).toBeNull();
        expect(mapped.createdAt).toBe('2026-12-26T08:00:00.000Z');
        expect(mapped.attachmentCount).toBe(2);
    });

    it('keeps the contact data', () => {
        const mapped = mapItem(item({ reporterName: 'Anna', reporterOrgName: 'Verein', reporterEmail: 'anna@example.org' }));

        expect([mapped.reporterName, mapped.reporterOrgName, mapped.reporterEmail]).toEqual(['Anna', 'Verein', 'anna@example.org']);
    });
});

describe('mapDetail', () => {
    it('maps the screenshots and the history', () => {
        const detail = mapDetail(
            new Hoppler.AdminReportDetail({
                ...item(),
                hasConversation: false,
                updatedAt: new Date('2026-12-27T09:00:00Z'),
                doneAt: new Date('2026-12-27T09:00:00Z'),
                attachments: [new Hoppler.Attachment({ id: 'a1', contentType: 'image/png', sizeBytes: 10, width: 4, height: 3 })],
                history: [new Hoppler.StatusChange({ toStatus: 'DONE', changedBy: 'team@hopps.app', changedAt: new Date('2026-12-27T09:00:00Z') })],
            })
        );

        expect(detail.attachments).toEqual([{ id: 'a1', contentType: 'image/png', sizeBytes: 10, width: 4, height: 3 }]);
        expect(detail.history).toEqual([{ fromStatus: null, toStatus: 'DONE', changedBy: 'team@hopps.app', changedAt: '2026-12-27T09:00:00.000Z' }]);
        expect(detail.doneAt).toBe('2026-12-27T09:00:00.000Z');
        expect(detail.reporterOrgId).toBeNull();
        expect(detail.clientMeta).toBeNull();
    });
});

describe('mapSummary', () => {
    it('has every status, also the ones the backend left out', () => {
        const summary = mapSummary(
            new Hoppler.AdminReportSummary({ cells: [new Hoppler.Cell({ type: 'BUG', topic: 'LOGIN', count: 2 })], totalsByStatus: { NEW: 2 }, total: 2 })
        );

        expect(summary.totalsByStatus).toEqual({ NEW: 2, IN_PROGRESS: 0, DONE: 0 });
        expect(summary.cells).toEqual([{ type: 'BUG', topic: 'LOGIN', count: 2 }]);
    });
});

describe('fetchReports', () => {
    it('asks for the page, newest first, with the filters', async () => {
        orgClient.listReports.mockResolvedValue(new Hoppler.AdminReportPage({ items: [item()], page: 1, size: 25, total: 31 }));

        const page = await fetchReports({ status: 'NEW', type: 'BUG', topic: 'LOGIN', org: 'Sport', days: 7 }, 1, NOW);

        // from, org, page, q, size, sort, source, status, to, topic, type
        expect(orgClient.listReports).toHaveBeenCalledWith(
            '2026-12-21',
            'Sport',
            1,
            undefined,
            25,
            'createdAt,desc',
            undefined,
            'NEW',
            undefined,
            'LOGIN',
            'BUG'
        );
        expect(page.total).toBe(31);
        expect(page.items[0].id).toBe('r1');
    });
});

describe('fetchSummary', () => {
    it('passes the filters on', async () => {
        orgClient.summarizeReports.mockResolvedValue(new Hoppler.AdminReportSummary({ cells: [], totalsByStatus: {}, total: 0 }));

        await fetchSummary({ status: 'NEW', days: 7 }, NOW);

        // from, org, q, source, status, to, topic, type
        expect(orgClient.summarizeReports).toHaveBeenCalledWith('2026-12-21', undefined, undefined, undefined, 'NEW', undefined, undefined, undefined);
    });
});

describe('changeReportStatus', () => {
    it('sends the status and returns the report as it is now', async () => {
        orgClient.updateReportStatus.mockResolvedValue(
            new Hoppler.AdminReportDetail({ ...item({ status: 'DONE' }), hasConversation: false, updatedAt: NOW, attachments: [], history: [] })
        );

        const detail = await changeReportStatus('r1', 'DONE');

        expect(orgClient.updateReportStatus.mock.calls[0][0]).toBe('r1');
        expect(orgClient.updateReportStatus.mock.calls[0][1].status).toBe('DONE');
        expect(detail.status).toBe('DONE');
    });
});

describe('removeReport and fetchAttachment', () => {
    it('deletes by id', async () => {
        orgClient.deleteReport.mockResolvedValue(undefined);

        await removeReport('r1');

        expect(orgClient.deleteReport).toHaveBeenCalledWith('r1');
    });

    it('asks for the screenshot of the report and returns the image', async () => {
        const data = new Blob(['x'], { type: 'image/png' });
        orgClient.getReportAttachment.mockResolvedValue({ data, status: 200 });

        expect(await fetchAttachment('r1', 'a1')).toBe(data);
        // The generated method takes the screenshot first, then the report
        expect(orgClient.getReportAttachment).toHaveBeenCalledWith('a1', 'r1');
    });
});

describe('questions', () => {
    it('asks for the questions since the first of the days', async () => {
        client.getQuestionStats.mockResolvedValue(
            new Hoppler.QuestionStats({ topics: [new Hoppler.TopicStats({ topic: 'SETUP', questions: 5, unanswered: 2, forwarded: 1 })] })
        );

        const topics = await fetchQuestionStats(7, NOW);

        expect(client.getQuestionStats).toHaveBeenCalledWith('2026-12-21', undefined);
        expect(topics).toEqual([{ topic: 'SETUP', questions: 5, unanswered: 2, forwarded: 1 }]);
    });

    it('lists only the unanswered ones', async () => {
        client.listQuestions.mockResolvedValue(
            new Hoppler.Page({
                items: [
                    new Hoppler.QuestionEntry({
                        id: 9,
                        channel: 'APP',
                        topic: 'SETUP',
                        kind: 'UNKNOWN',
                        summary: 'Gibt es DATEV?',
                        forwarded: false,
                        createdAt: new Date('2026-12-27T08:00:00Z'),
                    }),
                ],
                page: 0,
                size: 5,
                total: 1,
            })
        );

        const open = await fetchOpenQuestions(5, 7, NOW);

        // from, kind, page, size, to, topic
        expect(client.listQuestions).toHaveBeenCalledWith('2026-12-21', 'UNKNOWN', 0, 5, undefined, undefined);
        expect(open).toEqual([{ id: 9, topic: 'SETUP', summary: 'Gibt es DATEV?', createdAt: '2026-12-27T08:00:00.000Z' }]);
    });
});

describe('where a report lives', () => {
    const page = (items: Hoppler.AdminReportItem[]) => ({ items, page: 0, size: 25, total: items.length });

    it('asks org for every filter except the questions', async () => {
        orgClient.listReports.mockResolvedValue(page([item()]));

        await fetchReports({}, 0, NOW);

        expect(orgClient.listReports).toHaveBeenCalledTimes(1);
        expect(client.listReports).not.toHaveBeenCalled();
    });

    it('asks the chatbot service for the questions', async () => {
        client.listReports.mockResolvedValue(page([item({ id: 'q1', type: 'QUESTION' })]));

        const result = await fetchReports({ type: 'QUESTION' }, 0, NOW);

        expect(client.listReports).toHaveBeenCalledTimes(1);
        expect(orgClient.listReports).not.toHaveBeenCalled();
        expect(result.items[0].id).toBe('q1');
    });

    it('falls back to the chatbot service when org does not know the id', async () => {
        orgClient.getReport.mockRejectedValue({ status: 404 });
        client.getReport.mockResolvedValue(
            new Hoppler.AdminReportDetail({
                id: 'q1',
                type: 'QUESTION',
                topic: 'RECEIPTS',
                status: 'NEW',
                source: 'LOGIN',
                title: 'Frage',
                description: 'Wie?',
                hasConversation: false,
                createdAt: new Date('2026-12-26T08:00:00Z'),
                updatedAt: new Date('2026-12-26T08:00:00Z'),
                attachments: [],
                history: [],
            })
        );

        const detail = await fetchReport('q1');

        expect(detail.type).toBe('QUESTION');
    });

    it('adds up what waits in org and in the chatbot service', async () => {
        orgClient.countOpenReports.mockResolvedValue({ newReports: 2 });
        client.countOpenReports.mockResolvedValue({ newReports: 1, openQuestions: 4 });

        expect(await fetchReportCounts()).toEqual({ newReports: 3, openQuestions: 4 });
    });
});
