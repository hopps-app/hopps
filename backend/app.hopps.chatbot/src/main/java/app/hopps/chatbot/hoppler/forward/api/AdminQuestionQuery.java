package app.hopps.chatbot.hoppler.forward.api;

import app.hopps.chatbot.hoppler.report.domain.ReportSource;
import app.hopps.chatbot.hoppler.forward.domain.QuestionStatus;
import app.hopps.chatbot.hoppler.forward.repository.QuestionFilter;
import app.hopps.chatbot.hoppler.shared.api.DayParams;
import app.hopps.chatbot.hoppler.shared.domain.Topic;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;

/** The filters the report list, the summary and the export share. */
public class AdminQuestionQuery {

    @QueryParam("topic")
    @Parameter(description = "Only reports about this topic")
    public Topic topic;

    @QueryParam("status")
    @Parameter(description = "Only reports in this status")
    public QuestionStatus status;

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

    public QuestionFilter toFilter() {
        return new QuestionFilter(topic, status, source, org, q,
                DayParams.startOf("from", from), DayParams.endOf("to", to));
    }
}
