import { randomUUID } from 'node:crypto';
import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import type { ChatMessage, ClientToServerEvents, ServerToClientEvents } from '@pixelmatrix/shared';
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
});
