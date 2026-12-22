/** Flattens the nested locale files into "panel.title" style keys. */
export function flatten(tree: object, prefix = ''): Record<string, string> {
    return Object.entries(tree).reduce<Record<string, string>>((all, [key, value]) => {
        const path = prefix ? `${prefix}.${key}` : key;
        return typeof value === 'string' ? { ...all, [path]: value } : { ...all, ...flatten(value, path) };
    }, {});
}
