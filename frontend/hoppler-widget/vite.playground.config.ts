import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Development page for the widget: `pnpm run dev`. The local chatbot service is reached through a proxy, so the page
// works without CORS settings on the service.
export default defineConfig({
    root: 'playground',
    plugins: [react()],
    server: {
        port: 5174,
        proxy: {
            '/chatbot': {
                target: process.env.HOPPLER_SERVICE_URL ?? 'http://localhost:8104',
                changeOrigin: true,
                rewrite: path => path.replace(/^\/chatbot/, ''),
            },
        },
    },
});
