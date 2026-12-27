<#ftl output_format="plainText">
<#assign firstName = (user.firstName)!"">
<#if firstName?has_content>${msg("hoppsGreetingName", firstName)}<#else>${msg("hoppsGreeting")}</#if>

${msg("hoppsVerifyEmailIntro")}

${msg("hoppsVerifyEmailButton")}: ${link}

${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}

${msg("hoppsVerifyEmailIgnore")}

--
${msg("hoppsFooterTagline")}
