import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// ESM library: the SPA imports it and brings its own React.
export default defineConfig({
    plugins: [react()],
    build: {
        lib: { entry: 'src/index.ts', formats: ['es'], fileName: () => 'index.js' },
        rollupOptions: {
            external: [/^react($|\/)/, /^react-dom($|\/)/, /^zustand($|\/)/, /^i18next($|\/)/, /^react-i18next($|\/)/, /^lucide-react($|\/)/],
        },
    },
});
