import { Bug, ChevronRight, Lightbulb, MessageCircleQuestionMark, MessageSquareWarning } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { startersFor } from '../lib/starters';
import { Avatar } from './Avatar';
import { Markdown } from './Markdown';
import { useWidget, useWidgetState } from './WidgetContext';

const REPORT_ICONS = { BUG: Bug, FEATURE: Lightbulb, COMPLAINT: MessageSquareWarning } as const;

/** A thin line with a short title, to tell the two ways on from each other. */
function Divider({ children }: { children: string }) {
    return (
        <div role="separator" aria-label={children} className="flex items-center gap-2.5 pt-3.5 pb-2.5 text-[0.75rem] font-semibold text-ink-2">
            <span aria-hidden="true" className="h-px flex-1 bg-line-2" />
            <span>{children}</span>
            <span aria-hidden="true" className="h-px flex-1 bg-line-2" />
        </div>
    );
}

/** The first thing in a new conversation: a greeting and three starter questions that fit the current page. */
export function Welcome() {
    const { t } = useTranslation();
    const { controller } = useWidget();
    const context = useWidgetState(s => s.context);
    const getRoute = useWidgetState(s => s.config.getRoute);
    const route = getRoute?.() ?? location.pathname;
    const name = context?.displayName;
    const reportKinds = context?.reportKinds ?? [];
    const hideStarters = useWidgetState(s => s.hideStarters);

    // Shown once the context is known, so the greeting does not change from nameless to named in front of the user.
    if (!context) {
        return null;
    }

    return (
        <div data-hoppler-welcome="" className="flex items-start gap-2">
            <Avatar size="small" />
            <div className="max-w-[86%] min-w-0">
                <div className="rounded-[14px] rounded-tl-[5px] bg-surface-2 px-3 py-[9px] text-[0.875rem] leading-normal">
                    <Markdown>{name ? t('welcome.named', { name }) : t('welcome.anonymous')}</Markdown>
                </div>
                {!hideStarters && <Divider>{t('welcome.divider.questions')}</Divider>}
                {!hideStarters && <ul data-hoppler-starters="" className="m-0 flex list-none flex-col gap-1.5 p-0">
                    {startersFor(route).map(key => (
                        <li key={key}>
                            <button
                                type="button"
                                onClick={() => controller.send(t(`starter.${key}`))}
                                className="group flex w-full cursor-pointer items-center gap-2 rounded-xl border-0 bg-pp-tint/50 px-2.5 py-1 text-left max-md:min-h-11 text-[0.7812rem] leading-[1.3] font-medium text-ink hover:bg-pp-tint focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none"
                            >
                                <span className="grid size-6 flex-none place-items-center text-pp-ink">
                                    <MessageCircleQuestionMark aria-hidden="true" size={14} />
                                </span>
                                <span className="min-w-0 flex-1">{t(`starter.${key}`)}</span>
                                <ChevronRight
                                    aria-hidden="true"
                                    size={14}
                                    className="flex-none text-pp-ink opacity-0 transition-opacity group-hover:opacity-100 group-focus-visible:opacity-100"
                                />
                            </button>
                        </li>
                    ))}
                </ul>}
                {reportKinds.length > 0 && (
                    <>
                        {!hideStarters && <Divider>{t('welcome.divider.team')}</Divider>}
                    <ul className={`m-0 grid list-none gap-2 p-0 ${hideStarters ? 'mt-2.5' : ''}`} style={{ gridTemplateColumns: `repeat(${reportKinds.length}, minmax(0, 1fr))` }}>
                        {reportKinds.map(kind => {
                            const Icon = REPORT_ICONS[kind];
                            return (
                                <li key={kind}>
                                    <button
                                        type="button"
                                        onClick={() => controller.startReport(kind, t(`report.opening.${kind}`))}
                                        className="flex w-full cursor-pointer flex-col items-center gap-1 rounded-xl border-0 bg-pp-tint px-2 py-2.5 text-[0.7812rem] leading-[1.2] font-semibold text-pp-ink hover:brightness-95 focus-visible:ring-3 focus-visible:ring-pp focus-visible:outline-none"
                                    >
                                        <Icon aria-hidden="true" size={17} />
                                        {t(`report.tile.${kind}`)}
                                    </button>
                                </li>
                            );
                        })}
                    </ul>
                    </>
                )}
            </div>
        </div>
    );
}
