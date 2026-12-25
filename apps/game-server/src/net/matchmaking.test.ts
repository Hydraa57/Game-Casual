import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import type { ClientToServerEvents, JoinedRoom, ServerToClientEvents } from '@pixelmatrix/shared';
import { Server } from 'socket.io';
import { io as connect } from 'socket.io-client';
import type { Socket } from 'socket.io-client';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { Room } from '../rooms/Room';
import { RoomManager } from '../rooms/RoomManager';
import { SessionRegistry } from '../rooms/sessions';
import { registerHandlers } from './handlers';
import type { MatchHooks } from './handlers';
import { botFor, createMatchmaker, freeName } from './matchmaking';

type Client = Socket<ServerToClientEvents, ClientToServerEvents>;
const INTRO_MS = 80;

describe('cari lawan lewat koneksi sungguhan', () => {
  let http: ReturnType<typeof createServer>;
  let io: Server<ClientToServerEvents, ServerToClientEvents>;
  let rooms: RoomManager;
  let started: Room[];
  let clients: Client[];

  beforeEach(async () => {
    http = createServer();
    io = new Server(http);
    rooms = new RoomManager();
    started = [];
    clients = [];
    const sessions = new SessionRegistry();
    const match: MatchHooks = {
      onStart: (room) => {
        started.push(room);
        room.setStatus('playing');
      },
      onClick: () => undefined,
      onPlayerLeft: () => undefined,
      scoresOf: () => new Map(),
      snapshotOf: () => null,
    };
    const matchmaker = createMatchmaker(io, { rooms, match, sessions }, INTRO_MS);
    io.on('connection', (socket) => {
      registerHandlers(socket, { io, rooms, match, sessions, matchmaker });
    });
    await new Promise<void>((resolve) => http.listen(0, resolve));
  });

  afterEach(async () => {
    for (const client of clients) client.close();
    await io.close();
  });

  async function client(): Promise<Client> {
    const { port } = http.address() as AddressInfo;
    const socket: Client = connect(`http://127.0.0.1:${port}`, {
      transports: ['websocket'],
      forceNew: true,
      reconnection: false,
    });
    clients.push(socket);
    await new Promise<void>((resolve) => socket.on('connect', resolve));
    return socket;
  }
  const matched = (socket: Client) =>
    new Promise<JoinedRoom>((resolve) => socket.once('queue:matched', resolve));
  const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

  it('empat orang langsung sekamar dan match mulai sendiri', async () => {
    const people = await Promise.all([client(), client(), client(), client()]);
    const seats = people.map(matched);
    for (const [index, socket] of people.entries()) {
      const ack = await socket.emitWithAck('queue:join', { nickname: 'Budi', avatar: 'fox' });
      expect(ack.ok, `orang ke-${index + 1}`).toBe(true);
    }
    const joined = await Promise.all(seats);

    expect(new Set(joined.map((entry) => entry.roomCode)).size).toBe(1);
    expect(new Set(joined.map((entry) => entry.playerId)).size).toBe(4);
    const { players, quickMatch } = joined[3]!.roomState;
    expect(quickMatch).toBe(true);
    // Nama kembar dan avatar kembar dibedakan, seperti di room biasa.
    expect(players.map((player) => player.nickname)).toEqual([
      'Budi',
      'Budi 2',
      'Budi 3',
      'Budi 4',
    ]);
    expect(new Set(players.map((player) => player.avatar)).size).toBe(4);

    expect(started).toHaveLength(0);
    await wait(INTRO_MS + 60);
    expect(started).toHaveLength(1);
  });

  it('room cari lawan tidak bisa dimasuki lewat kode dan tidak punya lobby', async () => {
    const people = await Promise.all([client(), client(), client(), client()]);
    const seats = people.map(matched);
    for (const socket of people) {
      await socket.emitWithAck('queue:join', { nickname: 'Ani', avatar: 'cat' });
    }
    const { roomCode } = (await Promise.all(seats))[0]!;
    const stranger = await client();
    const ack = await stranger.emitWithAck('room:join', {
      roomCode,
      nickname: 'X9',
      avatar: 'owl',
    });
    expect(ack).toMatchObject({ ok: false, error: { code: 'ROOM_NOT_FOUND' } });

    const room = rooms.byCode(roomCode)!;
    room.setStatus('finished');
    people[0]!.emit('room:backToLobby');
    await wait(60);
    expect(room.currentStatus).toBe('finished');
  });

  it('keluar dari antrean, atau membuat room sendiri, membatalkan pencarian', async () => {
    const a = await client();
    const b = await client();
    await a.emitWithAck('queue:join', { nickname: 'Ani', avatar: 'cat' });
    a.emit('queue:leave');
    await wait(30);
    const first = await b.emitWithAck('queue:join', { nickname: 'Budi', avatar: 'fox' });
    expect(first).toMatchObject({ ok: true, data: { players: 1 } });

    await b.emitWithAck('room:create', { nickname: 'Budi', avatar: 'fox' });
    const again = await a.emitWithAck('queue:join', { nickname: 'Ani', avatar: 'cat' });
    expect(again).toMatchObject({ ok: true, data: { players: 1 } });
  });

  it('orang asing bisa bereaksi setelah match selesai, tapi tidak bisa berkirim teks', async () => {
    const [a, b] = await Promise.all([client(), client()]);
    const seats = [matched(a!), matched(b!)];
    await a!.emitWithAck('queue:join', { nickname: 'Budi', avatar: 'fox' });
    await b!.emitWithAck('queue:join', { nickname: 'Naya', avatar: 'cat' });
    const [seatA] = await Promise.all(seats);
    await wait(INTRO_MS + 60);
    const seen: string[] = [];
    b!.on('match:reaction', ({ playerId, reaction }) => {
      expect(playerId).toBe(seatA!.playerId);
      seen.push(reaction);
    });

    a!.emit('match:react', { reaction: 'api' });
    await wait(40);
    expect(seen, 'selama bermain diabaikan').toEqual([]);

    started[0]!.setStatus('finished');
    a!.emit('match:react', { reaction: 'haha' });
    a!.emit('match:react', { reaction: 'kasar' as 'haha' });
    for (let i = 0; i < 20; i += 1) a!.emit('match:react', { reaction: 'jempol' });
    await wait(80);
    expect(seen).toHaveLength(6);
    expect(seen.slice(0, 2)).toEqual(['haha', 'jempol']);

    const chat = await a!.emitWithAck('chat:send', { text: 'halo' });
    expect(chat.ok).toBe(false);
  }, 15_000);

  it('koneksi yang putus tidak tertinggal di antrean', async () => {
    const a = await client();
    await a.emitWithAck('queue:join', { nickname: 'Ani', avatar: 'cat' });
    a.close();
    await wait(60);
    const b = await client();
    const ack = await b.emitWithAck('queue:join', { nickname: 'Budi', avatar: 'fox' });
    expect(ack).toMatchObject({ ok: true, data: { players: 1 } });
  });
});

describe('aturan kecil cari lawan', () => {
  it('pemain baru mendapat bot yang mudah', () => {
    expect([1, 4, 5, 11, 12, 40].map(botFor)).toEqual([
      'easy',
      'easy',
      'medium',
      'medium',
      'hard',
      'hard',
    ]);
  });

  it('nama yang sudah dipakai diberi nomor tanpa melewati batas panjang', () => {
    const room = new RoomManager().create('p1', 'Muhamad12345', 'fox');
    expect(freeName(room, 'muhamad12345')).toBe('muhamad123 2');
    expect(freeName(room, 'Lain')).toBe('Lain');
  });
});
