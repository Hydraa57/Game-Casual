import { randomUUID } from 'node:crypto';
import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import { FACE_BYTES, FACE_LENGTH, FACE_VERSION } from '@pixelmatrix/shared';
import type {
  ChatMessage,
  ClientToServerEvents,
  EmotePayload,
  ServerToClientEvents,
} from '@pixelmatrix/shared';
import { Server } from 'socket.io';
import { io as connect } from 'socket.io-client';
import type { Socket } from 'socket.io-client';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { RoomManager } from '../rooms/RoomManager';
import { SessionRegistry } from '../rooms/sessions';
import { registerHandlers } from './handlers';
import type { GameSocket, MatchHooks } from './handlers';

type Client = Socket<ServerToClientEvents, ClientToServerEvents>;

const match: MatchHooks = {
  onStart: () => undefined,
  onClick: () => undefined,
  onPlayerLeft: () => undefined,
  scoresOf: () => new Map(),
  snapshotOf: () => null,
};

/** Server sungguhan di port acak; yang diuji justru kelakuan koneksinya. */
describe('koneksi dan kursi', () => {
  let http: ReturnType<typeof createServer>;
  let io: Server<ClientToServerEvents, ServerToClientEvents>;
  let rooms: RoomManager;
  let sessions: SessionRegistry;
  let clients: Client[];
  let latest: GameSocket | undefined;

  beforeEach(async () => {
    http = createServer();
    io = new Server(http);
    rooms = new RoomManager();
    sessions = new SessionRegistry();
    clients = [];
    io.on('connection', (socket) => {
      latest = socket;
      registerHandlers(socket, { io, rooms, match, sessions });
    });
    await new Promise<void>((resolve) => http.listen(0, resolve));
  });

  afterEach(async () => {
    delete process.env.AUTH_SECRET;
    for (const client of clients) client.close();
    await io.close();
  });

  async function client(delayMs = 0): Promise<Client> {
    const { port } = http.address() as AddressInfo;
    const socket: Client = connect(`http://127.0.0.1:${port}`, {
      transports: ['websocket'],
      forceNew: true,
      reconnection: false,
    });
    clients.push(socket);
    socket.on('net:ping', (reply) => {
      setTimeout(reply, delayMs);
    });
    await new Promise<void>((resolve) => socket.on('connect', resolve));
    return socket;
  }

  const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

  it('koneksi yang putus saat token diperiksa tidak meninggalkan room hantu', async () => {
    // Pemeriksaan token asinkron hanya kalau secret-nya ada; di situlah selanya.
    process.env.AUTH_SECRET = 'rahasia-untuk-test';
    const a = await client();
    latest!.on('room:create', () => latest!.disconnect(true));
    a.emit(
      'room:create',
      { nickname: 'Budi', avatar: 'fox', playerToken: 'bukan.token.sah' },
      () => undefined,
    );
    await wait(150);

    expect(rooms.roomCount).toBe(0);
    expect(sessions.size).toBe(0);
  });

  it('ping pemain terukur begitu ia duduk, tanpa menunggu giliran timer', async () => {
    const a = await client(30);
    const seen: (number | null)[] = [];
    a.on('room:state', (state) => seen.push(state.players[0]!.latencyMs));
    await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    await wait(250);

    expect(seen.at(-1)).toBeGreaterThanOrEqual(25);
  });

  it('ping yang tidak berubah tidak disiarkan ulang', async () => {
    const a = await client();
    let states = 0;
    a.on('room:state', () => (states += 1));
    await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    await wait(200);
    const settled = states;

    const data = latest!.data as { measurePing?: () => void };
    for (let i = 0; i < 5; i++) {
      data.measurePing!();
      await wait(30);
    }
    expect(states).toBe(settled);
  });

  it('ping yang belum dijawab tercatat, dan jawaban yang telat menghapusnya', async () => {
    const a = await client(300);
    const joined = await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    if (!joined.ok) throw new Error('gagal membuat room');
    const room = rooms.roomOf(joined.data.playerId)!;
    await wait(100);
    expect(room.get(joined.data.playerId)!.silentSince).not.toBeNull();
    await wait(400);
    expect(room.get(joined.data.playerId)!.silentSince).toBeNull();
  });

  it('teman yang meninggalkan aplikasinya di lobby langsung terlihat', async () => {
    const a = await client();
    const b = await client();
    const joined = await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    if (!joined.ok) throw new Error('gagal membuat room');
    await b.emitWithAck('room:join', {
      roomCode: joined.data.roomCode,
      nickname: 'Naya',
      avatar: 'cat',
    });
    const away: boolean[] = [];
    a.on('room:state', (state) =>
      away.push(state.players.find((p) => p.nickname === 'Naya')!.away),
    );
    b.emit('player:away', { away: true });
    await wait(80);
    expect(away.at(-1)).toBe(true);
    b.emit('player:away', { away: false });
    await wait(80);
    expect(away.at(-1)).toBe(false);
  });

  it('chat: kata kasar ditutup, dan laporannya memakai catatan server', async () => {
    const [a, b] = [await client(), await client()];
    const joined = await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    if (!joined.ok) throw new Error('gagal membuat room');
    expect((await a.emitWithAck('chat:send', { text: 'halo?' })).ok).toBe(false);
    await b.emitWithAck('room:join', {
      roomCode: joined.data.roomCode,
      nickname: 'Naya',
      avatar: 'cat',
    });
    const seen: ChatMessage[] = [];
    a.on('chat:message', (message) => seen.push(message));
    expect((await b.emitWithAck('chat:send', { text: 'dasar goblok' })).ok).toBe(true);
    await wait(50);
    expect(seen.map((message) => message.text)).toEqual(['dasar g*****']);

    const sent: { url: string; body: string }[] = [];
    vi.stubGlobal('fetch', (url: string, init: { body: string }) => {
      sent.push({ url, body: (JSON.parse(init.body) as { body: string }).body });
      return Promise.resolve(new Response('{}'));
    });
    const messageId = seen[0]!.id;
    expect((await b.emitWithAck('chat:report', { messageId })).ok).toBe(false);
    expect((await a.emitWithAck('chat:report', { messageId: randomUUID() })).ok).toBe(false);
    expect((await a.emitWithAck('chat:report', { messageId })).ok).toBe(true);
    vi.unstubAllGlobals();
    expect(sent).toHaveLength(1);
    expect(sent[0]!.url).toMatch(/\/chat-report$/);
    expect(JSON.parse(sent[0]!.body)).toMatchObject({
      message: messageId,
      nickname: 'Naya',
      text: 'dasar g*****',
      author: null,
    });
  });

  /** Muka pixel yang sah: versi, suara, baris mulut, lalu isi sembarang. */
  const muka = (isi: number, suara = 0, mulut = 50) => {
    const data = Buffer.alloc(FACE_BYTES, isi);
    data.set([FACE_VERSION, suara, mulut]);
    return data.toString('base64');
  };

  async function berdua() {
    const [a, b] = [await client(), await client()];
    const made = await a.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    if (!made.ok) throw new Error('gagal membuat room');
    const { roomCode } = made.data;
    const joined = await b.emitWithAck('room:join', { roomCode, nickname: 'Naya', avatar: 'cat' });
    if (!joined.ok) throw new Error('gagal bergabung');
    return { a, b, idA: made.data.playerId, idB: joined.data.playerId, roomCode };
  }

  it('emot sampai ke lawan saat main, tidak di lobby, dan ada batasnya', async () => {
    const { a, b, idA, roomCode } = await berdua();
    const seen: EmotePayload[] = [];
    const lama: string[] = [];
    b.on('match:emote', (payload) => seen.push(payload));
    b.on('match:reaction', ({ reaction }) => lama.push(reaction));

    a.emit('match:emote', { emote: 'ledek' });
    await wait(40);
    expect(seen, 'di lobby diabaikan').toEqual([]);

    rooms.byCode(roomCode)!.setStatus('playing');
    a.emit('match:emote', { emote: 'kasar' as 'ledek' });
    // Belum memasang muka, jadi permintaannya turun jadi emot biasa.
    a.emit('match:emote', { emote: 'haha', face: true });
    for (let i = 0; i < 9; i += 1) a.emit('match:emote', { emote: 'ayam' });
    await wait(60);
    expect(seen).toHaveLength(4);
    expect(seen.slice(0, 2)).toEqual([
      { playerId: idA, emote: 'haha', face: false },
      { playerId: idA, emote: 'ayam', face: false },
    ]);
    expect(lama, 'aplikasi lama tidak menampilkannya di tengah match').toEqual([]);
  });

  it('di layar hasil, aplikasi lama dan baru saling melihat', async () => {
    const { a, b, idA, idB, roomCode } = await berdua();
    rooms.byCode(roomCode)!.setStatus('finished');
    const diB: string[] = [];
    const diA: EmotePayload[] = [];
    b.on('match:reaction', ({ playerId, reaction }) => diB.push(`${playerId}:${reaction}`));
    a.on('match:emote', (payload) => diA.push(payload));

    a.emit('match:emote', { emote: 'haha' });
    a.emit('match:emote', { emote: 'badut' });
    await wait(40);
    expect(diB, 'yang tidak dikenal aplikasi lama tidak dikirim ke sana').toEqual([`${idA}:haha`]);

    diA.length = 0;
    b.emit('match:react', { reaction: 'api' });
    await wait(40);
    expect(diA).toEqual([{ playerId: idB, emote: 'api', face: false }]);
  });

  it('muka sendiri dikirim ke teman seroom, termasuk yang datang belakangan', async () => {
    const { a, b, idA, roomCode } = await berdua();
    const diB: (string | null)[] = [];
    b.on('player:face', ({ playerId, face }) => {
      expect(playerId).toBe(idA);
      diB.push(face);
    });
    for (const rusak of [
      '',
      'x'.repeat(FACE_LENGTH + 1),
      '!'.repeat(FACE_LENGTH),
      'A'.repeat(FACE_LENGTH),
      muka(7, 0, 41),
      muka(7, 0, 57),
      muka(1, 2),
    ]) {
      expect((await a.emitWithAck('player:face', { face: rusak })).ok, rusak.slice(0, 5)).toBe(
        false,
      );
    }
    expect((await a.emitWithAck('player:face', { face: muka(7) })).ok).toBe(true);
    await wait(30);
    expect(diB).toEqual([muka(7)]);

    const c = await client();
    const telat = await c.emitWithAck('room:join', { roomCode, nickname: 'Raka', avatar: 'owl' });
    expect(telat.ok && telat.data.faces).toEqual({ [idA]: muka(7) });

    rooms.byCode(roomCode)!.setStatus('playing');
    const seen: EmotePayload[] = [];
    b.on('match:emote', (payload) => seen.push(payload));
    a.emit('match:emote', { emote: 'ledek', face: true });
    a.emit('match:emote', { emote: 'ayam', face: true });
    await wait(40);
    expect(
      seen.map((payload) => payload.face),
      'ayam tidak punya versi muka',
    ).toEqual([true, false]);

    expect((await a.emitWithAck('player:face', { face: null })).ok).toBe(true);
    expect(rooms.byCode(roomCode)!.faceOf(idA)).toBeUndefined();
  });

  it('orang asing dari cari lawan tidak pernah menerima muka', async () => {
    const { a, b, roomCode } = await berdua();
    const room = rooms.byCode(roomCode)!;
    room.quickMatch = true;
    let sampai = 0;
    b.on('player:face', () => (sampai += 1));
    expect((await a.emitWithAck('player:face', { face: muka(3) })).ok).toBe(false);
    await wait(30);
    expect(sampai).toBe(0);
    expect(room.allFaces()).toEqual({});
  });

  it('laporan muka memakai gambar yang dipegang server', async () => {
    const { a, b, idA, idB } = await berdua();
    await a.emitWithAck('player:face', { face: muka(9) });
    const sent: string[] = [];
    vi.stubGlobal('fetch', (_url: string, init: { body: string }) => {
      sent.push((JSON.parse(init.body) as { body: string }).body);
      return Promise.resolve(new Response('{}'));
    });
    expect((await a.emitWithAck('face:report', { playerId: idA })).ok, 'diri sendiri').toBe(false);
    expect((await a.emitWithAck('face:report', { playerId: idB })).ok, 'tanpa muka').toBe(false);
    expect((await b.emitWithAck('face:report', { playerId: idA })).ok).toBe(true);
    vi.unstubAllGlobals();
    expect(sent).toHaveLength(1);
    expect(JSON.parse(sent[0]!)).toMatchObject({ nickname: 'Budi', text: `wajah:${muka(9)}` });
  });
});
