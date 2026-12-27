package app.hopps.bankimport.api;

import app.hopps.bankimport.api.dto.BankImportResponse;
import app.hopps.bankimport.api.dto.CsvPreviewResponse;
import app.hopps.bankimport.api.dto.SchemaDetectionResult;
import app.hopps.bankimport.domain.BankAccount;
import app.hopps.bankimport.domain.BankImport;
import app.hopps.bankimport.domain.BankTransactionStatus;
import app.hopps.bankimport.repository.BankTransactionRepository;
import app.hopps.bankimport.service.BankAccountService;
import app.hopps.bankimport.service.BankImportRejectedException;
import app.hopps.bankimport.service.BankImportService;
import app.hopps.bankimport.service.CsvPreviewService;
import app.hopps.bankimport.service.SchemaDetectionService;
import app.hopps.member.domain.Permission;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import java.util.Arrays;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;

/**
 * Per-account import endpoints: preview a CSV file, queue an import, and inspect the import history. The cross-cutting
 * status/rollback endpoints live on {@link BankImportResource} under {@code /imports}.
 */
@Path("/bankaccounts/{accountId}/imports")
public class BankAccountImportResource {

    private static final Logger LOG = LoggerFactory.getLogger(BankAccountImportResource.class);

    @Inject
    BankImportService importService;

    @Inject
    BankTransactionRepository transactionRepository;

    @Inject
    CsvPreviewService csvPreviewService;

    @Inject
    BankAccountService bankAccountService;

    @Inject
    SchemaDetectionService schemaDetectionService;

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Path("/preview")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Preview an uploaded CSV", description = "Synchronously decodes the file, detects encoding and delimiter, and returns the first 20 raw lines plus header columns for the schema wizard. MT940 files and PayPal activity exports (fileType MT940 / PAYPAL) instead return their parsed movements: bookingDate, amount, currency, purpose, counterpartyName (and kind PAYMENT / FEE / TRANSFER for PayPal). Does not persist anything.")
    @APIResponse(responseCode = "200", description = "Preview generated", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = CsvPreviewResponse.class)))
    @APIResponse(responseCode = "400", description = "File missing or unreadable")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Bank account not found")
    public CsvPreviewResponse preview(
            @PathParam("accountId") @Parameter(description = "Bank account ID") Long accountId,
            @RestForm("file") FileUpload file) {
        if (file == null || file.fileName() == null || file.fileName().isBlank()) {
            throw new BadRequestException("File is required");
        }
        byte[] content;
        try {
            content = Files.readAllBytes(file.uploadedFile());
        } catch (IOException e) {
            throw new BadRequestException("Could not read uploaded file: " + e.getMessage());
        }
        LOG.info("CSV preview requested: account={}, size={}", accountId, file.size());
        BankAccount account = bankAccountService.get(accountId);
        return csvPreviewService.preview(content, account.getCurrency());
    }

    @POST
    @PermissionsAllowed(Permission.Names.EDIT_BOOKKEEPING)
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Queue a bank file import", description = "Uploads the file (CSV or MT940), archives it in S3, creates a BankImport job in QUEUED state and returns 202 Accepted. MT940 files and PayPal activity exports are auto-detected and require no schemaId; a PayPal export only goes into a PayPal account and a PayPal account only takes a PayPal export (409 WRONG_ACCOUNT_TYPE otherwise). The worker picks it up within a few seconds. Poll GET /imports/{id} for status.")
    @APIResponse(responseCode = "202", description = "Import queued", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = BankImportResponse.class)))
    @APIResponse(responseCode = "400", description = "File missing, schemaId missing, or duplicate file already queued")
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Account or schema not found")
    @APIResponse(responseCode = "409", description = "The file's amounts are in another currency than the account, or in several (code "
            + BankImportRejectedException.CURRENCY_MISMATCH
            + ", fields fileCurrencies, accountCurrency), or the file was already imported into another account (code "
            + BankImportRejectedException.FILE_ALREADY_IMPORTED + ", fields accountName, accountArchived), or a PayPal "
            + "export was dropped on a bank account or a bank file on a PayPal account (code "
            + BankImportRejectedException.WRONG_ACCOUNT_TYPE + ", field fileAccountType BANK / PAYPAL)")
    public Response createImport(
            @PathParam("accountId") @Parameter(description = "Bank account ID") Long accountId,
            @RestForm("file") FileUpload file,
            @QueryParam("schemaId") @Parameter(description = "ID of the BankCsvSchema to apply; omit for MT940 files") Long schemaId,
            @QueryParam("includePending") @DefaultValue("false") @Parameter(description = "Whether to import movements the bank has only announced (CSV rows marked \"Umsatz vorgemerkt\") instead of skipping them") boolean includePending) {
        if (file == null || file.fileName() == null || file.fileName().isBlank()) {
            throw new BadRequestException("File is required");
        }
        BankImport job = importService.enqueueImport(
                accountId,
                schemaId,
                file.fileName(),
                file.size(),
                file.contentType(),
                file.uploadedFile(),
                includePending);
        return Response.status(Response.Status.ACCEPTED)
                .entity(BankImportResponse.from(job))
                .build();
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/suggest-schema")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Auto-detect schema from CSV headers", description = "Compares the provided header column names against the org's existing schemas and built-in templates. Returns the best match above the confidence threshold, or type=NONE if nothing matched.")
    @APIResponse(responseCode = "200", description = "Detection result (type may be NONE)", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = SchemaDetectionResult.class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    public SchemaDetectionResult suggestSchema(
            @PathParam("accountId") @Parameter(description = "Bank account ID") Long accountId,
            @QueryParam("headers") @Parameter(description = "Comma-separated CSV header column names") String headers) {
        List<String> headerColumns = (headers == null || headers.isBlank())
                ? List.of()
                : Arrays.stream(headers.split(",", -1)).map(String::trim).toList();
        return schemaDetectionService.detect(headerColumns);
    }

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "List imports for a bank account", description = "Returns the import history of the given account, newest first.")
    @APIResponse(responseCode = "200", description = "Import history", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = BankImportResponse[].class)))
    @APIResponse(responseCode = "401", description = "User not logged in")
    @APIResponse(responseCode = "404", description = "Bank account not found")
    public List<BankImportResponse> listImports(
            @PathParam("accountId") @Parameter(description = "Bank account ID") Long accountId,
            @QueryParam("limit") @Parameter(description = "Maximum number of imports returned (newest first)") Integer limit) {
        List<BankImport> jobs = importService.listForAccount(accountId);
        if (limit != null && limit > 0 && jobs.size() > limit) {
            jobs = jobs.subList(0, limit);
        }
        List<Long> importIds = jobs.stream().map(BankImport::getId).toList();
        var statusCounts = transactionRepository.countStatusesByImports(importIds);
        var inUse = transactionRepository.findImportsInUse(importIds);
        return jobs.stream()
                .map(j -> BankImportResponse.from(j, statusCounts.getOrDefault(j.getId(), java.util.Map.of()),
                        inUse.contains(j.getId())))
                .toList();
    }
}
