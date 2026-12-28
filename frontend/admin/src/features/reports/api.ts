import {
    AdminReportDetail as OrgReportDetail,
    AdminReportItem as OrgReportItem,
    AdminReportSummary as OrgReportSummary,
    Hoppler,
    UpdateReportStatusRequest,
} from '@hopps/api-client';

import { toQuery, dayBefore, OVERVIEW_DAYS } from './filters';
import type {
    OpenQuestion,
    ReportAttachment,
    ReportCounts,
    ReportDetail,
    ReportFilters,
    ReportItem,
    ReportsPage,
    ReportType,
    ReportStatus,
    ReportSummary,
    StatusChange,
    TopicQuestions,
} from './types';
import { REPORT_STATUSES } from './types';

import { apiClient, hopplerClient, hopplerEnabled } from '@/services/apiClient';

/**
 * Bugs, feature requests and complaints are kept by the org service, forwarded questions by the chatbot service.
 * A question has its own filter in the list; every other filter means the reports of org.
 */
const questionIds = new Set<string>();

type OrgType = Parameters<typeof apiClient.listReports>[10];
type AnyDetail = Hoppler.AdminQuestionDetail | OrgReportDetail;

function isQuestionFilter(type: ReportType | undefined): boolean {
    return type === 'QUESTION';
}

/** The client that keeps the report: a question the list or the detail showed before is the chatbot's. */
async function withOwner<T>(id: string, onOrg: () => Promise<T>, onQuestion: () => Promise<T>): Promise<T> {
    if (questionIds.has(id)) {
        return onQuestion();
    }
    try {
        return await onOrg();
    } catch (error) {
        if (hopplerEnabled && typeof error === 'object' && error !== null && 'status' in error && (error as { status: unknown }).status === 404) {
            const result = await onQuestion();
            questionIds.add(id);
            return result;
        }
        throw error;
    }
}

/**
 * Adapter between the generated clients and the app's own view types.
 *
 * The generated DTOs are the wire contract: dates are `Date` and empty values are missing. This module maps them onto
 * the stricter view types (ISO strings, `null` for nothing) so the components never deal with the wire shape. Every
 * call to the Hoppler service goes through here.
 */

export const PAGE_SIZE = 25;

function toIso(date: Date | undefined): string | null {
    return date ? new Date(date).toISOString() : null;
}

export function mapItem(item: Hoppler.AdminQuestionItem | OrgReportItem): ReportItem {
    return {
        id: item.id,
        type: 'type' in item ? item.type : 'QUESTION',
        topic: item.topic,
        status: item.status,
        source: item.source,
        title: item.title,
        description: item.description,
        reporterName: item.reporterName ?? null,
        reporterOrgName: item.reporterOrgName ?? null,
        reporterEmail: item.reporterEmail ?? null,
        attachmentCount: 'attachmentCount' in item ? item.attachmentCount : 0,
        createdAt: new Date(item.createdAt).toISOString(),
    };
}

function mapAttachment(attachment: { id: string; contentType: string; sizeBytes: number; width: number; height: number }): ReportAttachment {
    return {
        id: attachment.id,
        contentType: attachment.contentType,
        sizeBytes: attachment.sizeBytes,
        width: attachment.width,
        height: attachment.height,
    };
}

function mapChange(change: { fromStatus?: ReportStatus; toStatus: ReportStatus; changedBy: string; changedAt: Date }): StatusChange {
    return {
        fromStatus: change.fromStatus ?? null,
        toStatus: change.toStatus,
        changedBy: change.changedBy,
        changedAt: new Date(change.changedAt).toISOString(),
    };
}

export function mapDetail(detail: Hoppler.AdminQuestionDetail | OrgReportDetail): ReportDetail {
    const question = 'answeredAt' in detail ? detail : undefined;
    return {
        id: detail.id,
        type: 'type' in detail ? detail.type : 'QUESTION',
        topic: detail.topic,
        status: detail.status,
        source: detail.source,
        title: detail.title,
        description: detail.description,
        reporterName: detail.reporterName ?? null,
        reporterOrgName: detail.reporterOrgName ?? null,
        reporterOrgId: detail.reporterOrgId ?? null,
        reporterEmail: detail.reporterEmail ?? null,
        clientMeta: 'clientMeta' in detail ? (detail.clientMeta ?? null) : null,
        hasConversation: detail.hasConversation,
        createdAt: new Date(detail.createdAt).toISOString(),
        updatedAt: new Date(detail.updatedAt).toISOString(),
        doneAt: toIso(detail.doneAt),
        answer: question?.answeredAt
            ? {
                  faqEntryId: question.answerFaqEntryId ?? null,
                  text: question.answerText ?? null,
                  answeredBy: question.answeredBy ?? '',
                  answeredAt: new Date(question.answeredAt).toISOString(),
              }
            : null,
        attachments: 'attachments' in detail ? detail.attachments.map(mapAttachment) : [],
        history: detail.history.map(mapChange),
    };
}

export function mapSummary(summary: Hoppler.AdminQuestionSummary | OrgReportSummary): ReportSummary {
    // Every status is present, also without reports
    const totalsByStatus = Object.fromEntries(REPORT_STATUSES.map((status) => [status, summary.totalsByStatus[status] ?? 0])) as Record<ReportStatus, number>;
    return {
        cells: summary.cells.map((cell) => ({ type: 'type' in cell ? cell.type : 'QUESTION', topic: cell.topic, count: cell.count })),
        totalsByStatus,
        total: summary.total,
    };
}

/** One page of the reports matching the filters, newest first. */
export async function fetchReports(filters: ReportFilters, page: number, now: Date = new Date()): Promise<ReportsPage> {
    const q = toQuery(filters, now);
    const args = [q.from, q.org, page, undefined, PAGE_SIZE, 'createdAt,desc', undefined, q.status, undefined, q.topic] as const;
    if (isQuestionFilter(q.type)) {
        const result = await hopplerClient.listForwardedQuestions(...args);
        result.items.forEach((item) => questionIds.add(item.id));
        return { items: result.items.map(mapItem), page: result.page, size: result.size, total: result.total };
    }
    const result = await apiClient.listReports(...args, q.type as OrgType);
    return { items: result.items.map(mapItem), page: result.page, size: result.size, total: result.total };
}

/** How many reports there are for each type and topic, and in each status. */
export async function fetchSummary(filters: ReportFilters, now: Date = new Date()): Promise<ReportSummary> {
    const q = toQuery(filters, now);
    const args = [q.from, q.org, undefined, undefined, q.status, undefined, q.topic] as const;
    if (isQuestionFilter(q.type)) {
        return mapSummary(await hopplerClient.summarizeForwardedQuestions(...args));
    }
    return mapSummary(await apiClient.summarizeReports(...args, q.type as OrgType));
}

export async function fetchReport(id: string): Promise<ReportDetail> {
    return mapDetail(
        await withOwner<AnyDetail>(
            id,
            () => apiClient.getReport(id),
            () => hopplerClient.getForwardedQuestion(id)
        )
    );
}

/** Moves a report to another status and returns it as it is now. */
export async function changeReportStatus(id: string, status: ReportStatus): Promise<ReportDetail> {
    return mapDetail(
        await withOwner<AnyDetail>(
            id,
            () => apiClient.updateReportStatus(id, new UpdateReportStatusRequest({ status })),
            () => hopplerClient.updateForwardedQuestionStatus(id, new Hoppler.UpdateQuestionStatusRequest({ status }))
        )
    );
}

/** Answers a forwarded question by a FAQ entry (it stays as it is) or by a text only for this question. */
export async function answerReport(id: string, answer: { faqEntryId: string } | { text: string }): Promise<ReportDetail> {
    return mapDetail(await hopplerClient.answerForwardedQuestion(id, new Hoppler.AnswerQuestionRequest(answer)));
}

/** What waits for the team: reports nobody opened yet and forwarded questions without an answer. */
export async function fetchReportCounts(): Promise<ReportCounts> {
    const reports = await apiClient.countOpenReports();
    if (!hopplerEnabled) {
        return { newReports: reports.newReports, openQuestions: 0 };
    }
    const questions = await hopplerClient.countOpenForwardedQuestions().catch(() => undefined);
    return { newReports: reports.newReports + (questions?.newQuestions ?? 0), openQuestions: questions?.openQuestions ?? 0 };
}

export async function removeReport(id: string): Promise<void> {
    await withOwner<void>(
        id,
        () => apiClient.deleteReport(id),
        () => hopplerClient.deleteForwardedQuestion(id)
    );
}

/** The image of a screenshot. The route needs the bearer token, so it cannot be an img source on its own. */
export async function fetchAttachment(reportId: string, attachmentId: string): Promise<Blob> {
    return (await apiClient.getReportAttachment(attachmentId, reportId)).data;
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
