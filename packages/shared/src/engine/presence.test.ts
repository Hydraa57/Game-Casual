import { describe, expect, it } from 'vitest';
import { AFK_AFTER_MS, LAG_LATENCY_MS, LAG_SILENT_MS, OFFLINE_SILENT_MS } from '../constants/game';
import { presenceOf } from './presence';
import type { PresenceSignals } from './presence';

const sehat: PresenceSignals = {
  left: false,
  connected: true,
  away: false,
  silentMs: 0,
  lastRttMs: 60,
  idleMs: 0,
};

describe('presenceOf', () => {
  it('pemain yang mengetuk dengan sinyal wajar tidak diberi label apa pun', () => {
    expect(presenceOf(sehat)).toBe('ok');
    expect(presenceOf({ ...sehat, lastRttMs: null })).toBe('ok');
    expect(presenceOf({ ...sehat, silentMs: 250 })).toBe('ok');
  });

  it('ping tinggi atau tidak dijawab terbaca sebagai lag', () => {
    expect(presenceOf({ ...sehat, lastRttMs: LAG_LATENCY_MS })).toBe('lag');
    expect(presenceOf({ ...sehat, silentMs: LAG_SILENT_MS })).toBe('lag');
  });

  it('terlalu lama hening terbaca sebagai putus walau soketnya belum tutup', () => {
    expect(presenceOf({ ...sehat, silentMs: OFFLINE_SILENT_MS })).toBe('offline');
  });

  it('tidak mengetuk terbaca sebagai AFK, kecuali sinyalnya memang tersendat', () => {
    expect(presenceOf({ ...sehat, idleMs: AFK_AFTER_MS })).toBe('afk');
    expect(presenceOf({ ...sehat, idleMs: AFK_AFTER_MS, silentMs: LAG_SILENT_MS })).toBe('lag');
  });

  it('aplikasi yang ditinggal terbaca sebagai AFK walau pingnya ikut berhenti', () => {
    expect(presenceOf({ ...sehat, away: true, silentMs: OFFLINE_SILENT_MS })).toBe('afk');
  });

  it('putus dan keluar mengalahkan semuanya', () => {
    expect(presenceOf({ ...sehat, connected: false, away: true })).toBe('offline');
    expect(presenceOf({ ...sehat, connected: false, left: true })).toBe('left');
  });
});
