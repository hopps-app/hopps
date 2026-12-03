package app.hopps.organization.service;

import app.hopps.member.domain.Member;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import app.hopps.verband.domain.Verband;
import io.quarkus.mailer.Mailer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

/** The notice to a person with an existing account, without a running application. */
class MembershipNotifierTest {

    private MembershipNotifier notifier;
    private Member invited;
    private Member inviter;
    private Organization organization;

    @BeforeEach
    void setUp() {
        notifier = new MembershipNotifier();
        notifier.mailer = mock(Mailer.class);
        notifier.appUrl = "https://hopps.example/";

        invited = new Member();
        invited.setEmail("person@example.test");
        inviter = new Member();
        inviter.setFirstName("Erika");
        inviter.setLastName("Einladend");
        inviter.setEmail("erika@example.test");
        inviter.setPhoneNumber("+49 170 1111111");
        organization = new Organization();
        organization.setName("Testverein e.V.");
        organization.setSlug("testverein");
    }

    @Test
    void reportsAMailServerThatIsDown() {
        doThrow(new IllegalStateException("connection refused")).when(notifier.mailer).send(any());

        assertFalse(notifier.notifyAddedToOrganization(invited, organization, Role.VIEWER, inviter));
    }

    @Test
    void reportsASentNotice() {
        assertTrue(notifier.notifyAddedToOrganization(invited, organization, Role.VIEWER, inviter));
    }

    @Test
    void namesOrganizationRoleAndInviterInGermanThenEnglish() {
        String text = MembershipNotifier.text(organization, Role.ADMIN, MembershipNotifier.displayName(inviter),
                "https://hopps.example/");

        assertTrue(text.startsWith(
                "Mit dem bestehenden Zugang besteht jetzt Zugriff auf „Testverein e.V.“ als Admin, eingeladen von Erika Einladend."),
                text);
        assertTrue(text.contains(
                "Your existing login now gives access to \"Testverein e.V.\" as Admin, invited by Erika Einladend."),
                text);
        // The person may know hopps only through a login they use elsewhere (Authentik), so no hopps account is
        // claimed.
        assertFalse(text.contains("hopps-Konto"), text);
        assertFalse(text.contains("hopps account"), text);
        assertTrue(text.indexOf("als Admin") < text.indexOf("as Admin"), text);
        assertTrue(text.contains("https://hopps.example/"), text);
        // Nothing about the inviter but their name.
        assertFalse(text.contains("erika@example.test"), text);
        assertFalse(text.contains("+49"), text);
    }

    @Test
    void namesTheAssociationAndTheAppointingManagerInGermanThenEnglish() {
        Verband verband = new Verband("Landesverband Beispiel", "landesverband-beispiel", null);

        String text = MembershipNotifier.managerText(verband, MembershipNotifier.displayName(inviter),
                "https://hopps.example/");

        assertTrue(text.startsWith("Mit dem bestehenden Zugang besteht jetzt Zugriff auf den Verband "
                + "„Landesverband Beispiel“ als Verbandsmanagement, eingeladen von Erika Einladend.\n"
                + "Damit sind alle Vereine dieses Verbands und seiner Unterverbände erreichbar.\n"), text);
        assertTrue(text.contains("Your existing login now gives access to the association \"Landesverband Beispiel\" "
                + "as association management, invited by Erika Einladend.\n"
                + "This includes every organization of the association and of its sub-associations.\n"), text);
        assertFalse(text.contains("  "), text);
        assertTrue(text.indexOf("Verbandsmanagement") < text.indexOf("association management"), text);
        assertTrue(text.contains("https://hopps.example/"), text);
        assertFalse(text.contains("erika@example.test"), text);
        assertTrue(MembershipNotifier.managerSubject(verband).contains("Landesverband Beispiel"));
    }

    @Test
    void addressesNobodyInTheGermanText() {
        String text = MembershipNotifier.text(organization, Role.TREASURER, "Erika Einladend",
                "https://hopps.example/");
        String german = text.substring(0, text.indexOf("---"));

        assertFalse(Pattern.compile("\\b(Sie|Ihr|Ihre|Ihnen|du|dich|dir|dein|deine)\\b").matcher(german).find(),
                german);
    }

    @Test
    void leavesOutTheInviterWithoutAName() {
        String text = MembershipNotifier.text(organization, Role.TREASURER,
                MembershipNotifier.displayName(new Member()),
                "https://hopps.example/");

        assertTrue(text.contains("als Kassier:in.\n"), text);
        assertFalse(text.contains("eingeladen von"), text);
        assertFalse(text.contains("invited by"), text);
    }
}
