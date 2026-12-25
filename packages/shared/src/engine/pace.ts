import {
  BOMB_FIRST_LEVEL,
  CLICKS_PER_LEVEL,
  DUAL_TARGET_FIRST_LEVEL,
  GOLD_FIRST_LEVEL,
  LIFE_FIRST_LEVEL,
  STROOP_FIRST_LEVEL,
} from '../constants/index';
import type { PixelKind } from '../types/index';

/**
 * Seberapa cepat satu ronde dibuka: panjang tiap level, kepadatan pixel, dan
 * level tempat tiap mekanik muncul.
 *
 * Tempo 1 adalah angka asli game ini. Semua mode selain Klasik memakainya, dan
 * begitu juga ronde Klasik dari aplikasi sebelum 1.4.0. Angkanya tidak boleh
 * berubah lagi: catatan ronde lama dihitung ulang dengannya di server.
 *
 * Tempo 2 dipakai Klasik sejak 1.4.0. Di tempo 1 papan Lv 1 tidak punya apa pun
 * untuk diketuk selama 74% dari menit pertama, dan bom baru datang di menit
 * ke-3,5; penguji berhenti main sebelum gamenya mulai.
 */
export type Pace = 1 | 2;

export interface PaceRules {
  /** Klik benar yang dibutuhkan di Lv 1, 2, 3, dan seterusnya; yang terakhir berulang. */
  readonly levelClicks: readonly number[];
  /** Pengali kepadatan spawn di Lv 1 dan di ujung kurva kesulitan. */
  readonly crowd: readonly [number, number];
  readonly goldLevel: number;
  readonly lifeLevel: number;
  readonly bombLevel: number;
  readonly dualTargetLevel: number;
  readonly stroopLevel: number;
  /** Pixel spesial langsung muncul sekali begitu levelnya terbuka, tidak menunggu undian. */
  readonly debut: boolean;
  /** Babak bonus tiap sekian level; `null` berarti tidak ada. */
  readonly bonusEveryLevels: number | null;
}

export const PACES: Readonly<Record<Pace, PaceRules>> = {
  1: {
    levelClicks: [CLICKS_PER_LEVEL],
    crowd: [1, 1],
    goldLevel: GOLD_FIRST_LEVEL,
    lifeLevel: LIFE_FIRST_LEVEL,
    bombLevel: BOMB_FIRST_LEVEL,
    dualTargetLevel: DUAL_TARGET_FIRST_LEVEL,
    stroopLevel: STROOP_FIRST_LEVEL,
    debut: false,
    bonusEveryLevels: null,
  },
  2: {
    levelClicks: [8, 8, 10, 10, 12, 12, 14, 15],
    crowd: [1.8, 1.4],
    goldLevel: 2,
    lifeLevel: 4,
    bombLevel: 5,
    dualTargetLevel: 10,
    stroopLevel: 13,
    debut: true,
    bonusEveryLevels: 3,
  },
};

/** Klik benar yang sudah harus terkumpul untuk berada di awal `level`. */
export function clicksToReach(level: number, pace: Pace = 1): number {
  const { levelClicks } = PACES[pace];
  let total = 0;
  for (let index = 0; index < level - 1; index += 1) {
    total += levelClicks[Math.min(index, levelClicks.length - 1)]!;
  }
  return total;
}

/** Panjang satu level, dalam klik benar. */
export function clicksInLevel(level: number, pace: Pace = 1): number {
  const { levelClicks } = PACES[pace];
  return levelClicks[Math.min(Math.max(1, level) - 1, levelClicks.length - 1)]!;
}

/** Pixel spesial yang baru terbuka di level ini, kalau ada. */
export function debutAt(level: number, pace: Pace): PixelKind | null {
  const rules = PACES[pace];
  if (!rules.debut) return null;
  if (level === rules.goldLevel) return 'gold';
  if (level === rules.lifeLevel) return 'life';
  if (level === rules.bombLevel) return 'bomb';
  return null;
}
