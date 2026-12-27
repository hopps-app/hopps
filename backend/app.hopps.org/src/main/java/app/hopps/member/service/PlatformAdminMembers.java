package app.hopps.member.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.MemberStatus;
import app.hopps.member.repository.MemberRepository;
import app.hopps.shared.domain.EmailAddress;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.jwt.Claims;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Gives a platform admin the person hopps works with. Permission checks and the audit trail are about a {@link Member};
 * an admin account that never belonged to an organization has none. It gets one here, without any membership, when the
 * admin first opens an organization from the admin portal: created once, in a single request, rather than on whichever
 * of the member app's parallel requests comes first.
 * <p>
 * The row grants nothing by itself: support access comes from the realm role of the token, see
 * {@code PlatformAdminAccess}.
 */
@ApplicationScoped
public class PlatformAdminMembers {

    private static final Logger LOG = LoggerFactory.getLogger(PlatformAdminMembers.class);

    /** Code of the 409 answered when the admin's e-mail address already belongs to a person under another login. */
    public static final String EMAIL_IN_USE = "SUPPORT_ACCOUNT_EMAIL_IN_USE";

    /** Code of the 409 answered when the admin's account has no e-mail address: a person in hopps needs one. */
    public static final String EMAIL_MISSING = "SUPPORT_ACCOUNT_WITHOUT_EMAIL";

    @Inject
    MemberRepository memberRepository;

    /**
     * The member linked to the token's account, created from the token's name and e-mail address if there is none yet.
     *
     * @throws ClientErrorException
     *             (409) if the account has no member and none can be created: with code {@value #EMAIL_MISSING} if the
     *             token carries no e-mail address, with code {@value #EMAIL_IN_USE} if the address belongs to a person
     *             under another login (that person is not taken over, and a second one cannot share the address)
     */
    @Transactional
    public Member ensure(JsonWebToken jwt) {
        String keycloakId = jwt.getSubject();
        Member member = memberRepository.findByKeycloakId(keycloakId);
        if (member != null) {
            return member;
        }

        // Only the e-mail claim counts: a user name is no address, and hopps tells people apart by their address.
        String email = EmailAddress.normalize(jwt.getClaim(Claims.email));
        if (email == null || !email.contains("@")) {
            throw conflict(EMAIL_MISSING, "This account has no e-mail address");
        }
        if (memberRepository.findByEmailIgnoreCase(email) != null) {
            throw conflict(EMAIL_IN_USE, "The e-mail address of this account belongs to a person under another login");
        }

        member = new Member();
        member.setKeycloakId(keycloakId);
        member.setEmail(email);
        member.setFirstName(firstNonBlank(jwt.getClaim("given_name"), jwt.getClaim("preferred_username"),
                localPart(email), "Admin"));
        member.setLastName(firstNonBlank(jwt.getClaim("family_name"), "-"));
        // The account exists and is logged in right now.
        member.setStatus(MemberStatus.ACTIVE);
        memberRepository.persist(member);
        LOG.info("Created member {} for a platform admin", member.id);
        return member;
    }

    private static ClientErrorException conflict(String code, String message) {
        return new ClientErrorException(message, Response.status(Response.Status.CONFLICT)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("code", code, "message", message))
                .build());
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /** The part of an e-mail address before the {@code @}. */
    private static String localPart(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        return at > 0 ? email.substring(0, at) : email;
    }
}
