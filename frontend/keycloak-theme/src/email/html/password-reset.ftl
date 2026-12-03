<#-- Sent when someone asks for a new password on the login page ("Passwort vergessen"). -->
<#import "template.ftl" as layout>
<@layout.emailLayout preheader=msg("hoppsPasswordResetIntro")>
    <@layout.heading>${msg("hoppsPasswordResetTitle")}</@layout.heading>
    <@layout.greeting />
    <@layout.paragraph>${msg("hoppsPasswordResetIntro")}</@layout.paragraph>
    <@layout.button href=link>${msg("hoppsPasswordResetButton")}</@layout.button>
    <@layout.note>${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}</@layout.note>
    <@layout.note>${msg("hoppsPasswordResetIgnore")}</@layout.note>
    <@layout.linkFallback href=link />
</@layout.emailLayout>
