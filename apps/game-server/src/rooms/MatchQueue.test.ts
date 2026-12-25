import { QUEUE_ALONE_MS, QUEUE_GATHER_MS } from '@pixelmatrix/shared';
import type { QueueStatusPayload } from '@pixelmatrix/shared';
import { beforeEach, describe, expect, it } from 'vitest';
import { MatchQueue } from './MatchQueue';
import type { QueueTimers, Waiting } from './MatchQueue';

/** Jam yang maju hanya kalau disuruh. */
class FakeTimers implements QueueTimers {
  time = 1_000;
  private next = 1;
  private readonly jobs = new Map<number, { at: number; fn: () => void }>();
  now = () => this.time;
  set = (fn: () => void, ms: number) => {
    const id = this.next++;
    this.jobs.set(id, { at: this.time + ms, fn });
    return id;
  };
  clear = (id: unknown) => void this.jobs.delete(id as number);
  advance(ms: number) {
    const until = this.time + ms;
    for (;;) {
      const due = [...this.jobs].filter(([, job]) => job.at <= until);
      due.sort((a, b) => a[1].at - b[1].at);
      const [first] = due;
      if (!first) break;
      this.jobs.delete(first[0]);
      this.time = first[1].at;
      first[1].fn();
    }
    this.time = until;
  }
}

const person = (key: string, userId: string | null = null): Waiting => ({ key, userId });

describe('MatchQueue', () => {
  let timers: FakeTimers;
  let groups: string[][];
  let last: QueueStatusPayload | undefined;
  let queue: MatchQueue<Waiting>;

  beforeEach(() => {
    timers = new FakeTimers();
    groups = [];
    last = undefined;
    queue = new MatchQueue(
      {
        onChange: (_waiting, status) => (last = status),
        onReady: (group) => groups.push(group.map((entry) => entry.key)),
      },
      timers,
    );
  });

  it('sendirian menunggu, lalu dilepas sendiri supaya ditemani bot', () => {
    queue.join(person('a'));
    expect(last).toEqual({ players: 1, startsInMs: QUEUE_ALONE_MS });
    timers.advance(QUEUE_ALONE_MS - 1);
    expect(groups).toEqual([]);
    timers.advance(1);
    expect(groups).toEqual([['a']]);
    expect(queue.size).toBe(0);
  });

  it('berdua hanya menunggu sebentar', () => {
    queue.join(person('a'));
    queue.join(person('b'));
    expect(last).toEqual({ players: 2, startsInMs: QUEUE_GATHER_MS });
    timers.advance(QUEUE_GATHER_MS);
    expect(groups).toEqual([['a', 'b']]);
  });

  it('orang kedua yang datang di detik terakhir tidak memperpanjang tunggu', () => {
    queue.join(person('a'));
    timers.advance(QUEUE_ALONE_MS - 500);
    queue.join(person('b'));
    expect(last?.startsInMs).toBe(500);
  });

  it('orang ketiga tidak mengulang waktu tunggu', () => {
    queue.join(person('a'));
    queue.join(person('b'));
    timers.advance(3_000);
    queue.join(person('c'));
    expect(last).toEqual({ players: 3, startsInMs: QUEUE_GATHER_MS - 3_000 });
  });

  it('berempat langsung main', () => {
    for (const key of ['a', 'b', 'c', 'd']) queue.join(person(key));
    expect(groups).toEqual([['a', 'b', 'c', 'd']]);
  });

  it('yang ditinggal tetap mendapat match-nya', () => {
    queue.join(person('a'));
    timers.advance(QUEUE_ALONE_MS - 100);
    queue.join(person('b'));
    queue.leave('b');
    expect(last).toEqual({ players: 1, startsInMs: 2_000 });
    timers.advance(2_000);
    expect(groups).toEqual([['a']]);
  });

  it('semua pergi berarti tidak ada match', () => {
    queue.join(person('a'));
    queue.leave('a');
    timers.advance(60_000);
    expect(groups).toEqual([]);
  });

  it('satu akun tidak bisa bertemu dirinya sendiri', () => {
    expect(queue.join(person('hp1', 'akun'))).toBe(true);
    expect(queue.join(person('hp2', 'akun'))).toBe(false);
    expect(queue.size).toBe(1);
    // Koneksi yang sama boleh menekan tombolnya dua kali.
    expect(queue.join(person('hp1', 'akun'))).toBe(true);
    expect(queue.size).toBe(1);
  });
});
