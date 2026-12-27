package app.hopps.chatbot.hoppler.report.api;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.report.domain.ReportStatus;
import app.hopps.chatbot.hoppler.report.repository.ReportFilter;
import app.hopps.chatbot.hoppler.shared.api.DayParams;
import app.hopps.chatbot.hoppler.shared.domain.ReportType;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;

/** The filters the report list, the summary and the export share. */
public class AdminReportQuery {

    @QueryParam("type")
    @Parameter(description = "Only reports of this type")
    public ReportType type;

    @QueryParam("topic")
    @Parameter(description = "Only reports about this topic")
    public Topic topic;

    @QueryParam("status")
    @Parameter(description = "Only reports in this status")
    public ReportStatus status;

    @QueryParam("source")
    @Parameter(description = "Only reports sent from the app (LOGIN) or from the website (WEBSITE)")
    public ReportSource source;

    @QueryParam("org")
    @Parameter(description = "Part of the name of the Verein, case-insensitive")
    public String org;

    @QueryParam("q")
    @Parameter(description = "Part of the title or the description, case-insensitive")
    public String q;

    @QueryParam("from")
    @Parameter(description = "Only reports created on or after this day (UTC), like 2026-12-20")
    public String from;

    @QueryParam("to")
    @Parameter(description = "Only reports created on or before this day (UTC), like 2026-12-20")
    public String to;

    public ReportFilter toFilter() {
        return new ReportFilter(type, topic, status, source, org, q,
                DayParams.startOf("from", from), DayParams.endOf("to", to));
    }
}
