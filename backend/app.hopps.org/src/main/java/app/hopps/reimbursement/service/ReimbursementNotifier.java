package app.hopps.reimbursement.service;

import app.hopps.document.domain.Document;
import app.hopps.member.domain.Member;
import app.hopps.reimbursement.domain.Reimbursement;
import app.hopps.reimbursement.domain.ReimbursementStatus;
import io.quarkus.mailer.Mail;
import io.quarkus.mailer.reactive.ReactiveMailer;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * The mails of the reimbursement workflow, in German with the English version below: the responsible people learn about
 * a new reimbursement, the payee learns about the decision if they left an address.
 * <p>
 * The mails are written while the change is stored, and sent in the background once it is committed: a mail server that
 * is down or slow neither delays nor fails the upload or the decision, it is only logged. Nothing is sent when the
 * change is rolled back.
 */
@ApplicationScoped
public class ReimbursementNotifier {
    private static final Logger LOG = LoggerFactory.getLogger(ReimbursementNotifier.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    @Inject
    ReactiveMailer mailer;

    @Inject
    Event<ReimbursementMails> mailsEvent;

    /** The SPA; the reimbursement list is linked from the mails to the responsible people. */
    @ConfigProperty(name = "app.hopps.org.auth.invitation.redirect-uri")
    String appUrl;

    /** Mails written while a change was stored, to be sent once it is committed. */
    public record ReimbursementMails(List<Mail> mails) {
    }

    /** Tells the recipients that the document is waiting to be reimbursed. */
    void reimbursementOpened(Document document, List<Member> recipients) {
        if (recipients.isEmpty()) {
            LOG.info("Nobody to tell about the reimbursement of document {}", document.getId());
            return;
        }
        String subject = openedSubject(document);
        String text = openedText(document, reimbursementsUrl());
        List<Mail> mails = recipients.stream()
                .map(member -> Mail.withText(member.getEmail(), subject, text))
                .toList();
        mailsEvent.fire(new ReimbursementMails(mails));
    }

    /** Tells the payee about the decision, if they left an address. */
    void reimbursementDecided(Document document) {
        Reimbursement reimbursement = document.getReimbursement();
        if (reimbursement.getEmail() == null) {
            return;
        }
        mailsEvent.fire(new ReimbursementMails(List.of(
                Mail.withText(reimbursement.getEmail(), decidedSubject(document), decidedText(document)))));
    }

    void send(@Observes(during = TransactionPhase.AFTER_SUCCESS) ReimbursementMails event) {
        for (Mail mail : event.mails()) {
            mailer.send(mail)
                    .subscribe()
                    .with(
                            ignored -> LOG.info("Sent reimbursement mail '{}'", mail.getSubject()),
                            failure -> LOG.warn("Could not send reimbursement mail '{}': {}", mail.getSubject(),
                                    failure.getMessage()));
        }
    }

    private String reimbursementsUrl() {
        return (appUrl.endsWith("/") ? appUrl : appUrl + "/") + "reimbursements";
    }

    static String openedSubject(Document document) {
        String organization = document.getOrganization().getName();
        return "Neue Auslage zur Erstattung – " + organization + " / New expense to reimburse – " + organization;
    }

    static String openedText(Document document, String url) {
        Reimbursement reimbursement = document.getReimbursement();
        String bommel = document.getBommel() == null ? "—" : document.getBommel().getName();
        String submitter = orDash(document.getUploadedBy());
        String payee = orDash(reimbursement.getPayeeName());
        String receipt = orDash(document.getName() != null ? document.getName() : document.getFileName());
        String comment = orDash(document.getUploaderComment());
        return """
                Ein Beleg wurde als privat bezahlt eingereicht und wartet auf die Erstattung.

                Verein:           %s
                Bommel:           %s
                Beleg:            %s
                Eingereicht von:  %s
                Erstatten an:     %s
                Kommentar:        %s

                Zur Erstattung in hopps:
                %s

                ---

                A receipt was submitted as paid privately and is waiting to be reimbursed.

                Organization:     %s
                Bommel:           %s
                Receipt:          %s
                Submitted by:     %s
                Reimburse to:     %s
                Comment:          %s

                Reimburse it in hopps:
                %s
                """.formatted(
                document.getOrganization().getName(), bommel, receipt, submitter, payee, comment, url,
                document.getOrganization().getName(), bommel, receipt, submitter, payee, comment, url);
    }

    static String decidedSubject(Document document) {
        String organization = document.getOrganization().getName();
        return document.getReimbursement().getStatus() == ReimbursementStatus.REIMBURSED
                ? "Auslage erstattet – " + organization + " / Expense reimbursed – " + organization
                : "Auslage nicht erstattet – " + organization + " / Expense not reimbursed – " + organization;
    }

    static String decidedText(Document document) {
        Reimbursement reimbursement = document.getReimbursement();
        String organization = document.getOrganization().getName();
        String receipt = document.getName() != null ? document.getName() : orDash(document.getFileName());
        String amountDe = amount(document.getTotal(), document.getCurrencyCode(), Locale.GERMANY);
        String amountEn = amount(document.getTotal(), document.getCurrencyCode(), Locale.US);
        if (reimbursement.getStatus() == ReimbursementStatus.REIMBURSED) {
            String day = DATE.format(reimbursement.getReimbursedOn());
            return """
                    Die Auslage „%s“%s bei %s wurde am %s erstattet.

                    ---

                    The expense "%s"%s at %s was reimbursed on %s.
                    """.formatted(receipt, amountDe, organization, day, receipt, amountEn, organization, day);
        }
        return """
                Die Auslage „%s“%s bei %s wird nicht erstattet.

                Begründung: %s

                ---

                The expense "%s"%s at %s will not be reimbursed.

                Reason: %s
                """.formatted(receipt, amountDe, organization, reimbursement.getRejectReason(),
                receipt, amountEn, organization, reimbursement.getRejectReason());
    }

    /** " über 12,50 €" style suffix; empty while the amount is not known yet. */
    private static String amount(BigDecimal total, String currencyCode, Locale locale) {
        if (total == null) {
            return "";
        }
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        try {
            format.setCurrency(java.util.Currency.getInstance(currencyCode != null ? currencyCode : "EUR"));
        } catch (IllegalArgumentException e) {
            // Unknown currency code: keep the locale's own.
        }
        String formatted = format.format(total.abs());
        return locale == Locale.GERMANY ? " über " + formatted : " of " + formatted;
    }

    private static String orDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
