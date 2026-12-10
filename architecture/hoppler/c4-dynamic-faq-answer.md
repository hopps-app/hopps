# Flow: question answered from the FAQ

```mermaid
C4Dynamic
  title A question that matches a FAQ entry

  Person(treasurer, "Treasurer", "Logged in")
  Container(spa, "SPA", "React", "Chat panel")
  Container_Boundary(chatbot, "Hoppler service") {
    Component(web, "Web channel", "JAX-RS, OIDC", "")
    Component(agent, "Agent loop", "LangChain4j", "")
    Component(local, "answer_faq", "Java", "Reads faq.yaml")
  }
  System_Ext(regioai, "RegioAI", "Language model")

  Rel(treasurer, spa, "Asks: What are category groups?")
  Rel(spa, web, "Sends message with token", "JSON/HTTPS")
  Rel(web, agent, "Starts a turn")
  Rel(agent, regioai, "Sends message and tool list", "HTTPS")
  Rel(regioai, agent, "Returns tool call answer_faq(category-groups)")
  Rel(agent, local, "Executes the tool call")
  Rel(local, web, "Returns the FAQ text verbatim")
  Rel(web, spa, "Sends the answer", "JSON/HTTPS")
```

The model only chooses the FAQ id. The answer text goes from `faq.yaml` to the user without passing through the model
again, so it cannot be changed or embellished ([0004](decisions/0004-faq-answers-verbatim.md)). If no FAQ matches, the
model calls `explain` instead, or answers that it does not know.
