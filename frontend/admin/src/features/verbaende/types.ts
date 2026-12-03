/** An association, named by its slug and name. */
export type VerbandRef = {
    slug: string;
    name: string;
};

/** One row of the associations list. Mirrors the backend `AdminVerbandRow`. */
export type VerbandRow = VerbandRef & {
    /** Slug of the association above, null for a top-level association. */
    parentSlug: string | null;
    /** Organizations that belong to it directly. */
    organizationCount: number;
    /** People appointed for it; managers of the associations above are not counted. */
    managerCount: number;
    createdAt: string | null;
};

/** How far a manager's appointment got. Mirrors the backend `MemberStatus`. */
export type ManagerStatus = 'INVITED' | 'INVITATION_FAILED' | 'ACTIVE';

/** A person appointed as manager. Mirrors the backend `VerbandManagerResponse`. */
export type VerbandManager = {
    /** Member id, needed to remove the appointment. */
    id: number;
    firstName: string;
    lastName: string;
    email: string;
    status: ManagerStatus;
};

/** An organization as it is picked from a search: id, name and slug. */
export type OrganizationRef = {
    id: number;
    slug: string;
    name: string;
};

/** The first matches of an organization search, and how many organizations match in all. */
export type OrganizationSearchResult = {
    organizations: OrganizationRef[];
    total: number;
};

/** An organization that belongs to an association. */
export type VerbandOrganization = {
    /** Organization id, as in the organizations list. */
    id: number;
    slug: string;
    name: string;
    /** Its active members, who can become its owner when it leaves the association. */
    ownerCandidates: OwnerCandidate[];
};

/** One association with everything the admin manages there. Mirrors the backend `AdminVerbandDetail`. */
export type VerbandDetail = VerbandRef & {
    parent: VerbandRef | null;
    unterverbaende: VerbandRef[];
    managers: VerbandManager[];
    organizations: VerbandOrganization[];
    createdAt: string | null;
};

/** An active member of an organization, who may become its owner when it leaves the association. */
export type OwnerCandidate = {
    id: number;
    name: string;
    email: string;
};

/** Why an action was refused, as far as the app tells the cases apart. */
export type VerbandError = 'slugTaken' | 'alreadyManager' | 'alreadyInVerband' | 'ownerNotActive' | 'invalid' | 'notFound' | 'failed';
