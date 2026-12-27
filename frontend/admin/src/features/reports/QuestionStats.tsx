import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { OVERVIEW_DAYS } from './filters';
import type { OpenQuestion, TopicQuestions } from './types';

import { formatRelative } from '@/features/organizations/format';

type QuestionStatsProps = {
    questions: TopicQuestions[];
    /** The newest questions Hoppler could not answer. */
    open: OpenQuestion[];
};

/** The questions Hoppler could not answer, so the team sees which help is missing. */
export default function QuestionStats({ questions, open }: QuestionStatsProps) {
    const { t, i18n } = useTranslation();
    const [now] = useState(Date.now);
    const unanswered = questions.reduce((sum, topic) => sum + topic.unanswered, 0);

    return (
        <div className="card px-[22px] py-5 flex flex-col">
            <div className="flex justify-between items-start">
                <div>
                    <div className="eyebrow">{t('reports.questions.eyebrow')}</div>
                    <h3 className="text-[17px] font-extrabold mt-1.5">{t('reports.questions.title')}</h3>
                </div>
                <span className="badge badge--warn">{t('reports.questions.openCount', { count: unanswered })}</span>
            </div>
            <p className="text-[13px] text-ink-2 mt-1.5">{t('reports.questions.hint', { days: OVERVIEW_DAYS })}</p>

            {open.length === 0 ? (
                <p className="text-[14px] text-ink-2 font-semibold py-8 text-center">{t('reports.questions.empty')}</p>
            ) : (
                <ul className="mt-3 flex flex-col">
                    {open.map((question) => (
                        <li key={question.id} className="py-[11px] border-b border-line last:border-b-0">
                            <div className="text-[14px] font-bold">{question.summary}</div>
                            <div className="text-[12.5px] text-ink-2 font-semibold mt-1">
                                {t(`reports.topics.${question.topic}`)} · {formatRelative(question.createdAt, i18n.language, now)}
                            </div>
                        </li>
                    ))}
                </ul>
            )}
        </div>
    );
}
