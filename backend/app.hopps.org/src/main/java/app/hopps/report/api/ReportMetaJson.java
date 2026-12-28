package app.hopps.report.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.BadRequestException;

import java.util.Map;

/** The context a client sends with a report, kept as JSON text. */
@ApplicationScoped
public class ReportMetaJson {

    private final ObjectMapper mapper;

    public ReportMetaJson(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** @return the JSON text, or {@code null} when nothing was sent */
    public String of(Map<String, String> clientMeta) {
        if (clientMeta == null || clientMeta.isEmpty()) {
            return null;
        }
        try {
            return mapper.writeValueAsString(clientMeta);
        } catch (JsonProcessingException e) {
            throw new BadRequestException("clientMeta is not valid");
        }
    }
}
