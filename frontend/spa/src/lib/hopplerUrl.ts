/**
 * The address of the chatbot service the Hoppler widget talks to, or `undefined` when the assistant is off.
 *
 * Off is the default: self-hosted installations send nothing to anyone unless an operator sets `VITE_HOPPLER_URL`.
 * A plain truthiness check is wrong, because CI builds with the placeholder `VITE_HOPPLER_URL_VALUE` and the
 * container replaces it with an empty string when the variable is not set.
 */
export function hopplerUrl(value: string | undefined = import.meta.env.VITE_HOPPLER_URL): string | undefined {
    const url = value?.trim();
    if (!url || url.endsWith('_VALUE')) {
        return undefined;
    }
    return /^(https?:\/\/|\/)/.test(url) ? url.replace(/\/+$/, '') : undefined;
}
