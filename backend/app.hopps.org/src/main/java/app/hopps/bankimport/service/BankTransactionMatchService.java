package app.hopps.bankimport.service;

import app.hopps.bankimport.audit.BankTransactionAuditor;
import app.hopps.bankimport.domain.BankTransaction;
import app.hopps.bankimport.domain.BankTransactionMatch;
import app.hopps.bankimport.domain.BankTransactionMatchType;
import app.hopps.bankimport.domain.BankTransactionStatus;
import app.hopps.bankimport.repository.BankTransactionRepository;
import app.hopps.document.domain.Document;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.security.OrganizationContext;
import app.hopps.transaction.audit.TransactionAuditor;
import app.hopps.transaction.domain.Transaction;
import app.hopps.transaction.repository.TransactionRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class BankTransactionMatchService {

    @Inject
    BankTransactionRepository bankTransactionRepository;

    @Inject
    TransactionRepository transactionRepository;

    @Inject
    EntityManager em;

    @Inject
    OrganizationContext organizationContext;

    @Inject
    TransactionAuditor transactionAuditor;

    @Inject
    BankTransactionAuditor bankTransactionAuditor;

    @Transactional
    public void addMatch(Long bankTxId, Long transactionId, String username) {
        addMatch(bankTxId, transactionId, username, null);
    }

    /**
     * Links a bank transaction to a bookkeeping transaction. {@code requestedAmount} is the portion of the bank
     * movement that is used for this transaction (the allocation): pass {@code null} for the default full amount, or an
     * explicit value to split e.g. one collective transfer across several transactions. An explicit amount is stored as
     * a manual allocation and is not overwritten by later transaction-amount changes.
     */
    @Transactional
    public void addMatch(Long bankTxId, Long transactionId, String username, BigDecimal requestedAmount) {
        addMatch(bankTxId, transactionId, username, requestedAmount, BankTransactionMatchType.MANUAL);
    }

    /**
     * Links a movement in full to a booking that an import created for it (Pleo: the expense's own draft), recorded as
     * {@link BankTransactionMatchType#AUTO_RULE}.
     */
    public void addAutoMatch(Long bankTxId, Long transactionId, String username) {
        addMatch(bankTxId, transactionId, username, null, BankTransactionMatchType.AUTO_RULE);
    }

    private void addMatch(Long bankTxId, Long transactionId, String username, BigDecimal requestedAmount,
            BankTransactionMatchType matchType) {
        BankTransaction bankTx = bankTransactionRepository.findByIdScoped(bankTxId);
        if (bankTx == null) {
            throw new NotFoundException("Bank transaction not found");
        }
        if (bankTx.getStatus() == BankTransactionStatus.IGNORED) {
            throw new BadRequestException("Cannot match an ignored bank transaction");
        }
        if (bankTx.getStatus() == BankTransactionStatus.TRANSFER) {
            throw new BadRequestException("Cannot match a transfer between own accounts");
        }

        // Scoped like the bank transaction, so a movement can only be linked to a transaction of the same organization.
        Transaction tx = transactionRepository.findByIdScoped(transactionId);
        if (tx == null) {
            throw new NotFoundException("Transaction not found");
        }

        if (isLinked(bankTxId, transactionId)) {
            return;
        }

        boolean manual = requestedAmount != null;

        // When the transaction has no amount yet (e.g. it was cleared because the analysed value was in the wrong
        // currency), adopt the bank transaction's signed euro amount so the booking gets its correct value from the
        // reconciled movement. Only for the default (full) link — an explicit partial allocation means the user is
        // splitting the movement and the transaction is expected to already carry its own total.
        boolean adoptedTotal = false;
        if (!manual && tx.getTotal() == null) {
            tx.setTotal(bankTx.getAmount());
            adoptedTotal = true;
        }

        // matchedAmount is the covered magnitude (always positive). Both bank amount and transaction total share the
        // same sign (expense = negative, income = positive), so we compare absolute values in recomputeStatus.
        BigDecimal allocation = manual
                ? validateAllocation(requestedAmount, bankTx.getAmount())
                : defaultAllocation(tx.getTotal(), bankTx.getAmount());

        BankTransactionMatch match = new BankTransactionMatch();
        match.setBankTransaction(bankTx);
        match.setTransaction(tx);
        match.setMatchedAmount(allocation);
        match.setAmountManual(manual);
        match.setMatchType(matchType);
        match.setMatchedBy(username);
        em.persist(match);
        transactionAuditor.linked(tx, bankTxId, allocation, manual, adoptedTotal);

        linkOtherReceiptParts(bankTx, tx, username);

        recomputeStatus(bankTx);
    }

    /**
     * A split receipt paid in one go: when the movement is exactly the receipt's amount, it pays the receipt's other
     * parts too, so they are linked right away, in part order, each with what it still needs, as far as the movement
     * reaches. Parts already covered or already linked to this movement are left alone. Nothing gets confirmed; the
     * user confirms the parts afterwards.
     */
    private void linkOtherReceiptParts(BankTransaction bankTx, Transaction linked, String username) {
        Document document = linked.getDocument();
        if (document == null || document.getTotal() == null || document.getTransactions().size() < 2
                || bankTx.getAmount().abs().compareTo(document.getTotal().abs()) != 0) {
            return;
        }
        BigDecimal remaining = bankTx.getAmount().abs().subtract(allocatedAmount(bankTx.getId()));
        List<Transaction> otherParts = document.getTransactions()
                .stream()
                .filter(part -> !part.getId().equals(linked.getId()))
                .sorted(Comparator.comparing(Transaction::getId))
                .toList();
        for (Transaction part : otherParts) {
            if (remaining.signum() <= 0) {
                break;
            }
            // Only parts booked in the movement's direction (an expense part for an outgoing payment).
            if (part.getTotal() == null || part.getTotal().signum() != bankTx.getAmount().signum()
                    || isLinked(bankTx.getId(), part.getId())) {
                continue;
            }
            // Coverage is signed like the part's total when it covers it, so this is what the part still needs.
            BigDecimal covered = getCoveredAmountForTransaction(part.getId())
                    .multiply(BigDecimal.valueOf(part.getTotal().signum()));
            BigDecimal open = part.getTotal().abs().subtract(covered);
            if (open.signum() <= 0) {
                continue;
            }
            BigDecimal allocation = open.min(remaining);
            // A full allocation behaves like a default link (follows later amount changes), a partial one is kept.
            boolean partial = allocation.compareTo(part.getTotal().abs()) != 0;

            BankTransactionMatch match = new BankTransactionMatch();
            match.setBankTransaction(bankTx);
            match.setTransaction(part);
            match.setMatchedAmount(allocation);
            match.setAmountManual(partial);
            match.setMatchType(BankTransactionMatchType.MANUAL);
            match.setMatchedBy(username);
            em.persist(match);
            transactionAuditor.linked(part, bankTx.getId(), allocation, partial, false);
            remaining = remaining.subtract(allocation);
        }
    }

    /**
     * The same as {@link #linkOtherReceiptParts} for a receipt that was split after it was linked, as in the bank
     * drawer. Splitting turns the receipt's one transaction into several. If the bank movement linked to one of them
     * has the amount of the whole receipt, it paid all of them, so it gets linked to the other transactions as well. A
     * movement of another amount stays linked to its one transaction only.
     */
    @Transactional
    public void linkOtherParts(Document document, String username) {
        List<BankTransactionMatch> matches = em.createQuery(
                "SELECT m FROM BankTransactionMatch m WHERE m.transaction.document.id = :documentId",
                BankTransactionMatch.class)
                .setParameter("documentId", document.getId())
                .getResultList();
        Map<BankTransaction, Transaction> linkedPartByMovement = new HashMap<>();
        matches.forEach(match -> linkedPartByMovement.putIfAbsent(match.getBankTransaction(), match.getTransaction()));
        linkedPartByMovement.forEach((bankTx, part) -> {
            linkOtherReceiptParts(bankTx, part, username);
            recomputeStatus(bankTx);
        });
    }

    private boolean isLinked(Long bankTxId, Long transactionId) {
        return em.createQuery(
                "SELECT COUNT(m) FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId AND m.transaction.id = :txId",
                Long.class)
                .setParameter("bankTxId", bankTxId)
                .setParameter("txId", transactionId)
                .getSingleResult() > 0;
    }

    /** How much of the movement is allocated to transactions so far (sum of the positive allocations). */
    private BigDecimal allocatedAmount(Long bankTxId) {
        return em.createQuery(
                "SELECT COALESCE(SUM(m.matchedAmount), 0) FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId",
                BigDecimal.class)
                .setParameter("bankTxId", bankTxId)
                .getSingleResult();
    }

    /**
     * Updates the allocation (used amount) of an existing match and marks it as manual, then recomputes the bank
     * transaction status. Used to disentangle a collective transfer after the fact.
     */
    @Transactional
    public void updateMatchAmount(Long bankTxId, Long transactionId, BigDecimal amount) {
        BankTransaction bankTx = bankTransactionRepository.findByIdScoped(bankTxId);
        if (bankTx == null) {
            throw new NotFoundException("Bank transaction not found");
        }

        BankTransactionMatch match = em.createQuery(
                "SELECT m FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId AND m.transaction.id = :txId",
                BankTransactionMatch.class)
                .setParameter("bankTxId", bankTxId)
                .setParameter("txId", transactionId)
                .getResultStream()
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Match not found"));

        BigDecimal previousAmount = match.getMatchedAmount();
        match.setMatchedAmount(validateAllocation(amount, bankTx.getAmount()));
        match.setAmountManual(true);
        if (previousAmount == null || previousAmount.compareTo(match.getMatchedAmount()) != 0) {
            transactionAuditor.allocationChanged(organizationId(bankTx), transactionId, bankTxId, previousAmount,
                    match.getMatchedAmount());
        }

        recomputeStatus(bankTx);
    }

    /**
     * The default allocation for a new match: as much of the bank movement as the transaction needs, i.e. the smaller
     * of the transaction's amount and the movement's magnitude. Capping at the movement means a movement smaller than
     * the transaction leaves the remainder open (a 217 € movement does not fully cover a 320.50 € expense) instead of
     * appearing to pull more than it holds. Over-coverage from assigning *several* transactions to one movement still
     * surfaces (their allocations sum past the movement). For an amountless transaction the movement magnitude is used.
     */
    private static BigDecimal defaultAllocation(BigDecimal txTotal, BigDecimal bankAmount) {
        BigDecimal bankMagnitude = bankAmount.abs();
        if (txTotal == null || txTotal.signum() == 0) {
            return bankMagnitude;
        }
        return txTotal.abs().min(bankMagnitude);
    }

    /**
     * Validates a user-supplied allocation: it must be positive and cannot exceed the bank movement's own amount — a
     * single match can never use more of a movement than it holds. The transaction may still be over-covered in total,
     * because several movements (each within its own amount) can sum past the transaction's amount.
     */
    private static BigDecimal validateAllocation(BigDecimal amount, BigDecimal bankAmount) {
        if (amount == null || amount.signum() <= 0) {
            throw new BadRequestException("Allocation amount must be positive");
        }
        if (amount.compareTo(bankAmount.abs()) > 0) {
            throw new BadRequestException("Allocation amount cannot exceed the bank transaction amount");
        }
        return amount;
    }

    @Transactional
    public void removeMatch(Long bankTxId, Long transactionId) {
        BankTransaction bankTx = bankTransactionRepository.findByIdScoped(bankTxId);
        if (bankTx == null) {
            throw new NotFoundException("Bank transaction not found");
        }

        BigDecimal matchedAmount = em.createQuery(
                "SELECT m.matchedAmount FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId AND m.transaction.id = :txId",
                BigDecimal.class)
                .setParameter("bankTxId", bankTxId)
                .setParameter("txId", transactionId)
                .getResultStream()
                .findFirst()
                .orElse(null);

        int deleted = em.createQuery(
                "DELETE FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId AND m.transaction.id = :txId")
                .setParameter("bankTxId", bankTxId)
                .setParameter("txId", transactionId)
                .executeUpdate();

        if (deleted == 0) {
            throw new NotFoundException("Match not found");
        }
        transactionAuditor.unlinked(organizationId(bankTx), transactionId, bankTxId, matchedAmount);

        recomputeStatus(bankTx);
    }

    /**
     * Removes all matches that reference the given bookkeeping transaction (e.g. because it is being deleted) and
     * recomputes the status of every affected bank transaction. The DB-level {@code on delete cascade} removes the
     * match rows, but it does not refresh the denormalized {@code status}/{@code matchedAmount} on the bank transaction
     * — so without this it would stay stuck in MATCHED state.
     */
    @Transactional
    public void removeMatchesForTransaction(Long transactionId) {
        List<BankTransaction> affected = em.createQuery(
                "SELECT DISTINCT m.bankTransaction FROM BankTransactionMatch m WHERE m.transaction.id = :txId",
                BankTransaction.class)
                .setParameter("txId", transactionId)
                .getResultList();

        if (affected.isEmpty()) {
            return;
        }

        em.createQuery("DELETE FROM BankTransactionMatch m WHERE m.transaction.id = :txId")
                .setParameter("txId", transactionId)
                .executeUpdate();

        for (BankTransaction bankTx : affected) {
            recomputeStatus(bankTx);
        }
    }

    /**
     * Refreshes the {@code matchedAmount} snapshot of every match that references the given bookkeeping transaction to
     * the transaction's current total, then recomputes the status of each affected bank transaction. Needed because the
     * match stores the covered magnitude at match time (see {@link #addMatch}); when the user later edits the
     * transaction amount (e.g. because a receipt only covers part of the bank movement) the snapshot would otherwise go
     * stale and the bank transaction would stay FULLY_MATCHED with the still-open amount hidden.
     */
    @Transactional
    public void updateMatchedAmountForTransaction(Long transactionId) {
        List<BankTransactionMatch> matches = em.createQuery(
                "SELECT m FROM BankTransactionMatch m WHERE m.transaction.id = :txId",
                BankTransactionMatch.class)
                .setParameter("txId", transactionId)
                .getResultList();

        if (matches.isEmpty()) {
            return;
        }

        Transaction tx = em.find(Transaction.class, transactionId);
        BigDecimal txTotal = tx != null ? tx.getTotal() : null;
        boolean noTotal = txTotal == null || txTotal.signum() == 0;

        for (BankTransactionMatch match : matches) {
            // Never clobber a hand-set partial allocation — the user split this movement deliberately.
            if (match.isAmountManual()) {
                continue;
            }
            // Re-snapshot the default allocation to the transaction's current total, capped at this match's bank
            // movement (mirroring addMatch); a transaction that lost its amount drops back to no coverage.
            match.setMatchedAmount(noTotal
                    ? BigDecimal.ZERO
                    : txTotal.abs().min(match.getBankTransaction().getAmount().abs()));
        }

        // A transaction can be linked to several bank transactions; recompute each affected one exactly once.
        // Hibernate returns the same managed instance per row, so distinct() dedupes by identity here.
        matches.stream()
                .map(BankTransactionMatch::getBankTransaction)
                .distinct()
                .forEach(this::recomputeStatus);
    }

    @Transactional
    public void setIgnored(Long bankTxId) {
        BankTransaction bankTx = bankTransactionRepository.findByIdScoped(bankTxId);
        if (bankTx == null) {
            throw new NotFoundException("Bank transaction not found");
        }
        BankTransactionStatus before = bankTx.getStatus();
        if (before == BankTransactionStatus.TRANSFER) {
            throw new BadRequestException("A transfer between own accounts cannot be ignored");
        }
        bankTx.setStatus(BankTransactionStatus.IGNORED);
        bankTx.setMatchedAmount(BigDecimal.ZERO);
        bankTransactionAuditor.ignored(bankTx, before);
    }

    @Transactional
    public void unignore(Long bankTxId) {
        BankTransaction bankTx = bankTransactionRepository.findByIdScoped(bankTxId);
        if (bankTx == null) {
            throw new NotFoundException("Bank transaction not found");
        }
        BankTransactionStatus before = bankTx.getStatus();
        if (before == BankTransactionStatus.TRANSFER) {
            // Not ignored, so there is nothing to revert; recomputing would turn the transfer into an open movement.
            return;
        }
        recomputeStatus(bankTx);
        if (before == BankTransactionStatus.IGNORED) {
            bankTransactionAuditor.unignored(bankTx, before);
        }
    }

    /**
     * Returns the bank transactions linked (matched) to the given bookkeeping transaction — the reverse direction of
     * the N:M mapping. Scoped to the current organization.
     */
    public List<BankTransaction> getBankTransactionsForTransaction(Long transactionId) {
        Organization org = organizationContext.getCurrentOrganization();
        if (org == null) {
            return List.of();
        }
        return em.createQuery(
                "SELECT DISTINCT m.bankTransaction FROM BankTransactionMatch m "
                        + "WHERE m.transaction.id = :txId AND m.bankTransaction.organization.id = :orgId "
                        + "ORDER BY m.bankTransaction.bookingDate DESC",
                BankTransaction.class)
                .setParameter("txId", transactionId)
                .setParameter("orgId", org.getId())
                .getResultList();
    }

    /**
     * Returns the <strong>signed</strong> net bank movement linked to the given bookkeeping transaction — the sum of
     * all matched allocations, signed by the direction of the movement they come from. A transaction is fully covered
     * when this equals its (signed) total, so an expense movement linked to an income transaction (opposite signs) does
     * NOT count as coverage. Summing signed amounts also lets opposite movements net out, e.g. -5, +5, -5 nets to -5
     * and covers a 5 expense. The still-open amount is {@code total - coverage}.
     */
    public BigDecimal getCoveredAmountForTransaction(Long transactionId) {
        // Sum the per-match allocations (matchedAmount, always positive), signed by the direction of the bank movement
        // they come from. This respects partial allocations — a collective transfer only counts the portion actually
        // used for this transaction, not its whole amount.
        return (BigDecimal) em.createQuery(
                "SELECT COALESCE(SUM(CASE WHEN m.bankTransaction.amount < 0 THEN -m.matchedAmount ELSE m.matchedAmount END), 0) "
                        + "FROM BankTransactionMatch m WHERE m.transaction.id = :txId")
                .setParameter("txId", transactionId)
                .getSingleResult();
    }

    /**
     * Returns the allocation (used amount) per matched transaction for a bank transaction — {@code transactionId ->
     * matchedAmount}. Powers the editable "amount used" on the bank-transaction side.
     */
    public Map<Long, BigDecimal> getAllocationsByTransactionForBankTransaction(Long bankTxId) {
        return toAllocationMap(em.createQuery(
                "SELECT m.transaction.id, m.matchedAmount FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId",
                Object[].class)
                .setParameter("bankTxId", bankTxId)
                .getResultList());
    }

    /**
     * Returns the allocation (used amount) per matched bank transaction for a bookkeeping transaction — {@code
     * bankTransactionId -> matchedAmount}. Powers the editable "amount used" on the transaction side.
     */
    public Map<Long, BigDecimal> getAllocationsByBankTransactionForTransaction(Long transactionId) {
        return toAllocationMap(em.createQuery(
                "SELECT m.bankTransaction.id, m.matchedAmount FROM BankTransactionMatch m WHERE m.transaction.id = :txId",
                Object[].class)
                .setParameter("txId", transactionId)
                .getResultList());
    }

    private static Map<Long, BigDecimal> toAllocationMap(List<Object[]> rows) {
        Map<Long, BigDecimal> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], (BigDecimal) row[1]);
        }
        return map;
    }

    /**
     * Batch variant of {@link #getCoveredAmountForTransaction(Long)} for a set of transactions — one grouped query
     * instead of N. Returns a map of transaction id to <strong>signed</strong> net coverage; transactions with no
     * matches are absent from the map (treat as zero).
     */
    public Map<Long, BigDecimal> getCoveredAmountsForTransactions(Collection<Long> transactionIds) {
        if (transactionIds == null || transactionIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = em.createQuery(
                "SELECT m.transaction.id, "
                        + "COALESCE(SUM(CASE WHEN m.bankTransaction.amount < 0 THEN -m.matchedAmount ELSE m.matchedAmount END), 0) "
                        + "FROM BankTransactionMatch m WHERE m.transaction.id IN :ids GROUP BY m.transaction.id",
                Object[].class)
                .setParameter("ids", transactionIds)
                .getResultList();
        Map<Long, BigDecimal> covered = new HashMap<>();
        for (Object[] row : rows) {
            covered.put((Long) row[0], (BigDecimal) row[1]);
        }
        return covered;
    }

    public List<Long> getMatchedTransactionIds(Long bankTxId) {
        return em.createQuery(
                "SELECT m.transaction.id FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId",
                Long.class)
                .setParameter("bankTxId", bankTxId)
                .getResultList();
    }

    private static Long organizationId(BankTransaction bankTx) {
        return bankTx.getOrganization() == null ? null : bankTx.getOrganization().getId();
    }

    private void recomputeStatus(BankTransaction bankTx) {
        // How much of THIS movement is allocated, signed in the movement's OWN direction (income +, expense −). Every
        // allocation is a portion of this one movement, so it counts in the movement's direction regardless of the
        // linked transaction's income/expense direction. Signing by the transaction's direction instead gives the wrong
        // sign — and a doubled still-open amount, |amount − coverage| — whenever the two directions differ (e.g. an
        // income refund allocated to an expense transaction). The transaction-side coverage check (which enforces that
        // an expense is only covered by expense movements) lives separately in getCoveredAmountForTransaction.
        BigDecimal coverage = (BigDecimal) em.createQuery(
                "SELECT COALESCE(SUM(CASE WHEN m.bankTransaction.amount < 0 THEN -m.matchedAmount ELSE m.matchedAmount END), 0) "
                        + "FROM BankTransactionMatch m WHERE m.bankTransaction.id = :bankTxId")
                .setParameter("bankTxId", bankTx.getId())
                .getSingleResult();

        bankTx.setMatchedAmount(coverage);

        // coverage now always carries the movement's own sign (or is zero), so a magnitude comparison suffices.
        BigDecimal amount = bankTx.getAmount();
        if (coverage.signum() == 0) {
            bankTx.setStatus(BankTransactionStatus.UNMATCHED);
        } else if (coverage.abs().compareTo(amount.abs()) >= 0) {
            bankTx.setStatus(BankTransactionStatus.FULLY_MATCHED);
        } else {
            bankTx.setStatus(BankTransactionStatus.PARTIALLY_MATCHED);
        }
    }
}
