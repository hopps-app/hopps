import { useCallback, useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';

import { changeReportStatus, fetchOpenQuestions, fetchQuestionStats, fetchReports, fetchSummary } from '@/features/reports/api';
import { OVERVIEW_DAYS, parseFilters, serializeFilters } from '@/features/reports/filters';
import QuestionStats from '@/features/reports/QuestionStats';
import ReportDrawer from '@/features/reports/ReportDrawer';
import ReportsFilterBar from '@/features/reports/ReportsFilterBar';
import ReportsOverview from '@/features/reports/ReportsOverview';
import ReportsTable from '@/features/reports/ReportsTable';
import type { OpenQuestion, ReportFilters, ReportsPage, ReportStatus, ReportSummary, ReportType, Topic, TopicQuestions } from '@/features/reports/types';

const OPEN_QUESTIONS_SHOWN = 5;

type Overview = {
    summary: ReportSummary;
    newSummary: ReportSummary;
    questions: TopicQuestions[];
    open: OpenQuestion[];
};

/** The reports of Hoppler for the team: the figures of the last days, the questions without an answer, and the list. */
export default function ReportsView() {
    const { t } = useTranslation();
    const [params, setParams] = useSearchParams();
    const { filters, page } = useMemo(() => parseFilters(params), [params]);

    const [overview, setOverview] = useState<Overview | null>(null);
    const [list, setList] = useState<ReportsPage | null>(null);
    const [typeSummary, setTypeSummary] = useState<ReportSummary | null>(null);
    const [failed, setFailed] = useState(false);
    const [openId, setOpenId] = useState<string | null>(null);
    const [busyIds, setBusyIds] = useState<ReadonlySet<string>>(new Set());
    const [statusError, setStatusError] = useState(false);
    // Bumped when a report changed, so everything reloads
    const [version, setVersion] = useState(0);
    const reload = useCallback(() => setVersion((v) => v + 1), []);

    // The overview does not depend on the filters of the list
    useEffect(() => {
        let cancelled = false;
        const now = new Date();
        Promise.all([
            fetchSummary({ days: OVERVIEW_DAYS }, now),
            fetchSummary({ days: OVERVIEW_DAYS, status: 'NEW' }, now),
            fetchQuestionStats(OVERVIEW_DAYS, now),
            fetchOpenQuestions(OPEN_QUESTIONS_SHOWN, OVERVIEW_DAYS, now),
        ])
            .then(([summary, newSummary, questions, open]) => !cancelled && setOverview({ summary, newSummary, questions, open }))
            .catch((e) => {
                console.error('Failed to load the overview:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, [version]);

    // The list and the counts of its type chips
    useEffect(() => {
        let cancelled = false;
        const now = new Date();
        Promise.all([fetchReports(filters, page, now), fetchSummary({ ...filters, type: undefined }, now)])
            .then(([reports, summary]) => {
                if (cancelled) return;
                setList(reports);
                setTypeSummary(summary);
            })
            .catch((e) => {
                console.error('Failed to load the reports:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, [filters, page, version]);

    const setFilters = useCallback(
        (next: ReportFilters) => {
            // A changed filter starts at the first page again
            setParams(serializeFilters(next, 0), { replace: true });
        },
        [setParams]
    );

    const pickCell = (type: ReportType, topic: Topic) => setFilters({ ...filters, type, topic, days: OVERVIEW_DAYS });

    const changeStatus = async (id: string, status: ReportStatus) => {
        setBusyIds((ids) => new Set(ids).add(id));
        setStatusError(false);
        try {
            await changeReportStatus(id, status);
            reload();
        } catch (e) {
            console.error('Failed to change the status:', e);
            setStatusError(true);
        } finally {
            setBusyIds((ids) => {
                const next = new Set(ids);
                next.delete(id);
                return next;
            });
        }
    };

    const typeCounts = useMemo(() => {
        const counts: Partial<Record<ReportType, number>> = {};
        typeSummary?.cells.forEach((cell) => {
            counts[cell.type] = (counts[cell.type] ?? 0) + cell.count;
        });
        return counts;
    }, [typeSummary]);

    return (
        <div className="fade-up pb-10">
            <div className="mb-[22px]">
                <h1 className="text-[27px] font-extrabold text-ink">{t('reports.title')}</h1>
                <p className="text-[14.5px] text-ink-2 mt-[5px]">{t('reports.subtitle', { days: OVERVIEW_DAYS })}</p>
            </div>

            {failed ? (
                <div className="card card--flat p-10 text-center">
                    <p className="text-[13.5px] text-neg-ink">{t('reports.loadError')}</p>
                </div>
            ) : (
                <>
                    {overview ? (
                        <ReportsOverview
                            summary={overview.summary}
                            newSummary={overview.newSummary}
                            questions={overview.questions}
                            onPickCell={pickCell}
                            aside={<QuestionStats questions={overview.questions} open={overview.open} />}
                        />
                    ) : (
                        <div className="flex justify-center py-16">
                            <span className="spinner" />
                        </div>
                    )}

                    <div className="card p-0 overflow-hidden">
                        <ReportsFilterBar filters={filters} typeCounts={typeCounts} onChange={setFilters} />
                        {statusError && (
                            <p role="alert" className="px-[22px] pt-3 text-[13.5px] text-neg-ink">
                                {t('reports.drawer.statusError')}
                            </p>
                        )}
                        {list ? (
                            <ReportsTable
                                page={list}
                                busyIds={busyIds}
                                onOpen={setOpenId}
                                onStatus={changeStatus}
                                onPage={(next) => setParams(serializeFilters(filters, next), { replace: true })}
                            />
                        ) : (
                            <div className="flex justify-center py-16">
                                <span className="spinner" />
                            </div>
                        )}
                    </div>
                </>
            )}

            {openId && <ReportDrawer key={openId} reportId={openId} onClose={() => setOpenId(null)} onChanged={reload} />}
        </div>
    );
}
