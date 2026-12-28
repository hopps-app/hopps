package app.hopps.report.service;

import app.hopps.report.domain.ReportAttachment;
import app.hopps.report.repository.ReportAttachmentRepository;
import app.hopps.shared.infrastructure.storage.FileStorage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Takes the screenshots of a report: checks them, writes them again as PNG and stores them. A screenshot belongs to the
 * conversation of the chatbot service it came with, or, for the plain form, to the logged-in person who uploaded it.
 */
@ApplicationScoped
public class AttachmentService {

    static final int MAX_BYTES = 5 * 1024 * 1024;
    private final ReportAttachmentRepository attachments;
    private final FileStorage storage;
    private final Clock clock = Clock.systemUTC();

    public AttachmentService(ReportAttachmentRepository attachments, FileStorage storage) {
        this.attachments = attachments;
        this.storage = storage;
    }

    /** The screenshots of the conversation that no report has taken yet, oldest first. */
    public List<UUID> unboundIds(UUID conversationId) {
        return attachments.listUnbound(conversationId).stream().map(ReportAttachment::getId).toList();
    }

    /**
     * Removes a screenshot that no report has taken yet.
     *
     * @param conversationId
     *            the conversation the screenshot came with, {@code null} for the plain form
     * @param userSub
     *            the logged-in uploader for the plain form
     *
     * @throws NotFoundException
     *             when it does not exist, is not the caller's or is part of a report already
     */
    @Transactional
    public void remove(UUID conversationId, String userSub, UUID attachmentId) {
        ReportAttachment attachment = attachments.findById(attachmentId);
        if (attachment == null || attachment.getReportId() != null || !owns(attachment, conversationId, userSub)) {
            throw new NotFoundException();
        }
        storage.delete(attachment.getStorageKey());
        attachments.delete(attachment);
    }

    private static boolean owns(ReportAttachment attachment, UUID conversationId, String userSub) {
        if (conversationId != null) {
            return conversationId.equals(attachment.getConversationId());
        }
        return userSub != null && attachment.getConversationId() == null && userSub.equals(attachment.getUploadedBy());
    }

    /**
     * @param conversationId
     *            the conversation the screenshot came with, {@code null} for the plain form
     * @param uploadedBy
     *            the user sub of a logged-in person, or the conversation id for an anonymous upload
     *
     * @throws BadRequestException
     *             when the file is empty, too large, not a PNG, JPEG or WebP image, or does not decode
     * @throws ClientErrorException
     *             {@code 429} when the sender already holds the most screenshots a report takes
     */
    @Transactional
    public ReportAttachment add(UUID conversationId, String uploadedBy, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("The file is empty");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BadRequestException("The file is larger than 5 MB");
        }
        if (!ImageSanitizer.isSupported(bytes)) {
            throw new BadRequestException("Only PNG, JPEG and WebP images are accepted");
        }
        long held = conversationId != null ? attachments.countUnbound(conversationId)
                : attachments.countUnboundByUser(uploadedBy);
        if (held >= ReportService.ATTACHMENTS_MAX) {
            throw new ClientErrorException("At most " + ReportService.ATTACHMENTS_MAX + " screenshots per report",
                    Response.Status.TOO_MANY_REQUESTS);
        }
        ImageSanitizer.Result image;
        try {
            image = ImageSanitizer.reencode(bytes);
        } catch (IOException | RuntimeException e) {
            throw new BadRequestException("The image cannot be read");
        }

        var now = clock.instant();
        var date = LocalDate.ofInstant(now, ZoneOffset.UTC);
        String key = "report-attachments/%d/%02d/%s.png".formatted(date.getYear(), date.getMonthValue(),
                UUID.randomUUID());
        storage.put(key, image.png(), "image/png");
        var attachment = new ReportAttachment(conversationId, key, "image/png", image.png().length, image.width(),
                image.height(), uploadedBy, now);
        attachments.persist(attachment);
        return attachment;
    }
}
