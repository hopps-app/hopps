import { useTranslation } from 'react-i18next';
import { startersFor } from '../lib/starters';
import { Avatar } from './Avatar';
import { Chip } from './Chip';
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
            <div className="max-w-[86%] min-w-0 rounded-[14px] rounded-tl-[5px] border border-line bg-surface-2 px-3 py-[9px] text-[14px] leading-normal">
                <Markdown>{name ? t('welcome.named', { name }) : t('welcome.anonymous')}</Markdown>
                <div className="mt-[9px] flex flex-wrap gap-1.5">
                    {startersFor(route).map(key => (
                        <Chip key={key} tone="pp" onClick={() => controller.send(t(`starter.${key}`))}>
                            {t(`starter.${key}`)}
                        </Chip>
                    ))}
                </div>
            </div>
        </div>
    );
}
