package app.hopps.transaction.api;

import app.hopps.document.audit.DocumentAuditor;
import app.hopps.audit.domain.AuditAction;
import app.hopps.bankimport.service.BankTransactionMatchService;
import app.hopps.category.service.CategoryGroupService;
import app.hopps.document.domain.Document;
import app.hopps.document.domain.DocumentChangedEvent;
import app.hopps.document.domain.DocumentStatus;
import app.hopps.document.domain.TradeParty;
import app.hopps.document.service.DocumentTransactionService;
import app.hopps.document.service.TradePartyService;
import app.hopps.member.domain.Permission;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.security.OrganizationContext;
import app.hopps.transaction.api.dto.TransactionAggregateResponse;
import app.hopps.transaction.api.dto.TransactionCreateRequest;
import app.hopps.transaction.api.dto.TransactionResponse;
import app.hopps.transaction.api.dto.TransactionUpdateRequest;
import app.hopps.transaction.audit.TransactionAuditor;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.domain.TransactionChangedEvent;
import app.hopps.transaction.domain.TransactionDeletedEvent;
import app.hopps.transaction.domain.TransactionDisplayStatus;
import app.hopps.transaction.domain.TransactionStatus;
import app.hopps.transaction.repository.TransactionRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Sort;
import io.quarkus.security.PermissionsAllowed;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * REST API for transaction management.
 */
@Path("/transactions")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TransactionResource {

    private static final Logger LOG = LoggerFactory.getLogger(TransactionResource.class);

    @Inject
    TransactionRepository transactionRepository;

    @Inject
    DocumentAuditor documentAuditor;

    @Inject
    OrganizationContext organizationContext;

    @Inject
    SecurityIdentity securityIdentity;

    @Inject
    TransactionAuditor transactionAuditor;

    @Inject
    TransactionCreateConverter createConverter;

    @Inject
    TransactionUpdateConverter updateConverter;

    @Inject
    Event<TransactionDeletedEvent> transactionDeletedEvent;

    @Inject
    Event<TransactionChangedEvent> transactionChangedEvent;

    @Inject
    DocumentTransactionService documentTransactionService;

    @Inject
    BankTransactionMatchService bankTransactionMatchService;

    @Inject
    CategoryGroupService categoryGroupService;

    @Inject
    TradePartyService tradePartyService;

    @Inject
    Event<DocumentChangedEvent> documentChangedEvent;

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Operation(summary = "List all transactions", description = "Returns all transactions for the current organization with optional filters")
    @APIResponse(responseCode = "200", description = "List of transactions", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse[].class)))
    public List<TransactionResponse> listTransactions(
            @QueryParam("search") @Parameter(description = "Search in name and sender name") String search,
            @QueryParam("startDate") @Parameter(description = "Filter transactions from this date (ISO format: YYYY-MM-DD)") String startDate,
            @QueryParam("endDate") @Parameter(description = "Filter transactions until this date (ISO format: YYYY-MM-DD)") String endDate,
            @QueryParam("bommelId") @Parameter(description = "Filter by bommel ID(s); repeatable and combined with OR") List<Long> bommelIds,
            @QueryParam("status") @Parameter(description = "Filter by status (DRAFT or CONFIRMED)") TransactionStatus status,
            @QueryParam("displayStatus") @Parameter(description = "Filter by derived display status; repeatable and combined with OR. DRAFT: nothing linked, PARTIAL: bank movements cover only part of the amount, LINKED: covered exactly but not confirmed, CONFIRMED") List<TransactionDisplayStatus> displayStatuses,
            @QueryParam("privatelyPaid") @Parameter(description = "Filter by privately paid flag") Boolean privatelyPaid,
            @QueryParam("detached") @Parameter(description = "Filter unassigned transactions (no bommel)") Boolean detached,
            @QueryParam("categoryValue") @Parameter(description = "Filter by category-group value(s), each as 'groupId:value'; repeatable and combined with AND") List<String> categoryValues,
            @QueryParam("sortBy") @DefaultValue("createdAt") @Parameter(description = "Field to sort by: createdAt, updatedAt, transactionTime or total") String sortBy,
            @QueryParam("sortDir") @DefaultValue("desc") @Parameter(description = "Sort direction: asc or desc") String sortDir,
            @QueryParam("page") @DefaultValue("0") @Parameter(description = "Page index (0-based)") int pageIndex,
            @QueryParam("size") @DefaultValue("25") @Parameter(description = "Page size") int pageSize) {

        Page page = new Page(pageIndex, pageSize);
        Sort sort = buildSort(sortBy, sortDir);

        // Parse dates
        Instant startInstant = null;
        Instant endInstant = null;
        if (startDate != null && !startDate.isBlank()) {
            startInstant = LocalDate.parse(startDate).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        if (endDate != null && !endDate.isBlank()) {
            // End of day for inclusive range
            endInstant = LocalDate.parse(endDate).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        List<Transaction> transactions = transactionRepository.findFiltered(
                search,
                startInstant,
                endInstant,
                bommelIds,
                status,
                displayStatuses,
                privatelyPaid,
                detached,
                categoryValues,
                sort,
                page);

        // Batch the bank coverage for the whole page in a single grouped query (avoids N+1) so each row can show how
        // much of its amount still needs to be reconciled with bank movements.
        List<Long> ids = transactions.stream().map(Transaction::getId).toList();
        Map<Long, BigDecimal> covered = bankTransactionMatchService.getCoveredAmountsForTransactions(ids);
        // Same for the position within a split document ("Teil 2 von 3"); one query for the page.
        Map<Long, int[]> positions = transactionRepository.findSplitPositions(ids);
        return transactions.stream()
                .map(tx -> {
                    int[] position = positions.get(tx.getId());
                    return TransactionResponse.from(tx, covered.getOrDefault(tx.getId(), BigDecimal.ZERO),
                            position != null ? position[0] : null, position != null ? position[1] : null);
                })
                .toList();
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/aggregate")
    @Operation(summary = "Aggregate transaction totals", description = "Returns the total count and income/expense sums for the same filter set as GET /transactions. Drives paging (count) and the overview totals across all pages, not just the current one.")
    @APIResponse(responseCode = "200", description = "Aggregated totals", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionAggregateResponse.class)))
    public TransactionAggregateResponse aggregateTransactions(
            @QueryParam("search") @Parameter(description = "Search in name and counterparty; a numeric term also matches the amount") String search,
            @QueryParam("startDate") @Parameter(description = "Filter transactions from this date (ISO format: YYYY-MM-DD)") String startDate,
            @QueryParam("endDate") @Parameter(description = "Filter transactions until this date (ISO format: YYYY-MM-DD)") String endDate,
            @QueryParam("bommelId") @Parameter(description = "Filter by bommel ID(s); repeatable and combined with OR") List<Long> bommelIds,
            @QueryParam("status") @Parameter(description = "Filter by status (DRAFT or CONFIRMED)") TransactionStatus status,
            @QueryParam("displayStatus") @Parameter(description = "Filter by derived display status; repeatable and combined with OR. DRAFT: nothing linked, PARTIAL: bank movements cover only part of the amount, LINKED: covered exactly but not confirmed, CONFIRMED") List<TransactionDisplayStatus> displayStatuses,
            @QueryParam("privatelyPaid") @Parameter(description = "Filter by privately paid flag") Boolean privatelyPaid,
            @QueryParam("detached") @Parameter(description = "Filter unassigned transactions (no bommel)") Boolean detached,
            @QueryParam("categoryValue") @Parameter(description = "Filter by category-group value(s), each as 'groupId:value'; repeatable and combined with AND") List<String> categoryValues) {

        Instant startInstant = null;
        Instant endInstant = null;
        if (startDate != null && !startDate.isBlank()) {
            startInstant = LocalDate.parse(startDate).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        if (endDate != null && !endDate.isBlank()) {
            endInstant = LocalDate.parse(endDate).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        }

        BigDecimal[] sums = transactionRepository.aggregate(search, startInstant, endInstant, bommelIds, status,
                displayStatuses, privatelyPaid, detached, categoryValues);
        long count = transactionRepository.countFiltered(search, startInstant, endInstant, bommelIds, status,
                displayStatuses, privatelyPaid, detached, categoryValues);
        return new TransactionAggregateResponse(sums[0], sums[1], count);
    }

    /**
     * Builds a Panache Sort from user input, whitelisting sortable columns to prevent invalid/unsafe JPQL.
     */
    private static Sort buildSort(String sortBy, String sortDir) {
        String column = switch (sortBy == null ? "" : sortBy) {
            case "updatedAt" -> "updatedAt";
            case "transactionTime" -> "transactionTime";
            case "total" -> "total";
            default -> "createdAt";
        };
        Sort.Direction direction = "asc".equalsIgnoreCase(sortDir) ? Sort.Direction.Ascending
                : Sort.Direction.Descending;
        // The id settles ties, otherwise rows with the same value can repeat or go missing from one page to the next.
        return Sort.by(column, direction).and("id", direction);
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{id}")
    @Operation(summary = "Get a transaction", description = "Returns a transaction by ID")
    @APIResponse(responseCode = "200", description = "Transaction found", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse.class)))
    @APIResponse(responseCode = "404", description = "Transaction not found")
    public TransactionResponse getTransaction(
            @PathParam("id") @Parameter(description = "Transaction ID") Long id) {
        Transaction transaction = transactionRepository.findByIdScoped(id);
        if (transaction == null) {
            throw new NotFoundException("Transaction not found");
        }
        return toResponse(transaction);
    }

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Transactional
    @Operation(summary = "Create a manual transaction", description = "Creates a transaction without a document (manual entry)")
    @APIResponse(responseCode = "201", description = "Transaction created", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse.class)))
    @APIResponse(responseCode = "400", description = "Invalid input, or the bommel does not exist in the organization")
    public Response createTransaction(@Valid TransactionCreateRequest request) {
        Organization organization = organizationContext.getCurrentOrganization();
        if (organization == null) {
            throw new BadRequestException("User is not part of an organization");
        }

        Transaction transaction = new Transaction();
        transaction.setOrganization(organization);
        transaction.setCreatedBy(securityIdentity.getPrincipal().getName());
        transaction.setStatus(TransactionStatus.DRAFT);

        // Apply request fields
        createConverter.applyRequestToTransaction(transaction, request, organization);

        // Flush so the @CreationTimestamp/@UpdateTimestamp values are populated before building the response.
        transactionRepository.persistAndFlush(transaction);
        transactionAuditor.created(transaction);
        LOG.info("Transaction created: id={}", transaction.getId());

        return Response.status(Response.Status.CREATED)
                .entity(toResponse(transaction))
                .build();
    }

    @PATCH
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}")
    @Transactional
    @Operation(summary = "Update a transaction", description = "Updates a transaction with user-provided data")
    @APIResponse(responseCode = "200", description = "Transaction updated", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse.class)))
    @APIResponse(responseCode = "400", description = "The bommel does not exist in the transaction's organization")
    @APIResponse(responseCode = "404", description = "Transaction not found")
    @APIResponse(responseCode = "409", description = "Transaction is confirmed and must be reopened before it can be changed")
    public TransactionResponse updateTransaction(
            @PathParam("id") @Parameter(description = "Transaction ID") Long id,
            TransactionUpdateRequest request) {
        Transaction transaction = transactionRepository.findByIdScoped(id);
        if (transaction == null) {
            throw new NotFoundException("Transaction not found");
        }
        if (transaction.isConfirmed()) {
            throw new ClientErrorException("Transaction is confirmed, reopen it before changing it",
                    Response.Status.CONFLICT);
        }

        BigDecimal previousTotal = transaction.getTotal();
        Map<String, Object> before = transactionAuditor.snapshot(transaction);
        updateConverter.applyUpdateRequestToTransaction(transaction, request);
        transactionAuditor.updated(transaction, before);

        // If the amount changed, refresh any bank-transaction match snapshot so a partially covered bank transaction
        // no longer stays FULLY_MATCHED (and the still-open amount reappears in the list).
        if (totalChanged(previousTotal, transaction.getTotal())) {
            transactionChangedEvent.fire(new TransactionChangedEvent(transaction.getId()));

            // The amount was booked from a receipt: if it no longer agrees with it, the receipt goes back to review.
            if (documentTransactionService.revertToReviewIfAmountsDiverge(transaction, previousTotal)) {
                Document document = transaction.getDocument();
                documentChangedEvent.fire(new DocumentChangedEvent(document.getId(),
                        document.getOrganization() != null ? document.getOrganization().getId() : null));
            }
        }

        LOG.info("Transaction updated: id={}", transaction.getId());
        return toResponse(transaction);
    }

    /**
     * Compares two amounts by value (ignoring scale so e.g. {@code 10.0} equals {@code 10.00}) and treating null as "no
     * amount". Returns true when the amount effectively changed.
     */
    private static boolean totalChanged(BigDecimal previous, BigDecimal current) {
        if (previous == null || current == null) {
            return previous != current;
        }
        return previous.compareTo(current) != 0;
    }

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}/confirm")
    @Transactional
    @Operation(summary = "Confirm a transaction", description = "Marks a transaction as confirmed. Only permitted when the mandatory fields (amount, date, counterparty, name, bommel) are set and the amount is exactly covered by linked bank transactions.")
    @APIResponse(responseCode = "200", description = "Transaction confirmed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse.class)))
    @APIResponse(responseCode = "400", description = "Transaction is not ready to be confirmed (missing fields or amount not covered by bank transactions)")
    @APIResponse(responseCode = "404", description = "Transaction not found")
    public TransactionResponse confirmTransaction(
            @PathParam("id") @Parameter(description = "Transaction ID") Long id) {
        Transaction transaction = transactionRepository.findByIdScoped(id);
        if (transaction == null) {
            throw new NotFoundException("Transaction not found");
        }

        // Guard: a transaction may only be confirmed when it is complete and fully backed by bank transactions.
        // The UI greys out the confirm button under the same conditions; this is the server-side enforcement.
        if (transaction.getStatus() != TransactionStatus.CONFIRMED) {
            List<String> missing = collectConfirmBlockers(transaction);
            if (!missing.isEmpty()) {
                throw new BadRequestException(
                        "Transaction cannot be confirmed, still missing/invalid: " + String.join(", ", missing));
            }
        }

        TransactionStatus previousStatus = transaction.getStatus();
        transaction.setStatus(TransactionStatus.CONFIRMED);
        transactionAuditor.statusChanged(transaction, previousStatus, AuditAction.CONFIRM);

        // Keep the linked receipt (Beleg) in sync: confirming the bookkeeping transaction also confirms its document,
        // so it no longer lingers in the "needs manual review" state. Not when the booked amounts disagree with the
        // receipt: that deviation is exactly what the review is for (see revertToReviewIfAmountsDiverge).
        Document document = transaction.getDocument();
        if (document != null && document.getDocumentStatus() != DocumentStatus.CONFIRMED
                && documentTransactionService.bookedAmountsMatch(document)) {
            DocumentStatus previousDocumentStatus = document.getDocumentStatus();
            document.setDocumentStatus(DocumentStatus.CONFIRMED);
            documentAuditor.confirmed(document, previousDocumentStatus);
        }

        LOG.info("Transaction confirmed: id={}", transaction.getId());

        return toResponse(transaction);
    }

    /**
     * Collects the reasons a transaction cannot yet be confirmed. Empty list means it is ready. The mandatory fields
     * mirror the frontend gate: amount, date, counterparty, name and bommel must be set, and the amount must be exactly
     * covered (signed net) by the linked bank transactions. A zero amount is only accepted as a "pass-through"
     * (durchlaufender Posten) when it is backed by at least two bank movements that net to zero.
     */
    private List<String> collectConfirmBlockers(Transaction transaction) {
        List<String> missing = new ArrayList<>();

        BigDecimal total = transaction.getTotal();
        BigDecimal effectiveTotal = total == null ? BigDecimal.ZERO : total;
        boolean isZero = effectiveTotal.compareTo(BigDecimal.ZERO) == 0;

        // Coverage is signed (see getCoveredAmountForTransaction): opposite movements net out.
        BigDecimal covered = bankTransactionMatchService.getCoveredAmountForTransaction(transaction.getId());
        int linkedBankTxCount = bankTransactionMatchService
                .getAllocationsByBankTransactionForTransaction(transaction.getId())
                .size();

        // A zero-amount transaction ("durchlaufender Posten") may only be confirmed when it is backed by at least two
        // bank movements that net to exactly zero; otherwise a zero amount counts as "no amount entered".
        boolean isZeroPassThrough = isZero && linkedBankTxCount >= 2 && covered.signum() == 0;

        if (isZero && !isZeroPassThrough) {
            missing.add("amount");
        }
        if (transaction.getTransactionTime() == null) {
            missing.add("date");
        }
        TradeParty counterparty = transaction.getCounterparty();
        if (counterparty == null || counterparty.getName() == null || counterparty.getName().isBlank()) {
            missing.add("counterparty");
        }
        if (transaction.getName() == null || transaction.getName().isBlank()) {
            missing.add("name");
        }
        // A Bommel is not required to save a draft, but it must be assigned before the transaction can be confirmed:
        // the confirmation is what books the amount against an organizational unit.
        if (transaction.getBommel() == null) {
            missing.add("bommel");
        }

        // The linked movements must net to exactly the transaction's signed total, so an expense movement does not
        // cover an income transaction (and vice versa). A valid zero pass-through already nets to zero and is exempt.
        if (!isZeroPassThrough && covered.compareTo(effectiveTotal) != 0) {
            missing.add("bankCoverage");
        }

        // Every mandatory category group applicable to this transaction's bommel must have a value before confirming.
        for (String groupName : categoryGroupService.missingRequiredGroups(transaction)) {
            missing.add("categoryGroup:" + groupName);
        }

        return missing;
    }

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}/reopen")
    @Transactional
    @Operation(summary = "Reopen a transaction", description = "Reverts a confirmed transaction back to draft status")
    @APIResponse(responseCode = "200", description = "Transaction reopened", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = TransactionResponse.class)))
    @APIResponse(responseCode = "404", description = "Transaction not found")
    public TransactionResponse reopenTransaction(
            @PathParam("id") @Parameter(description = "Transaction ID") Long id) {
        Transaction transaction = transactionRepository.findByIdScoped(id);
        if (transaction == null) {
            throw new NotFoundException("Transaction not found");
        }

        TransactionStatus previousStatus = transaction.getStatus();
        transaction.setStatus(TransactionStatus.DRAFT);
        transactionAuditor.statusChanged(transaction, previousStatus, AuditAction.REOPEN);

        // Mirror the document back to a reviewable state so it isn't shown as confirmed while its transaction is a
        // draft. Only for a document with this single transaction: a split document stays confirmed, the reopened
        // part simply shows as a draft among its siblings.
        Document document = transaction.getDocument();
        if (document != null && document.getTransactions().size() <= 1) {
            revertToReview(document);
        }

        LOG.info("Transaction reopened: id={}", transaction.getId());

        return toResponse(transaction);
    }

    @DELETE
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/{id}")
    @Transactional
    @Operation(summary = "Delete a transaction", description = "Deletes a transaction")
    @APIResponse(responseCode = "204", description = "Transaction deleted")
    @APIResponse(responseCode = "404", description = "Transaction not found")
    public void deleteTransaction(
            @PathParam("id") @Parameter(description = "Transaction ID") Long id) {
        Transaction transaction = transactionRepository.findByIdScoped(id);
        if (transaction == null) {
            throw new NotFoundException("Transaction not found");
        }

        // Clean up any bank-transaction matches (and recompute their status) before the row is removed. The bank
        // movement itself is kept and becomes matchable again.
        transactionDeletedEvent.fire(new TransactionDeletedEvent(transaction.getId()));

        // Detach from the document. The document only returns to review when this was its last transaction; a split
        // document keeps its other parts and stays confirmed.
        Document document = transaction.getDocument();
        if (document != null) {
            document.getTransactions().remove(transaction);
            if (document.getTransactions().isEmpty()) {
                revertToReview(document);
            }
            documentChangedEvent.fire(new DocumentChangedEvent(document.getId(),
                    document.getOrganization() != null ? document.getOrganization().getId() : null));
        }

        TradeParty sender = transaction.getSender();
        TradeParty recipient = transaction.getRecipient();

        transactionRepository.delete(transaction);

        // Trade parties are shared with the document, so they are not cascaded
        tradePartyService.deleteIfUnreferenced(sender);
        tradePartyService.deleteIfUnreferenced(recipient);

        LOG.info("Transaction deleted: id={}, receiptRevertedToReview={}", id, document != null);
    }

    /**
     * The response of a single transaction: its bank coverage plus, when it is one part of a split document, its
     * position among the siblings.
     */
    private TransactionResponse toResponse(Transaction transaction) {
        int[] position = transactionRepository.findSplitPositions(List.of(transaction.getId()))
                .get(transaction.getId());
        return TransactionResponse.from(transaction,
                bankTransactionMatchService.getCoveredAmountForTransaction(transaction.getId()),
                position != null ? position[0] : null, position != null ? position[1] : null);
    }

    /**
     * Sends a document back to a reviewable state after its transaction was reopened or deleted, so it is not listed as
     * confirmed while nothing (or only a draft) is booked behind it. {@code reviewedBy} is cleared because the document
     * is awaiting review again.
     *
     * @param document
     *            the document to revert
     */
    private void revertToReview(Document document) {
        DocumentStatus previousStatus = document.getDocumentStatus();
        if (previousStatus == DocumentStatus.CONFIRMED) {
            document.setDocumentStatus(DocumentStatus.ANALYZED);
        }
        documentAuditor.reopened(document, previousStatus);
        document.setReviewedBy(null);
    }

}
