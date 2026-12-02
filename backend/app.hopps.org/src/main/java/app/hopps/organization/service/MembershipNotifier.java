package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import app.hopps.verband.domain.Verband;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.Mailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tells a person who already has a hopps account, or a login hopps links (an Authentik account they use already), that
 * they were added to a further organization, or appointed to manage an association. The text speaks of their existing
 * login, not of a hopps account, as the person may know hopps only through it. They need no new account and no
 * invitation from the identity provider, so hopps sends this notice itself, in German with the English version below.
 * <p>
 * Sent synchronously, unlike {@link RegistrationNotifier}: whether it went out becomes the status of the new membership
 * ({@code INVITED} or {@code INVITATION_FAILED}), which the inviting admin sees in the answer. A mail server that is
 * down only shows in that status, it never fails the invitation.
 */
@ApplicationScoped
public class MembershipNotifier {

    private static final Logger LOG = LoggerFactory.getLogger(MembershipNotifier.class);

    @Inject
    Mailer mailer;

    /** The SPA, where the invitation of a new account lands as well. */
    @ConfigProperty(name = "app.hopps.org.auth.invitation.redirect-uri")
    String appUrl;

    /**
     * Sends the notice to the invited person.
     *
     * @param invited
     *            the person with the existing account; the notice goes to their stored email address
     * @param organization
     *            the organization they now belong to
     * @param role
     *            the role they hold there
     * @param invitedBy
     *            the member who invited them; only their first and last name appear in the notice
     *
     * @return whether the notice went out
     */
    public boolean notifyAddedToOrganization(Member invited, Organization organization, Role role, Member invitedBy) {
        Mail mail = Mail.withText(invited.getEmail(), subject(organization),
                text(organization, role, displayName(invitedBy), appUrl));
        try {
            mailer.send(mail);
            LOG.info("Sent the membership notice for organization {} to member {}", organization.getSlug(),
                    invited.id);
            return true;
        } catch (RuntimeException e) {
            LOG.warn("Could not send the membership notice for organization {} to member {}: {}",
                    organization.getSlug(), invited.id, e.getMessage());
            return false;
        }
    }

    /**
     * Tells a person with an account that they now manage an association. Like {@link #notifyAddedToOrganization}: the
     * notice goes to their stored address, names only the inviting member's first and last name, and a mail server that
     * is down only shows in the returned value.
     *
     * @param invited
     *            the person with the existing account
     * @param verband
     *            the association they now manage
     * @param invitedBy
     *            the manager who appointed them
     *
     * @return whether the notice went out
     */
    public boolean notifyAppointedManager(Member invited, Verband verband, Member invitedBy) {
        Mail mail = Mail.withText(invited.getEmail(), managerSubject(verband),
                managerText(verband, displayName(invitedBy), appUrl));
        try {
            mailer.send(mail);
            LOG.info("Sent the manager notice for association {} to member {}", verband.getSlug(), invited.id);
            return true;
        } catch (RuntimeException e) {
            LOG.warn("Could not send the manager notice for association {} to member {}: {}", verband.getSlug(),
                    invited.id, e.getMessage());
            return false;
        }
    }

    static String managerSubject(Verband verband) {
        return "Zugriff auf den Verband " + verband.getName() + " in hopps / Access to the association "
                + verband.getName() + " in hopps";
    }

    static String managerText(Verband verband, String inviterName, String appUrl) {
        String invitedByDe = inviterName.isEmpty() ? "" : ", eingeladen von " + inviterName;
        String invitedByEn = inviterName.isEmpty() ? "" : ", invited by " + inviterName;
        return """
                Mit dem bestehenden Zugang besteht jetzt Zugriff auf den Verband „%s“ als Verbandsmanagement%s.
                Damit sind alle Vereine dieses Verbands und seiner Unterverbände erreichbar.

                Die Anmeldung funktioniert wie gewohnt mit den bisherigen Zugangsdaten:
                %s

                ---

                Your existing login now gives access to the association "%s" as association management%s.
                This includes every organization of the association and of its sub-associations.

                Sign in as usual with your current credentials:
                %s
                """
                .formatted(verband.getName(), invitedByDe, appUrl, verband.getName(), invitedByEn, appUrl);
    }

    static String subject(Organization organization) {
        return "Zugriff auf " + organization.getName() + " in hopps / Access to " + organization.getName()
                + " in hopps";
    }

    static String text(Organization organization, Role role, String inviterName, String appUrl) {
        String invitedByDe = inviterName.isEmpty() ? "" : ", eingeladen von " + inviterName;
        String invitedByEn = inviterName.isEmpty() ? "" : ", invited by " + inviterName;
        return """
                Mit dem bestehenden Zugang besteht jetzt Zugriff auf „%s“ als %s%s.

                Die Anmeldung funktioniert wie gewohnt mit den bisherigen Zugangsdaten:
                %s

                ---

                Your existing login now gives access to "%s" as %s%s.

                Sign in as usual with your current credentials:
                %s
                """.formatted(
                organization.getName(), germanName(role), invitedByDe, appUrl,
                organization.getName(), englishName(role), invitedByEn, appUrl);
    }

    /** First and last name of the inviting member, nothing else about them. */
    static String displayName(Member member) {
        return (nonBlank(member.getFirstName()) + " " + nonBlank(member.getLastName())).strip();
    }

    /** The role names the SPA shows in its member list. */
    static String germanName(Role role) {
        return switch (role) {
            case OWNER -> "Besitzer";
            case ADMIN -> "Vorstand";
            case TREASURER -> "Kassier:in";
            case VIEWER -> "Leser";
            case AUDITOR -> "Kassenprüfung";
        };
    }

    static String englishName(Role role) {
        return switch (role) {
            case OWNER -> "Owner";
            case ADMIN -> "Board";
            case TREASURER -> "Treasurer";
            case VIEWER -> "Reader";
            case AUDITOR -> "Auditor";
        };
    }

    private static String nonBlank(String value) {
        return value == null ? "" : value.strip();
    }
}
