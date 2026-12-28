package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.report.api.dto.ReportContactRequest;
import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.shared.org.OrgUserGateway;
import app.hopps.chatbot.hoppler.shared.org.UserOrganization;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/**
 * Who sends a report: a logged-in caller from the token and the organization, a website visitor from what they gave.
 */
@ApplicationScoped
public class ReportContacts {

    private final OrgUserGateway org;

    public ReportContacts(OrgUserGateway org) {
        this.org = org;
    }

    /**
     * @param given
     *            what a website visitor gave, {@code null} when nothing
     */
    public ReportContact of(CallerIdentity caller, Conversation conversation, ReportContactRequest given) {
        if (caller.isAuthenticated()) {
            Optional<UserOrganization> organization = conversation != null && conversation.getOrgId() != null
                    ? Optional.of(new UserOrganization(conversation.getOrgId(), conversation.getOrgName()))
                    : org.findMyOrganization();
            return new ReportContact(ReportSource.LOGIN, caller.name(), caller.email(),
                    organization.map(UserOrganization::name).orElse(null),
                    organization.map(UserOrganization::id).orElse(null), caller.sub());
        }
        return given == null ? ReportContact.anonymousWebsite()
                : new ReportContact(ReportSource.WEBSITE, given.name(), given.email(), given.organization(), null,
                        null);
    }
}
