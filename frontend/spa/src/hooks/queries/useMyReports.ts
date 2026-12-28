import { type Hoppler } from '@hopps/api-client';
import { useQuery } from '@tanstack/react-query';

import { createHopplerClient } from '@/lib/hopplerClient';
import apiService from '@/services/ApiService';

export type MyReportStatus = 'NEW' | 'IN_PROGRESS' | 'DONE';

/** A row of the list: a report kept by org, or a question that hoppler forwarded to the team. */
export interface MyReportRow {
    id: string;
    type: string;
    topic: string;
    status: MyReportStatus;
    title: string;
    excerpt: string;
    answered: boolean;
    createdAt: Date;
}

export interface MyReportEntry extends Omit<MyReportRow, 'excerpt'> {
    description: string;
    answer?: string;
}

export const myReportKeys = {
    all: ['my-reports'] as const,
    detail: (id: string, lang: string) => ['my-reports', id, lang] as const,
};

function isNotFound(error: unknown): boolean {
    return typeof error === 'object' && error !== null && 'status' in error && (error as { status: unknown }).status === 404;
}

/**
 * The reports the logged-in person sent to the hopps team, newest first: the reports from org and, while the chatbot
 * service answers, the questions it forwarded. Without the chatbot service only the reports show.
 */
export function useMyReports() {
    return useQuery({
        queryKey: myReportKeys.all,
        queryFn: async (): Promise<MyReportRow[]> => {
            const hoppler = createHopplerClient();
            const [reports, questions] = await Promise.all([
                apiService.orgService.listMyReports(),
                hoppler ? hoppler.listMyQuestions().catch((): Hoppler.MyQuestionItem[] => []) : Promise.resolve<Hoppler.MyQuestionItem[]>([]),
            ]);
            const rows: MyReportRow[] = [...reports.map((r) => ({ ...r, answered: false })), ...questions.map((q) => ({ ...q, type: 'QUESTION' }))];
            return rows.sort((a, b) => b.createdAt.getTime() - a.createdAt.getTime());
        },
    });
}

/** One report, or a forwarded question with the answer of the team in the language of the app. */
export function useMyReport(id: string | undefined, lang: string) {
    return useQuery({
        queryKey: myReportKeys.detail(id ?? '', lang),
        queryFn: async (): Promise<MyReportEntry> => {
            try {
                const report = await apiService.orgService.getMyReport(id!);
                return { ...report, answered: false };
            } catch (error) {
                const hoppler = createHopplerClient();
                if (!isNotFound(error) || !hoppler) {
                    throw error;
                }
                const question = await hoppler.getMyQuestion(id!, lang.startsWith('en') ? 'en' : 'de');
                return { ...question, type: 'QUESTION', answered: !!question.answer };
            }
        },
        enabled: !!id,
        retry: false,
    });
}
