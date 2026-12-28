import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { fetchFaqHistory } from './api';
import { changedFields } from './diff';
import type { FaqAction, FaqChange } from './types';

import { formatRelative } from '@/features/organizations/format';

const ACTION_TONE: Record<FaqAction, string> = {
    IMPORT: 'neutral',
    CREATE: 'pos',
    UPDATE: 'purple',
    WITHDRAW: 'warn',
    RESTORE: 'pos',
};

/** Who changed the entry when, newest first, with the fields an edit touched. */
export default function FaqHistory({ entryId, version }: { entryId: string; version: number }) {
    const { t, i18n } = useTranslation();
    const [changes, setChanges] = useState<FaqChange[] | null>(null);
    const [failed, setFailed] = useState(false);
    const [now] = useState(Date.now);

    useEffect(() => {
        let cancelled = false;
        fetchFaqHistory(entryId)
            .then((loaded) => !cancelled && setChanges(loaded))
            .catch((e) => {
                console.error('Failed to load the history:', e);
                if (!cancelled) setFailed(true);
            });
        return () => {
            cancelled = true;
        };
    }, [entryId, version]);

    if (failed) return <p className="text-[13.5px] text-neg-ink">{t('faq.history.loadError')}</p>;
    if (!changes) {
        return (
            <div className="flex justify-center py-6">
                <span className="spinner" />
            </div>
        );
    }
    if (changes.length === 0) return <p className="text-[13.5px] text-ink-2">{t('faq.history.none')}</p>;

    return (
        <div className="card overflow-hidden">
            <div className="grid items-center px-4 py-2.5" style={{ gridTemplateColumns: GRID, gap: 12, borderBottom: '1px solid var(--line)' }}>
                <ColumnLabel>{t('faq.history.columns.action')}</ColumnLabel>
                <ColumnLabel>{t('faq.history.columns.what')}</ColumnLabel>
                <ColumnLabel right>{t('faq.history.columns.who')}</ColumnLabel>
            </div>
            {[...changes]
                .sort((a, b) => b.changedAt.localeCompare(a.changedAt))
                .map((change, i, all) => {
                    const fields = change.action === 'UPDATE' ? changedFields(change.before, change.after) : [];
                    return (
                        <div
                            key={change.changedAt + change.action}
                            className="grid items-start px-4 py-3"
                            style={{ gridTemplateColumns: GRID, gap: 12, borderBottom: i < all.length - 1 ? '1px solid var(--line)' : 'none' }}
                        >
                            <span>
                                <span className={`badge badge--${ACTION_TONE[change.action]} text-[11.5px] px-[9px] py-[3px]`}>
                                    {t(`faq.history.action.${change.action}`)}
                                </span>
                            </span>
                            <span className="min-w-0 pt-[2px] text-[13px] text-ink-2">
                                {fields.length > 0 ? fields.map((field) => t(`faq.fields.${field}`)).join(', ') : ''}
                            </span>
                            <span className="min-w-0 text-right">
                                <span className="block truncate text-[13px] font-semibold text-ink">{change.changedBy}</span>
                                <span className="block text-[12px] text-ink-2">{formatRelative(change.changedAt, i18n.language, now)}</span>
                            </span>
                        </div>
                    );
                })}
        </div>
    );
}

/** Action, what changed, who and when. */
const GRID = '104px minmax(0,1fr) 128px';

function ColumnLabel({ children, right }: { children: string; right?: boolean }) {
    return <span className={`uppercase tracking-wider text-[11px] font-bold text-ink-2 ${right ? 'text-right' : ''}`}>{children}</span>;
}
