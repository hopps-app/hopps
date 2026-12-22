import { forwardRef } from 'react';
import { useTranslation } from 'react-i18next';
import { HopplerLogo } from './HopplerLogo';
import { useWidget, useWidgetState } from './WidgetContext';

/** The round button in the corner. Shows the hopps mark with the AI stars. */
export const Launcher = forwardRef<HTMLButtonElement, { seen: boolean }>(function Launcher({ seen }, ref) {
    const { t } = useTranslation();
    const { store } = useWidget();
    const open = useWidgetState(s => s.open);

    // The panel takes the place of the launcher while it is open.
    if (open) {
        return null;
    }

    return (
        <button
            ref={ref}
            data-hoppler-launcher=""
            type="button"
            aria-label={t('launcher.open')}
            onClick={() => store.getState().openPanel()}
            className="hpl-launcher fixed right-[calc(24px+env(safe-area-inset-right))] bottom-[calc(24px+env(safe-area-inset-bottom))] z-(--hpl-z) grid size-[52px] cursor-pointer place-items-center rounded-full border border-line bg-surface p-0 text-pp-ink shadow-widget transition-[transform,box-shadow] duration-200 hover:-translate-y-0.5 hover:shadow-widget-lg focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none md:size-[60px]"
        >
            <span className="hpl-logo relative grid place-items-center">
                    <HopplerLogo size={34} />
            </span>
            <AiStars />
            {!seen && <span data-hoppler-unseen="" className="absolute top-[3px] right-[3px] size-3 rounded-full border-2 border-surface bg-pp" />}
        </button>
    );
});

/** The usual AI mark: a large and a small four pointed star, with a ring in the button colour so they stay apart from the logo. */
function AiStars() {
    return (
        <svg
            data-hoppler-ai-badge=""
            width="20"
            height="20"
            viewBox="0 0 24 24"
            aria-hidden="true"
            focusable="false"
            className="absolute top-[5px] right-[5px] fill-pp stroke-surface"
            strokeWidth="3"
            strokeLinejoin="round"
            style={{ paintOrder: 'stroke' }}
        >
            <path d="M9 1.5l2 5.5 5.5 2-5.5 2-2 5.5-2-5.5-5.5-2 5.5-2z" />
            <path d="M19 13.5l1.2 3.3 3.3 1.2-3.3 1.2-1.2 3.3-1.2-3.3-3.3-1.2 3.3-1.2z" />
        </svg>
    );
}
