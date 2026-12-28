import { Bell, Bug, CircleHelp, Lightbulb } from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

import { OVERVIEW_DAYS } from './filters';
import { LISTED_TYPES, type ReportSummary, type ReportType, type Topic, type TopicQuestions } from './types';

import { formatNumber } from '@/features/organizations/format';

type ReportsOverviewProps = {
    /** The reports of the overview window. */
    summary: ReportSummary;
    /** The new reports of the overview window. */
    newSummary: ReportSummary;
    questions: TopicQuestions[];
    /** Called with a matrix cell, to show its reports in the list. */
    onPickCell: (type: ReportType, topic: Topic) => void;
    /** Shown beside the matrix. */
    aside: ReactNode;
};

const KPI_ICONS: Record<ReportType | 'ASK', LucideIcon> = { BUG: Bug, FEATURE: Lightbulb, COMPLAINT: Bell, QUESTION: CircleHelp, ASK: CircleHelp };

const KPI_STYLE: Record<ReportType | 'ASK', { box: string; ink: string }> = {
    BUG: { box: 'bg-neg-bg text-neg-ink', ink: 'text-neg-ink' },
    FEATURE: { box: 'bg-pp-tint text-pp-ink', ink: 'text-pp-ink' },
    COMPLAINT: { box: 'bg-warn-bg text-warn', ink: 'text-warn' },
    QUESTION: { box: 'bg-surface-3 text-ink-2', ink: 'text-ink' },
    ASK: { box: 'bg-surface-3 text-ink-2', ink: 'text-ink' },
};

const HEAT: Record<ReportType, string> = {
    BUG: 'var(--neg-bg)',
    FEATURE: 'var(--pp-tint2)',
    COMPLAINT: 'var(--warn-bg)',
    QUESTION: 'var(--surface-3)',
};

const STRONG_INK: Record<ReportType, string> = {
    BUG: 'var(--neg-ink)',
    FEATURE: 'var(--pp-ink)',
    COMPLAINT: 'var(--warn)',
    QUESTION: 'var(--ink)',
};

function count(summary: ReportSummary, type: ReportType, topic?: Topic): number {
    return summary.cells.filter((cell) => cell.type === type && (topic === undefined || cell.topic === topic)).reduce((sum, cell) => sum + cell.count, 0);
}

/** The darker the field, the more reports. */
function heat(n: number, type: ReportType): string {
    return n ? `color-mix(in srgb, ${HEAT[type]} ${Math.min(14 + n * 16, 62)}%, var(--surface))` : 'transparent';
}

function ink(n: number, type: ReportType): string {
    return n ? (n >= 3 ? STRONG_INK[type] : 'var(--ink)') : 'var(--ink-3)';
}

// The topic takes what a label needs, the figures share the rest evenly, so wide cards spread instead of leaving a gap
const MATRIX_GRID = 'minmax(140px, 4fr) repeat(3, minmax(64px, 1fr)) minmax(84px, 1fr) minmax(48px, 0.6fr)';

/** The four figures of the overview window and the matrix of reports and questions by topic. */
export default function ReportsOverview({ summary, newSummary, questions, onPickCell, aside }: ReportsOverviewProps) {
    const { t } = useTranslation();

    const questionTotal = questions.reduce((sum, topic) => sum + topic.questions, 0);
    const unanswered = questions.reduce((sum, topic) => sum + topic.unanswered, 0);

    const topics = [...new Set<Topic>([...summary.cells.map((cell) => cell.topic), ...questions.map((topic) => topic.topic)])]
        .map((topic) => {
            const asked = questions.find((entry) => entry.topic === topic)?.questions ?? 0;
            const reports = LISTED_TYPES.map((type) => count(summary, type, topic));
            return { topic, asked, reports, sum: reports.reduce((a, b) => a + b, 0) + asked };
        })
        .sort((a, b) => Number(a.topic === 'OTHER') - Number(b.topic === 'OTHER') || b.sum - a.sum);

    return (
        <>
            <div className="grid grid-cols-2 xl:grid-cols-4 gap-4 mb-4">
                {LISTED_TYPES.map((type) => {
                    const Icon = KPI_ICONS[type];
                    const open = count(newSummary, type);
                    return (
                        <div key={type} className="card px-5 py-[18px]">
                            <div className="flex items-center justify-between">
                                <div className="text-[13px] text-ink-2 font-bold">{t(`reports.kpi.${type}`)}</div>
                                <div className={`w-[30px] h-[30px] rounded-[9px] grid place-items-center ${KPI_STYLE[type].box}`}>
                                    <Icon size={16} aria-hidden="true" />
                                </div>
                            </div>
                            <div className={`tnum text-[29px] font-extrabold mt-2.5 tracking-tight ${KPI_STYLE[type].ink}`}>
                                {formatNumber(count(summary, type))}
                            </div>
                            <div className="text-[12.5px] text-ink-2 font-bold mt-1.5">{t('reports.kpi.newCount', { count: open })}</div>
                        </div>
                    );
                })}
                <div className="card px-5 py-[18px]">
                    <div className="flex items-center justify-between">
                        <div className="text-[13px] text-ink-2 font-bold">{t('reports.kpi.QUESTION')}</div>
                        <div className={`w-[30px] h-[30px] rounded-[9px] grid place-items-center ${KPI_STYLE.ASK.box}`}>
                            <CircleHelp size={16} aria-hidden="true" />
                        </div>
                    </div>
                    <div className="tnum text-[29px] font-extrabold mt-2.5 tracking-tight">{formatNumber(questionTotal)}</div>
                    <div className="text-[12.5px] text-warn font-bold mt-1.5">{t('reports.kpi.unansweredCount', { count: unanswered })}</div>
                </div>
            </div>

            <div className="grid gap-4 mb-4 grid-cols-1 xl:grid-cols-[minmax(0,1fr)_388px]">
                <div className="card px-6 py-[22px]">
                    <div className="eyebrow">{t('reports.matrix.eyebrow')}</div>
                    <h3 className="text-[17px] font-extrabold mt-1.5">{t('reports.matrix.title')}</h3>
                    <p className="text-[13px] text-ink-2 mt-0.5">{t('reports.matrix.hint', { days: OVERVIEW_DAYS })}</p>

                    {topics.length === 0 ? (
                        <p className="text-[14px] text-ink-2 font-semibold py-8 text-center">{t('reports.matrix.empty')}</p>
                    ) : (
                        <div className="overflow-x-auto mt-3.5">
                            <div className="min-w-[520px]">
                                <div className="grid gap-1 pb-1.5 text-xs font-bold text-ink-2" style={{ gridTemplateColumns: MATRIX_GRID }}>
                                    <span className="pr-6">{t('reports.matrix.topic')}</span>
                                    {LISTED_TYPES.map((type) => (
                                        <span key={type} className="text-center">
                                            {t(`reports.matrix.${type}`)}
                                        </span>
                                    ))}
                                    <span className="text-center">{t('reports.matrix.QUESTION')}</span>
                                    <span className="text-center">Σ</span>
                                </div>
                                {topics.map((row) => (
                                    <div key={row.topic} className="grid gap-1 items-center mb-1" style={{ gridTemplateColumns: MATRIX_GRID }}>
                                        <span className="truncate pr-6 text-[13.5px] font-semibold">{t(`reports.topics.${row.topic}`)}</span>
                                        {LISTED_TYPES.map((type, index) => {
                                            const n = row.reports[index];
                                            const style = { background: heat(n, type), color: ink(n, type) };
                                            return n > 0 ? (
                                                <button
                                                    key={type}
                                                    type="button"
                                                    onClick={() => onPickCell(type, row.topic)}
                                                    aria-label={t('reports.matrix.pick', {
                                                        count: n,
                                                        type: t(`reports.types.${type}`),
                                                        topic: t(`reports.topics.${row.topic}`),
                                                    })}
                                                    className="w-full max-w-[110px] justify-self-center tnum text-center py-[7px] rounded-lg text-[13.5px] font-bold cursor-pointer transition-[transform,box-shadow,filter] duration-150 hover:-translate-y-px hover:brightness-[0.96] hover:shadow-[0_4px_12px_rgba(60,20,90,0.16)] focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-(--purple-400)"
                                                    style={style}
                                                >
                                                    {n}
                                                </button>
                                            ) : (
                                                <span
                                                    key={type}
                                                    className="w-full max-w-[110px] justify-self-center tnum text-center py-[7px] rounded-lg text-[13.5px] font-bold"
                                                    style={style}
                                                >
                                                    ·
                                                </span>
                                            );
                                        })}
                                        <span
                                            className="w-full max-w-[110px] justify-self-center tnum text-center py-[7px] rounded-lg text-[13.5px] font-bold"
                                            style={{ background: heat(row.asked, 'QUESTION'), color: ink(row.asked, 'QUESTION') }}
                                        >
                                            {row.asked || '·'}
                                        </span>
                                        <span className="tnum text-center text-[13.5px] font-extrabold">{row.sum}</span>
                                    </div>
                                ))}
                            </div>
                        </div>
                    )}
                </div>
                {aside}
            </div>
        </>
    );
}
