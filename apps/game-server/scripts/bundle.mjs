/**
 * Satukan server menjadi beberapa berkas JavaScript biasa di `dist/`.
 *
 * Tanpa ini, menyala berarti pnpm memanggil tsx, dan tsx menerjemahkan seluruh
 * TypeScript lalu membuka ratusan modul satu per satu. Di instance gratis yang
 * jatah CPU-nya sepersepuluh inti, pekerjaan itu yang paling lama ditunggu
 * pemain saat server baru dibangunkan.
 *
 * Klien Prisma tidak ikut disatukan: ia mencari mesin native-nya relatif
 * terhadap letak berkasnya sendiri. Ia hanya di-import kalau DATABASE_URL ada.
 */
import { rm } from 'node:fs/promises';
import { dirname, relative, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

const akar = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const keluaran = resolve(akar, 'dist');
await rm(keluaran, { recursive: true, force: true });

await build({
  entryPoints: { server: resolve(akar, 'src/index.ts') },
  outdir: keluaran,
  outExtension: { '.js': '.mjs' },
  bundle: true,
  splitting: true,
  format: 'esm',
  platform: 'node',
  target: 'node22',
  // Percepatan opsional `ws`; tidak dipasang, dan `ws` sudah menanganinya.
  external: ['bufferutil', 'utf-8-validate'],
  // Express dan Socket.IO masih CommonJS dan memanggil `require` untuk modul bawaan.
  banner: {
    js: "import { createRequire as __cr } from 'node:module'; const require = __cr(import.meta.url);",
  },
  plugins: [
    {
      name: 'prisma-di-luar',
      setup(b) {
        b.onResolve({ filter: /generated\/client\/index$/ }, (arg) => ({
          path: relative(keluaran, resolve(arg.resolveDir, `${arg.path}.js`)).replaceAll('\\', '/'),
          external: true,
        }));
      },
    },
  ],
  logLevel: 'info',
});
