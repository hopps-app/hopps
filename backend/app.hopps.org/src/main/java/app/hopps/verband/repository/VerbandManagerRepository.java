package app.hopps.verband.repository;

import app.hopps.member.domain.MemberStatus;
import app.hopps.verband.domain.VerbandManager;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class VerbandManagerRepository implements PanacheRepository<VerbandManager> {

    /**
     * Whether the person manages any association, as stored. Such a person stays in hopps when their last membership
     * ends, as they still work through the association.
     */
    public boolean isManagerAnywhere(long memberId) {
        return count("member.id", memberId) > 0;
    }

    /** The person's own appointment for the association, as stored; not one for an association above it. */
    public Optional<VerbandManager> findAppointment(long verbandId, long memberId) {
        return find("verband.id = ?1 and member.id = ?2", verbandId, memberId).firstResultOptional();
    }

    /** The appointments for the given associations, with their people loaded. */
    public List<VerbandManager> listWithMembers(Collection<Long> verbandIds) {
        if (verbandIds.isEmpty()) {
            return List.of();
        }
        return find("select vm from VerbandManager vm join fetch vm.member where vm.verband.id in ?1", verbandIds)
                .list();
    }

    /**
     * Records that the notice about an appointment could not be sent. Only touches an appointment that is still
     * {@link MemberStatus#INVITED}, so it never undoes a person having started to work through it meanwhile.
     */
    public void markInvitationFailed(long verbandId, long memberId) {
        update("status = ?1 where verband.id = ?2 and member.id = ?3 and status = ?4", MemberStatus.INVITATION_FAILED,
                verbandId, memberId, MemberStatus.INVITED);
    }
}
