import { z } from 'zod';

import { SUPPORTED_CURRENCIES } from '@/lib/currency';

export function isoToGerman(iso: string): string {
    const match = iso.match(/^(\d{4})-(\d{2})-(\d{2})$/);
    if (!match) return iso;
    return `${match[3]}.${match[2]}.${match[1]}`;
}

export function germanToIso(german: string): string {
    const match = german.match(/^(\d{2})\.(\d{2})\.(\d{4})$/);
    if (!match) return german;
    return `${match[3]}-${match[2]}-${match[1]}`;
}

/** Mirrors the server-side allow-list in OrganizationLogoService. */
export const LOGO_ACCEPTED_TYPES = ['image/png', 'image/jpeg', 'image/svg+xml'];
export const LOGO_MAX_SIZE_BYTES = 2 * 1024 * 1024;

type Translate = (key: string) => string;

/** The fields of the organization form, shared by the areas of the settings page. */
export function createOrganizationSchema(t: Translate) {
    return z.object({
        name: z.string().min(1, t('organization.details.nameRequired')),
        type: z.string().min(1),
        currency: z.enum(SUPPORTED_CURRENCIES),
        website: z.string().optional(),
        street: z.string().optional(),
        number: z.string().optional(),
        city: z.string().optional(),
        plz: z.string().optional(),
        additionalLine: z.string().optional(),
        foundingDate: z
            .string()
            .optional()
            .refine((val) => !val || /^\d{2}\.\d{2}\.\d{4}$/.test(val), {
                message: t('organization.details.foundingDateFormat'),
            }),
        registrationCourt: z.string().optional(),
        registrationNumber: z.string().optional(),
        country: z.string().optional(),
        taxNumber: z.string().optional(),
        email: z.string().optional(),
        phoneNumber: z.string().optional(),
    });
}

export type OrganizationFormValues = z.infer<ReturnType<typeof createOrganizationSchema>>;

export const ORGANIZATION_FORM_DEFAULTS: OrganizationFormValues = {
    name: '',
    type: 'EINGETRAGENER_VEREIN',
    currency: 'EUR',
    website: '',
    street: '',
    number: '',
    city: '',
    plz: '',
    additionalLine: '',
    foundingDate: '',
    registrationCourt: '',
    registrationNumber: '',
    country: 'DE',
    taxNumber: '',
    email: '',
    phoneNumber: '',
};
