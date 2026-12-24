/**
 * Uji beban: berapa room yang sanggup dilayani satu proses.
 *
 * Menjalankan server sungguhan sebagai proses terpisah, lalu mengisi N room
 * dengan dua pemain (soket sungguhan) dan dua bot. Yang diukur dari luar:
 * waktu dari proses lahir sampai /health menjawab, CPU dan memori proses
 * server, dan seberapa teratur `game:tick` sampai ke pemain.
 *
 *   pnpm --filter @pixelmatrix/game-server bundle
 *   pnpm --filter @pixelmatrix/game-server exec tsx scripts/beban.mts [room] [perintah server...]
 */
import { spawn } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { io } from 'socket.io-client';
import type { Socket } from 'socket.io-client';

const ROOM = Number(process.argv[2] ?? 40);
const PERINTAH = process.argv.length > 3 ? process.argv.slice(3) : ['node', 'dist/server.mjs'];
const PORT = 3900 + Math.floor(Math.random() * 90);
const UKUR_MS = 20_000;
const tunggu = (ms: number) => new Promise((r) => setTimeout(r, ms));

const lahir = performance.now();
const proses = spawn(PERINTAH[0]!, PERINTAH.slice(1), {
  env: { ...process.env, PORT: String(PORT), DATABASE_URL: undefined, NODE_ENV: 'production' },
  stdio: 'ignore',
  detached: true,
});
for (;;) {
  try {
    if ((await fetch(`http://127.0.0.1:${PORT}/health`)).ok) break;
  } catch {
    // belum menyala
  }
  await tunggu(10);
}
console.log(`menyala dalam ${Math.round(performance.now() - lahir)} ms`);

/** Pid yang benar-benar memegang port: `npx`/`pnpm` cuma pembungkus. */
function anak(pid: number): number[] {
  const isi = readFileSync(`/proc/${pid}/task/${pid}/children`, 'utf8').trim();
  return isi === '' ? [pid] : [pid, ...isi.split(' ').flatMap((x) => anak(Number(x)))];
}
const semua = anak(proses.pid!);
const jiffies = (): number =>
  semua.reduce((n, pid) => {
    const s = readFileSync(`/proc/${pid}/stat`, 'utf8').split(') ')[1]!.split(' ');
    return n + Number(s[11]) + Number(s[12]);
  }, 0);
const rssMb = (): number =>
  semua.reduce((n, pid) => {
    const m = /VmRSS:\s+(\d+)/.exec(readFileSync(`/proc/${pid}/status`, 'utf8'));
    return n + Number(m?.[1] ?? 0) / 1024;
  }, 0);
console.log(`memori diam: ${rssMb().toFixed(0)} MB`);

const soket: Socket[] = [];
interface Balasan {
  ok: boolean;
  data: { roomCode: string };
}
const minta = (s: Socket, nama: string, isi?: unknown): Promise<Balasan> =>
  new Promise((r) => (isi === undefined ? s.emit(nama, r) : s.emit(nama, isi, r)));
async function pemain(): Promise<Socket> {
  const s = io(`http://127.0.0.1:${PORT}`, { transports: ['websocket'], forceNew: true });
  await new Promise<void>((r) => s.on('connect', () => r()));
  s.on('net:ping', (balas: () => void) => balas());
  soket.push(s);
  return s;
}

const jarak: number[] = [];
let byte = 0;
for (let i = 0; i < ROOM; i++) {
  const a = await pemain();
  const b = await pemain();
  const dibuat = await minta(a, 'room:create', {
    nickname: 'Satu',
    avatar: 'fox',
    settings: { maxPlayers: 4, targetScore: 4000, timeLimitSec: 300 },
  });
  await minta(b, 'room:join', { roomCode: dibuat.data.roomCode, nickname: 'Dua', avatar: 'cat' });
  await minta(a, 'room:addBot', { difficulty: 'hard' });
  await minta(a, 'room:addBot', { difficulty: 'hard' });
  a.emit('player:ready', { ready: true });
  b.emit('player:ready', { ready: true });
  await tunggu(5);
  const mulai = await minta(a, 'game:start');
  if (!mulai.ok) throw new Error(`gagal mulai: ${JSON.stringify(mulai)}`);
  let lalu = 0;
  a.on('game:tick', () => {
    const kini = performance.now();
    if (lalu > 0) jarak.push(kini - lalu);
    lalu = kini;
  });
  a.io.engine.on('packet', (p: { data?: string }) => (byte += p.data?.length ?? 0));
}
await tunggu(4500);

jarak.length = 0;
byte = 0;
const j0 = jiffies();
const t0 = performance.now();
await tunggu(UKUR_MS);
const detik = (performance.now() - t0) / 1000;
const cpu = (jiffies() - j0) / 100 / detik;
jarak.sort((x, y) => x - y);
console.log(
  `${ROOM} room, ${ROOM * 2} pemain + ${ROOM * 2} bot: CPU ${(cpu * 100).toFixed(1)}% satu inti ` +
    `(${((cpu * 100) / ROOM).toFixed(3)}% per room), memori ${rssMb().toFixed(0)} MB`,
);
console.log(
  `jarak tick: median ${jarak[jarak.length >> 1]!.toFixed(0)} ms, p99 ${jarak[Math.floor(jarak.length * 0.99)]!.toFixed(0)} ms; ` +
    `kiriman ${(byte / ROOM / detik / 1024).toFixed(1)} KB/dtk per pemain`,
);
soket.forEach((s) => s.close());
process.kill(-proses.pid!, 'SIGKILL');
process.exit(0);
