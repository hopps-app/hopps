package app.hopps.document.service;

import app.hopps.member.domain.Member;
import app.hopps.member.repository.MemberRepository;
import app.hopps.shared.security.NoOrganizationAccessException;
import app.hopps.shared.security.OrganizationNotAccessibleException;
import app.hopps.shared.security.OrganizationResolver;
import io.quarkus.websockets.next.UserData;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;

/**
 * Decides which organization's document changes a WebSocket connection receives: the organization the connection acts
 * in, resolved like for any request ({@link OrganizationResolver}, path prefix or the member's default).
 */
@ApplicationScoped
public class DocumentEventSubscriptions {

    /** Connection user data: id of the organization whose changes the connection receives. */
    public static final UserData.TypedKey<Long> ORGANIZATION_ID = UserData.TypedKey.forLong("hopps.organizationId");

    @Inject
    MemberRepository memberRepository;

    @Inject
    OrganizationResolver organizationResolver;

    /**
     * The id of the organization the member behind the login acts in; empty if there is no member for the login, the
     * requested organization is unknown or not accessible, or the member has no organization.
     *
     * @param keycloakId
     *            the {@code sub} of the token
     * @param requestedSlug
     *            the slug of the path prefix, if any
     * @param platformAdmin
     *            whether the login is a platform admin, who may follow any organization named in the prefix; said by
     *            the caller, as the request context opened here does not carry the login
     */
    @Transactional
    @ActivateRequestContext
    public Optional<Long> organizationOf(String keycloakId, Optional<String> requestedSlug, boolean platformAdmin) {
        Member member = memberRepository.findByKeycloakId(keycloakId);
        if (member == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(organizationResolver.resolve(member, requestedSlug, platformAdmin).getId());
        } catch (OrganizationNotAccessibleException | NoOrganizationAccessException e) {
            return Optional.empty();
        }
    }
}
