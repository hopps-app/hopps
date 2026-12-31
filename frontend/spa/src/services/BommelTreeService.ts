import { Bommel, IBommel, Member, TreeSearchBommel } from '@hopps/api-client';
import * as _ from 'lodash';

import { BommelTreeNodeModel } from '@/components/BommelTreeView/BommelTreeNodeModel';
import apiService from '@/services/ApiService.ts';

// Emoji-mart id, rendered by the Emoji component. Users can change it in the structure editor.
export const ROOT_BOMMEL_DEFAULT_EMOJI = 'house';

/**
 * The responsible member for the body of a bommel update. The update replaces every field, so it has to carry the
 * current responsible member, otherwise it is cleared. Only the id is needed.
 */
export function responsibleMemberReference(memberId?: number | null): Member | undefined {
    return memberId == null ? undefined : Member.fromJS({ id: memberId });
}

export class BommelTreeService {
    async getOrganizationBommels(organizationId: number): Promise<Bommel[]> {
        const items = await apiService.orgService.bommelsAll(organizationId);
        const bommelsWithDepth: (IBommel & { depth: number })[] = [];

        items.map((item: TreeSearchBommel) => {
            bommelsWithDepth.push({ ...item.bommel, depth: 0 });
        });

        // The root comes first (callers take the first one as the root), then siblings by their position; the id settles
        // Bommels with the same position
        const rank = (item: IBommel) => (item.parent ? 1 : 0);
        bommelsWithDepth.sort((a, b) => a.depth - b.depth || rank(a) - rank(b) || (a.position ?? 0) - (b.position ?? 0) || (a.id ?? 0) - (b.id ?? 0));

        return (
            bommelsWithDepth.map((item) => {
                return new Bommel(_.omit(item, 'depth'));
            }) || []
        );
    }

    bommelsToTreeNodes(bommels: Bommel[], rootBommelId?: number): BommelTreeNodeModel[] {
        return bommels.map((bommel) => {
            const isRoot = bommel.id === rootBommelId;
            return this.bommelToTreeNode(bommel, bommel.parent?.id && bommel.parent.id !== rootBommelId ? bommel.parent.id : 0, isRoot);
        });
    }

    protected bommelToTreeNode(bommel: Bommel, parentId?: number, isRoot?: boolean) {
        const node: BommelTreeNodeModel = {
            id: bommel.id!,
            parent: parentId || 0,
            text: bommel.name ?? '',
            droppable: !isRoot,
            data: { emoji: bommel.emoji ?? '', id: bommel.id, isRoot, responsibleMemberId: bommel.responsibleMember?.id },
        };

        return node;
    }

    async ensureRootBommelCreated(organizationId: number): Promise<Bommel> {
        const loadRootBommel = async () => {
            return await apiService.orgService.root(organizationId);
        };

        const createRootBommel = async () => {
            return await apiService.orgService.bommelPOST(
                new Bommel({
                    organizationId,
                    name: 'root',
                    emoji: ROOT_BOMMEL_DEFAULT_EMOJI,
                    children: [],
                    parent: undefined,
                })
            );
        };

        try {
            let rootBommel = await loadRootBommel().catch(() => undefined);
            if (!rootBommel) {
                rootBommel = await createRootBommel();
            }

            return rootBommel;
        } catch (e) {
            console.error('Failed to load root bommel', e);
            return await createRootBommel();
        }
    }
}

const bommelTreeService = new BommelTreeService();
export default bommelTreeService;
