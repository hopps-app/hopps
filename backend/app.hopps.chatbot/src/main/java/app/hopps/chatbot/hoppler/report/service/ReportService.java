package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.Report;
import app.hopps.chatbot.hoppler.report.kind.ReportContact;
import app.hopps.chatbot.hoppler.report.kind.ReportContext;
import app.hopps.chatbot.hoppler.report.kind.ReportDraft;
import app.hopps.chatbot.hoppler.report.kind.ReportSubmitted;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.report.repository.ReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.regex.Pattern;

/** Stores the reports the person confirmed. */
@ApplicationScoped
public class ReportService {

    static final int TITLE_MIN = 3;
    static final int TITLE_MAX = 140;
    static final int DESCRIPTION_MAX = 5000;
    static final int ATTACHMENTS_MAX = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final ReportRepository reports;
    private final ReportAttachmentRepository attachments;
    private final Clock clock = Clock.systemUTC();

    public ReportService(ReportRepository reports, ReportAttachmentRepository attachments) {
        this.reports = reports;
        this.attachments = attachments;
    }

    @Transactional
    public ReportSubmitted store(ReportDraft draft, ReportContext context) {
        validate(draft, context.contact());
        ReportContact contact = context.contact();
        var report = new Report(draft.type(), draft.topic(), draft.title().strip(), draft.description().strip(),
                contact.source(), clock.instant());
        report.setReporter(blankToNull(contact.name()), blankToNull(contact.email()),
                blankToNull(contact.organizationName()), contact.organizationId(), contact.userSub());
        report.setConversationId(context.conversationId());
        report.setClientMeta(blankToNull(context.clientMeta()));
        reports.persist(report);
        bind(draft, context, report);
        return new ReportSubmitted(report.getId());
    }

    /**
     * Hands the screenshots of the conversation over to the report. They must exist, be free and be this
     * conversation's.
     */
    private void bind(ReportDraft draft, ReportContext context, Report report) {
        if (draft.attachmentIds().isEmpty()) {
            return;
        }
        var found = attachments.listByIds(draft.attachmentIds());
        boolean usable = context.conversationId() != null && found.size() == draft.attachmentIds().size()
                && found.stream()
                        .allMatch(a -> a.getReportId() == null
                                && a.getConversationId().equals(context.conversationId()));
        if (!usable) {
            throw new InvalidReportException("A screenshot is unknown or already used");
        }
        found.forEach(a -> a.attachTo(report.getId()));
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
