/** Field widths follow the design's 6-column grid; everything collapses to full width on small screens. */
const SPAN: Record<number, string> = {
    1: 'col-span-2 lg:col-span-1',
    2: 'col-span-2 lg:col-span-2',
    3: 'col-span-2 lg:col-span-3',
    4: 'col-span-2 lg:col-span-4',
    6: 'col-span-2 lg:col-span-6',
};

export function FieldGrid({ children }: { children: React.ReactNode }) {
    return <div className="grid grid-cols-2 lg:grid-cols-6 gap-[14px]">{children}</div>;
}

/** Positions a field in the 6-column grid and renders the design's optional hint line underneath. */
export function GridField({ span, hint, children }: { span: number; hint?: string; children: React.ReactNode }) {
    return (
        <div className={SPAN[span]}>
            {children}
            {hint && <p className="mt-1 text-[12.5px] leading-snug text-[#6B6B76] dark:text-[#A0A0AC]">{hint}</p>}
        </div>
    );
}
