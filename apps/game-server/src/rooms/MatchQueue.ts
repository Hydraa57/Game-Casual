import { QUEUE_ALONE_MS, QUEUE_GATHER_MS, QUEUE_MATCH_SIZE } from '@pixelmatrix/shared';
import type { QueueStatusPayload } from '@pixelmatrix/shared';

/** Yang perlu diketahui antrean tentang orang yang menunggu; sisanya milik pemanggil. */
export interface Waiting {
  /** Id koneksinya. Satu koneksi hanya bisa menunggu satu kali. */
  readonly key: string;
  readonly userId: string | null;
}

export interface MatchQueueHooks<T extends Waiting> {
  /** Susunan antrean berubah; kabari semua yang masih menunggu. */
  readonly onChange: (waiting: readonly T[], status: QueueStatusPayload) => void;
  /** Waktunya main. Mereka sudah keluar dari antrean saat ini dipanggil. */
  readonly onReady: (group: readonly T[]) => void;
}

export interface QueueTimers {
  readonly now: () => number;
  readonly set: (fn: () => void, ms: number) => unknown;
  readonly clear: (handle: unknown) => void;
}

const REAL_TIMERS: QueueTimers = {
  now: () => Date.now(),
  set: (fn, ms) => setTimeout(fn, ms),
  clear: (handle) => clearTimeout(handle as NodeJS.Timeout),
};

/** Yang ditinggal sendirian di antrean tetap diberi waktu segini sebelum bot datang. */
const LEFT_ALONE_MIN_MS = 2_000;

/**
 * Antrean cari lawan: satu barisan untuk semua orang.
 *
 * Sengaja tidak ada pencocokan pangkat. Selama pemainnya masih puluhan, memilih
 * lawan yang "setara" hanya berarti menunggu lebih lama untuk bertemu bot.
 *
 * Aturannya cuma tiga: penuh langsung main, berdua tunggu sebentar siapa tahu
 * ada yang ketiga, sendirian tunggu lebih lama lalu main lawan bot. Kelas ini
 * tidak tahu soal bot maupun room; ia hanya memutuskan kapan dan dengan siapa.
 */
export class MatchQueue<T extends Waiting> {
  private waiting: { readonly person: T; readonly joinedAt: number }[] = [];
  private timer: unknown;
  private readyAt = 0;

  constructor(
    private readonly hooks: MatchQueueHooks<T>,
    private readonly timers: QueueTimers = REAL_TIMERS,
  ) {}

  get size(): number {
    return this.waiting.length;
  }

  has(key: string): boolean {
    return this.waiting.some((entry) => entry.person.key === key);
  }

  /**
   * Masuk antrean. `false` kalau akunnya sudah menunggu di HP lain: satu orang
   * yang bertemu dirinya sendiri adalah cara termudah mengumpulkan kemenangan.
   */
  join(person: T): boolean {
    const twin = this.waiting.some(
      ({ person: other }) =>
        other.key !== person.key && person.userId !== null && other.userId === person.userId,
    );
    if (twin) return false;

    const now = this.timers.now();
    this.waiting = this.waiting.filter((entry) => entry.person.key !== person.key);
    this.waiting.push({ person, joinedAt: now });

    if (this.waiting.length >= QUEUE_MATCH_SIZE) {
      this.release();
      return true;
    }
    if (this.waiting.length === 1) this.plan(now + QUEUE_ALONE_MS);
    // Yang ketiga tidak memperpanjang waktu tunggu dua orang sebelumnya.
    else if (this.waiting.length === 2) {
      this.plan(Math.min(this.readyAt, now + QUEUE_GATHER_MS));
    }
    this.announce();
    return true;
  }

  leave(key: string): boolean {
    const before = this.waiting.length;
    this.waiting = this.waiting.filter((entry) => entry.person.key !== key);
    if (this.waiting.length === before) return false;

    const [last] = this.waiting;
    if (last === undefined) this.cancel();
    else {
      if (this.waiting.length === 1) {
        this.plan(Math.max(last.joinedAt + QUEUE_ALONE_MS, this.timers.now() + LEFT_ALONE_MIN_MS));
      }
      this.announce();
    }
    return true;
  }

  status(): QueueStatusPayload {
    return {
      players: this.waiting.length,
      startsInMs: Math.max(0, this.readyAt - this.timers.now()),
    };
  }

  /** Server akan mati: jangan sampai ada match yang lahir di sela-selanya. */
  close(): void {
    this.cancel();
    this.waiting = [];
  }

  private release(): void {
    this.cancel();
    const group = this.waiting.map((entry) => entry.person);
    this.waiting = [];
    if (group.length > 0) this.hooks.onReady(group);
  }

  private plan(at: number): void {
    this.cancel();
    this.readyAt = at;
    this.timer = this.timers.set(() => this.release(), Math.max(0, at - this.timers.now()));
  }

  private cancel(): void {
    if (this.timer !== undefined) this.timers.clear(this.timer);
    this.timer = undefined;
  }

  private announce(): void {
    this.hooks.onChange(
      this.waiting.map((entry) => entry.person),
      this.status(),
    );
  }
}
