import { applyClick } from './click';
import { canContinue, continueFromCheckpoint, createGameState, startGame } from './state';
import type { GameState } from './state';
import { nextRandom } from './rng';
import { bonusPhase } from './bonus';
import { clicksToReach } from './pace';
import type { Pace } from './pace';
import { dailySeed, rankedRules, REPLAY_CONTINUE, REPLAY_TICK_MS } from './replay';
import type { RankedMode, Replay } from './replay';
import { step } from './step';

/**
 * Pemain tiruan yang mencatat ketukannya seperti aplikasi Android. Hanya untuk
 * tes; dipakai juga oleh `apps/accounts`.
 */
export function simulateReplay(options: {
  readonly mode: RankedMode;
  readonly pace?: Pace;
  readonly seed?: number;
  readonly day?: number;
  readonly reactionMs?: number;
  readonly mistakes?: number;
  readonly maxSeconds?: number;
  readonly useContinues?: boolean;
  /** Di hujan emas menepuk semua emas begitu muncul, dengan semua jari sekaligus. */
  readonly mashesGold?: boolean;
}): { readonly replay: Replay; readonly state: GameState } {
  const {
    mode,
    pace = 1,
    day = 20_812,
    reactionMs = 600,
    mistakes = 0.03,
    maxSeconds = 90,
  } = options;
  const seed = mode === 'harian' ? dailySeed(day) : (options.seed ?? 4321);
  const rules = rankedRules(mode, pace);
  const fresh = createGameState({ seed, config: rules.config });
  let state = startGame({
    ...fresh,
    board: { ...fresh.board, level: rules.startLevel },
    score: { ...fresh.score, correctClicks: clicksToReach(rules.startLevel, rules.config.pace) },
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

    const { bonus } = state;
    if (bonus !== null && bonusPhase(bonus, state.elapsedMs) !== 'play') continue;
    if (options.mashesGold && bonus?.kind === 'goldRain') {
      for (const { id } of state.board.pixels) {
        record(Number(id.slice(1)));
        state = applyClick(state, id).state;
      }
      continue;
    }
    const seen = state.board.pixels.filter(
      (pixel) => state.elapsedMs - pixel.spawnedAtMs >= reactionMs,
    );
    if (bonus !== null) {
      const goal = seen.find((pixel) =>
        bonus.kind === 'memory'
          ? pixel.id === bonus.sequence[bonus.hits]
          : bonus.kind === 'goldRain' || pixel.color === bonus.color,
      );
      if (goal === undefined) continue;
      const wrong = seen.find((pixel) => pixel.id !== goal.id && pixel.color !== bonus.color);
      const chosen = roll() < mistakes && wrong !== undefined ? wrong : goal;
      record(Number(chosen.id.slice(1)));
      state = applyClick(state, chosen.id).state;
      nextTapAt = state.elapsedMs + 200 + roll() * 160;
      continue;
    }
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
  return { replay: { mode, pace, seed, day, ticks: tick, actions }, state };
}
