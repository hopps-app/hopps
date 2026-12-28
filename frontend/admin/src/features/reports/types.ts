/** The kinds of reports the team gets. A forwarded question is a report of type QUESTION. */
export type ReportType = 'BUG' | 'FEATURE' | 'COMPLAINT' | 'QUESTION';

export type ReportStatus = 'NEW' | 'IN_PROGRESS' | 'DONE';

/** Where the contact data of a report comes from: a logged in person, or someone on the website. */
export type ReportSource = 'LOGIN' | 'WEBSITE';

export type Topic = 'RECEIPTS' | 'TRANSACTIONS' | 'BANK_ACCOUNTS' | 'CATEGORIES' | 'BOMMEL' | 'MEMBERS' | 'LOGIN' | 'REPORTS' | 'SETUP' | 'OTHER';

export const REPORT_STATUSES: ReportStatus[] = ['NEW', 'IN_PROGRESS', 'DONE'];

/** The types shown in the overview. Forwarded questions have their own chip in the list and the badge in the menu. */
export const LISTED_TYPES: ReportType[] = ['BUG', 'FEATURE', 'COMPLAINT'];

export const TOPICS: Topic[] = ['RECEIPTS', 'TRANSACTIONS', 'BANK_ACCOUNTS', 'CATEGORIES', 'BOMMEL', 'MEMBERS', 'LOGIN', 'REPORTS', 'SETUP', 'OTHER'];

/** A report in the list. */
export type ReportItem = {
    id: string;
    type: ReportType;
    topic: Topic;
    status: ReportStatus;
    source: ReportSource;
    title: string;
    description: string;
    reporterName: string | null;
    reporterOrgName: string | null;
    reporterEmail: string | null;
    attachmentCount: number;
    /** ISO-8601. */
    createdAt: string;
};

export type ReportsPage = {
    items: ReportItem[];
    /** Index of the page, counted from 0. */
    page: number;
    size: number;
    /** Reports matching the filters on all pages. */
    total: number;
};

export type ReportAttachment = {
    id: string;
    contentType: string;
    sizeBytes: number;
    width: number;
    height: number;
};

/** One step in the history of a report. */
export type StatusChange = {
    fromStatus: ReportStatus | null;
    toStatus: ReportStatus;
    changedBy: string;
    /** ISO-8601. */
    changedAt: string;
};

export type ReportDetail = Omit<ReportItem, 'attachmentCount'> & {
    reporterOrgId: number | null;
    /** Route, app version, browser and viewport as JSON text. */
    clientMeta: string | null;
    hasConversation: boolean;
    updatedAt: string;
    doneAt: string | null;
    /** How a forwarded question was answered; all empty while it is not. A FAQ entry or a text, never both. */
    answer: ReportAnswer | null;
    attachments: ReportAttachment[];
    history: StatusChange[];
};

/** The answer of the team to a forwarded question. */
export type ReportAnswer = {
    /** The FAQ entry that answers it; the person later sees its current text. */
    faqEntryId: string | null;
    /** An answer only for this question. */
    text: string | null;
    answeredBy: string;
    /** ISO-8601. */
    answeredAt: string;
};

/** What waits for the team, for the badge in the menu. */
export type ReportCounts = {
    newReports: number;
    openQuestions: number;
};

/** How many reports there are for one type and topic. */
export type SummaryCell = {
    type: ReportType;
    topic: Topic;
    count: number;
};

export type ReportSummary = {
    cells: SummaryCell[];
    totalsByStatus: Record<ReportStatus, number>;
    total: number;
};

/** The questions about one topic. */
export type TopicQuestions = {
    topic: Topic;
    questions: number;
    /** Questions Hoppler could not answer. */
    unanswered: number;
    forwarded: number;
};

/** A question Hoppler could not answer. */
export type OpenQuestion = {
    id: number;
    topic: Topic;
    summary: string;
    /** ISO-8601. */
    createdAt: string;
};

/** What the list is narrowed down to. Every value is optional. */
export type ReportFilters = {
    status?: ReportStatus;
    type?: ReportType;
    topic?: Topic;
    /** Part of the Verein name. */
    org?: string;
    /** Only reports of the last n days, today included. */
    days?: number;
};
