import { describe, expect, it } from 'vitest';
import { hopplerUrl } from '../hopplerUrl';

describe('hopplerUrl', () => {
    it('is off without a value, with the build placeholder and with something that is no address', () => {
        expect(hopplerUrl(undefined)).toBeUndefined();
        expect(hopplerUrl('')).toBeUndefined();
        expect(hopplerUrl('  ')).toBeUndefined();
        expect(hopplerUrl('VITE_HOPPLER_URL_VALUE')).toBeUndefined();
        expect(hopplerUrl('chatbot.hopps.app')).toBeUndefined();
    });

    it('accepts absolute and relative addresses and drops trailing slashes', () => {
        expect(hopplerUrl('https://chat.hopps.app/')).toBe('https://chat.hopps.app');
        expect(hopplerUrl('/chatbot')).toBe('/chatbot');
    });
});
