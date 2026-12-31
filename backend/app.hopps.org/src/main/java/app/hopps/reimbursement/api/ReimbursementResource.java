package app.hopps.reimbursement.api;

import app.hopps.document.domain.Document;
import app.hopps.document.repository.DocumentRepository;
import app.hopps.member.domain.Member;
import app.hopps.member.domain.Permission;
import app.hopps.reimbursement.api.dto.ReimburseRequest;
import app.hopps.reimbursement.api.dto.ReimbursementPayeeRequest;
import app.hopps.reimbursement.api.dto.ReimbursementResponse;
import app.hopps.reimbursement.api.dto.RejectReimbursementRequest;
import app.hopps.reimbursement.domain.ReimbursementStatus;
import app.hopps.reimbursement.service.ReimbursementService;
import app.hopps.shared.security.OrganizationContext;
import io.quarkus.security.PermissionsAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;

import java.util.List;

/**
 * Reimbursements of receipts someone paid out of their own pocket (Auslagen). Every member sees them; deciding needs
 * the books or responsibility for the receipt's bommel or one above it, checked per reimbursement (see
 * {@link ReimbursementService#canDecide}).
 */
@Path("/reimbursements")
@Produces(MediaType.APPLICATION_JSON)
public class ReimbursementResource {

    @Inject
    ReimbursementService reimbursementService;

    @Inject
    DocumentRepository documentRepository;

    @Inject
    OrganizationContext organizationContext;

    @GET
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Transactional
    @Operation(operationId = "listReimbursements", summary = "List reimbursements", description = "Returns the receipts of the current organization that are reimbursed through hopps, newest first. IBAN and e-mail address of the payee are only included where the current member may decide.")
    @APIResponse(responseCode = "200", description = "Reimbursements", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReimbursementResponse[].class)))
    @APIResponse(responseCode = "401", description = "Not authenticated")
    @APIResponse(responseCode = "403", description = "Not a member of the organization")
    public List<ReimbursementResponse> listReimbursements(
            @QueryParam("status") @Parameter(description = "Only reimbursements with this status") ReimbursementStatus status) {
        Member member = organizationContext.getCurrentMember();
        return reimbursementService.list(organizationContext.getCurrentOrganization(), status)
                .stream()
                .map(document -> ReimbursementResponse.from(document, reimbursementService.canDecide(member, document)))
                .toList();
    }

    @PUT
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{documentId}/payee")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @Operation(operationId = "updateReimbursementPayee", summary = "Change the payee of a reimbursement", description = "Sets name, IBAN and e-mail address of the person who gets the money back. Only while the reimbursement is open.")
    @APIResponse(responseCode = "200", description = "Payee changed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReimbursementResponse.class)))
    @APIResponse(responseCode = "400", description = "Invalid IBAN or e-mail address, or a field is too long")
    @APIResponse(responseCode = "401", description = "Not authenticated")
    @APIResponse(responseCode = "403", description = "Neither keeps the books nor is responsible for the receipt's bommel")
    @APIResponse(responseCode = "404", description = "No reimbursement for this receipt")
    @APIResponse(responseCode = "409", description = "The reimbursement is not open")
    public ReimbursementResponse updateReimbursementPayee(
            @PathParam("documentId") @Parameter(description = "The receipt (document) ID") Long documentId,
            ReimbursementPayeeRequest request) {
        Document document = findReimbursement(documentId);
        ReimbursementService.Payee payee = request == null
                ? new ReimbursementService.Payee(null, null, null)
                : new ReimbursementService.Payee(request.payeeName(), request.iban(), request.email());
        reimbursementService.updatePayee(document, payee, currentMember());
        return response(document);
    }

    @POST
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{documentId}/reimburse")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @Operation(operationId = "reimburse", summary = "Mark a reimbursement as paid back", description = "Marks an open reimbursement as paid back on the given day and tells the payee by mail, if they left an address.")
    @APIResponse(responseCode = "200", description = "Reimbursed", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReimbursementResponse.class)))
    @APIResponse(responseCode = "400", description = "The day is in the future")
    @APIResponse(responseCode = "401", description = "Not authenticated")
    @APIResponse(responseCode = "403", description = "Neither keeps the books nor is responsible for the receipt's bommel")
    @APIResponse(responseCode = "404", description = "No reimbursement for this receipt")
    @APIResponse(responseCode = "409", description = "The reimbursement is not open")
    public ReimbursementResponse reimburse(
            @PathParam("documentId") @Parameter(description = "The receipt (document) ID") Long documentId,
            ReimburseRequest request) {
        Document document = findReimbursement(documentId);
        reimbursementService.reimburse(document, request == null ? null : request.reimbursedOn(), currentMember());
        return response(document);
    }

    @POST
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{documentId}/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    @Transactional
    @Operation(operationId = "rejectReimbursement", summary = "Reject a reimbursement", description = "Rejects an open reimbursement with a reason and tells the payee by mail, if they left an address.")
    @APIResponse(responseCode = "200", description = "Rejected", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReimbursementResponse.class)))
    @APIResponse(responseCode = "400", description = "Reason missing or too long")
    @APIResponse(responseCode = "401", description = "Not authenticated")
    @APIResponse(responseCode = "403", description = "Neither keeps the books nor is responsible for the receipt's bommel")
    @APIResponse(responseCode = "404", description = "No reimbursement for this receipt")
    @APIResponse(responseCode = "409", description = "The reimbursement is not open")
    public ReimbursementResponse rejectReimbursement(
            @PathParam("documentId") @Parameter(description = "The receipt (document) ID") Long documentId,
            RejectReimbursementRequest request) {
        Document document = findReimbursement(documentId);
        reimbursementService.reject(document, request == null ? null : request.reason(), currentMember());
        return response(document);
    }

    @POST
    @PermissionsAllowed(Permission.Names.VIEW_BOOKKEEPING)
    @Path("/{documentId}/reopen")
    @Transactional
    @Operation(operationId = "reopenReimbursement", summary = "Reopen a reimbursement", description = "Takes back the decision on a reimbursement; it is open again. Nobody is told.")
    @APIResponse(responseCode = "200", description = "Open again", content = @Content(mediaType = MediaType.APPLICATION_JSON, schema = @Schema(implementation = ReimbursementResponse.class)))
    @APIResponse(responseCode = "401", description = "Not authenticated")
    @APIResponse(responseCode = "403", description = "Neither keeps the books nor is responsible for the receipt's bommel")
    @APIResponse(responseCode = "404", description = "No reimbursement for this receipt")
    public ReimbursementResponse reopenReimbursement(
            @PathParam("documentId") @Parameter(description = "The receipt (document) ID") Long documentId) {
        Document document = findReimbursement(documentId);
        reimbursementService.reopen(document, currentMember());
        return response(document);
    }

    private Document findReimbursement(Long documentId) {
        Document document = documentRepository.findByIdScoped(documentId);
        if (document == null || document.getReimbursement().getStatus() == null) {
            throw new NotFoundException("Reimbursement not found");
        }
        return document;
    }

    private Member currentMember() {
        return organizationContext.getCurrentMember();
    }

    private ReimbursementResponse response(Document document) {
        return ReimbursementResponse.from(document, reimbursementService.canDecide(currentMember(), document));
    }
}
