/**
 * Merekam ronde "emas" dari engine TypeScript (`packages/shared`), untuk diputar
 * ulang oleh `GoldenParityTest.kt`.
 *
 * Yang direkam: masukan (jeda waktu + id pixel yang diketuk) dan seluruh
 * keluarannya. Engine Kotlin harus menghasilkan keluaran yang sama persis untuk
 * masukan yang sama. Jalankan ulang setiap kali aturan main di `packages/shared`
 * berubah:
 *
 *   pnpm --filter @pixelmatrix/game-server exec tsx \
 *     ../android/engine/scripts/rekam-emas.mts
 */
import { writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import {
  applyClick,
  bonusPhase,
  canContinue,
  clicksToReach,
  continueFromCheckpoint,
  createGameState,
  litPad,
  soloConfig,
  startGame,
  step,
  stroopInkFor,
} from '../../../../packages/shared/src/index';
import type { GameEvent, GameState, Pace } from '../../../../packages/shared/src/index';

const n = (v: number | null) => (v === null ? '-' : String(v));

function tulisEvent(e: GameEvent): string {
  switch (e.type) {
    case 'pixelSpawned':
      return `S ${e.pixel.id} ${e.pixel.cell.row},${e.pixel.cell.col} ${e.pixel.color} ${e.pixel.kind} ${e.pixel.spawnedAtMs} ${e.pixel.lifetimeMs}`;
    case 'pixelExpired':
      return `X ${e.pixelId} ${e.wasTarget}`;
    case 'targetChanged':
      return `T ${e.colors.join('+')} < ${e.previousColors.join('+')}`;
    case 'pixelClaimed':
      return `C ${e.pixelId} ${e.points} ${e.combo} ${e.score} ${e.kind} ${e.color}`;
    case 'clickRejected':
      return `R ${e.pixelId} ${e.reason} ${e.penalty} ${n(e.livesLeft)}`;
    case 'bombHit':
      return `B ${e.pixelId} ${n(e.livesLeft)} ${e.scorePenalty}`;
    case 'lifeGained':
      return `L ${e.pixelId} ${e.lives}`;
    case 'boardShuffled':
      return 'H';
    case 'levelUp':
      return `U ${e.level}`;
    case 'checkpointReached':
      return `K ${e.level} ${e.score}`;
    case 'comboBroken':
      return `P ${e.previousCombo}`;
    case 'gameOver':
      return `G ${e.score}`;
    case 'targetScoreReached':
      return `W ${e.score}`;
    case 'bonusReady':
      return `BR ${e.kind} ${e.count}`;
    case 'bonusStarted':
      return `BS ${e.kind}`;
    case 'bonusHit':
      return `BH ${e.pixelId} ${e.cell.row},${e.cell.col} ${e.points} ${e.hits} ${e.kind} ${e.color}`;
    case 'bonusMissed':
      return `BM ${e.pixelId} ${e.cell.row},${e.cell.col}`;
    case 'bonusEnded':
      return `BE ${e.kind} ${e.points} ${e.extra} ${e.perfect}`;
    case 'bonusClosed':
      return 'BC';
  }
}

const ringkas = (s: GameState) =>
  [
    s.status,
    s.elapsedMs,
    s.score.score,
    s.score.combo,
    s.score.bestCombo,
    s.score.correctClicks,
    s.score.wrongClicks,
    n(s.score.lives),
    s.board.level,
    s.board.rngState,
    s.board.targetChangesAtMs,
    s.board.nextSpawnAtMs,
    s.board.pixels.map((p) => `${p.id}@${p.cell.row},${p.cell.col}`).join(' '),
    stroopInkFor(s.board.targetColors, s.board.targetChangesAtMs + s.board.chaosSeed).join('+'),
    // Hanya di tempo 2, supaya rekaman lama tidak ikut berubah.
    ...(s.config.pace === 2 ? [ringkasBonus(s)] : []),
  ].join('|');

function ringkasBonus({ bonus: b, board, elapsedMs }: GameState): string {
  const papan = `${board.debut ?? '-'} ${board.bonusesPlayed} ${board.lastBonus ?? '-'}`;
  if (b === null) return papan;
  return [
    papan,
    b.kind,
    bonusPhase(b, elapsedMs),
    litPad(b, elapsedMs) ?? '-',
    b.opensAtMs,
    b.endsAtMs,
    b.points,
    b.hits,
    b.goal,
    b.color,
    b.sequence.join('+'),
  ].join(' ');
}

interface Skenario {
  nama: string;
  seed: number;
  levelAwal: number;
  nyawa: number | null;
  batasMs: number | null;
  target: number | null;
  grid: number;
  langkah: number;
  /** Peluang salah ketuk per keputusan. */
  salah: number;
  tempo: Pace;
}

/** Pengacak pemain, terpisah dari RNG engine. */
function lcg(seed: number) {
  let s = seed >>> 0;
  return () => {
    s = (Math.imul(s, 1664525) + 1013904223) >>> 0;
    return s / 4294967296;
  };
}

function rekam(k: Skenario) {
  const acak = lcg(k.seed ^ 0x5bd1e995);
  let s = createGameState({
    seed: k.seed,
    config: soloConfig({
      startingLives: k.nyawa,
      timeLimitMs: k.batasMs,
      targetScore: k.target,
      gridSize: k.grid,
      pace: k.tempo,
    }),
  });
  const keLevelAwal = (g: GameState): GameState =>
    k.levelAwal > 1
      ? {
          ...g,
          board: { ...g.board, level: k.levelAwal },
          score: { ...g.score, correctClicks: clicksToReach(k.levelAwal, k.tempo) },
        }
      : g;
  s = startGame(keLevelAwal(s));

  const masukan: (number | string)[] = [];
  const keluaran: string[] = [];
  for (let i = 0; i < k.langkah; i += 1) {
    const dt = [8, 16, 16.5, 17, 33, 50, 100][Math.floor(acak() * 7)]!;
    masukan.push(dt);
    const r = step(s, dt);
    s = r.state;
    const baris = r.events.map(tulisEvent);

    if (acak() < 0.3 && s.board.pixels.length > 0) {
      const { bonus } = s;
      const benar = s.board.pixels.filter((p) => {
        if (bonus?.kind === 'memory') return p.id === bonus.sequence[bonus.hits];
        if (bonus?.kind === 'sweep') return p.color === bonus.color;
        return p.kind === 'normal' ? s.board.targetColors.includes(p.color) : p.kind !== 'bomb';
      });
      const pilihan = acak() < k.salah || benar.length === 0 ? s.board.pixels : benar;
      const sasaran =
        acak() < 0.03 ? 'p0' : pilihan[Math.floor(acak() * pilihan.length)]!.id;
      if (benar.length > 0 || acak() < k.salah) {
        masukan.push(sasaran);
        const c = applyClick(s, sasaran);
        s = c.state;
        baris.push(...c.events.map(tulisEvent));
      }
    }
    if (canContinue(s)) {
      s = continueFromCheckpoint(s);
      masukan.push('!lanjut');
    } else if (s.status === 'gameOver' || s.status === 'finished') {
      s = keLevelAwal(startGame(s));
      masukan.push('!ulang');
    }
    if (baris.length > 0 || i % 50 === 0) keluaran.push(`${i}: ${baris.join('; ')} # ${ringkas(s)}`);
  }
  return { ...k, masukan, keluaran };
}

const dasar = { nyawa: 3, batasMs: null, target: null, grid: 8, langkah: 3500, salah: 0.02, tempo: 1 as Pace };
const skenario: Skenario[] = [
  { nama: 'klasik', seed: 1, levelAwal: 1, ...dasar, langkah: 6000, salah: 0.02 },
  { nama: 'klasik-ceroboh', seed: 20261224, levelAwal: 1, ...dasar, salah: 0.3 },
  { nama: 'seed-negatif', seed: -987654321, levelAwal: 1, ...dasar },
  { nama: 'bom-dan-nyawa', seed: 77, levelAwal: 8, ...dasar },
  { nama: 'dua-target', seed: 1234567, levelAwal: 12, ...dasar },
  { nama: 'stroop', seed: 42, levelAwal: 15, ...dasar },
  { nama: 'puncak', seed: 555, levelAwal: 20, ...dasar, langkah: 4000, salah: 0.01 },
  ...[21, 22, 23, 24, 25, 26, 27, 28].map((levelAwal, i) => ({
    nama: `chaos-${levelAwal}`,
    seed: 9000 + i * 131,
    levelAwal,
    ...dasar,
    langkah: 2000,
  })),
  { nama: 'kilat', seed: 31337, levelAwal: 3, ...dasar, nyawa: null, batasMs: 60000 },
  { nama: 'harian', seed: 20261225, levelAwal: 4, ...dasar, batasMs: 90000 },
  { nama: 'duel', seed: 2024, levelAwal: 4, ...dasar, grid: 6, batasMs: 60000, target: 120 },
  { nama: 'tempo2', seed: 140, levelAwal: 1, ...dasar, tempo: 2, langkah: 7000, salah: 0.01 },
  { nama: 'tempo2-ceroboh', seed: -7, levelAwal: 1, ...dasar, tempo: 2, langkah: 5000, salah: 0.2 },
  { nama: 'tempo2-tengah', seed: 1404, levelAwal: 8, ...dasar, tempo: 2, langkah: 5000 },
  { nama: 'tempo2-puncak', seed: 88, levelAwal: 19, ...dasar, tempo: 2, langkah: 5000, salah: 0 },
];

const tujuan = fileURLToPath(new URL('../src/test/resources/ronde-emas.json', import.meta.url));
const hasil = skenario.map(rekam);
writeFileSync(tujuan, JSON.stringify(hasil));
const e = hasil.flatMap((h) => h.keluaran).join('\n');
const hitung = (re: RegExp) => (e.match(re) ?? []).length;
console.log(
  `${hasil.length} ronde, ${hasil.reduce((a, h) => a + h.langkah, 0)} langkah |`,
  `klaim ${hitung(/\bC p/g)}, salah ${hitung(/wrongColor/g)}, bom ${hitung(/\bB p/g)}, nyawa ${hitung(/\bL p/g)},`,
  `naik level ${hitung(/\bU \d/g)}, acak ${hitung(/\bH\b/g)}, babak ${hitung(/\bBE goldRain/g)}+${hitung(/\bBE sweep/g)}+${hitung(/\bBE memory/g)} (sempurna ${hitung(/\bBE \w+ \d+ \d+ true/g)}), tamat ${hitung(/\bG \d/g)}, target ${hitung(/\bW \d/g)}`,
);
