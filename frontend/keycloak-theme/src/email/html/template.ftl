<#--
  The frame of every HTML email: hopps logo, a white card on a light purple page, a short footer.
  Built with tables and inline styles, as mail clients ignore most of a stylesheet. No web fonts and nothing
  loaded from third parties; the logo comes from this Keycloak and shows its alt text where images are blocked.

  Templates of this theme build their content with the macros below. Templates inherited from Keycloak's base
  theme only nest their sanitized <p> and <a> elements, which the <style> block covers where it is supported.
-->
<#macro emailLayout preheader="">
<!DOCTYPE html>
<html lang="${locale.language}" dir="${(ltr!true)?then('ltr','rtl')}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <meta name="color-scheme" content="light">
    <meta name="supported-color-schemes" content="light">
    <style>
        body { margin: 0; padding: 0; background-color: #F4EEF9; }
        .hopps-content p { margin: 0 0 16px 0; font-size: 16px; line-height: 24px; color: #3A3A42; }
        .hopps-content a { color: #7E3FB4; font-weight: 600; }
        @media only screen and (max-width: 620px) {
            .hopps-card { padding: 28px 22px !important; }
            .hopps-page { padding: 24px 12px !important; }
        }
    </style>
</head>
<body style="margin:0;padding:0;background-color:#F4EEF9;">
    <#if preheader?has_content>
    <div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;">${preheader}</div>
    </#if>
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#F4EEF9;">
        <tr>
            <td class="hopps-page" align="center" style="padding:40px 16px;">
                <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:560px;">
                    <tr>
                        <td align="left" style="padding:0 8px 24px 8px;">
                            <#if url??>
                            <img src="${url.resourcesUrl}/img/hopps-logo.png" width="121" height="32" alt="hopps"
                                 style="display:block;border:0;outline:none;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:26px;font-weight:800;color:#9955CC;">
                            <#else>
                            <span style="font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:26px;font-weight:800;color:#9955CC;">hopps</span>
                            </#if>
                        </td>
                    </tr>
                    <tr>
                        <td class="hopps-card hopps-content" style="background-color:#FFFFFF;border-radius:20px;padding:36px 36px 28px 36px;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:16px;line-height:24px;color:#3A3A42;">
                            <#nested>
                        </td>
                    </tr>
                    <tr>
                        <td align="left" style="padding:20px 8px 0 8px;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:13px;line-height:19px;color:#7A7388;">
                            ${msg("hoppsFooterTagline")}<br>
                            ${msg("hoppsFooterAutomatic")}
                        </td>
                    </tr>
                </table>
            </td>
        </tr>
    </table>
</body>
</html>
</#macro>

<#-- The headline of an email. -->
<#macro heading>
<h1 style="margin:0 0 18px 0;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:24px;line-height:30px;font-weight:800;color:#1B1B1F;"><#nested></h1>
</#macro>

<#-- A paragraph of running text. -->
<#macro paragraph>
<p style="margin:0 0 16px 0;font-size:16px;line-height:24px;color:#3A3A42;"><#nested></p>
</#macro>

<#-- The one action of an email, as a button that also works where rounded corners and backgrounds are limited. -->
<#macro button href>
<table role="presentation" cellpadding="0" cellspacing="0" border="0" style="margin:26px 0 26px 0;">
    <tr>
        <td align="center" bgcolor="#7E3FB4" style="border-radius:12px;background-color:#7E3FB4;">
            <a href="${href}" target="_blank"
               style="display:inline-block;padding:14px 28px;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:16px;line-height:20px;font-weight:700;color:#FFFFFF;text-decoration:none;border-radius:12px;"><#nested></a>
        </td>
    </tr>
</table>
</#macro>

<#-- Quiet text below the action: how long the link works, what to do when the email was not expected. -->
<#macro note>
<p style="margin:0 0 10px 0;font-size:14px;line-height:21px;color:#6B6B76;"><#nested></p>
</#macro>

<#--
  The link once more as a plain text link, for clients that show no button. Not the address itself: it carries a
  long token and would fill half the email. The text part of the email has the full address for copying.
-->
<#macro linkFallback href>
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin-top:22px;border-top:1px solid #ECE6F2;">
    <tr>
        <td style="padding-top:18px;font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;font-size:13px;line-height:19px;color:#7A7388;">
            ${msg("hoppsLinkFallbackText")}
            <a href="${href}" target="_blank" style="color:#7E3FB4;font-weight:600;">${msg("hoppsLinkFallbackLink")}</a>
        </td>
    </tr>
</table>
</#macro>

<#-- "Hallo Bob," or, without a first name, "Hallo,". -->
<#macro greeting>
<#local firstName = (user.firstName)!"">
<@paragraph><#if firstName?has_content>${msg("hoppsGreetingName", firstName)}<#else>${msg("hoppsGreeting")}</#if></@paragraph>
</#macro>
