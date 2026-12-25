/** Kalender papan peringkat mengikuti WIB: minggu berganti Senin 00.00 waktu Jakarta. */
const WIB_MS = 7 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

export const dayNumber = (now: number): number => Math.floor((now + WIB_MS) / DAY_MS);

/** Hari Senin dari minggu ini. 1 Januari 1970 itu Kamis, jadi Senin pertama hari ke-4. */
export const weekStart = (now: number): number => {
  const day = dayNumber(now);
  return day - ((((day - 4) % 7) + 7) % 7);
};

const startOf = (day: number): number => day * DAY_MS - WIB_MS;

export const weekKey = (now: number): string => `w${weekStart(now)}`;
export const weekEndsAt = (now: number): number => startOf(weekStart(now) + 7);
export const dayKey = (day: number): string => `d${day}`;

/**
 * Tantangan harian memakai tanggal di HP pemain, dan bumi punya 26 zona waktu.
 * Selisih satu hari dari WIB masih wajar; lebih dari itu berarti jamnya diubah.
 */
export const isPlayableDay = (day: number, now: number): boolean =>
  Math.abs(day - dayNumber(now)) <= 1;
