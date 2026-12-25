import { afterEach, describe, expect, it, vi } from 'vitest';
import { AFK_AFTER_MS, LAG_SILENT_MS, MP_FREEZE_MS } from '@pixelmatrix/shared';
import { Match } from './Match';
import { Room } from '../rooms/Room';
import type { GameServer } from '../net/handlers';

const io = { to: () => ({ emit: () => undefined }) } as unknown as GameServer;

/** Dua orang dan satu bot, match-nya sudah jalan. */
function berjalan() {
  vi.useFakeTimers();
  const room = new Room('AAA111', 'p1', 'Bimo', 'fox', { maxPlayers: 4, targetScore: 1500 });
  room.add('p2', 'Naya', 'cat');
  room.addBot('bot', 'Bot 1', 'owl', 'easy');
  const match = new Match(room, io, () => undefined);
  match.start();
  vi.advanceTimersByTime(3000);
  const kabar = (id: string) => match.debugScoreboard().find((e) => e.playerId === id)!.presence;
  return { room, match, kabar };
}

afterEach(() => {
  vi.useRealTimers();
});

describe('kabar tiap pemain di papan skor', () => {
  it('yang berhenti mengetuk jadi AFK, dan langsung pulih begitu mengetuk lagi', () => {
    const { match, kabar } = berjalan();
    expect(kabar('p2')).toBe('ok');
    vi.advanceTimersByTime(AFK_AFTER_MS / 2);
    match.handleClick('p1', 'tidak-ada');
    vi.advanceTimersByTime(AFK_AFTER_MS / 2);
    expect(kabar('p1')).toBe('ok');
    expect(kabar('p2')).toBe('afk');
    expect(kabar('bot')).toBe('ok');

    match.handleClick('p2', 'tidak-ada');
    expect(kabar('p2')).toBe('ok');
    match.stop();
  });

  it('beku karena nyawa habis tidak dihitung sebagai AFK', () => {
    const { match, kabar } = berjalan();
    // Habiskan nyawanya lewat jalur yang sama dengan pemain sungguhan.
    for (let i = 0; i < 12; i += 1) {
      match.handleClick('p1', match.debugPlaceWrongPixel());
      vi.advanceTimersByTime(260);
      if (match.debugScoreboard().find((e) => e.playerId === 'p1')!.frozenMs > 0) break;
    }
    expect(match.debugScoreboard().find((e) => e.playerId === 'p1')!.frozenMs).toBeGreaterThan(0);
    vi.advanceTimersByTime(MP_FREEZE_MS + AFK_AFTER_MS - 1500);
    expect(kabar('p1')).toBe('ok');
    vi.advanceTimersByTime(2500);
    expect(kabar('p1')).toBe('afk');
    match.stop();
  });

  it('ping yang tidak dijawab terbaca lag, dan jawabannya memulihkannya', () => {
    const { room, match, kabar } = berjalan();
    room.pingSent('p2', Date.now());
    vi.advanceTimersByTime(LAG_SILENT_MS + 50);
    // Ping susulan tidak boleh mengulang hitungan yang pertama.
    room.pingSent('p2', Date.now());
    expect(kabar('p2')).toBe('lag');
    room.heard('p2');
    expect(kabar('p2')).toBe('ok');
    match.stop();
  });

  it('putus, kembali, lalu keluar terbaca berbeda', () => {
    const { room, match, kabar } = berjalan();
    vi.advanceTimersByTime(AFK_AFTER_MS - 1000);
    room.setConnected('p2', false);
    expect(kabar('p2')).toBe('offline');
    vi.advanceTimersByTime(5000);
    room.setConnected('p2', true);
    // Baru kembali: belum sempat mengetuk bukan berarti AFK.
    expect(kabar('p2')).toBe('ok');
    match.removePlayer('p2');
    room.remove('p2');
    expect(kabar('p2')).toBe('left');
    match.stop();
  });

  it('aplikasi yang ditinggal langsung AFK, tanpa menunggu dua belas detik', () => {
    const { room, match, kabar } = berjalan();
    expect(room.setAway('p2', true)).toBe(true);
    expect(room.setAway('p2', true)).toBe(false);
    expect(kabar('p2')).toBe('afk');
    room.setAway('p2', false);
    expect(kabar('p2')).toBe('ok');
    match.stop();
  });
});
