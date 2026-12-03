package app.hopps.shared.bootstrap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Root configuration class for testdata YAML file. Maps directly to the YAML structure.
 */
public class TestdataConfig {

    private List<OrganizationData> organizations;
    private List<MemberData> members;
    private List<BommelData> bommels;
    private List<TransactionData> transactions;
    private List<DocumentData> documents;
    private List<BankAccountData> bankAccounts;
    private List<BankTransactionData> bankTransactions;
    private List<CategoryGroupData> categoryGroups;
    private List<VerbandData> verbaende;
    private List<VerbandCategoryGroupData> verbandCategoryGroups;
    private Map<String, Long> sequences;

    public List<OrganizationData> getOrganizations() {
        return organizations;
    }

    public void setOrganizations(List<OrganizationData> organizations) {
        this.organizations = organizations;
    }

    public List<MemberData> getMembers() {
        return members;
    }

    public void setMembers(List<MemberData> members) {
        this.members = members;
    }

    public List<BommelData> getBommels() {
        return bommels;
    }

    public void setBommels(List<BommelData> bommels) {
        this.bommels = bommels;
    }

    public List<TransactionData> getTransactions() {
        return transactions;
    }

    public void setTransactions(List<TransactionData> transactions) {
        this.transactions = transactions;
    }

    public List<DocumentData> getDocuments() {
        return documents;
    }

    public void setDocuments(List<DocumentData> documents) {
        this.documents = documents;
    }

    public List<BankAccountData> getBankAccounts() {
        return bankAccounts;
    }

    public void setBankAccounts(List<BankAccountData> bankAccounts) {
        this.bankAccounts = bankAccounts;
    }

    public List<BankTransactionData> getBankTransactions() {
        return bankTransactions;
    }

    public void setBankTransactions(List<BankTransactionData> bankTransactions) {
        this.bankTransactions = bankTransactions;
    }

    public List<CategoryGroupData> getCategoryGroups() {
        return categoryGroups;
    }

    public void setCategoryGroups(List<CategoryGroupData> categoryGroups) {
        this.categoryGroups = categoryGroups;
    }

    public List<VerbandData> getVerbaende() {
        return verbaende;
    }

    public void setVerbaende(List<VerbandData> verbaende) {
        this.verbaende = verbaende;
    }

    public List<VerbandCategoryGroupData> getVerbandCategoryGroups() {
        return verbandCategoryGroups;
    }

    public void setVerbandCategoryGroups(List<VerbandCategoryGroupData> verbandCategoryGroups) {
        this.verbandCategoryGroups = verbandCategoryGroups;
    }

    /**
     * Adds the entries of another configuration (e.g. the dev-only extras) to this one: lists are appended, sequence
     * values of {@code extra} win.
     */
    public void merge(TestdataConfig extra) {
        organizations = concat(organizations, extra.organizations);
        members = concat(members, extra.members);
        bommels = concat(bommels, extra.bommels);
        transactions = concat(transactions, extra.transactions);
        documents = concat(documents, extra.documents);
        bankAccounts = concat(bankAccounts, extra.bankAccounts);
        bankTransactions = concat(bankTransactions, extra.bankTransactions);
        categoryGroups = concat(categoryGroups, extra.categoryGroups);
        verbaende = concat(verbaende, extra.verbaende);
        verbandCategoryGroups = concat(verbandCategoryGroups, extra.verbandCategoryGroups);
        if (extra.sequences != null) {
            Map<String, Long> merged = new HashMap<>(sequences != null ? sequences : Map.of());
            merged.putAll(extra.sequences);
            sequences = merged;
        }
    }

    private static <T> List<T> concat(List<T> base, List<T> extra) {
        if (extra == null || extra.isEmpty()) {
            return base;
        }
        List<T> merged = new ArrayList<>(base != null ? base : List.of());
        merged.addAll(extra);
        return merged;
    }

    public Map<String, Long> getSequences() {
        return sequences;
    }

    public void setSequences(Map<String, Long> sequences) {
        this.sequences = sequences;
    }

    public static class OrganizationData {
        private Long id;
        private String slug;
        private String name;
        private String type;
        private String website;
        private AddressData address;
        private Long rootBommelId;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getSlug() {
            return slug;
        }

        public void setSlug(String slug) {
            this.slug = slug;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getWebsite() {
            return website;
        }

        public void setWebsite(String website) {
            this.website = website;
        }

        public AddressData getAddress() {
            return address;
        }

        public void setAddress(AddressData address) {
            this.address = address;
        }

        public Long getRootBommelId() {
            return rootBommelId;
        }

        public void setRootBommelId(Long rootBommelId) {
            this.rootBommelId = rootBommelId;
        }
    }

    /**
     * An association: the organizations that belong to it (their owners become admins, as in an organization that joins
     * an association) and the members appointed as its managers. Associations above others come first.
     */
    public static class VerbandData {
        private Long id;
        private String slug;
        private String name;
        private Long parentId;
        private List<Long> organizationIds;
        private List<Long> managerIds;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getSlug() {
            return slug;
        }

        public void setSlug(String slug) {
            this.slug = slug;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Long getParentId() {
            return parentId;
        }

        public void setParentId(Long parentId) {
            this.parentId = parentId;
        }

        public List<Long> getOrganizationIds() {
            return organizationIds;
        }

        public void setOrganizationIds(List<Long> organizationIds) {
            this.organizationIds = organizationIds;
        }

        public List<Long> getManagerIds() {
            return managerIds;
        }

        public void setManagerIds(List<Long> managerIds) {
            this.managerIds = managerIds;
        }
    }

    /**
     * A category group an association presets for every organization below it, with its top-level categories. Created
     * the way one of the association's managers would, so the organizations below get their copies.
     */
    public static class VerbandCategoryGroupData {
        private Long verbandId;
        private String name;
        private boolean required;
        private String extensionRule;
        private List<String> values;

        public Long getVerbandId() {
            return verbandId;
        }

        public void setVerbandId(Long verbandId) {
            this.verbandId = verbandId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public boolean isRequired() {
            return required;
        }

        public void setRequired(boolean required) {
            this.required = required;
        }

        public String getExtensionRule() {
            return extensionRule;
        }

        public void setExtensionRule(String extensionRule) {
            this.extensionRule = extensionRule;
        }

        public List<String> getValues() {
            return values;
        }

        public void setValues(List<String> values) {
            this.values = values;
        }
    }

    public static class AddressData {
        private String plz;
        private String city;
        private String street;
        private String number;
        private String additionalLine;

        public String getPlz() {
            return plz;
        }

        public void setPlz(String plz) {
            this.plz = plz;
        }

        public String getCity() {
            return city;
        }

        public void setCity(String city) {
            this.city = city;
        }

        public String getStreet() {
            return street;
        }

        public void setStreet(String street) {
            this.street = street;
        }

        public String getNumber() {
            return number;
        }

        public void setNumber(String number) {
            this.number = number;
        }

        public String getAdditionalLine() {
            return additionalLine;
        }

        public void setAdditionalLine(String additionalLine) {
            this.additionalLine = additionalLine;
        }
    }

    public static class MemberData {
        private Long id;
        private String email;
        private String keycloakId;
        private String firstName;
        private String lastName;
        private List<Long> organizationIds;
        /** Role in the organizations listed in {@link #organizationIds}: OWNER, ADMIN, TREASURER, VIEWER or AUDITOR. */
        private String role;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getKeycloakId() {
            return keycloakId;
        }

        public void setKeycloakId(String keycloakId) {
            this.keycloakId = keycloakId;
        }

        public String getFirstName() {
            return firstName;
        }

        public void setFirstName(String firstName) {
            this.firstName = firstName;
        }

        public String getLastName() {
            return lastName;
        }

        public void setLastName(String lastName) {
            this.lastName = lastName;
        }

        public List<Long> getOrganizationIds() {
            return organizationIds;
        }

        public void setOrganizationIds(List<Long> organizationIds) {
            this.organizationIds = organizationIds;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }
    }

    public static class BommelData {
        private Long id;
        private String name;
        private Long parentId;
        private String emoji;
        private Long responsibleMemberId;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Long getParentId() {
            return parentId;
        }

        public void setParentId(Long parentId) {
            this.parentId = parentId;
        }

        public String getEmoji() {
            return emoji;
        }

        public void setEmoji(String emoji) {
            this.emoji = emoji;
        }

        public Long getResponsibleMemberId() {
            return responsibleMemberId;
        }

        public void setResponsibleMemberId(Long responsibleMemberId) {
            this.responsibleMemberId = responsibleMemberId;
        }
    }

    public static class TransactionData {
        private Long id;
        private Long organizationId;
        private Long bommelId;
        private String name;
        private String total;
        private String currencyCode;
        private String transactionTime;
        private String status;
        private Boolean privatelyPaid;
        private String createdBy;
        private String senderName;
        // Category-group values by group id, e.g. {1: "Aufführung"}. Raw map: SnakeYAML reads the keys as Integer.
        private Map<?, ?> categoryValues;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getOrganizationId() {
            return organizationId;
        }

        public void setOrganizationId(Long organizationId) {
            this.organizationId = organizationId;
        }

        public Long getBommelId() {
            return bommelId;
        }

        public void setBommelId(Long bommelId) {
            this.bommelId = bommelId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getTotal() {
            return total;
        }

        public void setTotal(String total) {
            this.total = total;
        }

        public String getCurrencyCode() {
            return currencyCode;
        }

        public void setCurrencyCode(String currencyCode) {
            this.currencyCode = currencyCode;
        }

        public String getTransactionTime() {
            return transactionTime;
        }

        public void setTransactionTime(String transactionTime) {
            this.transactionTime = transactionTime;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public Boolean getPrivatelyPaid() {
            return privatelyPaid;
        }

        public void setPrivatelyPaid(Boolean privatelyPaid) {
            this.privatelyPaid = privatelyPaid;
        }

        public String getCreatedBy() {
            return createdBy;
        }

        public void setCreatedBy(String createdBy) {
            this.createdBy = createdBy;
        }

        public String getSenderName() {
            return senderName;
        }

        public void setSenderName(String senderName) {
            this.senderName = senderName;
        }

        public Map<?, ?> getCategoryValues() {
            return categoryValues;
        }

        public void setCategoryValues(Map<?, ?> categoryValues) {
            this.categoryValues = categoryValues;
        }
    }

    /**
     * A test receipt (Document). Optionally linked to an existing transaction via {@code transactionId} so it appears
     * in the receipts view and the receipt-review drawer. No file is stored in S3 — the file endpoint simply returns
     * 404 for these, which the UI handles gracefully (no preview). A split receipt lists its parts in
     * {@code transactionIds} instead.
     */
    public static class DocumentData {
        private Long id;
        private Long organizationId;
        private Long bommelId;
        private Long transactionId;
        private List<Long> transactionIds;
        private String name;
        private String total;
        private String currencyCode;
        private String transactionTime;
        private String fileName;
        private String fileContentType;
        private Long fileSize;
        private String documentStatus;
        private String analysisStatus;
        private String direction;
        private String extractionSource;
        private String uploadedBy;
        private Long monthsAgo;
        private String senderName;
        private Boolean privatelyPaid;

        public String getSenderName() {
            return senderName;
        }

        public void setSenderName(String senderName) {
            this.senderName = senderName;
        }

        public Boolean getPrivatelyPaid() {
            return privatelyPaid;
        }

        public void setPrivatelyPaid(Boolean privatelyPaid) {
            this.privatelyPaid = privatelyPaid;
        }

        public Long getMonthsAgo() {
            return monthsAgo;
        }

        public void setMonthsAgo(Long monthsAgo) {
            this.monthsAgo = monthsAgo;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getOrganizationId() {
            return organizationId;
        }

        public void setOrganizationId(Long organizationId) {
            this.organizationId = organizationId;
        }

        public Long getBommelId() {
            return bommelId;
        }

        public void setBommelId(Long bommelId) {
            this.bommelId = bommelId;
        }

        public Long getTransactionId() {
            return transactionId;
        }

        public void setTransactionId(Long transactionId) {
            this.transactionId = transactionId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getTotal() {
            return total;
        }

        public void setTotal(String total) {
            this.total = total;
        }

        public String getCurrencyCode() {
            return currencyCode;
        }

        public void setCurrencyCode(String currencyCode) {
            this.currencyCode = currencyCode;
        }

        public String getTransactionTime() {
            return transactionTime;
        }

        public void setTransactionTime(String transactionTime) {
            this.transactionTime = transactionTime;
        }

        public String getFileName() {
            return fileName;
        }

        public void setFileName(String fileName) {
            this.fileName = fileName;
        }

        public String getFileContentType() {
            return fileContentType;
        }

        public void setFileContentType(String fileContentType) {
            this.fileContentType = fileContentType;
        }

        public Long getFileSize() {
            return fileSize;
        }

        public void setFileSize(Long fileSize) {
            this.fileSize = fileSize;
        }

        public String getDocumentStatus() {
            return documentStatus;
        }

        public void setDocumentStatus(String documentStatus) {
            this.documentStatus = documentStatus;
        }

        public String getAnalysisStatus() {
            return analysisStatus;
        }

        public void setAnalysisStatus(String analysisStatus) {
            this.analysisStatus = analysisStatus;
        }

        public String getDirection() {
            return direction;
        }

        public void setDirection(String direction) {
            this.direction = direction;
        }

        public String getExtractionSource() {
            return extractionSource;
        }

        public void setExtractionSource(String extractionSource) {
            this.extractionSource = extractionSource;
        }

        public String getUploadedBy() {
            return uploadedBy;
        }

        public void setUploadedBy(String uploadedBy) {
            this.uploadedBy = uploadedBy;
        }

        public List<Long> getTransactionIds() {
            return transactionIds;
        }

        public void setTransactionIds(List<Long> transactionIds) {
            this.transactionIds = transactionIds;
        }
    }

    /**
     * A test bank account. A single seed {@link app.hopps.bankimport.domain.BankImport} is created per account by the
     * loader so bank transactions (which require an import FK) can reference it.
     */
    public static class BankAccountData {
        private Long id;
        private Long organizationId;
        private Long bommelId;
        private String name;
        private String iban;
        private String bic;
        private String bankName;
        private String accountHolder;
        private String currency;
        private String openingBalance;
        private String openingBalanceDate;
        private String description;
        private String color;
        private String createdBy;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getOrganizationId() {
            return organizationId;
        }

        public void setOrganizationId(Long organizationId) {
            this.organizationId = organizationId;
        }

        public Long getBommelId() {
            return bommelId;
        }

        public void setBommelId(Long bommelId) {
            this.bommelId = bommelId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getIban() {
            return iban;
        }

        public void setIban(String iban) {
            this.iban = iban;
        }

        public String getBic() {
            return bic;
        }

        public void setBic(String bic) {
            this.bic = bic;
        }

        public String getBankName() {
            return bankName;
        }

        public void setBankName(String bankName) {
            this.bankName = bankName;
        }

        public String getAccountHolder() {
            return accountHolder;
        }

        public void setAccountHolder(String accountHolder) {
            this.accountHolder = accountHolder;
        }

        public String getCurrency() {
            return currency;
        }

        public void setCurrency(String currency) {
            this.currency = currency;
        }

        public String getOpeningBalance() {
            return openingBalance;
        }

        public void setOpeningBalance(String openingBalance) {
            this.openingBalance = openingBalance;
        }

        public String getOpeningBalanceDate() {
            return openingBalanceDate;
        }

        public void setOpeningBalanceDate(String openingBalanceDate) {
            this.openingBalanceDate = openingBalanceDate;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getColor() {
            return color;
        }

        public void setColor(String color) {
            this.color = color;
        }

        public String getCreatedBy() {
            return createdBy;
        }

        public void setCreatedBy(String createdBy) {
            this.createdBy = createdBy;
        }
    }

    /** A test bank transaction. Negative amount = outgoing (expense), positive = incoming (income). */
    public static class BankTransactionData {
        private Long id;
        private Long bankAccountId;
        private String bookingDate;
        private String valueDate;
        private String amount;
        private String currency;
        private String purpose;
        private String counterpartyName;
        private String counterpartyIban;
        private String transactionType;
        private String status;
        private String matchedAmount;
        // Allocations to bookkeeping transactions; when present, status and matchedAmount are derived from them.
        private List<MatchData> matches;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getBankAccountId() {
            return bankAccountId;
        }

        public void setBankAccountId(Long bankAccountId) {
            this.bankAccountId = bankAccountId;
        }

        public String getBookingDate() {
            return bookingDate;
        }

        public void setBookingDate(String bookingDate) {
            this.bookingDate = bookingDate;
        }

        public String getValueDate() {
            return valueDate;
        }

        public void setValueDate(String valueDate) {
            this.valueDate = valueDate;
        }

        public String getAmount() {
            return amount;
        }

        public void setAmount(String amount) {
            this.amount = amount;
        }

        public String getCurrency() {
            return currency;
        }

        public void setCurrency(String currency) {
            this.currency = currency;
        }

        public String getPurpose() {
            return purpose;
        }

        public void setPurpose(String purpose) {
            this.purpose = purpose;
        }

        public String getCounterpartyName() {
            return counterpartyName;
        }

        public void setCounterpartyName(String counterpartyName) {
            this.counterpartyName = counterpartyName;
        }

        public String getCounterpartyIban() {
            return counterpartyIban;
        }

        public void setCounterpartyIban(String counterpartyIban) {
            this.counterpartyIban = counterpartyIban;
        }

        public String getTransactionType() {
            return transactionType;
        }

        public void setTransactionType(String transactionType) {
            this.transactionType = transactionType;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }

        public String getMatchedAmount() {
            return matchedAmount;
        }

        public void setMatchedAmount(String matchedAmount) {
            this.matchedAmount = matchedAmount;
        }

        public List<MatchData> getMatches() {
            return matches;
        }

        public void setMatches(List<MatchData> matches) {
            this.matches = matches;
        }
    }

    /** Allocation of (part of) a bank transaction to a bookkeeping transaction. Amount is positive. */
    public static class MatchData {
        private Long transactionId;
        private String amount;

        public Long getTransactionId() {
            return transactionId;
        }

        public void setTransactionId(Long transactionId) {
            this.transactionId = transactionId;
        }

        public String getAmount() {
            return amount;
        }

        public void setAmount(String amount) {
            this.amount = amount;
        }
    }

    /**
     * A category group of an organization with its allowed values and the bommels it is assigned to. It applies to an
     * assigned bommel and all of its descendants; without bommels it applies to none.
     */
    public static class CategoryGroupData {
        private Long id;
        private Long organizationId;
        private String name;
        private boolean required;
        private List<Long> bommelIds;
        private List<String> values;

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getOrganizationId() {
            return organizationId;
        }

        public void setOrganizationId(Long organizationId) {
            this.organizationId = organizationId;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public boolean isRequired() {
            return required;
        }

        public void setRequired(boolean required) {
            this.required = required;
        }

        public List<Long> getBommelIds() {
            return bommelIds;
        }

        public void setBommelIds(List<Long> bommelIds) {
            this.bommelIds = bommelIds;
        }

        public List<String> getValues() {
            return values;
        }

        public void setValues(List<String> values) {
            this.values = values;
        }
    }
}
