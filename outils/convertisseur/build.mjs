// npm install && node build.mjs : refait app/src/main/assets/conv/conv.js
import { build } from 'esbuild';
await build({ entryPoints: ['conv.js'], bundle: true, format: 'iife', minify: true, target: 'chrome90', legalComments: 'none',
  outfile: process.argv[2] || '../../app/src/main/assets/conv/conv.js', external: ['pdfjs-dist', 'pdfjs-dist/*'],
  define: { 'process.env.NODE_ENV': '"production"', 'import.meta.url': '"https://sunnydeck.local/"' } });
