import { ValueSort } from '@hopps/api-client';

import { usePersistedState } from '@/hooks/usePersistedState';

/** The orders a list of categories offers, in the order of the select; `key` names the text under `categoryGroups.sort`. */
export const VALUE_SORTS: { sort: ValueSort; key: string }[] = [
    { sort: 'CREATION', key: 'creation' },
    { sort: 'NAME_ASC', key: 'nameAsc' },
    { sort: 'NAME_DESC', key: 'nameDesc' },
    { sort: 'NEWEST', key: 'newest' },
];

/**
 * How this person likes categories ordered, remembered in the browser: one choice for the editor's list and the pickers.
 * It is no setting of a group, so others can see another order.
 */
export function useValueSort(): [ValueSort, (sort: ValueSort) => void] {
    const [stored, setStored] = usePersistedState<ValueSort>('hopps.categoryValueSort', 'CREATION');
    return [VALUE_SORTS.some((s) => s.sort === stored) ? stored : 'CREATION', setStored];
}
