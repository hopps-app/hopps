/** The IBAN without spaces, in upper case: the form it is stored and compared in. */
export function normalizeIban(value: string): string {
    return value.replace(/\s+/g, '').toUpperCase();
}

/** The IBAN in groups of four, as printed on bank statements: "CH93 0076 2011 6238 5295 7". */
export function formatIban(value: string): string {
    return normalizeIban(value).replace(/(.{4})(?=.)/g, '$1 ');
}

/**
 * Caret position in `formatted` right after its `count`-th IBAN character (spaces not counted). Keeps the caret where
 * the user was typing when the input is re-grouped, instead of jumping to the end.
 */
export function caretAfterChars(formatted: string, count: number): number {
    if (count <= 0) return 0;
    let seen = 0;
    for (let i = 0; i < formatted.length; i++) {
        if (formatted[i] !== ' ' && ++seen === count) return i + 1;
    }
    return formatted.length;
}

/** Whether the IBAN, in any spacing and case, is well-formed and passes the ISO 13616 mod-97 check, as the backend checks it. */
export function isValidIban(value: string): boolean {
    const normalized = normalizeIban(value);
    if (!/^[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}$/.test(normalized)) return false;
    const rearranged = normalized.slice(4) + normalized.slice(0, 4);
    let remainder = 0;
    for (const char of rearranged) {
        for (const digit of parseInt(char, 36).toString()) remainder = (remainder * 10 + Number(digit)) % 97;
    }
    return remainder === 1;
}
