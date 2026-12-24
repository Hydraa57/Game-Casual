import { createServer } from 'node:http';
import type { AddressInfo } from 'node:net';
import type { ClientToServerEvents, ServerToClientEvents } from '@pixelmatrix/shared';
import { Server } from 'socket.io';
import { io as connect } from 'socket.io-client';
import type { Socket } from 'socket.io-client';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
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
});
