import { ChevronRight, MessageCircleQuestionMark } from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { startersFor } from '../lib/starters';
import { Avatar } from './Avatar';
import { Markdown } from './Markdown';
import { useWidget, useWidgetState } from './WidgetContext';

/** The first thing in a new conversation: a greeting and three starter questions that fit the current page. */
export function Welcome() {
    const { t } = useTranslation();
    const { controller } = useWidget();
    const context = useWidgetState(s => s.context);
    const getRoute = useWidgetState(s => s.config.getRoute);
    const route = getRoute?.() ?? location.pathname;
    const name = context?.displayName;

    // Shown once the context is known, so the greeting does not change from nameless to named in front of the user.
    if (!context) {
        return null;
    }

    return (
        <div data-hoppler-welcome="" className="flex items-start gap-2">
            <Avatar size="small" />
            <div className="max-w-[86%] min-w-0">
                <div className="rounded-[14px] rounded-tl-[5px] bg-surface-2 px-3 py-[9px] text-[14px] leading-normal">
                    <Markdown>{name ? t('welcome.named', { name }) : t('welcome.anonymous')}</Markdown>
                </div>
                <ul className="m-0 mt-3 flex list-none flex-col gap-1.5 p-0">
                    {startersFor(route).map(key => (
                        <li key={key}>
                            <button
                                type="button"
                                onClick={() => controller.send(t(`starter.${key}`))}
                                className="group flex w-full cursor-pointer items-center gap-2.5 rounded-xl border-0 bg-pp-tint/50 px-2.5 py-1.5 text-left text-[13.5px] leading-[1.35] font-medium text-ink hover:bg-pp-tint focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none"
                            >
                                <span className="grid size-7 flex-none place-items-center text-pp-ink">
                                    <MessageCircleQuestionMark aria-hidden="true" size={16} />
                                </span>
                                <span className="min-w-0 flex-1">{t(`starter.${key}`)}</span>
                                <ChevronRight
                                    aria-hidden="true"
                                    size={16}
                                    className="flex-none text-pp-ink opacity-0 transition-opacity group-hover:opacity-100 group-focus-visible:opacity-100"
                                />
                            </button>
                        </li>
                    ))}
                </ul>
            </div>
        </div>
    );
}
