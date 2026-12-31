import { CategoryGroupExport, ValueSort } from '@hopps/api-client';

/** A category before it is saved: new groups and import previews work on these. */
export type PendingCategory = { value: string; parent?: string; bookable: boolean; hidden: boolean };

/** Format of the export file this app can read. */
const EXPORT_FORMAT_VERSION = 1;

/** Sort by name as the server does: case ignored, umlauts with their base letter. */
const nameKey = (value?: string) => (value ?? '').toLowerCase().replace(/ä/g, 'a').replace(/ö/g, 'o').replace(/ü/g, 'u').replace(/ß/g, 'ss');

/**
 * Each top-level category directly followed by its children, as the server orders them. `sort` orders the top level and
 * the children of each parent; the order of the given list counts as the order of creation.
 */
export function inTreeOrder<T extends { value?: string; parent?: string }>(categories: T[], sort: ValueSort = 'CREATION'): T[] {
    const known = new Set(categories.map((c) => c.value));
    const created = new Map(categories.map((c, index) => [c, index]));
    const compare = (a: T, b: T) => {
        switch (sort) {
            case 'NAME_ASC':
                return nameKey(a.value).localeCompare(nameKey(b.value));
            case 'NAME_DESC':
                return nameKey(b.value).localeCompare(nameKey(a.value));
            case 'NEWEST':
                return (created.get(b) ?? 0) - (created.get(a) ?? 0);
            default:
                return (created.get(a) ?? 0) - (created.get(b) ?? 0);
        }
    };
    const topLevel = categories.filter((c) => !c.parent || !known.has(c.parent)).sort(compare);
    return topLevel.flatMap((c) => [c, ...categories.filter((child) => child.parent != null && child.parent === c.value).sort(compare)]);
}

/** Removes a category; its children move to the top level, as they do on the server. */
export function withoutCategory(categories: PendingCategory[], value: string): PendingCategory[] {
    return categories.filter((c) => c.value !== value).map((c) => (c.parent === value ? { ...c, parent: undefined } : c));
}

/** Reads an export file; null when the text is not one this app can import. */
export function parseCategoryGroupFile(text: string): CategoryGroupExport | null {
    let data: unknown;
    try {
        data = JSON.parse(text);
    } catch {
        return null;
    }
    const file = data as { formatVersion?: unknown; name?: unknown; values?: unknown } | null;
    if (file?.formatVersion !== EXPORT_FORMAT_VERSION || typeof file.name !== 'string' || !file.name.trim() || !Array.isArray(file.values)) {
        return null;
    }
    return CategoryGroupExport.fromJS(data);
}

/** Hands an export file to the browser as a download. */
export function downloadCategoryGroupFile(file: CategoryGroupExport) {
    const blob = new Blob([JSON.stringify(file, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `kategorien_${(file.name ?? 'export').replace(/[^\p{L}\p{N}_-]+/gu, '_')}.json`;
    link.click();
    URL.revokeObjectURL(url);
}
