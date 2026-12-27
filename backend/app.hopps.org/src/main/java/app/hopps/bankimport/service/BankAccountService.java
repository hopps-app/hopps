package app.hopps.bankimport.service;

import app.hopps.bankimport.api.dto.BankAccountCreateRequest;
import app.hopps.bankimport.api.dto.BankAccountUpdateRequest;
import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankAccountType;
import app.hopps.bankimport.domain.BankCsvSchema;
import app.hopps.bankimport.repository.BankAccountRepository;
import app.hopps.bankimport.repository.BankImportRepository;
import app.hopps.bankimport.repository.BankTransactionRepository;
import app.hopps.bommel.domain.Bommel;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.ClientErrorException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.core.Response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Business logic for bank accounts: org-scoping, default-bommel resolution, IBAN validation, and soft-delete. The IBAN
 * is optional; when one is given it is checked and may belong to one account only.
 */
@ApplicationScoped
public class BankAccountService {

    /** Coarse IBAN format check: country prefix (2 letters) + 2 check digits + 11–30 alphanumerics. */
    private static final Pattern IBAN_FORMAT = Pattern.compile("^[A-Z]{2}\\d{2}[A-Z0-9]{11,30}$");

    @Inject
    BankAccountRepository bankAccountRepository;

    @Inject
    BankTransactionRepository bankTransactionRepository;

    @Inject
    BankImportRepository bankImportRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    OrganizationContext organizationContext;

    @Inject
    SecurityIdentity securityIdentity;

    public List<BankAccount> list(boolean includeArchived) {
        return bankAccountRepository.listForCurrentOrganization(includeArchived);
    }

    public BankAccount get(Long id) {
        BankAccount account = bankAccountRepository.findByIdScoped(id);
        if (account == null) {
            throw new NotFoundException("Bank account not found");
        }
        return account;
    }

    /**
     * Current balance of the account: the opening balance plus all transaction amounts booked after the opening balance
     * date. After a gap-free import this matches the balance reported by the bank.
     */
    public BigDecimal computeBalance(BankAccount account) {
        return bankTransactionRepository.computeBalance(
                account.getId(), account.getOpeningBalance(), account.getOpeningBalanceDate());
    }

    @Transactional
    public BankAccount create(BankAccountCreateRequest request) {
        Organization organization = requireOrganization();
        BankAccountType type = request.accountType() != null ? request.accountType() : BankAccountType.BANK;
        String normalizedIban = null;
        String paypalEmail = null;
        if (type == BankAccountType.PAYPAL) {
            // A PayPal account has no IBAN: the PayPal login email tells it apart.
            if (request.iban() != null && !request.iban().isBlank()) {
                throw new BadRequestException("A PayPal account has no IBAN");
            }
            paypalEmail = normalizePaypalEmail(request.paypalEmail());
            if (paypalEmail == null) {
                throw new BadRequestException("paypalEmail is required for a PayPal account");
            }
        } else {
            // The IBAN is optional for bank and Pleo accounts, but checked when given.
            normalizedIban = normalizeIban(request.iban());
        }
        if (normalizedIban != null) {
            validateIban(normalizedIban);
            requireIbanFree(normalizedIban, null);
        }
        Bommel bommel = resolveBommel(request.bommelId(), organization);
        BankCsvSchema defaultSchema = resolveDefaultSchema(request.defaultSchemaId());

        BankAccount account = new BankAccount();
        account.setOrganization(organization);
        account.setBommel(bommel);
        account.setName(request.name());
        account.setAccountType(type);
        account.setIban(normalizedIban);
        account.setPaypalEmail(paypalEmail);
        account.setBic(request.bic());
        account.setBankName(request.bankName());
        account.setAccountHolder(request.accountHolder());
        // Accounts are kept in the organization's currency (no conversion yet), and the IBAN has to fit it.
        String currency = organization.getCurrency().name();
        if (request.currency() != null && !request.currency().equals(currency)) {
            throw new BadRequestException("Bank accounts are kept in the organization's currency " + currency);
        }
        if (normalizedIban != null) {
            validateIbanFitsCurrency(normalizedIban, currency);
        }
        account.setCurrency(currency);
        account.setOpeningBalance(request.openingBalance());
        account.setOpeningBalanceDate(request.openingBalanceDate());
        validateOpeningBalancePair(account.getOpeningBalance(), account.getOpeningBalanceDate());
        account.setDescription(request.description());
        account.setColor(request.color());
        account.setDefaultSchema(defaultSchema);
        account.setCreatedBy(securityIdentity.getPrincipal().getName());

        bankAccountRepository.persist(account);
        return account;
    }

    @Transactional
    public BankAccount update(Long id, BankAccountUpdateRequest request) {
        BankAccount account = get(id);

        if (request.iban() != null && account.isPaypal()) {
            if (!request.iban().isBlank()) {
                throw new BadRequestException("A PayPal account has no IBAN");
            }
        } else if (request.iban() != null) {
            // An empty IBAN removes it.
            String normalizedIban = normalizeIban(request.iban());
            if (normalizedIban != null) {
                validateIban(normalizedIban);
                if (!normalizedIban.equals(account.getIban())) {
                    requireIbanFree(normalizedIban, id);
                    validateIbanFitsCurrency(normalizedIban, account.getCurrency());
                }
            }
            account.setIban(normalizedIban);
        }
        if (request.paypalEmail() != null) {
            if (!account.isPaypal()) {
                throw new BadRequestException("Only a PayPal account has a PayPal email");
            }
            String paypalEmail = normalizePaypalEmail(request.paypalEmail());
            if (paypalEmail == null) {
                throw new BadRequestException("paypalEmail cannot be removed from a PayPal account");
            }
            account.setPaypalEmail(paypalEmail);
        }
        if (request.name() != null) {
            account.setName(request.name());
        }
        if (request.bic() != null) {
            account.setBic(request.bic());
        }
        if (request.bankName() != null) {
            account.setBankName(request.bankName());
        }
        if (request.accountHolder() != null) {
            account.setAccountHolder(request.accountHolder());
        }
        // The currency follows the organization; re-sending the current one (a full-form save) is fine.
        if (request.currency() != null && !request.currency().equals(account.getCurrency())) {
            throw new BadRequestException("The currency of a bank account cannot be changed");
        }
        if (request.openingBalance() != null) {
            account.setOpeningBalance(request.openingBalance());
        }
        if (request.openingBalanceDate() != null) {
            account.setOpeningBalanceDate(request.openingBalanceDate());
        }
        validateOpeningBalancePair(account.getOpeningBalance(), account.getOpeningBalanceDate());
        if (request.description() != null) {
            account.setDescription(request.description());
        }
        if (request.color() != null) {
            account.setColor(request.color());
        }
        if (request.defaultSchemaId() != null) {
            account.setDefaultSchema(resolveDefaultSchema(request.defaultSchemaId()));
        }
        return account;
    }

    @Transactional
    public void archive(Long id) {
        BankAccount account = get(id);
        if (!account.isArchived()) {
            if (hasLinks(account)) {
                throw BankAccountConflictException.hasLinks();
            }
            account.setArchived(true);
            account.setArchivedAt(Instant.now());
        }
    }

    /**
     * Whether movements of the account are linked to transactions. Such an account can be neither archived nor deleted.
     */
    public boolean hasLinks(BankAccount account) {
        return bankTransactionRepository.hasLinks(account.getId());
    }

    /**
     * Whether the account holds no bookkeeping data at all, neither imports nor movements. Only then it can be deleted
     * for good; anything else stays traceable and can only be archived.
     */
    public boolean isDeletable(BankAccount account) {
        return !bankImportRepository.existsForAccount(account.getId())
                && !bankTransactionRepository.existsForAccount(account.getId());
    }

    /** Deletes an unused account for good, e.g. one created with a mistyped IBAN. See {@link #isDeletable}. */
    @Transactional
    public void delete(Long id) {
        BankAccount account = get(id);
        if (!isDeletable(account)) {
            throw new ClientErrorException("A bank account with imports or transactions can only be archived",
                    Response.Status.CONFLICT);
        }
        bankAccountRepository.delete(account);
    }

    @Transactional
    public BankAccount restore(Long id) {
        BankAccount account = get(id);
        if (account.isArchived()) {
            if (account.getIban() != null && bankAccountRepository.existsByIban(account.getIban(), id)) {
                throw BankAccountConflictException.ibanInUse();
            }
            account.setArchived(false);
            account.setArchivedAt(null);
        }
        return account;
    }

    /** An IBAN belongs to one account: an archived account with it is to be restored, not created a second time. */
    private void requireIbanFree(String iban, Long excludeId) {
        if (bankAccountRepository.existsByIban(iban, excludeId)) {
            throw BankAccountConflictException.ibanInUse();
        }
        BankAccount archived = bankAccountRepository.findArchivedByIban(iban, excludeId);
        if (archived != null) {
            throw BankAccountConflictException.ibanArchived(archived);
        }
    }

    private Organization requireOrganization() {
        Organization organization = organizationContext.getCurrentOrganization();
        if (organization == null) {
            throw new BadRequestException("User is not part of an organization");
        }
        return organization;
    }

    private Bommel resolveBommel(Long bommelId, Organization organization) {
        if (bommelId == null) {
            return bommelRepository.getRootBommel(organization.id)
                    .orElseThrow(() -> new BadRequestException("Organization has no root bommel"));
        }
        Bommel bommel = bommelRepository.findById(bommelId);
        if (bommel == null) {
            throw new NotFoundException("Bommel not found");
        }
        Organization bommelOrg = bommelRepository.getOrganization(bommel);
        if (bommelOrg == null || !bommelOrg.id.equals(organization.id)) {
            throw new BadRequestException("Bommel does not belong to current organization");
        }
        return bommel;
    }

    private BankCsvSchema resolveDefaultSchema(Long schemaId) {
        if (schemaId == null) {
            return null;
        }
        BankCsvSchema schema = BankCsvSchema.findById(schemaId);
        if (schema == null) {
            throw new NotFoundException("CSV schema not found");
        }
        Long orgId = organizationContext.getCurrentOrganizationId();
        if (schema.getOrganization() == null || !orgId.equals(schema.getOrganization().id)) {
            throw new BadRequestException("CSV schema does not belong to current organization");
        }
        return schema;
    }

    private static void validateIbanFitsCurrency(String iban, String currency) {
        String ibanCurrency = IbanCurrencies.currencyOf(iban);
        if (!ibanCurrency.equals(currency)) {
            throw new BadRequestException("An account with a " + iban.substring(0, 2) + " IBAN is kept in "
                    + ibanCurrency + ", but the organization uses " + currency
                    + "; accounts in another currency are not supported yet");
        }
    }

    private void validateIban(String iban) {
        if (!IBAN_FORMAT.matcher(iban).matches()) {
            throw new BadRequestException("Invalid IBAN format");
        }
    }

    private static String normalizePaypalEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Strips the spaces; null for a missing or blank IBAN. */
    private String normalizeIban(String iban) {
        if (iban == null || iban.isBlank()) {
            return null;
        }
        return iban.replaceAll("\\s+", "").toUpperCase();
    }

    private void validateOpeningBalancePair(Object balance, Object date) {
        boolean balanceSet = balance != null;
        boolean dateSet = date != null;
        if (balanceSet != dateSet) {
            throw new BadRequestException("openingBalance and openingBalanceDate must be set together");
        }
    }
}
