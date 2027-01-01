package app.hopps.shared.api.dto;

import app.hopps.shared.tenancy.TenancyConfig;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * What a client needs to know about this installation before anyone is logged in.
 *
 * @param tenancy
 *            whether the installation serves one organization or many
 * @param setupRequired
 *            true while a single-tenant installation still waits for its organization to be created. Always false in
 *            multi-tenant mode.
 * @param organizationName
 *            the name of the one organization of a single-tenant installation, once it exists; null otherwise
 * @param setupRestricted
 *            true while the pending setup is reserved for the owner account configured by the operator; the anonymous
 *            sign-up is closed then. The address itself is not disclosed.
 * @param setupAllowed
 *            whether the caller may do the pending setup: false for an anonymous caller when the setup is restricted,
 *            and for a logged-in caller whose email is not the configured one. False once the setup is done.
 * @param whatsAppEnabled
 *            whether the operator switched WhatsApp on; the SPA hides everything about it otherwise
 */
@Schema(name = "InstanceInfo", description = "Public facts about this installation, available without logging in")
public record InstanceInfo(
        @Schema(description = "Whether this installation serves one organization (single) or many (multi)", examples = "single") TenancyConfig.Mode tenancy,
        @Schema(description = "True while a single-tenant installation still has to be set up, i.e. no organization exists yet", examples = "false") boolean setupRequired,
        @Schema(description = "Name of the organization of a single-tenant installation, once set up", examples = "Musterverein e.V.", nullable = true) String organizationName,
        @Schema(description = "True while the pending setup of a single-tenant installation needs an existing account: it is reserved for the owner account configured by the operator (HOPPS_SETUP_OWNER_EMAIL), or the accounts are managed at Authentik (HOPPS_AUTHENTIK_PROVISIONING=external). The anonymous sign-up is closed then", examples = "false") boolean setupRestricted,
        @Schema(description = "Whether the caller may do the pending setup now; a logged-in caller only if their email is the configured owner's when the setup is restricted", examples = "false") boolean setupAllowed,
        @Schema(description = "Whether receipts via WhatsApp are switched on (HOPPS_WHATSAPP_ENABLED)", examples = "false") boolean whatsAppEnabled) {
}
