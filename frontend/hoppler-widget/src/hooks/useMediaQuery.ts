import { useEffect, useState } from 'react';

/** Whether a media query matches, kept up to date. `false` where `matchMedia` does not exist (tests). */
export function useMediaQuery(query: string): boolean {
    const read = () => (typeof window.matchMedia === 'function' ? window.matchMedia(query).matches : false);
    const [matches, setMatches] = useState(read);

    useEffect(() => {
        if (typeof window.matchMedia !== 'function') {
            return;
        }
        const list = window.matchMedia(query);
        const onChange = () => setMatches(list.matches);
        onChange();
        list.addEventListener('change', onChange);
        return () => list.removeEventListener('change', onChange);
    }, [query]);

    return matches;
}

/** Below 768 px the panel is a full screen dialog. */
export const useIsPhone = () => useMediaQuery('(max-width: 767px)');
