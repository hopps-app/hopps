import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useWidgetState } from './WidgetContext';
import { BlockView } from './blocks';
import { Welcome } from './Welcome';

const BOTTOM_TOLERANCE = 48;

/** The conversation. Follows new text only while the person is at the bottom, so reading older messages is not interrupted. */
export function MessageList() {
    const { t } = useTranslation();
    const blocks = useWidgetState(s => s.blocks);
    const listRef = useRef<HTMLDivElement>(null);
    const atBottom = useRef(true);

    useEffect(() => {
        const list = listRef.current;
        if (list && atBottom.current) {
            list.scrollTop = list.scrollHeight;
        }
    }, [blocks]);

    return (
        <div
            ref={listRef}
            role="log"
            aria-live="polite"
            aria-label={t('panel.label')}
            onScroll={event => {
                const list = event.currentTarget;
                atBottom.current = list.scrollHeight - list.scrollTop - list.clientHeight <= BOTTOM_TOLERANCE;
            }}
            className="flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto p-4"
        >
            <Welcome />
            {blocks.map(block => (
                <BlockView key={block.id} block={block} />
            ))}
        </div>
    );
}
