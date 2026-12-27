import type { ChatBlock } from '../../chat/blocks';
import { AnswerBubble } from './AnswerBubble';
import { NoticeBubble } from './NoticeBubble';
import { ReportStartLine } from './ReportStartLine';
import { ReportCard } from './ReportCard';
import { UserBubble } from './UserBubble';

/** One renderer per kind of block. */
export function BlockView({ block }: { block: ChatBlock }) {
    switch (block.kind) {
        case 'user':
            return <UserBubble block={block} />;
        case 'answer':
            return <AnswerBubble block={block} />;
        case 'report':
            return <ReportCard block={block} />;
        case 'notice':
            return <NoticeBubble block={block} />;
        case 'reportStart':
            return <ReportStartLine block={block} />;
    }
}
