import { applyClick } from './click';
import {
  canContinue,
  continueFromCheckpoint,
  createGameState,
  soloConfig,
  startGame,
} from './state';
import type { GameConfig, GameState } from './state';
import { clicksToReach } from './pace';
import type { Pace } from './pace';
import { step } from './step';
import { seedFromString } from './rng';

/**
 * Memutar ulang satu ronde solo dari catatan ketukannya.
 *
 * Skor solo dihitung di HP pemain, jadi angka yang dikirimnya cuma pengakuan.
 * Yang dikirim karena itu bukan skornya, melainkan BAHAN skornya: seed papan dan
 * daftar ketukan. Server menjalankan engine yang sama dari awal, dan angka yang
 * keluar di sini yang masuk papan peringkat.
 *
 * Syaratnya waktu harus maju dalam langkah yang sama di kedua sisi. `step()`
 * memberi hasil berbeda kalau 32 ms dimakan sekaligus atau dua kali 16 ms, jadi
 * aplikasi Android menjalankan ronde solo dalam detak tetap REPLAY_TICK_MS dan
 * ketukan dicatat sebagai nomor detak.
 */
export const REPLAY_TICK_MS = 10;

/** Dua jam. Ronde yang lebih lama dari ini bukan ronde. */
export const REPLAY_MAX_TICKS = (2 * 60 * 60 * 1000) / REPLAY_TICK_MS;
export const REPLAY_MAX_ACTIONS = 12_000;

/** Ketukan dengan nomor pixel 0 berarti "lanjut dari checkpoint". */
export const REPLAY_CONTINUE = 0;

export type RankedMode = 'klasik' | 'harian' | 'kilat';
export const RANKED_MODES = ['klasik', 'harian', 'kilat'] as const satisfies readonly RankedMode[];

export interface Replay {
  readonly mode: RankedMode;
  /** Tempo yang dipakai aplikasinya. Aplikasi sebelum 1.4.0 tidak mengirimnya: tempo 1. */
  readonly pace: Pace;
  readonly seed: number;
  /** Nomor hari sejak 1970 menurut kalender pemain; menentukan papan harian. */
  readonly day: number;
  /** Panjang ronde dalam detak. */
  readonly ticks: number;
  /**
   * Pasangan datar [selisih detak, nomor pixel, ...]. Datar dan selisih supaya
   * ronde seribu ketukan tetap beberapa kilobyte.
   */
  readonly actions: readonly number[];
}

export interface ReplayResult {
  readonly score: number;
  readonly level: number;
  readonly bestCombo: number;
  readonly correctClicks: number;
  readonly wrongClicks: number;
  readonly durationMs: number;
}

export type ReplayRejection =
  'malformed' | 'wrongSeed' | 'impossibleAction' | 'tooFast' | 'tooReactive';

export type ReplayVerdict =
  | { readonly ok: true; readonly result: ReplayResult }
  | { readonly ok: false; readonly reason: ReplayRejection };

interface ModeRules {
  readonly config: GameConfig;
  readonly startLevel: number;
  readonly continues: boolean;
}

/** Harus sama dengan `AturanMode` di aplikasi Android (SesiSolo.kt). */
export function rankedRules(mode: RankedMode, pace: Pace = 1): ModeRules {
  switch (mode) {
    case 'harian':
      return {
        config: soloConfig({ spawnCrowdFactor: 2, timeLimitMs: 90_000 }),
        startLevel: 4,
        continues: false,
      };
    case 'kilat':
      return {
        config: soloConfig({ spawnCrowdFactor: 2, startingLives: null, timeLimitMs: 60_000 }),
        startLevel: 3,
        continues: false,
      };
    case 'klasik':
      return { config: soloConfig({ pace }), startLevel: 1, continues: true };
  }
}

/** Seed tantangan harian; semua orang mendapat papan yang sama di hari yang sama. */
export function dailySeed(day: number): number {
  return seedFromString(`pixel-matrix-harian-${day}`);
}

/** Seolah pemain sudah mengumpulkan klik untuk sampai di level itu. */
function startingAtLevel(state: GameState, level: number): GameState {
  if (level <= 1) return state;
  return {
    ...state,
    board: { ...state.board, level },
    score: { ...state.score, correctClicks: clicksToReach(level, state.config.pace) },
  };
}

const isWhole = (value: unknown, min: number, max: number): value is number =>
  typeof value === 'number' && Number.isInteger(value) && value >= min && value <= max;

/** Bentuk yang masuk dari jaringan; `null` kalau ada satu saja yang tidak wajar. */
export function parseReplay(value: unknown): Replay | null {
  if (typeof value !== 'object' || value === null) return null;
  const raw = value as Record<string, unknown>;
  if (!(RANKED_MODES as readonly unknown[]).includes(raw.mode)) return null;
  // Hanya Klasik yang punya tempo kedua; di mode lain ia berarti catatannya rusak.
  const pace = raw.pace ?? 1;
  if (pace !== 1 && !(pace === 2 && raw.mode === 'klasik')) return null;
  if (!isWhole(raw.seed, -(2 ** 31), 2 ** 32 - 1)) return null;
  if (!isWhole(raw.day, 20_000, 80_000)) return null;
  if (!isWhole(raw.ticks, 1, REPLAY_MAX_TICKS)) return null;
  const actions = raw.actions;
  if (!Array.isArray(actions) || actions.length % 2 !== 0) return null;
  if (actions.length > REPLAY_MAX_ACTIONS * 2) return null;
  if (!actions.every((entry) => isWhole(entry, 0, REPLAY_MAX_TICKS))) return null;
  return {
    mode: raw.mode as RankedMode,
    pace,
    seed: raw.seed,
    day: raw.day,
    ticks: raw.ticks,
    actions: actions as number[],
  };
}

/** Jendela untuk menghitung laju ketuk, dan jumlah ketukan yang sudah mustahil di dalamnya. */
const BURST_WINDOW_TICKS = 1000 / REPLAY_TICK_MS;
const BURST_LIMIT = 22;
/**
 * Reaksi manusia untuk memilih satu dari beberapa warna sekitar 400 ms, dan yang
 * tercepat pun jarang di bawah 250 ms. Yang diperiksa nilai tengahnya, bukan
 * tiap ketukan: sesekali jari memang sudah di tempat yang tepat.
 */
const MEDIAN_REACTION_MIN_MS = 170;
const REACTION_SAMPLES_MIN = 25;

export function replayRound(replay: Replay): ReplayVerdict {
  if (replay.mode === 'harian' && replay.seed !== dailySeed(replay.day)) {
    return { ok: false, reason: 'wrongSeed' };
  }

  const rules = rankedRules(replay.mode, replay.pace);
  let state = startGame(
    startingAtLevel(createGameState({ seed: replay.seed, config: rules.config }), rules.startLevel),
  );

  const reactions: number[] = [];
  const taps: number[] = [];
  let tick = 0;

  const runTo = (target: number): void => {
    while (tick < target && state.status === 'running') {
      state = step(state, REPLAY_TICK_MS).state;
      tick += 1;
    }
  };

  let at = 0;
  for (let index = 0; index < replay.actions.length; index += 2) {
    at += replay.actions[index]!;
    const pixelSeq = replay.actions[index + 1]!;
    if (at > replay.ticks) return { ok: false, reason: 'impossibleAction' };
    runTo(at);

    if (pixelSeq === REPLAY_CONTINUE) {
      if (!rules.continues || !canContinue(state)) return { ok: false, reason: 'impossibleAction' };
      state = continueFromCheckpoint(state);
      tick = at;
      continue;
    }

    // Ronde sudah usai tapi masih ada ketukan: catatannya bukan dari ronde ini.
    if (state.status !== 'running') return { ok: false, reason: 'impossibleAction' };

    const pixel = state.board.pixels.find((entry) => entry.id === `p${pixelSeq}`);
    // Aplikasi hanya mencatat ketukan yang mengenai pixel. Pixel yang tidak ada
    // di papan berarti ronde di HP dan di sini sudah berpisah.
    if (pixel === undefined) return { ok: false, reason: 'impossibleAction' };

    // Di babak bonus tidak ada laju yang terlalu cepat: yang bisa diketuk dibatasi
    // papannya, dan menepuk hujan emas dengan semua jari memang cara mainnya.
    const inBonus = state.bonus !== null;
    const before = state.score.correctClicks;
    state = applyClick(state, pixel.id).state;
    if (state.score.correctClicks > before) reactions.push(state.elapsedMs - pixel.spawnedAtMs);

    if (inBonus) continue;
    taps.push(at);
    const oldest = taps[taps.length - BURST_LIMIT];
    if (oldest !== undefined && at - oldest < BURST_WINDOW_TICKS) {
      return { ok: false, reason: 'tooFast' };
    }
  }
  runTo(replay.ticks);

  if (reactions.length >= REACTION_SAMPLES_MIN) {
    const sorted = [...reactions].sort((a, b) => a - b);
    if (sorted[Math.floor(sorted.length / 2)]! < MEDIAN_REACTION_MIN_MS) {
      return { ok: false, reason: 'tooReactive' };
    }
  }

  return {
    ok: true,
    result: {
      score: state.score.score,
      level: state.board.level,
      bestCombo: state.score.bestCombo,
      correctClicks: state.score.correctClicks - clicksToReach(rules.startLevel, rules.config.pace),
      wrongClicks: state.score.wrongClicks,
      durationMs: state.elapsedMs,
    },
  };
}
