# Flow: action with confirmation

```mermaid
C4Dynamic
  title A change to data, confirmed by the user (Phase 2 and 3)

  Person(treasurer, "Treasurer", "Logged in")
  Container(spa, "SPA", "React", "Chat panel")
  Container_Boundary(chatbot, "Hoppler service") {
    Component(agent, "Agent loop", "LangChain4j", "")
    Component(guard, "Guardrails", "Java", "")
    Component(mcp, "MCP client", "LangChain4j MCP", "")
  }
  System_Ext(regioai, "RegioAI", "Language model")
  Container(org, "org service", "Quarkus", "MCP server, roles")

  Rel(treasurer, spa, "Asks to create a bommel")
  Rel(spa, agent, "Sends message with token", "JSON/HTTPS")
  Rel(agent, regioai, "Sends message and tools", "HTTPS")
  Rel(regioai, agent, "Returns tool call create_bommel")
  Rel(agent, guard, "Submits the write call")
  Rel(guard, spa, "Shows a confirmation card")
  Rel(treasurer, spa, "Confirms")
  Rel(spa, guard, "Sends confirmation", "JSON/HTTPS")
  Rel(guard, mcp, "Releases the call and logs it")
  Rel(mcp, org, "Calls create_bommel with user token", "MCP over HTTPS")
  Rel(org, mcp, "Checks role, creates bommel, returns result")
```

Two independent checks protect every write: the user confirms the concrete action, and org checks the user's role
exactly as for a request from the SPA. If the user declines, the call is dropped and the model is told so. If org
refuses, Hoppler reports that the user lacks the permission.
