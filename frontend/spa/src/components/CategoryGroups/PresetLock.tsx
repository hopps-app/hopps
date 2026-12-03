import { Lock } from 'lucide-react';
import { FC } from 'react';

import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/shadecn/Tooltip';
import { cn } from '@/lib/utils';

type PresetLockProps = {
    /** Accessible name, e.g. "Sport is preset". */
    label: string;
    /** What the preset means for the user, shown on hover or focus. */
    hint: string;
    size?: number;
    className?: string;
};

/** Lock that marks a preset category group or category, with what that means in a tooltip. */
const PresetLock: FC<PresetLockProps> = ({ label, hint, size = 14, className }) => (
    <TooltipProvider delayDuration={100}>
        <Tooltip>
            <TooltipTrigger asChild>
                <span role="img" aria-label={label} tabIndex={0} className={cn('inline-flex shrink-0 cursor-help text-purple-700', className)}>
                    <Lock size={size} aria-hidden="true" />
                </span>
            </TooltipTrigger>
            {/* Portalled: lists scroll and would clip it, and it has to sit above the group dialog. */}
            <TooltipContent
                side="top"
                className="z-[120] max-w-[280px] rounded-[10px] bg-[#1B1B1F] px-3.5 py-2.5 text-[12.5px] font-medium leading-snug text-white"
            >
                {hint}
            </TooltipContent>
        </Tooltip>
    </TooltipProvider>
);

export default PresetLock;
