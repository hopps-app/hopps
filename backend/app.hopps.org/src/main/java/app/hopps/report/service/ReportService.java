package app.hopps.report.service;

import app.hopps.report.domain.Report;
import app.hopps.report.domain.ReportAttachment;
import app.hopps.report.model.ReportContact;
import app.hopps.report.model.ReportInput;
import app.hopps.report.repository.ReportAttachmentRepository;
import app.hopps.report.repository.ReportRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

import java.time.Clock;
import java.util.UUID;
import java.util.regex.Pattern;

/** Stores the reports the person confirmed. */
@ApplicationScoped
public class ReportService {

    public static final int TITLE_MIN = 3;
    public static final int TITLE_MAX = 140;
    public static final int DESCRIPTION_MAX = 5000;
    public static final int ATTACHMENTS_MAX = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final ReportRepository reports;
    private final ReportAttachmentRepository attachments;
    private final Clock clock = Clock.systemUTC();

    public ReportService(ReportRepository reports, ReportAttachmentRepository attachments) {
        this.reports = reports;
        this.attachments = attachments;
    }

    /**
     * @throws InvalidReportException
     *             when a limit is broken or a screenshot is unknown, used already or not the sender's
     */
    @Transactional
    public UUID store(ReportInput input, ReportContact contact) {
        validate(input, contact);
        var report = new Report(input.type(), input.topic(), input.title().strip(), input.description().strip(),
                contact.source(), clock.instant());
        report.setReporter(blankToNull(contact.name()), blankToNull(contact.email()),
                blankToNull(contact.organizationName()), contact.organizationId(), contact.userSub());
        report.setConversationId(input.conversationId());
        report.setClientMeta(blankToNull(input.clientMeta()));
        reports.persist(report);
        bind(input, contact, report);
        return report.getId();
    }

    /**
     * Hands the screenshots over to the report. They must exist, be free and be the sender's: the conversation's when
     * the report came from a conversation, the logged-in person's own otherwise.
     */
    private void bind(ReportInput input, ReportContact contact, Report report) {
        if (input.attachmentIds().isEmpty()) {
            return;
        }
        var found = attachments.listByIds(input.attachmentIds());
        boolean usable = found.size() == input.attachmentIds().size()
                && found.stream().allMatch(a -> a.getReportId() == null && belongsToSender(a, input, contact));
        if (!usable) {
            throw new InvalidReportException("A screenshot is unknown or already used");
        }
        found.forEach(a -> a.attachTo(report.getId()));
    }

    private static boolean belongsToSender(ReportAttachment attachment, ReportInput input, ReportContact contact) {
        if (input.conversationId() != null) {
            return input.conversationId().equals(attachment.getConversationId());
        }
        String sub = contact.userSub();
        return sub != null && attachment.getConversationId() == null && sub.equals(attachment.getUploadedBy());
    }

    static void validate(ReportInput input, ReportContact contact) {
        String title = input.title() == null ? "" : input.title().strip();
        if (title.length() < TITLE_MIN || title.length() > TITLE_MAX) {
            throw new InvalidReportException("The title needs " + TITLE_MIN + " to " + TITLE_MAX + " characters");
        }
        String description = input.description() == null ? "" : input.description().strip();
        if (description.isEmpty() || description.length() > DESCRIPTION_MAX) {
            throw new InvalidReportException("The description needs 1 to " + DESCRIPTION_MAX + " characters");
        }
        if (input.attachmentIds().size() > ATTACHMENTS_MAX) {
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
