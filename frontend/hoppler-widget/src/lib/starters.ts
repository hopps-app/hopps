/** Locale keys under `starter.` for the three questions offered in a new conversation. */
export type StarterKey = 'gettingStarted' | 'bommel' | 'categories' | 'uploadReceipt' | 'bankImport' | 'matching' | 'reports' | 'roadmap';

const BY_PATH: Array<[prefix: string, key: StarterKey]> = [
    ['/receipts', 'uploadReceipt'],
    ['/structure', 'bommel'],
    ['/transactions', 'matching'],
    ['/bank-accounts', 'bankImport'],
    ['/bank-schemas', 'bankImport'],
    ['/admin/categories', 'categories'],
    ['/reports', 'reports'],
];

const FILL: StarterKey[] = ['bommel', 'uploadReceipt', 'roadmap'];

/**
 * The starter questions for a page: the one that fits the page first, then the general ones, three in all. A path
 * starts with the organization prefix `/v/{slug}` in the app, which is ignored here.
 */
export function startersFor(route: string): StarterKey[] {
    const path = route.replace(/^\/v\/[^/]+/, '') || '/';
    const first = BY_PATH.find(([prefix]) => path === prefix || path.startsWith(`${prefix}/`))?.[1] ?? 'gettingStarted';
    return [first, ...FILL.filter(key => key !== first)].slice(0, 3);
}
