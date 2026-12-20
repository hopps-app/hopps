import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

// Standalone script for the website: a classic script with React bundled in, so loading it from another origin needs
// no CORS. Written next to the library build, which must run first (it empties dist).
export default defineConfig({
    plugins: [react()],
    define: { 'process.env.NODE_ENV': '"production"' },
    build: {
        outDir: 'dist/standalone',
        emptyOutDir: true,
        lib: { entry: 'src/standalone.ts', formats: ['iife'], name: 'HopplerWidget', fileName: () => 'hoppler.js' },
    },
});
