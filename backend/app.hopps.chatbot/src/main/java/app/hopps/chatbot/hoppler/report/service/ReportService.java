package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.report.kind.ReportSubmitted;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.org.client.dto.OrgReportRequest;
import app.hopps.chatbot.org.service.OrgReportGateway;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Stores the reports the person confirmed. A question stays here, where the FAQ is; a bug, a feature request or a
 * complaint goes to org, which keeps the reports for the team.
 */
@ApplicationScoped
public class ReportService {

    static final int TITLE_MIN = 3;
    static final int TITLE_MAX = 140;
    static final int DESCRIPTION_MAX = 5000;
    static final int ATTACHMENTS_MAX = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final ReportRepository reports;
    private final OrgReportGateway org;
    private final ObjectMapper mapper;
    private final Clock clock = Clock.systemUTC();

    public ReportService(ReportRepository reports, OrgReportGateway org, ObjectMapper mapper) {
        this.reports = reports;
        this.org = org;
        this.mapper = mapper;
    }

    public ReportSubmitted store(ReportDraft draft, ReportContext context) {
        validate(draft, context.contact());
        return draft.type() == ReportType.QUESTION
                ? QuarkusTransaction.requiringNew().call(() -> storeQuestion(draft, context))
                : forward(draft, context);
    }

    private ReportSubmitted storeQuestion(ReportDraft draft, ReportContext context) {
        ReportContact contact = context.contact();
        var report = new Report(draft.type(), draft.topic(), draft.title().strip(), draft.description().strip(),
                contact.source(), clock.instant());
        report.setReporter(blankToNull(contact.name()), blankToNull(contact.email()),
                blankToNull(contact.organizationName()), contact.organizationId(), contact.userSub());
        report.setConversationId(context.conversationId());
        report.setClientMeta(blankToNull(context.clientMeta()));
        reports.persist(report);
        return new ReportSubmitted(report.getId());
    }

    private ReportSubmitted forward(ReportDraft draft, ReportContext context) {
        ReportContact contact = context.contact();
        var request = new OrgReportRequest(draft.type().name(), draft.topic().name(), draft.title().strip(),
                draft.description().strip(), draft.attachmentIds(), context.conversationId(), contact.source().name(),
                blankToNull(contact.name()), blankToNull(contact.email()), blankToNull(contact.organizationName()),
                contact.organizationId(), contact.userSub(), meta(context.clientMeta()));
        return new ReportSubmitted(org.submit(request));
    }

    private Map<String, String> meta(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return mapper.readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (java.io.IOException e) {
            return null;
        }
    }

    static void validate(ReportDraft draft, ReportContact contact) {
        String title = draft.title() == null ? "" : draft.title().strip();
        if (title.length() < TITLE_MIN || title.length() > TITLE_MAX) {
            throw new InvalidReportException("The title needs " + TITLE_MIN + " to " + TITLE_MAX + " characters");
        }
        String description = draft.description() == null ? "" : draft.description().strip();
        if (description.isEmpty() || description.length() > DESCRIPTION_MAX) {
            throw new InvalidReportException("The description needs 1 to " + DESCRIPTION_MAX + " characters");
        }
        if (draft.attachmentIds().size() > ATTACHMENTS_MAX) {
            throw new InvalidReportException("At most " + ATTACHMENTS_MAX + " screenshots");
        }
        String email = contact.email();
        if (email != null && !email.isBlank() && !EMAIL.matcher(email.strip()).matches()) {
            throw new InvalidReportException("The e-mail address is not valid");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
