import { NavLink } from 'react-router-dom';

import { cn } from '@/lib/utils';

export interface SubNavItem {
    to: string;
    label: string;
    /** Match only this exact address, for the first area whose address is the start of the others. */
    end?: boolean;
}

interface SubNavProps {
    items: SubNavItem[];
    ariaLabel: string;
    className?: string;
}

/** Links between the areas of one page. On a narrow screen the row scrolls sideways instead of wrapping. */
export function SubNav({ items, ariaLabel, className }: SubNavProps) {
    return (
        <nav aria-label={ariaLabel} className={cn('-mb-[19px] flex gap-1 overflow-x-auto', className)}>
            {items.map((item) => (
                <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) =>
                        cn(
                            'whitespace-nowrap border-b-2 px-3.5 pb-[11px] pt-2 text-[14.5px] font-bold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#9955CC]',
                            isActive
                                ? 'border-[#9955CC] text-[#7E3FB4] dark:border-[#AE73DC] dark:text-[#D2AEEE]'
                                : 'border-transparent text-[#6B6B76] hover:text-[#1B1B1F] dark:text-[#A0A0AC] dark:hover:text-[#F2F2F5]'
                        )
                    }
                >
                    {item.label}
                </NavLink>
            ))}
        </nav>
    );
}
