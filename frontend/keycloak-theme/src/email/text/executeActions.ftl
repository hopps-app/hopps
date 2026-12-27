<#ftl output_format="plainText">
<#assign requiredActionsText><#if requiredActions??><#list requiredActions><#items as reqActionItem>${msg("requiredAction.${reqActionItem}")}<#sep>, </#items></#list><#else></#if></#assign>
<#assign setsPassword = requiredActions?? && requiredActions?seq_contains("UPDATE_PASSWORD")>
<#assign firstName = (user.firstName)!"">
<#if firstName?has_content>${msg("hoppsGreetingName", firstName)}<#else>${msg("hoppsGreeting")}</#if>

<#if setsPassword>
${msg("hoppsInvitationIntro")}

${msg("hoppsInvitationButton")}: ${link}

${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}

${msg("hoppsInvitationIgnore")}
<#else>
${msg("hoppsActionsIntro", requiredActionsText)}

${msg("hoppsActionsButton")}: ${link}

${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}

${msg("hoppsActionsIgnore")}
</#if>

--
${msg("hoppsFooterTagline")}
