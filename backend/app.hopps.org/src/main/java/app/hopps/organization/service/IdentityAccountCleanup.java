package app.hopps.organization.service;

import app.hopps.member.domain.IdentityAccountReleasedEvent;
import app.hopps.member.repository.MemberRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Deletes the identity provider account of a deleted person, once the deletion has committed, so a rolled back request
 * leaves the account in place. Only accounts hopps created are released ({@link IdentityAccountReleasedEvent}); the
 * account of a person who never worked in hopps only if it was never used.
 */
@ApplicationScoped
public class IdentityAccountCleanup {

    private static final Logger LOG = LoggerFactory.getLogger(IdentityAccountCleanup.class);

    @Inject
    IdentityProvisioningService identityProvisioningService;

    @Inject
    MemberRepository memberRepository;

    void onReleased(@Observes(during = TransactionPhase.AFTER_SUCCESS) IdentityAccountReleasedEvent event) {
        // An invitation right after the deletion may have linked the account to a new person, who keeps it.
        if (memberRepository.findByKeycloakId(event.identityId()) != null) {
            LOG.info("Keeping identity provider account {}: a person points at it again", event.identityId());
            return;
        }
        if (event.onlyIfUnused()) {
            if (identityProvisioningService.deleteUnusedUser(event.identityId())) {
                LOG.info("Deleted the unused identity provider account {} of a deleted person", event.identityId());
            }
            return;
        }
        identityProvisioningService.deleteUser(event.identityId());
        LOG.info("Deleted identity provider account {} of a deleted person", event.identityId());
    }
}
