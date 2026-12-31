package app.hopps.reimbursement.service;

import app.hopps.bommel.domain.Bommel;
import app.hopps.document.audit.DocumentAuditor;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.DocumentChangedEvent;
import app.hopps.document.repository.DocumentRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.member.domain.Role;
import app.hopps.organization.domain.Organization;
import app.hopps.reimbursement.domain.Iban;
import app.hopps.reimbursement.domain.Reimbursement;
import app.hopps.reimbursement.domain.ReimbursementStatus;
import app.hopps.shared.security.AccessService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.core.Response;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The reimbursement workflow of receipts someone paid out of their own pocket (Auslagen): a receipt marked privately
 * paid becomes {@link ReimbursementStatus#OPEN}; the person responsible for its bommel (Bommelwart) or for one above
 * it, or anyone who keeps the books, then marks it reimbursed or rejects it. Opening one tells the responsible people
 * by mail, deciding one tells the payee, if they left an address.
 */
@ApplicationScoped
public class ReimbursementService {
    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_EMAIL_LENGTH = 255;
    public static final int MAX_REASON_LENGTH = 2000;
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    @Inject
    AccessService accessService;

    @Inject
    DocumentRepository documentRepository;

    @Inject
    DocumentAuditor documentAuditor;

    @Inject
    ReimbursementNotifier notifier;

    @Inject
    Event<DocumentChangedEvent> documentChangedEvent;

    /** The payee data as entered; blank values count as missing. */
    public record Payee(String name, String iban, String email) {
    }

    /**
     * Starts the workflow for a receipt submitted as privately paid, e.g. through an upload link, and tells the
     * responsible people. Call before the document is persisted or within its transaction.
     *
     * @param actor
     *            the member who marked it, who is not told about their own action; null for a submission without login
     *
     * @throws BadRequestException
     *             if the payee data is invalid
     */
    public void open(Document document, Payee payee, Member actor) {
        Reimbursement reimbursement = document.getReimbursement();
        applyPayee(reimbursement, payee);
        reimbursement.reopen();
        document.setPrivatelyPaid(true);
        notifier.reimbursementOpened(document, recipientsForOpened(document, actor));
    }

    /**
     * Keeps the workflow in step with the privately-paid flag after a member changed it on the receipt: marking a
     * receipt privately paid opens a reimbursement (with no payee yet, to be filled in by whoever pays it back), taking
     * the mark away drops a reimbursement that is still open. A decided one stays as it is.
     */
    public void syncWithPrivatelyPaid(Document document, Member actor) {
        Reimbursement reimbursement = document.getReimbursement();
        if (document.isPrivatelyPaid() && reimbursement.getStatus() == null) {
            reimbursement.reopen();
            notifier.reimbursementOpened(document, recipientsForOpened(document, actor));
        } else if (!document.isPrivatelyPaid() && reimbursement.getStatus() == ReimbursementStatus.OPEN) {
            clear(reimbursement);
        }
    }

    /** The reimbursements of the organization, newest first, optionally only those with the given status. */
    public List<Document> list(Organization organization, ReimbursementStatus status) {
        List<Document> documents = status == null
                ? documentRepository.list("organization = ?1 and reimbursement.status is not null", organization)
                : documentRepository.list("organization = ?1 and reimbursement.status = ?2", organization, status);
        return documents.stream()
                .sorted(Comparator.comparing(Document::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /**
     * Whether the member may decide on the document's reimbursement: they keep the books of its organization, or are
     * responsible for its bommel or one above it.
     */
    public boolean canDecide(Member member, Document document) {
        if (member == null) {
            return false;
        }
        if (accessService.permissions(member, document.getOrganization()).contains(Permission.EDIT_BOOKKEEPING)) {
            return true;
        }
        for (Bommel bommel = document.getBommel(); bommel != null; bommel = bommel.getParent()) {
            if (bommel.getResponsibleMember() != null && bommel.getResponsibleMember().id.equals(member.id)) {
                return true;
            }
        }
        return false;
    }

    /** Changes the payee data of an open reimbursement. */
    public void updatePayee(Document document, Payee payee, Member actor) {
        Map<String, Object> before = requireOpen(document, actor);
        applyPayee(document.getReimbursement(), payee);
        changed(document, before);
    }

    /**
     * Marks an open reimbursement as paid back on the given day and tells the payee.
     *
     * @throws BadRequestException
     *             if the day is in the future, or the payee is not named
     */
    public void reimburse(Document document, LocalDate reimbursedOn, Member actor) {
        Map<String, Object> before = requireOpen(document, actor);
        LocalDate day = reimbursedOn != null ? reimbursedOn : LocalDate.now();
        if (day.isAfter(LocalDate.now().plusDays(1))) {
            throw new BadRequestException("The reimbursement date must not be in the future");
        }
        Reimbursement reimbursement = document.getReimbursement();
        reimbursement.setStatus(ReimbursementStatus.REIMBURSED);
        reimbursement.setReimbursedOn(day);
        decided(reimbursement, actor);
        changed(document, before);
        notifier.reimbursementDecided(document);
    }

    /**
     * Rejects an open reimbursement and tells the payee why.
     *
     * @throws BadRequestException
     *             if the reason is missing or too long
     */
    public void reject(Document document, String reason, Member actor) {
        Map<String, Object> before = requireOpen(document, actor);
        String why = reason == null ? "" : reason.strip();
        if (why.isEmpty()) {
            throw new BadRequestException("A reason is required");
        }
        if (why.length() > MAX_REASON_LENGTH) {
            throw new BadRequestException("Reason is too long");
        }
        Reimbursement reimbursement = document.getReimbursement();
        reimbursement.setStatus(ReimbursementStatus.REJECTED);
        reimbursement.setRejectReason(why);
        decided(reimbursement, actor);
        changed(document, before);
        notifier.reimbursementDecided(document);
    }

    /** Takes a decision back: the reimbursement is open again. Nobody is told. */
    public void reopen(Document document, Member actor) {
        requireDecider(document, actor);
        if (document.getReimbursement().getStatus() == ReimbursementStatus.OPEN) {
            return;
        }
        Map<String, Object> before = documentAuditor.snapshot(document);
        document.getReimbursement().reopen();
        changed(document, before);
    }

    /**
     * Who is told about a new reimbursement: the person responsible for the bommel, or for the nearest one above it,
     * else the owners and the board. Never the member who opened it themselves.
     */
    List<Member> recipientsForOpened(Document document, Member actor) {
        List<Member> recipients = new ArrayList<>();
        for (Bommel bommel = document.getBommel(); bommel != null; bommel = bommel.getParent()) {
            if (bommel.getResponsibleMember() != null) {
                recipients.add(bommel.getResponsibleMember());
                break;
            }
        }
        if (recipients.isEmpty()) {
            Organization organization = document.getOrganization();
            Collection<Member> members = organization.getMembers();
            members.stream()
                    .filter(member -> member.getRole(organization)
                            .map(role -> role == Role.OWNER || role == Role.ADMIN)
                            .orElse(false))
                    .sorted(Comparator.comparing(member -> member.id))
                    .forEach(recipients::add);
        }
        Long actorId = actor == null ? null : actor.id;
        return recipients.stream()
                .filter(member -> !Objects.equals(member.id, actorId))
                .filter(member -> member.getEmail() != null && !member.getEmail().isBlank())
                .distinct()
                .toList();
    }

    private Map<String, Object> requireOpen(Document document, Member actor) {
        requireDecider(document, actor);
        if (document.getReimbursement().getStatus() != ReimbursementStatus.OPEN) {
            throw new ClientErrorException("Reimbursement is not open", Response.Status.CONFLICT);
        }
        return documentAuditor.snapshot(document);
    }

    private void requireDecider(Document document, Member actor) {
        if (!canDecide(actor, document)) {
            throw new ForbiddenException("Not allowed to decide on this reimbursement");
        }
    }

    private void changed(Document document, Map<String, Object> before) {
        documentAuditor.updated(document, before);
        documentChangedEvent.fire(new DocumentChangedEvent(document.getId(), document.getOrganization().getId()));
    }

    private static void decided(Reimbursement reimbursement, Member actor) {
        reimbursement.setDecidedAt(Instant.now());
        reimbursement.setDecidedBy(displayName(actor));
    }

    private static void clear(Reimbursement reimbursement) {
        reimbursement.reopen();
        reimbursement.setStatus(null);
        reimbursement.setPayeeName(null);
        reimbursement.setIban(null);
        reimbursement.setEmail(null);
    }

    /**
     * Validates and stores the payee data. Every field is optional here; whoever pays the money back fills in what is
     * missing.
     */
    static void applyPayee(Reimbursement reimbursement, Payee payee) {
        if (payee == null) {
            return;
        }
        String name = blankToNull(payee.name());
        if (name != null && name.length() > MAX_NAME_LENGTH) {
            throw new BadRequestException("Payee name is too long");
        }
        String iban = blankToNull(payee.iban());
        if (iban != null && !Iban.isValid(iban)) {
            throw new BadRequestException("IBAN is invalid");
        }
        String email = blankToNull(payee.email());
        if (email != null && (email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches())) {
            throw new BadRequestException("E-mail address is invalid");
        }
        reimbursement.setPayeeName(name);
        reimbursement.setIban(Iban.normalize(iban));
        reimbursement.setEmail(email);
    }

    /** First and last name, else the e-mail address. */
    static String displayName(Member member) {
        String name = (Optional.ofNullable(member.getFirstName()).orElse("") + " "
                + Optional.ofNullable(member.getLastName()).orElse("")).strip();
        return name.isEmpty() ? member.getEmail() : name;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
