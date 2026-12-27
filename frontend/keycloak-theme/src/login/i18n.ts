import { i18nBuilder } from "keycloakify/login";
import type { ThemeName } from "../kc.gen";

/**
 * @see: https://docs.keycloakify.dev/i18n
 *
 * German follows the hopps tone (see CLAUDE.md, "Internationalisierung"):
 * neutral, no formal or informal address, instructions in the infinitive.
 * Keycloak's own German texts address the user formally and mix in English
 * ("One-time Code"), so every default text a user can run into on the login
 * pages is overridden here. keycloakify requires each overridden key in
 * English too; those keep Keycloak's English text unless noted.
 * The object must stay a plain literal: keycloakify evaluates it at build
 * time to write the server-side messages_*.properties.
 */
const { useI18n, ofTypeI18n } = i18nBuilder
    .withThemeName<ThemeName>()
    .withCustomTranslations({
        en: {
            loginSubtitle: "Welcome back! Please enter your valid data.",
            deletingAccountForbidden:
                "You do not have enough permissions to delete your own account, contact admin.",
            bypassKerberosDetail:
                "Either you are not logged in by Kerberos or your browser is not set up for Kerberos login.  Please click continue to login in through other means",
            kerberosNotSetUp: "Kerberos is not set up.  You cannot login.",
            loginAccountTitle: "Sign in to your account",
            loginTimeout:
                "Your login attempt timed out.  Login will start from the beginning.",
            oauthGrantInformation:
                "Make sure you trust {0} by learning how {0} will handle your data.",
            oauthGrantReview: "You could review the ",
            emailUpdateConfirmationSent:
                "A confirmation email has been sent to {0}. You must follow the instructions of the former to complete the email update.",
            termsAcceptanceRequired: "You must agree to our terms and conditions.",
            deleteCredentialMessage: "Do you want to delete {0}?",
            authenticatorCode: "One-time code",
            loginTotpIntro:
                "You need to set up a One Time Password generator to access this account",
            loginTotpStep1: "Install one of the following applications on your mobile:",
            loginTotpStep2: "Open the application and scan the barcode:",
            loginTotpStep3:
                "Enter the one-time code provided by the application and click Submit to finish the setup.",
            loginTotpStep3DeviceName:
                "Provide a Device Name to help you manage your OTP devices.",
            loginTotpManualStep2: "Open the application and enter the key:",
            loginTotpManualStep3:
                "Use the following configuration values if the application allows setting them:",
            loginTotpUnableToScan: "Unable to scan?",
            loginOtpOneTime: "One-time code",
            oauthGrantRequest: "Do you grant these access privileges?",
            verifyOAuth2DeviceUserCode:
                "Enter the code provided by your device and click Submit",
            oauth2DeviceInvalidUserCodeMessage: "Invalid code, please try again.",
            oauth2DeviceExpiredUserCodeMessage:
                "The code has expired. Please go back to your device and try connecting again.",
            oauth2DeviceVerificationCompleteMessage:
                "You may close this browser window and go back to your device.",
            oauth2DeviceVerificationFailedMessage:
                "You may close this browser window and go back to your device and try connecting again.",
            emailVerifyInstruction1:
                "An email with instructions to verify your email address has been sent to your address {0}.",
            emailVerifyInstruction2:
                "Haven't received a verification code in your email?",
            emailLinkIdp1:
                "An email with instructions to link {0} account {1} with your {2} account has been sent to you.",
            emailLinkIdp2: "Haven't received a verification code in your email?",
            emailLinkIdp4: "If you already verified the email in different browser",
            emailInstruction:
                "Enter your username or email address and we will send you instructions on how to create a new password.",
            emailInstructionUsername:
                "Enter your username and we will send you instructions on how to create a new password.",
            copyCodeInstruction:
                "Please copy this code and paste it into your application:",
            accountDisabledMessage: "Account is disabled, contact your administrator.",
            accountTemporarilyDisabledMessage:
                "Account is temporarily disabled; contact your administrator or retry later.",
            expiredCodeMessage: "Login timeout. Please sign in again.",
            expiredActionMessage: "Action expired. Please continue with login now.",
            expiredActionTokenSessionExistsMessage: "Action expired. Please start again.",
            missingFirstNameMessage: "Please specify first name.",
            missingLastNameMessage: "Please specify last name.",
            missingEmailMessage: "Please specify email.",
            missingUsernameMessage: "Please specify username.",
            missingPasswordMessage: "Please specify password.",
            missingTotpMessage: "Please specify authenticator code.",
            missingTotpDeviceNameMessage: "Please specify device name.",
            "error-invalid-blank": "Please specify value.",
            "error-empty": "Please specify value.",
            "error-user-attribute-required": "Please specify this field.",
            "error-reset-otp-missing-id": "Please choose an OTP configuration.",
            invalidTotpMessage: "Invalid authenticator code.",
            federatedIdentityExistsMessage:
                "User with {0} {1} already exists. Please login to account management to link the account.",
            federatedIdentityUnavailableMessage:
                "User {0} authenticated with identity provider {1} does not exist. Please contact your administrator.",
            federatedIdentityUnmatchedEssentialClaimMessage:
                "The ID token issued by the identity provider does not match the configured essential claim. Please contact your administrator.",
            federatedIdentityConfirmLinkMessage:
                "User with {0} {1} already exists. How do you want to continue?",
            configureTotpMessage:
                "You need to set up Mobile Authenticator to activate your account.",
            configureBackupCodesMessage:
                "You need to set up Backup Codes to activate your account.",
            updateProfileMessage:
                "You need to update your user profile to activate your account.",
            updatePasswordMessage:
                "You need to change your password to activate your account.",
            updateEmailMessage:
                "You need to update your email address to activate your account.",
            resetPasswordMessage: "You need to change your password.",
            verifyEmailMessage:
                "You need to verify your email address to activate your account.",
            linkIdpMessage:
                "You need to verify your email address to link your account with {0}.",
            emailSentMessage:
                "You should receive an email shortly with further instructions.",
            emailSendErrorMessage: "Failed to send email, please try again later.",
            accountUpdatedMessage: "Your account has been updated.",
            accountPasswordUpdatedMessage: "Your password has been updated.",
            delegationCompleteMessage:
                "You may close this browser window and go back to your console application.",
            delegationFailedMessage:
                "You may close this browser window and go back to your console application and try logging in again.",
            successLogout: "You are logged out",
            invalidCodeMessage:
                "An error occurred, please login again through your application.",
            cookieNotFoundMessage:
                "Cookie not found. Please make sure cookies are enabled in your browser.",
            identityProviderLinkSuccess:
                "You successfully verified your email. Please go back to your original browser and continue there with the login.",
            staleCodeMessage:
                "This page is no longer valid, please go back to your application and sign in again",
            emailVerifiedMessage: "Your email address has been verified.",
            emailVerifiedAlreadyMessage: "Your email address has been verified already.",
            staleEmailVerificationLink:
                "The link you clicked is an old stale link and is no longer valid.  Maybe you have already verified your email.",
            confirmAccountLinking:
                "Confirm linking the account {0} of identity provider {1} with your account.",
            confirmEmailAddressVerification: "Confirm validity of e-mail address {0}.",
            confirmExecutionOfActions: "Perform the following action(s)",
            backToApplication: "&laquo; Back to Application",
            alreadyLoggedIn: "You are already logged in.",
            differentUserAuthenticated:
                "You are already authenticated as different user '{0}' in this session. Please sign out first.",
            brokerLinkingSessionExpired:
                "Requested broker account linking, but current session is no longer valid.",
            proceedWithAction: "&raquo; Click here to proceed",
            doX509Login: "You will be logged in as:",
            "console-otp": "One Time Password:",
            "console-update-password": "Update of your password is required.",
            "console-verify-email":
                "You need to verify your email address.  We sent an email to {0} that contains a verification code.  Please enter this code into the input below.",
            "saml.post-form.message": "Redirecting, please wait.",
            "saml.post-form.js-disabled":
                "JavaScript is disabled. We strongly recommend to enable it. Click the button below to continue. ",
            "password-help-text": "Sign in by entering your password.",
            "auth-username-password-form-help-text":
                "Sign in by entering your username and password.",
            "auth-recovery-authn-code-form-help-text":
                "Enter a recovery authentication code from a previously generated list.",
            "auth-recovery-code-info-message": "Enter the specified recovery code.",
            "recovery-code-config-warning-message":
                "Make sure to print, download, or copy them to a password manager and keep them save. Canceling this setup will remove these recovery codes from your account.",
            "recovery-codes-download-file-header":
                "Keep these recovery codes somewhere safe.",
            "recovery-codes-download-file-description":
                "Recovery codes are single-use passcodes that allow you to sign in to your account if you do not have access to your authenticator.",
            "webauthn-help-text": "Use your Passkey to sign in.",
            "webauthn-passwordless-help-text":
                "Use your Passkey for passwordless sign in.",
            "webauthn-unsupported-browser-text":
                "WebAuthn is not supported by this browser. Try another one or contact your administrator.",
            "webauthn-error-registration": "Failed to register your Passkey.<br/> {0}",
            "idp-email-verification-help-text":
                "Link your account by validating your email.",
            "idp-username-password-form-help-text": "Link your account by logging in.",
            finalDeletionConfirmation:
                "If you delete your account, it cannot be restored. To keep your account, click Cancel.",
            deletingImplies: "Deleting your account implies:",
            errasingData: "Erasing all your data",
            "frontchannel-logout.message": "You are logging out from following apps",
            logoutConfirmHeader: "Do you want to log out?",
            readOnlyUsernameMessage: "You can't update your username as it is read-only.",
            "webauthn-registration-init-label-prompt":
                "Please input your registered passkey's label",
            federatedIdentityConfirmOverrideMessage:
                "You are trying to link your account {0} with the {1} account {2}. But your account is already linked with different {3} account {4}. Can you confirm if you want to replace the existing link with the new account?",
            selectAnOption: "Select an option",
            loginTotpTitle: "Set up two-factor authentication",
            "requiredAction.CONFIGURE_TOTP": "Set up two-factor authentication",
            "otp-reset-description": "Which OTP configuration should be removed?",
            "loginTotp.totp": "time-based",
            "loginTotp.hotp": "counter-based",
            loginTotpScanBarcode: "Scan barcode?",
            requiredFields: "Required fields",
            loginProfileTitle: "Update Account Information",
            loginIdpReviewProfileTitle: "Update Account Information",
            emailVerifyTitle: "Email verification",
            emailVerifyInstruction3: "to re-send the email.",
            pageExpiredMsg1: "To restart the login process",
            pageExpiredMsg2: "To continue the login process"
        },
        de: {
            loginSubtitle: "Willkommen zurück! Bitte die Zugangsdaten eingeben.",
            deletingAccountForbidden:
                "Für das Löschen des eigenen Kontos fehlen die Berechtigungen. Bitte an eine Administratorin oder einen Administrator wenden.",
            bypassKerberosDetail:
                "Entweder besteht keine Kerberos-Anmeldung oder der Browser ist nicht für eine Anmeldung mit Kerberos eingerichtet. Mit „Weiter“ geht es zu einer anderen Anmeldeart.",
            kerberosNotSetUp:
                "Kerberos ist nicht eingerichtet. Eine Anmeldung damit ist nicht möglich.",
            loginAccountTitle: "Anmelden",
            loginTimeout: "Die Anmeldung hat zu lange gedauert. Bitte erneut versuchen.",
            oauthGrantInformation:
                "Bitte sicherstellen, dass {0} vertrauenswürdig ist, und nachlesen, wie {0} mit den Daten umgeht.",
            oauthGrantReview: "Zur Prüfung: ",
            emailUpdateConfirmationSent:
                "Eine Bestätigungs-E-Mail wurde an {0} gesendet. Bitte den Anweisungen darin folgen, um die Änderung der E-Mail-Adresse abzuschließen.",
            termsAcceptanceRequired: "Bitte den Nutzungsbedingungen zustimmen.",
            deleteCredentialMessage: "{0} wirklich löschen?",
            authenticatorCode: "Einmalcode",
            loginTotpIntro:
                "Für den Zugriff auf dieses Konto ist eine Zwei-Faktor-Authentifizierung mit einer Authenticator-App nötig.",
            loginTotpStep1:
                "Eine dieser Authenticator-Apps auf dem Smartphone installieren:",
            loginTotpStep2: "Die App öffnen und den QR-Code scannen:",
            loginTotpStep3:
                "Den Einmalcode aus der App eingeben und auf „Absenden“ klicken.",
            loginTotpStep3DeviceName:
                "Ein Gerätename hilft später, die eingerichteten Geräte auseinanderzuhalten.",
            loginTotpManualStep2: "Die App öffnen und diesen Schlüssel eingeben:",
            loginTotpManualStep3:
                "Falls die App es erlaubt, diese Einstellungen verwenden:",
            loginTotpUnableToScan: "QR-Code lässt sich nicht scannen?",
            loginOtpOneTime: "Einmalcode",
            oauthGrantRequest: "Diese Zugriffsrechte gewähren?",
            verifyOAuth2DeviceUserCode:
                "Den Code vom Gerät eingeben und auf „Absenden“ klicken",
            oauth2DeviceInvalidUserCodeMessage:
                "Ungültiger Code, bitte erneut versuchen.",
            oauth2DeviceExpiredUserCodeMessage:
                "Der Code ist abgelaufen. Bitte das Gerät erneut verbinden.",
            oauth2DeviceVerificationCompleteMessage:
                "Dieses Browserfenster kann jetzt geschlossen werden. Weiter geht es auf dem Gerät.",
            oauth2DeviceVerificationFailedMessage:
                "Dieses Browserfenster kann jetzt geschlossen werden. Danach das Gerät erneut verbinden.",
            emailVerifyInstruction1:
                "Eine E-Mail mit Anweisungen zur Bestätigung der E-Mail-Adresse wurde an {0} gesendet.",
            emailVerifyInstruction2: "Keine E-Mail mit Bestätigungscode erhalten?",
            emailLinkIdp1:
                "Eine E-Mail mit Anweisungen, um das {0}-Konto {1} mit dem {2}-Konto zu verknüpfen, wurde gesendet.",
            emailLinkIdp2: "Keine E-Mail mit Code erhalten?",
            emailLinkIdp4:
                "Wenn die E-Mail bereits in einem anderen Browser bestätigt wurde",
            emailInstruction:
                "Benutzername oder E-Mail-Adresse eingeben und auf „Absenden“ klicken. Danach kommt eine E-Mail mit den nächsten Schritten.",
            emailInstructionUsername:
                "Benutzername eingeben und auf „Absenden“ klicken. Danach kommt eine E-Mail mit den nächsten Schritten.",
            copyCodeInstruction:
                "Bitte diesen Code kopieren und in die Anwendung einfügen:",
            accountDisabledMessage:
                "Das Konto ist gesperrt. Bitte an die Administration wenden.",
            accountTemporarilyDisabledMessage:
                "Das Konto ist vorübergehend gesperrt. Bitte an die Administration wenden oder später erneut versuchen.",
            expiredCodeMessage:
                "Zeitüberschreitung bei der Anmeldung. Bitte erneut anmelden.",
            expiredActionMessage:
                "Die Aktion ist nicht mehr gültig. Bitte mit der Anmeldung fortfahren.",
            expiredActionTokenSessionExistsMessage:
                "Die Aktion ist nicht mehr gültig. Bitte noch einmal von vorne beginnen.",
            missingFirstNameMessage: "Bitte einen Vornamen eingeben.",
            missingLastNameMessage: "Bitte einen Nachnamen eingeben.",
            missingEmailMessage: "Bitte eine E-Mail-Adresse eingeben.",
            missingUsernameMessage: "Bitte einen Benutzernamen eingeben.",
            missingPasswordMessage: "Bitte ein Passwort eingeben.",
            missingTotpMessage: "Bitte den Einmalcode eingeben.",
            missingTotpDeviceNameMessage: "Bitte einen Gerätenamen eingeben.",
            "error-invalid-blank": "Bitte einen Wert eingeben.",
            "error-empty": "Bitte einen Wert eingeben.",
            "error-user-attribute-required": "Bitte dieses Feld ausfüllen.",
            "error-reset-otp-missing-id":
                "Bitte eine Zwei-Faktor-Konfiguration auswählen.",
            invalidTotpMessage: "Ungültiger Einmalcode.",
            federatedIdentityExistsMessage:
                "Ein Konto mit {0} {1} existiert bereits. Bitte in der Kontoverwaltung anmelden, um die Konten zu verknüpfen.",
            federatedIdentityUnavailableMessage:
                "Das über {1} angemeldete Konto {0} existiert nicht. Bitte an die Administration wenden.",
            federatedIdentityUnmatchedEssentialClaimMessage:
                "Dem ID-Token des Identitätsanbieters fehlen benötigte Angaben. Bitte an die Administration wenden.",
            federatedIdentityConfirmLinkMessage:
                "Ein Konto mit {0} {1} existiert bereits. Wie soll es weitergehen?",
            configureTotpMessage:
                "Zum Aktivieren des Kontos ist eine Zwei-Faktor-Authentifizierung nötig.",
            configureBackupCodesMessage:
                "Zum Aktivieren des Kontos sind Wiederherstellungscodes nötig.",
            updateProfileMessage:
                "Zum Aktivieren des Kontos bitte das Profil aktualisieren.",
            updatePasswordMessage: "Zum Aktivieren des Kontos bitte das Passwort ändern.",
            updateEmailMessage:
                "Zum Aktivieren des Kontos bitte die E-Mail-Adresse aktualisieren.",
            resetPasswordMessage: "Bitte das Passwort ändern.",
            verifyEmailMessage:
                "Zum Aktivieren des Kontos bitte die E-Mail-Adresse bestätigen.",
            linkIdpMessage:
                "Bitte die E-Mail-Adresse bestätigen, um das Konto mit {0} zu verknüpfen.",
            emailSentMessage: "In Kürze kommt eine E-Mail mit den nächsten Schritten.",
            emailSendErrorMessage:
                "Die E-Mail konnte nicht gesendet werden. Bitte später erneut versuchen.",
            accountUpdatedMessage: "Das Konto wurde aktualisiert.",
            accountPasswordUpdatedMessage: "Das Passwort wurde aktualisiert.",
            delegationCompleteMessage:
                "Dieses Browserfenster kann jetzt geschlossen werden. Weiter geht es in der Konsolenanwendung.",
            delegationFailedMessage:
                "Dieses Browserfenster kann jetzt geschlossen werden. Danach in der Konsolenanwendung erneut anmelden.",
            successLogout: "Abmeldung erfolgreich.",
            invalidCodeMessage:
                "Ungültiger Code. Bitte erneut über die Anwendung anmelden.",
            cookieNotFoundMessage:
                "Cookie nicht gefunden. Bitte sicherstellen, dass Cookies im Browser aktiviert sind.",
            identityProviderLinkSuccess:
                "Die E-Mail-Adresse wurde bestätigt. Bitte zum ursprünglichen Browser zurückkehren und dort mit der Anmeldung fortfahren.",
            staleCodeMessage:
                "Diese Seite ist nicht mehr gültig. Bitte zur Anwendung zurückkehren und erneut anmelden.",
            emailVerifiedMessage: "Die E-Mail-Adresse wurde bestätigt.",
            emailVerifiedAlreadyMessage: "Die E-Mail-Adresse wurde bereits bestätigt.",
            staleEmailVerificationLink:
                "Dieser Link ist nicht mehr gültig. Vielleicht wurde die E-Mail-Adresse bereits bestätigt.",
            confirmAccountLinking:
                "Bitte bestätigen, dass das Konto {0} von {1} mit diesem Konto verknüpft werden soll.",
            confirmEmailAddressVerification:
                "Bitte bestätigen, dass die E-Mail-Adresse {0} gültig ist.",
            confirmExecutionOfActions: "Bitte die folgenden Schritte ausführen",
            backToApplication: "&laquo; Zurück zur Anwendung",
            alreadyLoggedIn: "Bereits angemeldet.",
            differentUserAuthenticated:
                "In dieser Sitzung ist bereits ein anderes Konto ('{0}') angemeldet. Bitte zuerst abmelden.",
            brokerLinkingSessionExpired:
                "Kontoverknüpfung angefordert, die Sitzung ist aber nicht mehr gültig.",
            proceedWithAction: "» Hier klicken, um fortzufahren",
            doX509Login: "Anmeldung als:",
            "console-otp": "Einmalcode:",
            "console-update-password": "Das Passwort muss aktualisiert werden.",
            "console-verify-email":
                "Die E-Mail-Adresse muss bestätigt werden. Eine E-Mail mit Bestätigungscode wurde an {0} gesendet. Bitte den Code unten eingeben.",
            "saml.post-form.message": "Weiterleitung läuft, bitte warten.",
            "saml.post-form.js-disabled":
                "JavaScript ist deaktiviert. Wir empfehlen dringend, es zu aktivieren. Zum Fortfahren auf die Schaltfläche unten klicken. ",
            "password-help-text": "Mit Passwort anmelden.",
            "auth-username-password-form-help-text":
                "Mit Benutzername und Passwort anmelden.",
            "auth-recovery-authn-code-form-help-text":
                "Einen Wiederherstellungscode aus der zuvor erstellten Liste eingeben.",
            "auth-recovery-code-info-message":
                "Den angegebenen Wiederherstellungscode eingeben.",
            "recovery-code-config-warning-message":
                "Bitte ausdrucken, herunterladen oder in einen Passwort-Manager kopieren und sicher aufbewahren. Wird diese Einrichtung abgebrochen, werden die Wiederherstellungscodes vom Konto entfernt.",
            "recovery-codes-download-file-header":
                "Diese Wiederherstellungscodes an einem sicheren Ort aufbewahren.",
            "recovery-codes-download-file-description":
                "Wiederherstellungscodes sind Einmalpasswörter für die Anmeldung, falls die Authenticator-App nicht zur Hand ist.",
            "webauthn-help-text": "Mit Passkey anmelden.",
            "webauthn-passwordless-help-text": "Ohne Passwort mit Passkey anmelden.",
            "webauthn-unsupported-browser-text":
                "Dieser Browser unterstützt WebAuthn nicht. Bitte einen anderen Browser verwenden oder an die Administration wenden.",
            "webauthn-error-registration":
                "Fehler beim Registrieren des Passkeys.<br/> {0}",
            "idp-email-verification-help-text": "Konto per E-Mail bestätigen",
            "idp-username-password-form-help-text":
                "Konto mit Benutzername und Passwort bestätigen",
            finalDeletionConfirmation:
                "Ein gelöschtes Konto lässt sich nicht wiederherstellen. Um das Konto zu behalten, auf „Abbrechen“ klicken.",
            deletingImplies: "Das Löschen des Kontos bedeutet:",
            errasingData: "Alle Daten werden gelöscht",
            "frontchannel-logout.message": "Abmeldung von diesen Anwendungen",
            logoutConfirmHeader: "Wirklich abmelden?",
            readOnlyUsernameMessage:
                "Der Benutzername ist schreibgeschützt und kann nicht geändert werden.",
            "webauthn-registration-init-label-prompt":
                "Bitte eine Bezeichnung für den Passkey eingeben",
            federatedIdentityConfirmOverrideMessage:
                "Das Konto {0} soll mit dem {1}-Konto {2} verknüpft werden, ist aber bereits mit einem anderen {3}-Konto {4} verknüpft. Soll die bestehende Verknüpfung durch das neue Konto ersetzt werden?",
            selectAnOption: "Bitte eine Option wählen",
            loginTotpTitle: "Zwei-Faktor-Authentifizierung einrichten",
            "requiredAction.CONFIGURE_TOTP": "Zwei-Faktor-Authentifizierung einrichten",
            "otp-reset-description":
                "Welche Zwei-Faktor-Konfiguration soll entfernt werden?",
            "loginTotp.totp": "zeitbasiert",
            "loginTotp.hotp": "zählerbasiert",
            loginTotpScanBarcode: "Doch den QR-Code scannen?",
            requiredFields: "Pflichtfelder",
            loginProfileTitle: "Kontodaten aktualisieren",
            loginIdpReviewProfileTitle: "Kontodaten aktualisieren",
            emailVerifyTitle: "E-Mail-Adresse bestätigen",
            emailVerifyInstruction3: "um eine neue E-Mail zu erhalten.",
            pageExpiredMsg1: "Anmeldung neu starten: ",
            pageExpiredMsg2: "Anmeldung fortsetzen: "
        }
    })
    .build();

type I18n = typeof ofTypeI18n;

export { useI18n, type I18n };
