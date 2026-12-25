/**
 * Satukan layanan akun jadi dua berkas untuk Deno: engine game dan layanannya.
 *
 * Deno menuntut ekstensi di setiap import, sedangkan `packages/shared` ditulis
 * untuk bundler. Hasilnya di `dist/`: JavaScript biasa, siap di-deploy sebagai
 * Edge Function bernama `game` (JWT dimatikan; layanan ini punya sesinya sendiri).
 */
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { build } from 'esbuild';

const akar = resolve(dirname(fileURLToPath(import.meta.url)), '..');

const umum = {
  bundle: true,
  minify: true,
  format: 'esm',
  platform: 'neutral',
  target: 'es2022',
  external: ['node:*'],
  banner: {
    js: '// @ts-nocheck\n// Dibuat oleh apps/accounts/scripts/bundle.mjs; ubah sumbernya, bukan ini.',
  },
  logLevel: 'info',
};

/** Hanya yang dipakai layanan ini, supaya musik dan bot tidak ikut terbawa. */
await build({
  ...umum,
  stdin: {
    contents:
      "export { ACCOUNT_TOKEN_PREFIX, AVATAR_IDS, BLOCKED_ANYWHERE, BLOCKED_EXACT, NICKNAME_MAX_LENGTH, parseReplay, readLeet, replayRound } from '@pixelmatrix/shared';",
    resolveDir: akar,
  },
  outfile: resolve(akar, 'dist/engine.ts'),
});

await build({
  ...umum,
  entryPoints: [resolve(akar, 'src/index.ts')],
  outfile: resolve(akar, 'dist/index.ts'),
  plugins: [
    {
      name: 'di-luar',
      setup(b) {
        const luar = (path) => () => ({ path, external: true });
        // Pustakanya diambil Deno sendiri saat fungsi dipasang.
        b.onResolve({ filter: /^postgres$/ }, luar('npm:postgres@3.4.7'));
        b.onResolve({ filter: /^@pixelmatrix\/shared$/ }, luar('./engine.ts'));
      },
    },
  ],
});
