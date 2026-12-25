import { describe, expect, it } from 'vitest';
import { CLICKS_PER_LEVEL } from '../constants/index';
import type { Pixel, PixelKind } from '../types/index';
import { applyClick } from './click';
import { levelFor, paceCrowd } from './difficulty';
import { clicksInLevel, clicksToReach, PACES } from './pace';
import { createGameState, soloConfig, startGame, targetColorCount } from './state';
import type { GameState } from './state';
import { bombChance, step } from './step';

describe('tempo 1', () => {
  it('sama persis dengan angka asli game ini', () => {
    for (let clicks = 0; clicks < 400; clicks += 1) {
      expect(levelFor(clicks)).toBe(Math.floor(clicks / CLICKS_PER_LEVEL) + 1);
    }
    expect(clicksToReach(5)).toBe(4 * CLICKS_PER_LEVEL);
    for (let level = 1; level <= 40; level += 1) expect(paceCrowd(level, 1)).toBe(1);
  });
});

describe('tempo 2', () => {
  it('levelFor dan clicksToReach saling membalik', () => {
    for (let level = 1; level <= 40; level += 1) {
      const from = clicksToReach(level, 2);
      expect(levelFor(from, 2)).toBe(level);
      expect(levelFor(from + clicksInLevel(level, 2) - 1, 2)).toBe(level);
    }
  });

  it('tiap mekanik terbuka lebih awal, tapi dalam urutan yang sama', () => {
    const order = (
      ['goldLevel', 'lifeLevel', 'bombLevel', 'dualTargetLevel', 'stroopLevel'] as const
    ).map((key) => PACES[2][key]);
    expect(order).toEqual([...order].sort((a, b) => a - b));
    expect(bombChance(4, 2)).toBe(0);
    expect(bombChance(5, 2)).toBeGreaterThan(0);
    expect(bombChance(20, 2)).toBe(bombChance(20, 1));
    expect(targetColorCount(10, 2)).toBe(2);
  });

  it('pixel spesial langsung muncul begitu levelnya terbuka', () => {
    for (const [level, kind] of [
      [2, 'gold'],
      [4, 'life'],
      [5, 'bomb'],
    ] as const satisfies readonly (readonly [number, PixelKind])[]) {
      for (const seed of [3, 44, 555]) {
        const first = firstSpawnAfterReaching(seed, level);
        expect(first).toBe(kind);
      }
    }
  });

  it('nyawa yang sudah penuh menunda pixel nyawanya, bukan membuangnya', () => {
    let state = atLastClickOf(9, 3);
    state = { ...state, score: { ...state.score, lives: 5 } };
    state = clickAnything(state);
    expect(state.board.debut).toBe('life');
    state = { ...state, board: { ...state.board, pixels: [] } };
    for (let index = 0; index < 100; index += 1) state = step(state, 16).state;
    expect(state.board.debut).toBe('life');
    expect(state.board.pixels.length).toBeGreaterThan(0);
  });
});

const isTarget = (state: GameState) => (pixel: Pixel) =>
  pixel.kind === 'normal' && state.board.targetColors.includes(pixel.color);

/** Satu klik benar lagi dan level berikutnya tercapai. */
function atLastClickOf(seed: number, level: number): GameState {
  let state = startGame(createGameState({ seed, config: soloConfig({ pace: 2 }) }));
  state = {
    ...state,
    board: { ...state.board, level },
    score: { ...state.score, correctClicks: clicksToReach(level + 1, 2) - 1 },
  };
  while (!state.board.pixels.some(isTarget(state))) state = step(state, 16).state;
  return state;
}

function clickAnything(state: GameState): GameState {
  const target = state.board.pixels.find(isTarget(state));
  return applyClick(state, target!.id).state;
}

function firstSpawnAfterReaching(seed: number, level: number): PixelKind {
  let state = clickAnything(atLastClickOf(seed, level - 1));
  expect(state.board.level).toBe(level);
  for (;;) {
    const result = step(state, 16);
    state = result.state;
    for (const event of result.events) {
      if (event.type === 'pixelSpawned') return event.pixel.kind;
    }
  }
}
