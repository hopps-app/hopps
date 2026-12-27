package app.hopps.chatbot.hoppler.report.service;

import app.hopps.chatbot.hoppler.report.domain.ReportAttachment;
import app.hopps.chatbot.hoppler.report.repository.ReportAttachmentRepository;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import app.hopps.chatbot.hoppler.shared.storage.FileStorage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.core.Response;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** Takes the screenshots of a conversation: checks them, writes them again as PNG and stores them. */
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

    /**
     * @throws BadRequestException
     *             when the file is empty, too large, not a PNG, JPEG or WebP image, or does not decode
     * @throws ClientErrorException
     *             {@code 429} when the conversation already holds the most screenshots a report takes
     */
    @Transactional
    public ReportAttachment add(Conversation conversation, CallerIdentity caller, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("The file is empty");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BadRequestException("The file is larger than 5 MB");
        }
        if (!ImageSanitizer.isSupported(bytes)) {
            throw new BadRequestException("Only PNG, JPEG and WebP images are accepted");
        }
        if (attachments.countUnbound(conversation.getId()) >= ReportService.ATTACHMENTS_MAX) {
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
        String key = "attachments/%d/%02d/%s.png".formatted(date.getYear(), date.getMonthValue(), UUID.randomUUID());
        storage.put(key, image.png(), "image/png");
        var attachment = new ReportAttachment(conversation.getId(), key, "image/png", image.png().length,
                image.width(), image.height(),
                caller.isAuthenticated() ? caller.sub() : conversation.getId().toString(),
                now);
        attachments.persist(attachment);
        return attachment;
    }
}
