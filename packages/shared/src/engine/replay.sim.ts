import { applyClick } from './click';
import { canContinue, continueFromCheckpoint, createGameState, startGame } from './state';
import type { GameState } from './state';
import { nextRandom } from './rng';
import { CLICKS_PER_LEVEL } from '../constants/index';
import { dailySeed, rankedRules, REPLAY_CONTINUE, REPLAY_TICK_MS } from './replay';
import type { RankedMode, Replay } from './replay';
import { step } from './step';

/**
 * Pemain tiruan yang mencatat ketukannya seperti aplikasi Android. Hanya untuk
 * tes; dipakai juga oleh `apps/accounts`.
 */
export function simulateReplay(options: {
  readonly mode: RankedMode;
  readonly seed?: number;
  readonly day?: number;
  readonly reactionMs?: number;
  readonly mistakes?: number;
  readonly maxSeconds?: number;
  readonly useContinues?: boolean;
}): { readonly replay: Replay; readonly state: GameState } {
  const { mode, day = 20_812, reactionMs = 600, mistakes = 0.03, maxSeconds = 90 } = options;
  const seed = mode === 'harian' ? dailySeed(day) : (options.seed ?? 4321);
  const rules = rankedRules(mode);
  const fresh = createGameState({ seed, config: rules.config });
  let state = startGame({
    ...fresh,
    board: { ...fresh.board, level: rules.startLevel },
    score: { ...fresh.score, correctClicks: (rules.startLevel - 1) * CLICKS_PER_LEVEL },
  });

  let dice = seed ^ 0x5f3759df;
  const roll = (): number => {
    const next = nextRandom(dice);
    dice = next.state;
    return next.value;
  };

  const actions: number[] = [];
  let tick = 0;
  let last = 0;
  let nextTapAt = 0;
  const record = (seq: number): void => {
    actions.push(tick - last, seq);
    last = tick;
  };

  while (tick * REPLAY_TICK_MS < maxSeconds * 1000) {
    if (state.status === 'gameOver' && options.useContinues && canContinue(state)) {
      record(REPLAY_CONTINUE);
      state = continueFromCheckpoint(state);
    }
    if (state.status !== 'running') break;
    state = step(state, REPLAY_TICK_MS).state;
    tick += 1;
    if (state.status !== 'running' || state.elapsedMs < nextTapAt) continue;

    const seen = state.board.pixels.filter(
      (pixel) => state.elapsedMs - pixel.spawnedAtMs >= reactionMs,
    );
    const worth = seen.find(
      (pixel) =>
        pixel.kind !== 'bomb' &&
        (pixel.kind !== 'normal' || state.board.targetColors.includes(pixel.color)),
    );
    if (worth === undefined) continue;
    const slipped = seen.find(
      (pixel) => pixel.kind === 'normal' && !state.board.targetColors.includes(pixel.color),
    );
    const wanted = roll() < mistakes && slipped !== undefined ? slipped : worth;
    record(Number(wanted.id.slice(1)));
    state = applyClick(state, wanted.id).state;
    nextTapAt = state.elapsedMs + 260 + roll() * 200;
  }
  return { replay: { mode, seed, day, ticks: tick, actions }, state };
}
