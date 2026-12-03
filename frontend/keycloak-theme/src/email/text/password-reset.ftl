<#ftl output_format="plainText">
<#assign firstName = (user.firstName)!"">
<#if firstName?has_content>${msg("hoppsGreetingName", firstName)}<#else>${msg("hoppsGreeting")}</#if>

${msg("hoppsPasswordResetIntro")}

${msg("hoppsPasswordResetButton")}: ${link}

${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}

${msg("hoppsPasswordResetIgnore")}

--
${msg("hoppsFooterTagline")}
