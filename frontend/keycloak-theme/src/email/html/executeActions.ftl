<#--
  The email with a link to steps a person has to take for their account. hopps sends it as the invitation:
  a new account without a password, whose person picks one here (UPDATE_PASSWORD, with VERIFY_EMAIL).
  Other sets of steps, as an administrator can request them in Keycloak, get the neutral wording.
-->
<#outputformat "plainText">
<#assign requiredActionsText><#if requiredActions??><#list requiredActions><#items as reqActionItem>${msg("requiredAction.${reqActionItem}")}<#sep>, </#sep></#items></#list></#if></#assign>
</#outputformat>
<#assign setsPassword = requiredActions?? && requiredActions?seq_contains("UPDATE_PASSWORD")>
<#import "template.ftl" as layout>
<#if setsPassword>
<@layout.emailLayout preheader=msg("hoppsInvitationIntro")>
    <@layout.heading>${msg("hoppsInvitationTitle")}</@layout.heading>
    <@layout.greeting />
    <@layout.paragraph>${msg("hoppsInvitationIntro")}</@layout.paragraph>
    <@layout.button href=link>${msg("hoppsInvitationButton")}</@layout.button>
    <@layout.note>${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}</@layout.note>
    <@layout.note>${msg("hoppsInvitationIgnore")}</@layout.note>
    <@layout.linkFallback href=link />
</@layout.emailLayout>
<#else>
<@layout.emailLayout preheader=msg("hoppsActionsIntro", requiredActionsText)>
    <@layout.heading>${msg("hoppsActionsTitle")}</@layout.heading>
    <@layout.greeting />
    <@layout.paragraph>${msg("hoppsActionsIntro", requiredActionsText)}</@layout.paragraph>
    <@layout.button href=link>${msg("hoppsActionsButton")}</@layout.button>
    <@layout.note>${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}</@layout.note>
    <@layout.note>${msg("hoppsActionsIgnore")}</@layout.note>
    <@layout.linkFallback href=link />
</@layout.emailLayout>
</#if>
