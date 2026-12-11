import { Link } from 'react-router-dom';

import type { LegalLinkTarget } from './use-legal-links';

import { cn } from '@/lib/utils';

type LegalLinkProps = {
    link: LegalLinkTarget;
    className?: string;
    /** Takes over the navigation to a page inside hopps, e.g. to ask about unsaved changes first. */
    onNavigate?: (route: string) => void;
};

/** A link to one legal page: the external address in a new tab, otherwise the page inside hopps. */
export function LegalLink({ link, className, onNavigate }: LegalLinkProps) {
    const linkClass = cn('hover:text-foreground transition-colors', className);

    if (link.url) {
        return (
            <a href={link.url} target="_blank" rel="noopener noreferrer" className={linkClass}>
                {link.label}
            </a>
        );
    }

    return (
        <Link
            to={link.route}
            className={linkClass}
            onClick={
                onNavigate
                    ? (event) => {
                          event.preventDefault();
                          onNavigate(link.route);
                      }
                    : undefined
            }
        >
            {link.label}
        </Link>
    );
}

export default LegalLink;
