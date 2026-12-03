/** Turns a name into a URL-safe slug (lowercase, ascii, hyphen-separated), e.g. for a new organization or association. */
export function createSlug(input: string): string {
    return input
        .toLowerCase()
        .normalize('NFKD')
        .replace(/[\u0300-\u036f]/g, '') // strip combining diacritics (ä→a, é→e, …)
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-+|-+$/g, '');
}
