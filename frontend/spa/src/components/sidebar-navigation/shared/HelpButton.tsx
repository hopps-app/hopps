import { CircleHelp } from 'lucide-react';
import { useTranslation } from 'react-i18next';

import { hopplerConfigured, openHoppler, openReportDrawer, useHopplerAvailable } from '@/lib/hopplerHost';

type HelpButtonProps = {
    collapsed?: boolean;
    /** Closes the drawer on small screens before the panel opens. */
    onOpen?: () => void;
};

/** Opens the Hoppler assistant, or the report form while it does not answer. Not rendered when the assistant is off. */
export function HelpButton({ collapsed = false, onOpen }: HelpButtonProps) {
    const { t } = useTranslation();
    const available = useHopplerAvailable();
    // While the assistant does not answer, the button opens the report form instead of the chat.
    if (!hopplerConfigured()) {
        return null;
    }
    return (
        <>
            <div className="-mx-2 mt-2 mb-1 border-t border-separator" />
            <div className={`!m-0 flex ${collapsed ? 'justify-center' : 'px-1'}`}>
                <button
                    type="button"
                    title={t('header.help')}
                    aria-label={t('header.help')}
                    onClick={() => {
                        onOpen?.();
                        if (available) {
                            openHoppler();
                        } else {
                            openReportDrawer();
                        }
                    }}
                    className="flex h-8 w-8 items-center justify-center rounded-lg text-grey-700 transition-colors hover:bg-hover-effect hover:text-primary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-1 dark:hover:bg-purple-200"
                >
                    <CircleHelp size={18} aria-hidden="true" />
                </button>
            </div>
        </>
    );
}
