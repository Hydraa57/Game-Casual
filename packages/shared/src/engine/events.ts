import type { Color, Pixel } from '../types/index';
import type { BonusKind } from './bonus';

export type ClickRejectReason =
  /** Warna pixel tidak sama dengan warna target — satu-satunya alasan yang berpenalti. */
  | 'wrongColor'
  /** Pixel sudah lewat umurnya saat klik diproses. */
  | 'tooLate'
  /** Pixel tidak ada (sudah diklaim / sudah pudar) — biasanya tap ganda. */
  | 'notFound'
  /** Terlalu banyak klik per detik (multiplayer, anti-spam). */
  | 'rateLimited'
  /** Game sedang pause / sudah selesai. */
  | 'notRunning';

/**
 * Event hasil `step()` dan `applyClick()`.
 *
 * Namanya sengaja sama dengan event Socket.IO di ARCHITECTURE.md §3, supaya
 * game server multiplayer nanti bisa meneruskan event ini langsung ke client
 * tanpa lapisan penerjemah.
 */
export type GameEvent =
  | { readonly type: 'pixelSpawned'; readonly pixel: Pixel }
  | {
      readonly type: 'pixelExpired';
      readonly pixelId: string;
      /** True kalau pixel ini warna target — berarti pemain melewatkannya. */
      readonly wasTarget: boolean;
    }
  | {
      readonly type: 'targetChanged';
      readonly colors: readonly Color[];
      readonly previousColors: readonly Color[];
    }
  | {
      readonly type: 'pixelClaimed';
      readonly pixelId: string;
      readonly cell: Pixel['cell'];
      readonly points: number;
      readonly combo: number;
      readonly multiplier: number;
      readonly score: number;
      /**
       * Jenis pixel yang direbut — dipakai untuk memilih bunyinya.
       *
       * Solo membacanya dari papannya sendiri, tapi multiplayer tidak punya
       * papan lokal: ia cuma menerima event dari server. Tanpa field ini,
       * mengambil ♥ atau ★ di multiplayer tidak berbunyi apa pun.
       */
      readonly kind: Pixel['kind'];
      /**
       * Warna pixel yang direbut — dipakai untuk mewarnai semburannya.
       *
       * Dibutuhkan karena alasan yang sama seperti `kind`, dan tidak bisa
       * ditebak dari warna target: dengan modifier dua-target ada DUA warna
       * yang sah pada saat yang sama, jadi "yang mana yang barusan diambil"
       * hanya diketahui di sini.
       *
       * Tanpa ini, semburannya harus memakai satu warna tetap — dan warna
       * tetap membuatnya terbaca sebagai kilatan generik, bukan sebagai pixel
       * yang barusan direbut.
       */
      readonly color: Color;
    }
  | {
      readonly type: 'clickRejected';
      readonly pixelId: string;
      readonly reason: ClickRejectReason;
      readonly penalty: number;
      readonly livesLeft: number | null;
    }
  | {
      /** Bom di-tap: satu-satunya pixel yang menghukum karena DISENTUH. */
      readonly type: 'bombHit';
      readonly pixelId: string;
      readonly livesLeft: number | null;
      /** Hanya terisi di mode tanpa nyawa (multiplayer). */
      readonly scorePenalty: number;
    }
  | { readonly type: 'lifeGained'; readonly pixelId: string; readonly lives: number }
  | { readonly type: 'boardShuffled' }
  | { readonly type: 'levelUp'; readonly level: number }
  | {
      readonly type: 'checkpointReached';
      readonly level: number;
      readonly score: number;
    }
  | { readonly type: 'comboBroken'; readonly previousCombo: number }
  | { readonly type: 'gameOver'; readonly score: number }
  /** Papan dikosongkan dan judul babak bonus tampil. `count` = babak keberapa di ronde ini. */
  | { readonly type: 'bonusReady'; readonly kind: BonusKind; readonly count: number }
  | { readonly type: 'bonusStarted'; readonly kind: BonusKind }
  | {
      readonly type: 'bonusHit';
      readonly pixelId: string;
      readonly cell: Pixel['cell'];
      readonly points: number;
      readonly hits: number;
      readonly kind: Pixel['kind'];
      readonly color: Color;
    }
  | { readonly type: 'bonusMissed'; readonly pixelId: string; readonly cell: Pixel['cell'] }
  | {
      readonly type: 'bonusEnded';
      readonly kind: BonusKind;
      /** Seluruh poin babak ini, termasuk `extra`. */
      readonly points: number;
      /** Tambahan karena sempurna; 0 kalau tidak. */
      readonly extra: number;
      readonly perfect: boolean;
    }
  /** Kembali ke permainan biasa. */
  | { readonly type: 'bonusClosed' }
  | { readonly type: 'targetScoreReached'; readonly score: number };
