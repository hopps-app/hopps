import {
    AdminVerbandInput,
    ApiException,
    NewManagerInput,
    type AdminVerbandDetail,
    type AdminVerbandRow,
    type VerbandManagerResponse,
    type VerbandRef as GenVerbandRef,
} from '@hopps/api-client';

import type { ManagerStatus, OrganizationSearchResult, VerbandDetail, VerbandError, VerbandManager, VerbandRef, VerbandRow } from './types';

import { apiClient } from '@/services/apiClient';

/**
 * Adapter between the generated api-client and the associations feature (`/admin/verbaende`). Maps the
 * optional-everything wire DTOs onto the stricter view types, like `features/organizations/api.ts` does.
 */

function toIso(d: Date | undefined): string | null {
    return d ? new Date(d).toISOString() : null;
}

function mapRef(r: GenVerbandRef): VerbandRef {
    return { slug: r.slug ?? '', name: r.name ?? '' };
}

function mapRow(r: AdminVerbandRow): VerbandRow {
    return {
        slug: r.slug ?? '',
        name: r.name ?? '',
        parentSlug: r.parentSlug ?? null,
        organizationCount: r.organizationCount ?? 0,
        managerCount: r.managerCount ?? 0,
        createdAt: toIso(r.createdAt),
    };
}

function mapManager(m: VerbandManagerResponse): VerbandManager {
    return {
        id: m.id ?? 0,
        firstName: m.firstName ?? '',
        lastName: m.lastName ?? '',
        email: m.email ?? '',
        status: (m.status as ManagerStatus | undefined) ?? 'INVITED',
    };
}

function mapDetail(d: AdminVerbandDetail): VerbandDetail {
    return {
        slug: d.slug ?? '',
        name: d.name ?? '',
        parent: d.parent ? mapRef(d.parent) : null,
        unterverbaende: (d.unterverbaende ?? []).map(mapRef),
        managers: (d.managers ?? []).map(mapManager),
        organizations: (d.organizations ?? []).map((o) => ({
            id: o.id ?? 0,
            slug: o.slug ?? '',
            name: o.name ?? '',
            ownerCandidates: (o.ownerCandidates ?? []).map((m) => ({
                id: m.id ?? 0,
                name: `${m.firstName ?? ''} ${m.lastName ?? ''}`.trim(),
                email: m.email ?? '',
            })),
        })),
        createdAt: toIso(d.createdAt),
    };
}

/** The body of a refused request, if it is JSON. */
function errorBody(e: unknown): { code?: string; conflictingFields?: string[] } | null {
    if (!ApiException.isApiException(e)) return null;
    try {
        return JSON.parse(e.response);
    } catch {
        return null;
    }
}

/** Which of the known cases a failed request is, so the dialogs can say what went wrong. */
export function verbandError(e: unknown): VerbandError {
    if (!ApiException.isApiException(e)) return 'failed';
    const body = errorBody(e);
    if (e.status === 409 && body?.conflictingFields?.includes('slug')) return 'slugTaken';
    if (e.status === 409 && body?.code === 'ALREADY_MANAGER') return 'alreadyManager';
    if (e.status === 409 && body?.code === 'ALREADY_IN_VERBAND') return 'alreadyInVerband';
    if (e.status === 400 && body?.code === 'OWNER_NOT_ACTIVE') return 'ownerNotActive';
    if (e.status === 400) return 'invalid';
    if (e.status === 404) return 'notFound';
    return 'failed';
}

/** Whether a slug has the form the backend accepts: lowercase letters, digits and hyphens, not at either end. */
export function isValidSlug(slug: string): boolean {
    return /^[a-z0-9][a-z0-9-]*[a-z0-9]$/.test(slug) && slug !== 'mine';
}

/** A slug suggested for a name: lowercase, umlauts spelled out, everything else turned into hyphens. */
export function slugFromName(name: string): string {
    return name
        .toLowerCase()
        .replace(/ä/g, 'ae')
        .replace(/ö/g, 'oe')
        .replace(/ü/g, 'ue')
        .replace(/ß/g, 'ss')
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .replace(/[^a-z0-9]+/g, '-')
        .replace(/^-+|-+$/g, '');
}

export async function fetchVerbaende(): Promise<VerbandRow[]> {
    return (await apiClient.listAdminVerbaende()).map(mapRow);
}

export async function fetchVerband(slug: string): Promise<VerbandDetail> {
    return mapDetail(await apiClient.getAdminVerband(slug));
}

export async function createVerband(name: string, slug: string, parentSlug: string | null): Promise<VerbandDetail> {
    return mapDetail(await apiClient.createAdminVerband(new AdminVerbandInput({ name, slug, parentSlug: parentSlug ?? undefined })));
}

export async function appointManager(slug: string, firstName: string, lastName: string, email: string): Promise<VerbandManager> {
    return mapManager(await apiClient.appointAdminVerbandManager(slug, new NewManagerInput({ firstName, lastName, email })));
}

export async function removeManager(slug: string, memberId: number): Promise<void> {
    await apiClient.removeAdminVerbandManager(memberId, slug);
}

/** How many organizations the search field lists at once; the rest is reached by typing more. */
export const ORGANIZATION_SEARCH_LIMIT = 20;

/**
 * The first organizations without an association whose name or slug contains the text, sorted by name, and the number
 * of all matches. The server searches, so this stays fast with thousands of organizations.
 */
export async function searchAttachableOrganizations(text: string): Promise<OrganizationSearchResult> {
    const result = await apiClient.searchAdminOrganizationsWithoutVerband(ORGANIZATION_SEARCH_LIMIT, text.trim() || undefined);
    return {
        organizations: (result.organizations ?? []).map((o) => ({ id: o.id ?? 0, slug: o.slug ?? '', name: o.name ?? '' })),
        total: result.total ?? 0,
    };
}

export async function attachOrganization(slug: string, organizationId: number): Promise<void> {
    await apiClient.attachAdminVerbandOrganization(organizationId, slug);
}

export async function detachOrganization(slug: string, organizationId: number, newOwnerMemberId: number): Promise<void> {
    await apiClient.detachAdminVerbandOrganization(organizationId, slug, newOwnerMemberId);
}
