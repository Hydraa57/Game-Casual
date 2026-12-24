import type { PrismaClient } from '@pixelmatrix/db';

/**
 * Apakah server ini dipasangi database.
 *
 * Dibaca SEKALI, saat modul ini dievaluasi, dan tanpa meng-import klien Prisma.
 * Klien itu menyuntikkan isi `.env` ke `process.env` saat di-import, jadi
 * pemeriksaan sesudahnya bisa melihat nilai yang tidak pernah diset siapa pun
 * (lihat `packages/db/src/env.ts`).
 */
const ADA = (process.env.DATABASE_URL ?? '') !== '';

export function hasDatabase(): boolean {
  return ADA;
}

/**
 * Klien database, dimuat hanya kalau memang dipakai.
 *
 * Prisma membawa mesin native belasan MB dan menjadi bagian terberat dari waktu
 * menyala server ini, padahal keadaan yang paling umum adalah tanpa database
 * sama sekali. Di instance gratis yang tidur saat sepi, setiap detik CPU yang
 * dihabiskan untuk menyala ditunggu oleh pemain pertama yang datang.
 */
export async function openDatabase(): Promise<PrismaClient | null> {
  if (!ADA) return null;
  const { db } = await import('@pixelmatrix/db');
  return db();
}
