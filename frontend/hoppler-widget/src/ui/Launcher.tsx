import { forwardRef } from 'react';
import { useTranslation } from 'react-i18next';
import hopplerImage from '../assets/hoppler-launcher.png';
import { useWidget, useWidgetState } from './WidgetContext';

/** The rounded square button in the corner. Shows Hoppler's upper body. */
export const Launcher = forwardRef<HTMLButtonElement>(function Launcher(_props, ref) {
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
            className="hpl-launcher hpl-scale fixed right-[calc(24px+env(safe-area-inset-right))] bottom-[calc(24px+env(safe-area-inset-bottom))] z-(--hpl-z) grid size-[52px] cursor-pointer place-items-center rounded-[18px] border border-line bg-surface p-0 text-pp-ink shadow-widget transition-[transform,box-shadow] duration-200 hover:-translate-y-0.5 hover:shadow-widget-lg focus-visible:ring-3 focus-visible:ring-pp-tint2 focus-visible:outline-none md:size-[60px]"
        >
            <img src={hopplerImage} alt="" draggable={false} className="hpl-logo size-full rounded-[17px] object-cover" />
        </button>
    );
});
