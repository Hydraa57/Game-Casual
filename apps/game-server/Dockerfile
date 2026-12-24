# Game server Pixel Matrix.
# Sengaja host-agnostic: image ini jalan sama saja di Render, Fly.io, Railway,
# Koyeb, atau VPS biasa. Yang dibutuhkan host cuma satu hal — koneksi WebSocket
# yang hidup lama. Platform serverless (termasuk Vercel Functions) TIDAK bisa
# menjalankan ini; lihat README bagian Deployment.
# Debian slim, bukan alpine: esbuild dan mesin Prisma membawa binary native.
# Alpine (musl) menambah satu variabel yang tidak sebanding dengan selisih
# ukuran image-nya.
FROM node:22-slim

ENV PNPM_HOME=/pnpm
ENV PATH=$PNPM_HOME:$PATH
RUN corepack enable

WORKDIR /app

# Manifest disalin lebih dulu supaya layer install ter-cache selama daftar
# dependensinya tidak berubah.
COPY package.json pnpm-lock.yaml pnpm-workspace.yaml ./
# Tambalan dependensi didaftarkan di pnpm-workspace.yaml, jadi pnpm memintanya
# walau paket yang ditambal (punya apps/mobile) tidak dipasang di sini. Tanpa
# baris ini build gagal dengan ENOENT dan Render diam-diam menahan versi lama.
COPY patches patches
COPY packages/shared/package.json packages/shared/
COPY packages/db/package.json packages/db/
COPY apps/game-server/package.json apps/game-server/

# Schema Prisma ikut SEBELUM install, bukan sesudahnya: postinstall di
# packages/db menjalankan `prisma generate`, dan itu butuh schema-nya sudah
# ada. Klien yang dihasilkan tidak pernah di-commit (lihat .gitignore), jadi
# ini satu-satunya tempat ia dibuat di dalam image.
COPY packages/db/prisma packages/db/prisma

# `...` di akhir filter berarti "paket ini beserta dependensi workspace-nya".
# Jadi apps/web (Next + Phaser, ratusan MB) tidak ikut terpasang.
#
# devDependencies sengaja ikut: esbuild menyatukan server jadi JavaScript biasa
# di langkah bundle di bawah.
RUN pnpm install --frozen-lockfile --filter @pixelmatrix/game-server...

COPY tsconfig.base.json ./
COPY packages/shared packages/shared
COPY packages/db/src packages/db/src
COPY apps/game-server apps/game-server

# Hasilnya apps/game-server/dist/server.mjs. Menyala dari sini memakai CPU
# sekitar sepersembilan dari menyala lewat tsx, dan itu yang ditunggu pemain
# saat instance gratis baru dibangunkan.
RUN pnpm --filter @pixelmatrix/game-server bundle

ENV NODE_ENV=production
# Kebanyakan host menimpa PORT lewat env; index.ts sudah membacanya.
ENV PORT=3001
EXPOSE 3001

# CORS_ORIGIN WAJIB diisi di produksi dengan origin web-nya, misal
# https://pixel-matrix.vercel.app. Kalau dibiarkan kosong, server menerima
# koneksi dari origin mana pun.
#
# DATABASE_URL opsional: tanpa itu game jalan penuh, hanya riwayat match yang
# tidak tersimpan.
#
# `node` langsung, bukan lewat pnpm: SIGTERM dari host harus sampai ke proses
# servernya sendiri supaya match yang berjalan ditutup dengan rapi.
CMD ["node", "apps/game-server/dist/server.mjs"]
