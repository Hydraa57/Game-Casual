import { AFK_AFTER_MS, LAG_LATENCY_MS, LAG_SILENT_MS, OFFLINE_SILENT_MS } from '../constants/game';

/**
 * Apa yang terjadi pada seorang pemain di ujung sana, dari kacamata lawannya.
 *
 * Lawan yang diam selalu terlihat sama: skornya berhenti. Padahal artinya bisa
 * empat hal yang sepenuhnya berbeda, dan hanya server yang tahu yang mana.
 *
 * Mati dan KO tidak ada di sini karena itu keadaan permainan, bukan keadaan
 * orangnya; keduanya sudah punya field sendiri di scoreboard.
 */
export type Presence = 'ok' | 'lag' | 'afk' | 'offline' | 'left';

export interface PresenceSignals {
  /** Kursinya sudah dilepas: keluar sendiri, atau terlalu lama putus. */
  readonly left: boolean;
  readonly connected: boolean;
  /** HP-nya sendiri yang bilang aplikasinya sedang tidak dibuka. */
  readonly away: boolean;
  /** Sejak kapan server menunggu jawaban ping; 0 kalau tidak sedang menunggu. */
  readonly silentMs: number;
  /** Sampel ping terakhir apa adanya, belum diratakan. */
  readonly lastRttMs: number | null;
  /** Lama tidak mengetuk padahal boleh mengetuk. */
  readonly idleMs: number;
}

/**
 * Urutannya dari yang paling pasti ke yang paling dugaan.
 *
 * `away` didahulukan dari sinyal yang hening karena Android membekukan aplikasi
 * di latar: pingnya ikut berhenti dijawab, tapi penyebabnya bukan sinyal. Yang
 * hening didahulukan dari yang tidak mengetuk karena pemain yang tersendat juga
 * tidak bisa mengetuk, dan menyebutnya AFK menyalahkan orangnya.
 */
export function presenceOf(s: PresenceSignals): Presence {
  if (s.left) return 'left';
  if (!s.connected) return 'offline';
  if (s.away) return 'afk';
  if (s.silentMs >= OFFLINE_SILENT_MS) return 'offline';
  if (s.silentMs >= LAG_SILENT_MS || (s.lastRttMs ?? 0) >= LAG_LATENCY_MS) return 'lag';
  if (s.idleMs >= AFK_AFTER_MS) return 'afk';
  return 'ok';
}
