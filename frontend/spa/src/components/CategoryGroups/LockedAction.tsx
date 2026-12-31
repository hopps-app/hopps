import { FC, ReactNode, useId } from 'react';

import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/shadecn/Tooltip';
import { cn } from '@/lib/utils';

type LockedActionProps = {
    /** Accessible name of the action, the same as when it is allowed. */
    label: string;
    /** Why the action is not possible, shown in a tooltip and read as the button's description. */
    reason: string;
    className?: string;
    children: ReactNode;
};

/**
 * An icon button for an action that a preset or its extension rule rules out. Unlike a `disabled` button it stays
 * focusable, so keyboard and screen reader users also learn why (`aria-describedby`); a click does nothing.
 */
const LockedAction: FC<LockedActionProps> = ({ label, reason, className, children }) => {
    const reasonId = useId();
    return (
        <>
            <TooltipProvider delayDuration={100} disableHoverableContent>
                <Tooltip>
                    <TooltipTrigger asChild>
                        <button
                            type="button"
                            aria-disabled="true"
                            aria-label={label}
                            aria-describedby={reasonId}
                            onClick={(e) => e.preventDefault()}
                            className={cn(className, 'cursor-not-allowed opacity-40 hover:bg-transparent')}
                        >
                            {children}
                        </button>
                    </TooltipTrigger>
                    {/* Portalled: lists scroll and would clip it, and it has to sit above the group dialog. */}
                    <TooltipContent
                        side="left"
                        className="pointer-events-none z-[120] max-w-[280px] rounded-[10px] bg-[#1B1B1F] px-3.5 py-2.5 text-[12.5px] font-medium leading-snug text-white"
                    >
                        {reason}
                    </TooltipContent>
                </Tooltip>
            </TooltipProvider>
            <span id={reasonId} className="sr-only">
                {reason}
            </span>
        </>
    );
};

export default LockedAction;
