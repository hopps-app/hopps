// Puts the standalone Hoppler bundle into the build, where the frontend container serves it at /hoppler/v1/hoppler.js.
// The website loads it from there with a script tag. Skipped when the widget has not been built (e.g. a quick local build).
import { copyFileSync, existsSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const source = resolve(root, '../hoppler-widget/dist/standalone/hoppler.js');
const target = resolve(root, 'dist/hoppler/v1/hoppler.js');

if (!existsSync(source)) {
    console.warn(`Hoppler standalone bundle not found at ${source}, not copied.`);
} else {
    mkdirSync(dirname(target), { recursive: true });
    copyFileSync(source, target);
    console.log('Copied Hoppler standalone bundle to dist/hoppler/v1/hoppler.js');
}
