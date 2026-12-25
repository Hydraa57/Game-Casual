import { describe, expect, it } from 'vitest';
import {
  BONUS_READY_MS,
  BONUS_RESULT_MS,
  bonusPhase,
  litPad,
  MEMORY_PADS,
  openBonus,
  RAIN_DURATION_MS,
  SWEEP_MISS_COST_MS,
} from './bonus';
import type { BonusKind, BonusState } from './bonus';
import { applyClick } from './click';
import type { GameEvent } from './events';
import { clicksToReach } from './pace';
import { createGameState, multiplayerConfig, soloConfig, startGame } from './state';
import type { GameState } from './state';
import { step } from './step';

const TICK = 10;

/** Ronde yang babak bonusnya `kind` dan baru saja dibuka. */
function opened(kind: BonusKind, level = 6): GameState {
  for (let seed = 1; seed < 200; seed += 1) {
    let state = startGame(createGameState({ seed, config: soloConfig({ pace: 2 }) }));
    for (let index = 0; index < 60; index += 1) state = step(state, 50).state;
    state = {
      ...state,
      board: { ...state.board, level, lastBonus: kind === 'goldRain' ? null : 'goldRain' },
      score: { ...state.score, combo: 7, bestCombo: 7, correctClicks: clicksToReach(level, 2) },
    };
    const result = openBonus(state).state;
    if (result.bonus!.kind === kind) return result;
  }
  throw new Error(`tidak ketemu babak ${kind}`);
}

function until(state: GameState, done: (state: GameState) => boolean): GameState {
  let current = state;
  for (let index = 0; index < 5000; index += 1) {
    if (done(current)) return current;
    current = step(current, TICK).state;
  }
  throw new Error('tidak pernah sampai');
}

const inPhase = (phase: string) => (state: GameState) =>
  state.bonus !== null && bonusPhase(state.bonus, state.elapsedMs) === phase;
const bonusOf = (state: GameState): BonusState => {
  if (state.bonus === null) throw new Error('tidak ada babak');
  return state.bonus;
};
const ended = (events: readonly GameEvent[]) => events.find((event) => event.type === 'bonusEnded');

describe('kapan babak bonus dibuka', () => {
  function reach(level: number, config = soloConfig({ pace: 2 })) {
    let state = startGame(createGameState({ seed: 5, config }));
    const clicks = clicksToReach(level, config.pace) - 1;
    state = {
      ...state,
      board: { ...state.board, level: level - 1 },
      score: { ...state.score, correctClicks: clicks },
    };
    state = until(state, (current) =>
      current.board.pixels.some(
        (pixel) => pixel.kind === 'normal' && current.board.targetColors.includes(pixel.color),
      ),
    );
    const target = state.board.pixels.find(
      (pixel) => pixel.kind === 'normal' && state.board.targetColors.includes(pixel.color),
    )!;
    return applyClick(state, target.id);
  }

  it('tiap tiga level di tempo 2, dan yang pertama selalu hujan emas', () => {
    expect([2, 3, 4, 5, 6, 9, 12].map((level) => reach(level).state.bonus !== null)).toEqual([
      false,
      true,
      false,
      false,
      true,
      true,
      true,
    ]);
    const { state, events } = reach(3);
    expect(state.bonus).toMatchObject({ kind: 'goldRain', count: 1 });
    expect(events.at(-1)).toEqual({ type: 'bonusReady', kind: 'goldRain', count: 1 });
    expect(state.board.pixels).toEqual([]);
  });

  it('tidak pernah di tempo 1, mode berwaktu, atau main bareng', () => {
    expect(reach(3, soloConfig()).state.bonus).toBeNull();
    expect(reach(3, soloConfig({ pace: 2, timeLimitMs: 60_000 })).state.bonus).toBeNull();
    expect(reach(3, multiplayerConfig(9999, 300, { pace: 2 })).state.bonus).toBeNull();
  });

  it('checkpoint di level yang sama tetap tercatat', () => {
    const { state } = reach(15);
    expect(state.checkpoint?.level).toBe(15);
    expect(state.bonus).not.toBeNull();
  });

  it('babak yang sama tidak datang dua kali beruntun', () => {
    let state = opened('goldRain');
    let previous: BonusKind = 'goldRain';
    for (let index = 0; index < 40; index += 1) {
      state = openBonus({ ...state, bonus: null }).state;
      expect(bonusOf(state).kind).not.toBe(previous);
      previous = bonusOf(state).kind;
    }
  });
});

describe('selama babak bonus', () => {
  it.each(['goldRain', 'sweep', 'memory'] as const)(
    '%s: judul dulu, lalu main, lalu hasil, lalu kembali ke permainan biasa',
    (kind) => {
      const start = opened(kind);
      const rest = start.board.targetChangesAtMs - start.elapsedMs;
      const playing = until(start, inPhase('play'));
      expect(playing.elapsedMs - start.elapsedMs).toBeGreaterThanOrEqual(BONUS_READY_MS);
      const result = until(playing, inPhase('result'));
      const back = until(result, (state) => state.bonus === null);
      expect(back.elapsedMs - result.elapsedMs).toBe(BONUS_RESULT_MS);
      expect(back.board.pixels).toEqual([]);
      expect(back.board.targetChangesAtMs - back.elapsedMs).toBe(rest);
      expect(back.score).toEqual(start.score);
      expect(step(back, TICK).state.board.pixels).toHaveLength(1);
    },
  );

  it.each(['goldRain', 'sweep', 'memory'] as const)(
    '%s: ketukan ngawur tidak pernah memotong nyawa, skor, combo, atau level',
    (kind) => {
      let state = opened(kind);
      const before = state;
      let turn = 0;
      while (state.bonus !== null) {
        state = step(state, TICK).state;
        const pixel = state.board.pixels[turn % Math.max(1, state.board.pixels.length)];
        turn += 1;
        if (pixel !== undefined && turn % 7 === 0) state = applyClick(state, pixel.id).state;
        expect(state.status).toBe('running');
      }
      expect(state.score.score).toBeGreaterThanOrEqual(before.score.score);
      expect({ ...state.score, score: 0 }).toEqual({ ...before.score, score: 0 });
      expect(state.board.level).toBe(before.board.level);
    },
  );

  it('ketukan sebelum babaknya mulai diabaikan', () => {
    const state = opened('memory');
    const showing = until(state, inPhase('show'));
    const result = applyClick(showing, showing.board.pixels[0]!.id);
    expect(result).toEqual({ state: showing, events: [], claimed: false });
  });
});

describe('hujan emas', () => {
  it('emasnya terus turun sampai waktunya habis, dan papannya tidak pernah sesak', () => {
    let state = until(opened('goldRain'), inPhase('play'));
    const from = state.elapsedMs;
    let taps = 0;
    let most = 0;
    while (inPhase('play')(state)) {
      most = Math.max(most, state.board.pixels.length);
      const pixel = state.board.pixels[0];
      if (pixel !== undefined && (state.elapsedMs - from) % 250 === 0) {
        expect(pixel.kind).toBe('gold');
        state = applyClick(state, pixel.id).state;
        taps += 1;
      }
      state = step(state, TICK).state;
    }
    expect(state.elapsedMs - from).toBe(RAIN_DURATION_MS);
    expect(most).toBeGreaterThanOrEqual(10);
    expect(most).toBeLessThanOrEqual(18);
    expect(bonusOf(state).hits).toBe(taps);
  });
});

describe('sapu bersih', () => {
  const ready = () => until(opened('sweep'), inPhase('play'));

  it('papan langsung penuh dan bersih memberi poin untuk sisa waktunya', () => {
    let state = ready();
    const { color, goal } = bonusOf(state);
    const targets = state.board.pixels.filter((pixel) => pixel.color === color);
    expect(targets).toHaveLength(goal);
    expect(state.board.pixels.length).toBeGreaterThan(20);
    const before = state.score.score;
    let last: readonly GameEvent[] = [];
    for (const pixel of targets) ({ state, events: last } = applyClick(state, pixel.id));
    expect(ended(last)).toMatchObject({ perfect: true, points: state.score.score - before });
    expect((ended(last) as { extra: number }).extra).toBeGreaterThan(0);
    expect(state.board.pixels).toEqual([]);
  });

  it('salah warna memakan waktu dan pixelnya tetap di tempat', () => {
    const state = ready();
    const { color, endsAtMs } = bonusOf(state);
    const wrong = state.board.pixels.find((pixel) => pixel.color !== color)!;
    const result = applyClick(state, wrong.id);
    expect(bonusOf(result.state).endsAtMs).toBe(endsAtMs - SWEEP_MISS_COST_MS);
    expect(result.state.board.pixels).toHaveLength(state.board.pixels.length);
    expect(result.events).toMatchObject([{ type: 'bonusMissed' }]);
  });
});

describe('ingat pola', () => {
  it('menunjukkan tiap petak menurut urutannya, satu per satu', () => {
    let state = until(opened('memory'), inPhase('show'));
    const { sequence, goal } = bonusOf(state);
    expect(state.board.pixels).toHaveLength(MEMORY_PADS);
    expect(sequence).toHaveLength(goal);
    const seen: string[] = [];
    let previous: string | null = null;
    while (inPhase('show')(state)) {
      const lit = litPad(bonusOf(state), state.elapsedMs);
      if (lit !== null && lit !== previous) seen.push(lit);
      previous = lit;
      state = step(state, TICK).state;
    }
    expect(seen).toEqual(sequence);
    expect(litPad(bonusOf(state), state.elapsedMs)).toBeNull();
  });

  it('urutan lengkap itu sempurna, satu petak salah langsung mengakhirinya', () => {
    const start = until(opened('memory'), inPhase('play'));
    let state = start;
    let events: readonly GameEvent[] = [];
    for (const id of bonusOf(start).sequence) ({ state, events } = applyClick(state, id));
    expect(ended(events)).toMatchObject({ perfect: true });

    const { sequence } = bonusOf(start);
    const one = applyClick(start, sequence[0]!).state;
    const wrong = start.board.pixels.find((pixel) => pixel.id !== sequence[1])!;
    const failed = applyClick(one, wrong.id);
    expect(ended(failed.events)).toMatchObject({ perfect: false });
    expect(failed.state.score.score).toBe(one.score.score);
  });
});
