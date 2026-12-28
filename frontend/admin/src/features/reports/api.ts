import { Hoppler } from '@hopps/api-client';

import { toQuery, dayBefore, OVERVIEW_DAYS } from './filters';
import type {
    OpenQuestion,
    ReportAttachment,
    ReportCounts,
    ReportDetail,
    ReportFilters,
    ReportItem,
    ReportsPage,
    ReportStatus,
    ReportSummary,
    StatusChange,
    TopicQuestions,
} from './types';
import { REPORT_STATUSES } from './types';

import { hopplerClient } from '@/services/apiClient';

/**
 * Adapter between the generated Hoppler client and the app's own view types.
 *
 * The generated DTOs are the wire contract: dates are `Date` and empty values are missing. This module maps them onto
 * the stricter view types (ISO strings, `null` for nothing) so the components never deal with the wire shape. Every
 * call to the Hoppler service goes through here.
 */

export const PAGE_SIZE = 25;

function toIso(date: Date | undefined): string | null {
    return date ? new Date(date).toISOString() : null;
}

export function mapItem(item: Hoppler.AdminReportItem): ReportItem {
    return {
        id: item.id,
        type: item.type,
        topic: item.topic,
        status: item.status,
        source: item.source,
        title: item.title,
        description: item.description,
        reporterName: item.reporterName ?? null,
        reporterOrgName: item.reporterOrgName ?? null,
        reporterEmail: item.reporterEmail ?? null,
        attachmentCount: item.attachmentCount,
        createdAt: new Date(item.createdAt).toISOString(),
    };
}

function mapAttachment(attachment: Hoppler.Attachment): ReportAttachment {
    return {
        id: attachment.id,
        contentType: attachment.contentType,
        sizeBytes: attachment.sizeBytes,
        width: attachment.width,
        height: attachment.height,
    };
}

function mapChange(change: Hoppler.StatusChange): StatusChange {
    return {
        fromStatus: change.fromStatus ?? null,
        toStatus: change.toStatus,
        changedBy: change.changedBy,
        changedAt: new Date(change.changedAt).toISOString(),
    };
}

export function mapDetail(detail: Hoppler.AdminReportDetail): ReportDetail {
    return {
        id: detail.id,
        type: detail.type,
        topic: detail.topic,
        status: detail.status,
        source: detail.source,
        title: detail.title,
        description: detail.description,
        reporterName: detail.reporterName ?? null,
        reporterOrgName: detail.reporterOrgName ?? null,
        reporterOrgId: detail.reporterOrgId ?? null,
        reporterEmail: detail.reporterEmail ?? null,
        clientMeta: detail.clientMeta ?? null,
        hasConversation: detail.hasConversation,
        createdAt: new Date(detail.createdAt).toISOString(),
        updatedAt: new Date(detail.updatedAt).toISOString(),
        doneAt: toIso(detail.doneAt),
        answer: detail.answeredAt
            ? {
                  faqEntryId: detail.answerFaqEntryId ?? null,
                  text: detail.answerText ?? null,
                  answeredBy: detail.answeredBy ?? '',
                  answeredAt: new Date(detail.answeredAt).toISOString(),
              }
            : null,
        attachments: detail.attachments.map(mapAttachment),
        history: detail.history.map(mapChange),
    };
}

export function mapSummary(summary: Hoppler.AdminReportSummary): ReportSummary {
    // Every status is present, also without reports
    const totalsByStatus = Object.fromEntries(REPORT_STATUSES.map((status) => [status, summary.totalsByStatus[status] ?? 0])) as Record<ReportStatus, number>;
    return {
        cells: summary.cells.map((cell) => ({ type: cell.type, topic: cell.topic, count: cell.count })),
        totalsByStatus,
        total: summary.total,
    };
}

/** One page of the reports matching the filters, newest first. */
export async function fetchReports(filters: ReportFilters, page: number, now: Date = new Date()): Promise<ReportsPage> {
    const q = toQuery(filters, now);
    const result = await hopplerClient.listReports(
        q.from,
        q.org,
        page,
        undefined,
        PAGE_SIZE,
        'createdAt,desc',
        undefined,
        q.status,
        undefined,
        q.topic,
        q.type
    );
    return { items: result.items.map(mapItem), page: result.page, size: result.size, total: result.total };
}

/** How many reports there are for each type and topic, and in each status. */
export async function fetchSummary(filters: ReportFilters, now: Date = new Date()): Promise<ReportSummary> {
    const q = toQuery(filters, now);
    return mapSummary(await hopplerClient.summarizeReports(q.from, q.org, undefined, undefined, q.status, undefined, q.topic, q.type));
}

export async function fetchReport(id: string): Promise<ReportDetail> {
    return mapDetail(await hopplerClient.getReport(id));
}

/** Moves a report to another status and returns it as it is now. */
export async function changeReportStatus(id: string, status: ReportStatus): Promise<ReportDetail> {
    return mapDetail(await hopplerClient.updateReportStatus(id, new Hoppler.UpdateReportStatusRequest({ status })));
}

/** Answers a forwarded question by a FAQ entry (it stays as it is) or by a text only for this question. */
export async function answerReport(id: string, answer: { faqEntryId: string } | { text: string }): Promise<ReportDetail> {
    return mapDetail(await hopplerClient.answerReport(id, new Hoppler.AnswerReportRequest(answer)));
}

/** What waits for the team: reports nobody opened yet and forwarded questions without an answer. */
export async function fetchReportCounts(): Promise<ReportCounts> {
    const counts = await hopplerClient.countOpenReports();
    return { newReports: counts.newReports, openQuestions: counts.openQuestions };
}

export async function removeReport(id: string): Promise<void> {
    await hopplerClient.deleteReport(id);
}

/** The image of a screenshot. The route needs the bearer token, so it cannot be an img source on its own. */
export async function fetchAttachment(reportId: string, attachmentId: string): Promise<Blob> {
    return (await hopplerClient.getReportAttachment(attachmentId, reportId)).data;
}

/** The questions of the last {@code days} days, per topic. */
export async function fetchQuestionStats(days: number = OVERVIEW_DAYS, now: Date = new Date()): Promise<TopicQuestions[]> {
    const result = await hopplerClient.getQuestionStats(dayBefore(days, now), undefined);
    return result.topics.map((topic) => ({ topic: topic.topic, questions: topic.questions, unanswered: topic.unanswered, forwarded: topic.forwarded }));
}

/** The newest questions Hoppler could not answer in the last {@code days} days. */
export async function fetchOpenQuestions(size: number, days: number = OVERVIEW_DAYS, now: Date = new Date()): Promise<OpenQuestion[]> {
    const result = await hopplerClient.listQuestions(dayBefore(days, now), 'UNKNOWN', 0, size, undefined, undefined);
    return result.items.map((entry) => ({ id: entry.id, topic: entry.topic, summary: entry.summary, createdAt: new Date(entry.createdAt).toISOString() }));
}
