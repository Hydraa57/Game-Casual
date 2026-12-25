import { COLOR_UNLOCK_LEVELS } from '../constants/index';
import type { Color, Pixel } from '../types/index';
import { activeColors } from './difficulty';
import type { GameEvent } from './events';
import { PACES } from './pace';
import { nextInt, pickOne } from './rng';
import { levelBonusMultiplier } from './scoring';
import type { BoardState, GameState } from './state';

/**
 * Babak bonus: selingan pendek di papan yang sama, tiap beberapa level.
 *
 * Selama babak berjalan, permainan biasanya berhenti total: warna target tidak
 * berganti, combo tidak putus, dan nyawa tidak bisa berkurang. Yang bisa
 * bertambah hanya skor. Waktunya tetap waktu engine, jadi babaknya ikut
 * terulang persis saat server menghitung ulang rondenya.
 *
 * - `goldRain`: papan dihujani pixel emas, ketuk sebanyak-banyaknya.
 * - `sweep`: papan langsung penuh, habiskan satu warna sebelum waktunya habis.
 * - `memory`: sembilan petak besar, beberapa menyala bergiliran; ulangi urutannya.
 */
export type BonusKind = 'goldRain' | 'sweep' | 'memory';
export const BONUS_KINDS = ['goldRain', 'sweep', 'memory'] as const satisfies readonly BonusKind[];

export type BonusPhase = 'ready' | 'show' | 'play' | 'result';

export interface BonusState {
  readonly kind: BonusKind;
  /** Babak keberapa di ronde ini, mulai dari 1. */
  readonly count: number;
  /** Papan mulai diisi; sebelum ini hanya judul babaknya. */
  readonly startsAtMs: number;
  /** Ketukan mulai dihitung. Hanya beda dari `startsAtMs` di `memory`. */
  readonly opensAtMs: number;
  /** Batas waktu; salah ketuk di `sweep` memajukannya. */
  readonly endsAtMs: number;
  readonly started: boolean;
  /** `null` selama belum usai. */
  readonly finishedAtMs: number | null;
  readonly perfect: boolean;
  readonly points: number;
  readonly hits: number;
  /** Berapa ketukan benar untuk sempurna; 0 kalau tidak ada batasnya. */
  readonly goal: number;
  /** Warna yang harus dihabiskan di `sweep`, dan warna nyala di `memory`. */
  readonly color: Color;
  /** `memory`: id petak menurut urutan nyalanya. */
  readonly sequence: readonly string[];
  /** Sisa waktu jadwal papan saat babak dimulai, untuk dilanjutkan sesudahnya. */
  readonly targetRestMs: number;
  readonly shuffleRestMs: number;
}

/** Judul dan aturan babaknya terbaca dulu sebelum papannya jalan. */
export const BONUS_READY_MS = 2200;
export const BONUS_RESULT_MS = 1500;
/** Umur pixel yang memang tidak boleh pudar selama babak berlangsung. */
const STAY_MS = 60_000;

export const RAIN_DURATION_MS = 8000;
const RAIN_FIRST = 12;
const RAIN_INTERVAL_MS = 170;
const RAIN_LIFETIME_MS = 1700;
const RAIN_MAX_ALIVE = 18;
const RAIN_POINTS = 10;

export const SWEEP_DURATION_MS = 10_000;
const SWEEP_TARGETS = 12;
const SWEEP_OTHERS = 20;
const SWEEP_POINTS = 14;
export const SWEEP_MISS_COST_MS = 1000;
/** Tiap detik yang tersisa saat papannya bersih. */
const SWEEP_SECOND_POINTS = 20;

/** Petak `memory`: 3×3 petak, masing-masing menutup 2×2 sel, dengan sela satu sel. */
export const MEMORY_PADS = 9;
export const MEMORY_STEP_MS = 560;
/** Bagian awal tiap langkah saat petaknya menyala; sisanya jeda gelap. */
export const MEMORY_LIT_MS = 420;
const MEMORY_LEAD_MS = 400;
const MEMORY_POINTS = 25;
const MEMORY_PERFECT_POINTS = 100;

const memoryLength = (count: number): number => Math.min(7, 3 + Math.ceil(count / 2));

const worth = (points: number, level: number): number =>
  Math.round(points * levelBonusMultiplier(level));

export function bonusPhase(bonus: BonusState, elapsedMs: number): BonusPhase {
  if (bonus.finishedAtMs !== null) return 'result';
  if (!bonus.started) return 'ready';
  return elapsedMs < bonus.opensAtMs ? 'show' : 'play';
}

/** Petak yang sedang menyala selama urutannya ditunjukkan. */
export function litPad(bonus: BonusState, elapsedMs: number): string | null {
  if (bonus.kind !== 'memory' || bonusPhase(bonus, elapsedMs) !== 'show') return null;
  const since = elapsedMs - bonus.startsAtMs - MEMORY_LEAD_MS;
  if (since < 0 || since % MEMORY_STEP_MS >= MEMORY_LIT_MS) return null;
  return bonus.sequence[Math.floor(since / MEMORY_STEP_MS)] ?? null;
}

/** Naik ke level ini membuka babak bonus? */
export function opensBonus(state: GameState, level: number): boolean {
  const every = PACES[state.config.pace].bonusEveryLevels;
  return (
    every !== null &&
    state.config.mode === 'solo' &&
    state.config.timeLimitMs === null &&
    state.status === 'running' &&
    level % every === 0
  );
}

/** Kosongkan papan dan mulai babaknya. Isinya baru turun di `stepBonus`. */
export function openBonus(state: GameState): {
  readonly state: GameState;
  readonly event: GameEvent;
} {
  const { board, elapsedMs } = state;
  const count = board.bonusesPlayed + 1;
  let rngState = board.rngState;

  // Yang pertama selalu hujan emas: tidak ada aturan yang perlu dipelajari.
  let kind: BonusKind = 'goldRain';
  if (board.lastBonus !== null) {
    const picked = pickOne(
      rngState,
      BONUS_KINDS.filter((entry) => entry !== board.lastBonus),
    );
    kind = picked.value;
    rngState = picked.state;
  }
  const color = pickOne(rngState, activeColors(board.level));
  rngState = color.state;

  const startsAtMs = elapsedMs + BONUS_READY_MS;
  const length = memoryLength(count);
  const opensAtMs =
    kind === 'memory' ? startsAtMs + MEMORY_LEAD_MS + length * MEMORY_STEP_MS : startsAtMs;
  const limitMs =
    kind === 'goldRain'
      ? RAIN_DURATION_MS
      : kind === 'sweep'
        ? SWEEP_DURATION_MS
        : 2000 + length * 1000;

  return {
    state: {
      ...state,
      board: { ...board, pixels: [], rngState, bonusesPlayed: count, lastBonus: kind },
      bonus: {
        kind,
        count,
        startsAtMs,
        opensAtMs,
        endsAtMs: opensAtMs + limitMs,
        started: false,
        finishedAtMs: null,
        perfect: false,
        points: 0,
        hits: 0,
        goal: kind === 'goldRain' ? 0 : kind === 'sweep' ? SWEEP_TARGETS : length,
        color: color.value,
        sequence: [],
        targetRestMs: Math.max(0, board.targetChangesAtMs - elapsedMs),
        shuffleRestMs: Math.max(0, board.nextShuffleAtMs - elapsedMs),
      },
    },
    event: { type: 'bonusReady', kind, count },
  };
}

export function stepBonus(
  state: GameState,
  bonus: BonusState,
  elapsedMs: number,
): { readonly state: GameState; readonly events: readonly GameEvent[] } {
  const { gridSize } = state.config;

  if (bonus.finishedAtMs !== null) {
    if (elapsedMs < bonus.finishedAtMs + BONUS_RESULT_MS) {
      return { state: { ...state, elapsedMs }, events: [] };
    }
    const board = {
      ...state.board,
      nextSpawnAtMs: elapsedMs,
      targetChangesAtMs: elapsedMs + bonus.targetRestMs,
      nextShuffleAtMs: elapsedMs + bonus.shuffleRestMs,
    };
    return {
      state: { ...state, elapsedMs, board, bonus: null },
      events: [{ type: 'bonusClosed' }],
    };
  }

  const events: GameEvent[] = [];
  let board = state.board;
  let current = bonus;

  if (!current.started) {
    if (elapsedMs < current.startsAtMs) return { state: { ...state, elapsedMs }, events };
    const filled = fillBoard(board, current, gridSize, elapsedMs);
    board = filled.board;
    current = filled.bonus;
    events.push({ type: 'bonusStarted', kind: current.kind });
    for (const pixel of board.pixels) events.push({ type: 'pixelSpawned', pixel });
  }

  if (current.kind === 'goldRain') {
    const alive = board.pixels.filter((pixel) => pixel.spawnedAtMs + pixel.lifetimeMs > elapsedMs);
    if (alive.length !== board.pixels.length) {
      const kept = new Set(alive.map((pixel) => pixel.id));
      for (const pixel of board.pixels) {
        if (!kept.has(pixel.id)) {
          events.push({ type: 'pixelExpired', pixelId: pixel.id, wasTarget: false });
        }
      }
      board = { ...board, pixels: alive };
    }
    while (board.nextSpawnAtMs <= elapsedMs) {
      const spawnAtMs = board.nextSpawnAtMs;
      if (board.pixels.length < RAIN_MAX_ALIVE) {
        board = place(board, gridSize, 'yellow', 'gold', spawnAtMs, RAIN_LIFETIME_MS);
        events.push({ type: 'pixelSpawned', pixel: board.pixels[board.pixels.length - 1]! });
      }
      board = { ...board, nextSpawnAtMs: spawnAtMs + RAIN_INTERVAL_MS };
    }
  }

  let next: GameState = { ...state, elapsedMs, board, bonus: current };
  if (elapsedMs >= current.endsAtMs) {
    const done = finish(next, current, false, 0);
    next = done.state;
    events.push(done.event);
  }
  return { state: next, events };
}

export function clickBonus(
  state: GameState,
  bonus: BonusState,
  pixel: Pixel,
): { readonly state: GameState; readonly events: readonly GameEvent[]; readonly claimed: boolean } {
  // Petak yang masih menunjukkan urutannya belum bisa diketuk, dan itu bukan kesalahan.
  if (bonusPhase(bonus, state.elapsedMs) !== 'play') return { state, events: [], claimed: false };

  const right =
    bonus.kind === 'goldRain' ||
    (bonus.kind === 'sweep'
      ? pixel.color === bonus.color
      : pixel.id === bonus.sequence[bonus.hits]);

  if (!right) {
    const missed: GameEvent = { type: 'bonusMissed', pixelId: pixel.id, cell: pixel.cell };
    if (bonus.kind === 'memory') {
      const done = finish(state, bonus, false, 0);
      return { state: done.state, events: [missed, done.event], claimed: false };
    }
    const hurried = { ...bonus, endsAtMs: bonus.endsAtMs - SWEEP_MISS_COST_MS };
    return { state: { ...state, bonus: hurried }, events: [missed], claimed: false };
  }

  const level = state.board.level;
  const points = worth(
    bonus.kind === 'goldRain' ? RAIN_POINTS : bonus.kind === 'sweep' ? SWEEP_POINTS : MEMORY_POINTS,
    level,
  );
  const hits = bonus.hits + 1;
  const scored: BonusState = { ...bonus, hits, points: bonus.points + points };
  const next: GameState = {
    ...state,
    bonus: scored,
    score: { ...state.score, score: state.score.score + points },
    // Petak `memory` tetap di tempatnya: satu petak bisa muncul dua kali dalam urutannya.
    board:
      bonus.kind === 'memory'
        ? state.board
        : { ...state.board, pixels: state.board.pixels.filter((entry) => entry.id !== pixel.id) },
  };
  const hit: GameEvent = {
    type: 'bonusHit',
    pixelId: pixel.id,
    cell: pixel.cell,
    points,
    hits,
    kind: pixel.kind,
    color: pixel.color,
  };
  if (bonus.goal === 0 || hits < bonus.goal) return { state: next, events: [hit], claimed: true };

  const secondsLeft = Math.ceil((bonus.endsAtMs - state.elapsedMs) / 1000);
  const extra = worth(
    bonus.kind === 'sweep' ? secondsLeft * SWEEP_SECOND_POINTS : MEMORY_PERFECT_POINTS,
    level,
  );
  const done = finish(next, scored, true, extra);
  return { state: done.state, events: [hit, done.event], claimed: true };
}

function finish(
  state: GameState,
  bonus: BonusState,
  perfect: boolean,
  extra: number,
): { readonly state: GameState; readonly event: GameEvent } {
  const points = bonus.points + extra;
  return {
    state: {
      ...state,
      board: { ...state.board, pixels: [] },
      score: { ...state.score, score: state.score.score + extra },
      bonus: { ...bonus, points, perfect, finishedAtMs: state.elapsedMs },
    },
    event: { type: 'bonusEnded', kind: bonus.kind, points, extra, perfect },
  };
}

function fillBoard(
  from: BoardState,
  bonus: BonusState,
  gridSize: number,
  elapsedMs: number,
): { readonly board: BoardState; readonly bonus: BonusState } {
  let board = from;
  switch (bonus.kind) {
    case 'goldRain':
      for (let index = 0; index < RAIN_FIRST; index += 1) {
        // Umurnya dibuat berselisih, supaya yang pertama tidak pudar serentak.
        board = place(board, gridSize, 'yellow', 'gold', elapsedMs, RAIN_LIFETIME_MS + index * 120);
      }
      return {
        board: { ...board, nextSpawnAtMs: elapsedMs + RAIN_INTERVAL_MS },
        bonus: { ...bonus, started: true },
      };
    case 'sweep': {
      const others = activeColors(Math.max(board.level, COLOR_UNLOCK_LEVELS[0])).filter(
        (color) => color !== bonus.color,
      );
      for (let index = 0; index < SWEEP_TARGETS; index += 1) {
        board = place(board, gridSize, bonus.color, 'normal', elapsedMs, STAY_MS);
      }
      for (let index = 0; index < SWEEP_OTHERS; index += 1) {
        board = place(
          board,
          gridSize,
          others[index % others.length]!,
          'normal',
          elapsedMs,
          STAY_MS,
        );
      }
      return { board, bonus: { ...bonus, started: true } };
    }
    case 'memory': {
      const first = board.nextPixelSeq;
      const pads: Pixel[] = Array.from({ length: MEMORY_PADS }, (_, index) => ({
        id: `p${first + index}`,
        cell: { row: Math.floor(index / 3) * 3, col: (index % 3) * 3 },
        color: bonus.color,
        kind: 'normal',
        spawnedAtMs: elapsedMs,
        lifetimeMs: STAY_MS,
      }));
      const sequence: string[] = [];
      let rngState = board.rngState;
      while (sequence.length < bonus.goal) {
        // Petak yang sama dua kali beruntun terlihat seperti satu nyala yang panjang.
        const choice = pickOne(
          rngState,
          pads.filter((pad) => pad.id !== sequence[sequence.length - 1]),
        );
        sequence.push(choice.value.id);
        rngState = choice.state;
      }
      return {
        board: { ...board, pixels: pads, nextPixelSeq: first + MEMORY_PADS, rngState },
        bonus: { ...bonus, started: true, sequence },
      };
    }
  }
}

function place(
  board: BoardState,
  gridSize: number,
  color: Color,
  kind: Pixel['kind'],
  spawnedAtMs: number,
  lifetimeMs: number,
): BoardState {
  const occupied = new Set(board.pixels.map((pixel) => pixel.cell.row * gridSize + pixel.cell.col));
  const free: number[] = [];
  for (let index = 0; index < gridSize * gridSize; index += 1) {
    if (!occupied.has(index)) free.push(index);
  }
  const choice = nextInt(board.rngState, free.length);
  const cell = free[choice.value]!;
  const pixel: Pixel = {
    id: `p${board.nextPixelSeq}`,
    cell: { row: Math.floor(cell / gridSize), col: cell % gridSize },
    color,
    kind,
    spawnedAtMs,
    lifetimeMs,
  };
  return {
    ...board,
    pixels: [...board.pixels, pixel],
    rngState: choice.state,
    nextPixelSeq: board.nextPixelSeq + 1,
  };
}
