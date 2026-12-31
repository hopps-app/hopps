import { useEffect, useRef } from 'react';

/**
 * Sits at the end of a scrolling list and calls `onVisible` while it is in view, so the next page loads as the list is
 * scrolled and keeps loading until the list is full. Render it only while there is more to load.
 */
export function LoadMoreSentinel({ onVisible }: { onVisible: () => void }) {
    const ref = useRef<HTMLDivElement>(null);

    useEffect(() => {
        const element = ref.current;
        if (!element) return;
        const observer = new IntersectionObserver((entries) => entries.some((entry) => entry.isIntersecting) && onVisible(), { rootMargin: '80px' });
        observer.observe(element);
        return () => observer.disconnect();
    }, [onVisible]);

    return <div ref={ref} aria-hidden="true" className="h-px" />;
}

export default LoadMoreSentinel;
