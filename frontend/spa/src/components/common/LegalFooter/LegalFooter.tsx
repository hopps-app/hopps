import { Fragment } from 'react';

import { LegalLink } from './LegalLink';
import { useLegalLinks } from './use-legal-links';

import { cn } from '@/lib/utils';

/**
 * Footer linking to the Impressum / Datenschutzerklärung. Both entries are shown
 * only when the operator has configured them (via env URL or a mounted file);
 * otherwise nothing is rendered. See docker/node/server.js for the config source.
 */
export function LegalFooter({ className = '' }: { className?: string }) {
    const links = useLegalLinks();

    if (links.length === 0) return null;

    return (
        <footer className={cn('flex flex-wrap items-center justify-center gap-x-4 gap-y-1 py-4 text-sm text-muted-foreground', className)}>
            {links.map((link, index) => (
                <Fragment key={link.page}>
                    {index > 0 && <span aria-hidden="true">·</span>}
                    <LegalLink link={link} />
                </Fragment>
            ))}
        </footer>
    );
}

export default LegalFooter;
