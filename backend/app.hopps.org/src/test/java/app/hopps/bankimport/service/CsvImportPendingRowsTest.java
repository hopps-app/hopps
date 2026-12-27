package app.hopps.bankimport.service;

import app.hopps.bankimport.api.dto.BankCsvColumnMappingDto;
import app.hopps.bankimport.api.dto.BankCsvSchemaTemplateResponse;
import app.hopps.bankimport.api.dto.CsvPreviewResponse;
import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankCsvColumnMapping;
import app.hopps.bankimport.domain.BankCsvSchema;
import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.BankImportStatus;
import app.hopps.bankimport.domain.BankTransaction;
import app.hopps.bommel.repository.BommelRepository;
import app.hopps.organization.domain.Organization;
import app.hopps.organization.repository.OrganizationRepository;
import app.hopps.shared.bootstrap.TestdataBootstrapper;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * A Sparkasse export also lists movements the bank has only announced ("Umsatz vorgemerkt" in the Info column). They
 * are skipped and counted, so a movement does not come in twice when the bank books it under another date.
 */
@QuarkusTest
class CsvImportPendingRowsTest {

    private static final String HEADER = "Auftragskonto;Buchungstag;Valutadatum;Buchungstext;Verwendungszweck;"
            + "Beguenstigter/Zahlungspflichtiger;Kontonummer;BLZ;Betrag;Waehrung;Info\n";

    @Inject
    Flyway flyway;

    @Inject
    TestdataBootstrapper testdataBootstrapper;

    @Inject
    OrganizationRepository organizationRepository;

    @Inject
    BommelRepository bommelRepository;

    @Inject
    SystemTemplateService templates;

    @Inject
    CsvImportService importService;

    @Inject
    EntityManager em;

    @InjectMock
    ImportFileStorageService fileStorage;

    private Long accountId;
    private Long schemaId;

    @BeforeEach
    void setup() {
        flyway.clean();
        flyway.migrate();
        testdataBootstrapper.loadTestdata();
        QuarkusTransaction.requiringNew().run(this::seedAccountAndSchema);
    }

    @Test
    void skipsAndCountsPendingRows() {
        BankImport job = runImport("first.csv",
                row("10.12.26", "Miete", "-500,00", "Umsatz gebucht"),
                row("11.12.26", "Strom", "-80,00", "Umsatz vorgemerkt"));

        assertEquals(BankImportStatus.COMPLETED, job.getStatus());
        assertEquals(2, job.getTotalRows());
        assertEquals(1, job.getImportedRows());
        assertEquals(1, job.getPendingRows());
        assertEquals(0, job.getDuplicateRows());
        assertEquals(0, job.getErrorRows());
        assertEquals(List.of("Miete"), purposes());
    }

    @Test
    void importsTheMovementOnceItIsBookedUnderAnotherDate() {
        runImport("first.csv", row("11.12.26", "Strom", "-80,00", "Umsatz vorgemerkt"));
        BankImport second = runImport("second.csv", row("15.12.26", "Strom", "-80,00", "Umsatz gebucht"));

        assertEquals(1, second.getImportedRows());
        assertEquals(0, second.getPendingRows());
        List<BankTransaction> imported = BankTransaction.list("bankAccount.id", accountId);
        assertEquals(1, imported.size());
        assertEquals(LocalDate.of(2026, 12, 15), imported.getFirst().getBookingDate());
    }

    @Test
    void importsPendingRowsOnRequest() {
        BankImport job = runImport("first.csv", true,
                row("10.12.26", "Miete", "-500,00", "Umsatz gebucht"),
                row("11.12.26", "Strom", "-80,00", "Umsatz vorgemerkt"));

        assertEquals(2, job.getImportedRows());
        assertEquals(0, job.getPendingRows());
        assertEquals(2, purposes().size());
    }

    @Test
    void skipsAndCountsRowsOfZero() {
        BankImport job = runImport("first.csv",
                row("10.12.26", "Miete", "-500,00", "Umsatz gebucht"),
                row("11.12.26", "Abrechnung 30.11.2026", "0,00", "Umsatz gebucht"),
                row("12.12.26", "Entgelt", "-0,01", "Umsatz gebucht"));

        assertEquals(BankImportStatus.COMPLETED, job.getStatus());
        assertEquals(2, job.getImportedRows());
        assertEquals(1, job.getZeroRows());
        assertEquals(0, job.getPendingRows());
        assertEquals(0, job.getErrorRows());
        assertEquals(Set.of("Miete", "Entgelt"), Set.copyOf(purposes()));
    }

    @Test
    void previewCountsRowsOfZeroPerColumn() {
        String file = HEADER + row("10.12.26", "Miete", "-500,00", "Umsatz gebucht")
                + row("11.12.26", "Abrechnung", "0,00", "Umsatz gebucht")
                + row("12.12.26", "Vorgemerkt", "0,00", "Umsatz vorgemerkt");

        List<Integer> zeroRows = new CsvPreviewService().preview(file.getBytes(Charset.forName("windows-1252")))
                .zeroRowsByColumn();

        // Betrag is column 8; the pending row counts as pending only.
        assertEquals(List.of(0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0), zeroRows);
    }

    @Test
    void previewCountsPendingRowsOfTheWholeFile() {
        // More rows than the preview's sample shows, with the pending one last.
        String file = HEADER + row("10.12.26", "Miete", "-500,00", "Umsatz gebucht").repeat(30)
                + row("11.12.26", "Strom", "-80,00", "Umsatz vorgemerkt");

        CsvPreviewResponse preview = new CsvPreviewService().preview(file.getBytes(Charset.forName("windows-1252")));

        assertEquals(1, preview.pendingRows());
        // Header, 30 booked rows and the pending one.
        assertEquals(32, preview.totalLines());
        assertEquals(32, preview.sampleRows().size());
    }

    @Test
    void onlyACellHoldingJustTheMarkerIsPending() {
        assertTrue(CsvImportService.isPending(List.of("Strom", " Umsatz vorgemerkt ")));
        assertTrue(CsvImportService.isPending(List.of("Strom", "UMSATZ VORGEMERKT")));
        assertFalse(CsvImportService.isPending(List.of("Strom", "Umsatz gebucht")));
        assertFalse(CsvImportService.isPending(List.of("Termin ist als Umsatz vorgemerkt, danke", "Umsatz gebucht")));
        assertFalse(CsvImportService.isPending(List.of()));
    }

    private static String row(String date, String purpose, String amount, String info) {
        return String.join(";", "DE89370400440532013000", date, date, "LASTSCHRIFT", "SVWZ+" + purpose,
                "Testfirma GmbH", "DE21500105171234567890", "TESTDEFFXXX", amount, "EUR", info) + "\n";
    }

    private List<String> purposes() {
        return BankTransaction.<BankTransaction> list("bankAccount.id", accountId)
                .stream()
                .map(BankTransaction::getPurpose)
                .toList();
    }

    private BankImport runImport(String fileName, String... rows) {
        return runImport(fileName, false, rows);
    }

    private BankImport runImport(String fileName, boolean includePending, String... rows) {
        when(fileStorage.readImportFile(fileName))
                .thenReturn((HEADER + String.join("", rows)).getBytes(Charset.forName("windows-1252")));
        Long id = QuarkusTransaction.requiringNew().call(() -> {
            BankImport job = new BankImport();
            job.setOrganization(em.getReference(Organization.class, 4L));
            job.setBankAccount(em.find(BankAccount.class, accountId));
            job.setSchema(em.find(BankCsvSchema.class, schemaId));
            job.setFileName(fileName);
            job.setFileSha256("test-" + fileName);
            job.setS3FileKey(fileName);
            job.setIncludePending(includePending);
            job.setImportedBy("alice@example.test");
            // Not QUEUED, so the background worker leaves it alone.
            job.setStatus(BankImportStatus.PROCESSING);
            em.persist(job);
            return job.getId();
        });
        importService.runImport(id);
        return QuarkusTransaction.requiringNew().call(() -> BankImport.<BankImport> findById(id));
    }

    private void seedAccountAndSchema() {
        Organization org = organizationRepository.findById(4L);

        BankAccount account = new BankAccount();
        account.setOrganization(org);
        account.setBommel(bommelRepository.findById(23L));
        account.setName("Pending Account");
        account.setIban("DE89370400440532013000");
        account.setCreatedBy("alice@example.test");
        em.persist(account);
        accountId = account.getId();

        BankCsvSchemaTemplateResponse template = templates.requireById("sparkasse-mt940");
        BankCsvSchema schema = new BankCsvSchema();
        schema.setOrganization(org);
        schema.setName(template.name());
        schema.setEncoding(template.encoding());
        schema.setDateFormat(template.dateFormat());
        schema.setAmountStrategy(template.amountStrategy());
        schema.setCreatedBy("alice@example.test");
        for (BankCsvColumnMappingDto dto : template.columnMappings()) {
            BankCsvColumnMapping mapping = new BankCsvColumnMapping();
            mapping.setSchema(schema);
            mapping.setTargetField(dto.targetField());
            mapping.setSourceColumnIndex(dto.sourceColumnIndex());
            mapping.setTransform(dto.transform());
            schema.getColumnMappings().add(mapping);
        }
        em.persist(schema);
        schemaId = schema.getId();
    }
}
