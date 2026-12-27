# Simple runtime image - uses pre-built dist from CI
FROM node:22-slim

# Environment variables (replaced at runtime by replaceEnvs.sh)
ENV VITE_TITLE="VITE_TITLE_VALUE"
ENV VITE_GENERAL_DATE_FORMAT="VITE_GENERAL_DATE_FORMAT_VALUE"
ENV VITE_OIDC_PROVIDER_URL="VITE_OIDC_PROVIDER_URL_VALUE"
ENV VITE_OIDC_CLIENT_ID="VITE_OIDC_CLIENT_ID_VALUE"
ENV VITE_API_ORG_URL="VITE_API_ORG_URL_VALUE"
ENV VITE_API_FIN_URL="VITE_API_FIN_URL_VALUE"
# VITE_HOPPLER_URL is optional too: left unset the assistant is off.
# VITE_OIDC_SCOPE is optional and deliberately has no default here: left unset,
# replaceEnvs.sh fills in "openid profile email".
# VITE_ADMIN_URL is optional, too: the address of the admin portal, linked from the
# support-access banner. Left unset, replaceEnvs.sh empties it and no link is shown.

# Legal pages (Impressum / Datenschutzerklärung) are configured at runtime, not
# baked in. Link an external page with HOPPS_IMPRINT_URL / HOPPS_PRIVACY_URL, or
# mount your own content into /app/legal (impressum.{html,txt,md},
# datenschutz.{html,txt,md}). Override the directory with HOPPS_LEGAL_DIR.

WORKDIR /app

# Copy the pre-built React app (built by CI before Docker step)
COPY dist ./build

# Default mount point for operator-supplied legal content (see server.js)
RUN mkdir -p /app/legal

# Copy server and scripts
COPY docker/node/server.js .
COPY docker/replaceEnvs.sh .
COPY docker/startup.sh .

# Install express for serving
RUN npm install express@5.1.0

# Make scripts executable
RUN chmod +x ./replaceEnvs.sh ./startup.sh

# Set ownership for node user
RUN chown -R node:node /app

EXPOSE 8080

# Start the server (replaces env placeholders at runtime, then starts express)
CMD ["sh", "./startup.sh"]
