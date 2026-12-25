import { describe, expect, it } from 'vitest';
import { dailySeed, parseReplay, RANKED_MODES, replayRound } from './replay';
import type { Replay, ReplayVerdict } from './replay';
import { simulateReplay } from './replay.sim';
import fromAndroid13 from './replay-android-1.3.json';
import fromAndroid from './replay-android.json';

const scoreOf = (verdict: ReplayVerdict): number => {
  if (!verdict.ok) throw new Error(`ditolak: ${verdict.reason}`);
  return verdict.result.score;
};
const reasonOf = (verdict: ReplayVerdict): string => (verdict.ok ? 'ok' : verdict.reason);

describe('replayRound', () => {
  it.each(RANKED_MODES)('mode %s: hasil ulangnya sama dengan yang dimainkan', (mode) => {
    for (const seed of [1, 77, -90210, 2_000_000_000]) {
      const { replay, state } = simulateReplay({ mode, seed, day: 20_800 + (Math.abs(seed) % 9) });
      const verdict = replayRound(replay);
      expect(scoreOf(verdict)).toBe(state.score.score);
      expect(state.score.score).toBeGreaterThan(200);
      expect(verdict).toMatchObject({
        result: { level: state.board.level, bestCombo: state.score.bestCombo },
      });
    }
  });

  it('klasik tempo 2, lengkap dengan babak bonusnya, terulang sama', () => {
    for (const seed of [4, 91, -7001]) {
      const { replay, state } = simulateReplay({
        mode: 'klasik',
        pace: 2,
        seed,
        mistakes: 0.02,
        maxSeconds: 400,
        useContinues: true,
      });
      expect(state.board.bonusesPlayed).toBeGreaterThan(2);
      expect(scoreOf(replayRound(replay))).toBe(state.score.score);
      // Aplikasi lama dan baru tidak boleh saling meminjam aturan.
      const old = replayRound({ ...replay, pace: 1 });
      expect(old.ok ? old.result.score : 0).toBeLessThan(state.score.score / 3);
    }
  });

  it('ronde dari aplikasi Android 1.3.0 tetap dihitung sama seperti saat dimainkan', () => {
    // Tidak semua orang memperbarui aplikasinya di hari yang sama. Berkas ini
    // direkam aplikasi 1.3.0 dan tidak boleh ditulis ulang.
    for (const { score, level, replay } of fromAndroid13) {
      const verdict = replayRound(parseReplay(replay)!);
      expect(scoreOf(verdict)).toBe(score);
      expect(verdict).toMatchObject({ result: { level } });
    }
  });

  it('ronde yang dimainkan aplikasi Android diputar ulang dengan skor yang sama', () => {
    // Ditulis oleh AkunTest.kt di apps/android. Kalau ini gagal, skor pemain
    // Android akan berbeda dari yang tertulis di layarnya, atau ditolak.
    expect(fromAndroid).toHaveLength(4);
    for (const { score, level, replay } of fromAndroid) {
      const parsed = parseReplay(replay);
      if (parsed === null) throw new Error('bentuknya ditolak');
      const verdict = replayRound(parsed);
      expect(scoreOf(verdict)).toBe(score);
      expect(verdict).toMatchObject({ result: { level } });
      expect(score).toBeGreaterThan(200);
    }
  });

  it('lanjut dari checkpoint ikut terulang', () => {
    const { replay, state } = simulateReplay({
      mode: 'klasik',
      seed: 5,
      mistakes: 0.06,
      maxSeconds: 600,
      useContinues: true,
    });
    const continues = replay.actions.filter((entry, index) => index % 2 === 1 && entry === 0);
    expect(continues.length).toBeGreaterThan(0);
    expect(scoreOf(replayRound(replay))).toBe(state.score.score);
  });

  it('catatan yang diutak-atik ketahuan', () => {
    const { replay } = simulateReplay({ mode: 'klasik', seed: 9 });
    const change = (patch: Partial<Replay>): string =>
      reasonOf(replayRound({ ...replay, ...patch }));

    // Papan lain: ketukan yang sama di sana cuma ngawur, dan skornya ikut jatuh.
    const elsewhere = replayRound({ ...replay, seed: 10 });
    expect(elsewhere.ok ? elsewhere.result.score : 0).toBeLessThan(
      scoreOf(replayRound(replay)) / 3,
    );
    // Ketukan diulang supaya poinnya dobel.
    const [gap, seq] = replay.actions as [number, number];
    expect(change({ actions: [gap, seq, 0, seq, ...replay.actions.slice(2)] })).toBe(
      'impossibleAction',
    );
    // Lanjut padahal belum kalah, dan ketukan sesudah ronde usai.
    expect(change({ actions: [1, 0] })).toBe('impossibleAction');
    expect(change({ ticks: 10 })).toBe('impossibleAction');
  });

  it('menepuk hujan emas dengan semua jari tidak dianggap curang', () => {
    const { replay, state } = simulateReplay({
      mode: 'klasik',
      pace: 2,
      seed: 6,
      mashesGold: true,
      maxSeconds: 60,
    });
    expect(state.board.bonusesPlayed).toBe(1);
    expect(scoreOf(replayRound(replay))).toBe(state.score.score);
  });

  it('harian harus memakai papan hari itu', () => {
    const { replay } = simulateReplay({ mode: 'harian', day: 20_812 });
    expect(reasonOf(replayRound({ ...replay, seed: replay.seed + 1 }))).toBe('wrongSeed');
    expect(replay.seed).toBe(dailySeed(20_812));
  });

  it('bot ditolak: reaksinya mustahil untuk manusia', () => {
    const { replay } = simulateReplay({ mode: 'kilat', reactionMs: 20, mistakes: 0 });
    expect(reasonOf(replayRound(replay))).toBe('tooReactive');
  });

  it('ronde 40 menit pun selesai dihitung dengan cepat', () => {
    const { replay } = simulateReplay({ mode: 'klasik', seed: 3, mistakes: 0, maxSeconds: 2400 });
    const started = Date.now();
    expect(replayRound(replay).ok).toBe(true);
    expect(Date.now() - started).toBeLessThan(2_000);
  });
});

describe('parseReplay', () => {
  const good = { mode: 'klasik', pace: 1, seed: 1, day: 20_812, ticks: 100, actions: [5, 1] };

  it('menerima bentuk yang benar', () => {
    expect(parseReplay(good)).toEqual(good);
    expect(parseReplay({ ...good, pace: 2 })).toEqual({ ...good, pace: 2 });
    // Aplikasi sebelum 1.4.0 belum mengenal tempo.
    expect(parseReplay({ ...good, pace: undefined })).toEqual(good);
  });

  it.each([
    null,
    'x',
    { ...good, mode: 'duel' },
    { ...good, pace: 3 },
    { ...good, pace: 2, mode: 'kilat' },
    { ...good, seed: 1.5 },
    { ...good, day: 3 },
    { ...good, ticks: 0 },
    { ...good, ticks: 1e9 },
    { ...good, actions: [1] },
    { ...good, actions: [1, -2] },
    { ...good, actions: ['1', 2] },
    { ...good, actions: Array.from({ length: 24_002 }, () => 1) },
  ])('menolak %j', (value) => {
    expect(parseReplay(value)).toBeNull();
  });
});
