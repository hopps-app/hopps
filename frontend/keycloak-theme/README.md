<p align="center">
    <i>🚀 <a href="https://keycloakify.dev">Keycloakify</a> v11 starter 🚀</i>
    <br/>
    <br/>
</p>

This starter is based on Vite. There is also [a Webpack based starter](https://github.com/keycloakify/keycloakify-starter-webpack).

# Quick start

```bash
pnpm i # Or use an other package manager, just be sure to delete the pnpm.lock if you use another package manager.
```

# Testing the theme locally

[Documentation](https://docs.keycloakify.dev/v/v10/testing-your-theme)

# How to customize the theme

[Documentation](https://docs.keycloakify.dev/v/v10/customization-strategies)

# Building the theme

You need to have [Maven](https://maven.apache.org/) installed to build the theme (Maven >= 3.1.1, Java >= 7).  
The `mvn` command must be in the $PATH.

-   On macOS: `brew install maven`
-   On Debian/Ubuntu: `sudo apt-get install maven`
-   On Windows: `choco install openjdk` and `choco install maven` (Or download from [here](https://maven.apache.org/download.cgi))

```bash
npm run build-keycloak-theme
```

Note that by default Keycloakify generates multiple .jar files for different versions of Keycloak.  
You can customize this behavior, see documentation [here](https://docs.keycloakify.dev/targeting-specific-keycloak-versions).

# Initializing the account theme

```bash
npx keycloakify initialize-account-theme
```

# Email theme

`src/email` holds the emails Keycloak sends for hopps, in the hopps look: the invitation (a new account whose person
picks a password, `executeActions`), the password reset and the email verification, each as HTML and as text, in German
and English. Everything else (other templates, other languages) comes from Keycloak's base email theme and is wrapped
in the same frame by `html/template.ftl`.

- The theme is built into the same jar and has the same name as the login theme. A realm uses it with
  `"emailTheme": "hopps-login-theme"` (Realm settings → Themes → Email theme). A Keycloak without the jar falls back
  to its built-in emails.
- Texts are in `messages/messages_*.properties` (UTF-8). They go through `MessageFormat`, so an apostrophe is written
  twice (`''`). German texts use the neutral address of hopps: no "Sie", no "du".
- The layout uses tables and inline styles, no web fonts and nothing from third parties. The logo is served by
  Keycloak itself (`resources/img`); clients that block images show its alt text.

To look at an email locally: build the image (`docker build -t hopps-keycloak-theme:local .`), run the backend's dev
mode with it (see `.claude/CLAUDE.md`) and a mail sink as the realm's SMTP server, then invite someone or use
"Passwort vergessen" on the login page.

# GitHub Actions

The starter comes with a generic GitHub Actions workflow that builds the theme and publishes
the jars [as GitHub releases artifacts](https://github.com/keycloakify/keycloakify-starter/releases/tag/v10.0.0).  
To release a new version **just update the `package.json` version and push**.

To enable the workflow go to your fork of this repository on GitHub then navigate to:
`Settings` > `Actions` > `Workflow permissions`, select `Read and write permissions`.
