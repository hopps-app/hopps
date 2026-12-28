package app.hopps.chatbot.org.client;

import app.hopps.chatbot.org.client.dto.OrgAttachment;
import app.hopps.chatbot.org.client.dto.OrgReportRequest;
import app.hopps.chatbot.org.client.dto.OrgReportSubmitted;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.annotation.ClientHeaderParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;
import org.jboss.resteasy.reactive.client.api.ClientMultipartForm;

import java.util.List;
import java.util.UUID;

/** org's internal reports API: stores the reports and screenshots Hoppler and the website forward. */
@Path("/internal/reports")
@RegisterRestClient(configKey = "org")
@ClientHeaderParam(name = "X-Hopps-Internal-Token", value = "${hopps.chatbot.org.internal-token}")
public interface OrgReportsClient {

    @POST
    @Consumes(MediaType.APPLICATION_JSON + ";charset=UTF-8")
    @Produces(MediaType.APPLICATION_JSON)
    OrgReportSubmitted submit(OrgReportRequest request);

    @POST
    @Path("/attachments")
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    OrgAttachment upload(ClientMultipartForm form);

    @GET
    @Path("/attachments")
    @Produces(MediaType.APPLICATION_JSON)
    List<UUID> listAttachments(@QueryParam("conversationId") UUID conversationId);

    @DELETE
    @Path("/attachments/{id}")
    void deleteAttachment(@PathParam("id") UUID id, @QueryParam("conversationId") UUID conversationId);
}
