package app.hopps.verband.service;

import app.hopps.member.domain.Member;
import app.hopps.organization.domain.Organization;
import app.hopps.verband.domain.Verband;
import app.hopps.verband.repository.VerbandRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Set;

/**
 * Decides what a person reaches as an association manager: every association they manage, every association below
 * those, and every organization that belongs to one of them. Deleted associations count for nothing, and nothing below
 * them is reached through them.
 */
@ApplicationScoped
public class VerbandAccess {

    @Inject
    VerbandRepository verbandRepository;

    /**
     * The ids of the associations the member manages, including all sub-associations below them; empty for a member not
     * stored yet.
     */
    public Set<Long> managedVerbandIds(Member member) {
        if (member == null || member.id == null) {
            return Set.of();
        }
        return verbandRepository.managedVerbandIds(member.id);
    }

    /**
     * Whether the member manages the association the organization belongs to, or one above it. Asks the database only
     * for an organization that belongs to an association.
     */
    public boolean managesOrganization(Member member, Organization organization) {
        if (organization == null || organization.getVerband() == null) {
            return false;
        }
        // Reading the id leaves the lazy association uninitialized, also on a detached organization.
        return managedVerbandIds(member).contains(organization.getVerband().getId());
    }

    /** Whether the member manages the association, or one above it. */
    public boolean managesVerband(Member member, Verband verband) {
        return verband != null && managedVerbandIds(member).contains(verband.getId());
    }
}
