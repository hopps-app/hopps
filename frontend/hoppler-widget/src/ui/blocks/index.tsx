import type { ChatBlock } from '../../chat/blocks';
import { AnswerBubble } from './AnswerBubble';
import { UserBubble } from './UserBubble';

/** One renderer per kind of block. The report feature adds its draft and "sent" cards here. */
export function BlockView({ block }: { block: ChatBlock }) {
    switch (block.kind) {
        case 'user':
            return <UserBubble block={block} />;
        case 'answer':
            return <AnswerBubble block={block} />;
    }
}
