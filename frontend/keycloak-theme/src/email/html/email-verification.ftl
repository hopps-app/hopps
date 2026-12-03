<#-- Sent to confirm that an email address belongs to the person who entered it. -->
<#import "template.ftl" as layout>
<@layout.emailLayout preheader=msg("hoppsVerifyEmailIntro")>
    <@layout.heading>${msg("hoppsVerifyEmailTitle")}</@layout.heading>
    <@layout.greeting />
    <@layout.paragraph>${msg("hoppsVerifyEmailIntro")}</@layout.paragraph>
    <@layout.button href=link>${msg("hoppsVerifyEmailButton")}</@layout.button>
    <@layout.note>${msg("hoppsLinkExpires", linkExpirationFormatter(linkExpiration))}</@layout.note>
    <@layout.note>${msg("hoppsVerifyEmailIgnore")}</@layout.note>
    <@layout.linkFallback href=link />
</@layout.emailLayout>
