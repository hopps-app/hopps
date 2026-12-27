# Simple runtime image - uses pre-built dist from CI
FROM node:22-slim

# Environment variables (replaced at runtime by replaceEnvs.sh)
ENV VITE_KEYCLOAK_URL="VITE_KEYCLOAK_URL_VALUE"
ENV VITE_KEYCLOAK_REALM="VITE_KEYCLOAK_REALM_VALUE"
ENV VITE_KEYCLOAK_CLIENT_ID="VITE_KEYCLOAK_CLIENT_ID_VALUE"
ENV VITE_API_ORG_URL="VITE_API_ORG_URL_VALUE"
ENV VITE_HOPPLER_API_URL="VITE_HOPPLER_API_URL_VALUE"
ENV VITE_SPA_URL="VITE_SPA_URL_VALUE"
# The app only falls back to `admin` when this value is nullish, so ship a real
# default instead of a placeholder that would survive into the role check.
ENV VITE_ADMIN_REALM_ROLE="admin"

WORKDIR /app

# Copy the pre-built React app (built by CI before Docker step)
COPY dist ./build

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
