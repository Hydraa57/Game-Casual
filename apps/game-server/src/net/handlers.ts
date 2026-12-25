import type { Server, Socket } from 'socket.io';
import { randomUUID } from 'node:crypto';
import {
  BOT_EMOTE_IDS,
  BOT_REACTION_DELAY_MS,
  CHAT_RATE_MAX,
  CHAT_RATE_WINDOW_MS,
  CHAT_REPORT_MAX,
  CHAT_REPORT_WINDOW_MS,
  EMOTE_RATE_MAX,
  EMOTE_RATE_WINDOW_MS,
  FACE_EMOTE_IDS,
  FACE_REPORT_PREFIX,
  PING_INTERVAL_MS,
  PING_TIMEOUT_MS,
  REACTION_IDS,
  REACTION_RATE_MAX,
  REACTION_RATE_WINDOW_MS,
  RECONNECT_GRACE_MS,
} from '@pixelmatrix/shared';
import type {
  ClientToServerEvents,
  EmoteId,
  ReactionId,
  ResyncPayload,
  RoomState,
  ServerToClientEvents,
} from '@pixelmatrix/shared';
import type { RoomManager } from '../rooms/RoomManager';
import type { Room } from '../rooms/Room';
import type { SessionRegistry } from '../rooms/sessions';
import { RateLimiter } from '../game/RateLimiter';
import { fail, socketError, succeed } from './errors';
import { identify } from './identity';
import type { Matchmaker } from './matchmaking';
import { reportChat } from '../persistence/accountApi';
import {
  addBotSchema,
  awaySchema,
  chatSchema,
  clickSchema,
  createRoomSchema,
  emoteSchema,
  faceSchema,
  joinQueueSchema,
  joinRoomSchema,
  reactSchema,
  readySchema,
  setTeamSchema,
  reconnectSchema,
  removeBotSchema,
  reportChatSchema,
  reportFaceSchema,
  updateSettingsSchema,
} from './schemas';

export type GameServer = Server<ClientToServerEvents, ServerToClientEvents>;
export type GameSocket = Socket<ClientToServerEvents, ServerToClientEvents>;

/**
 * Hook yang diisi oleh lapisan match (Patch 10). Dipisah supaya aturan lobby
 * bisa berdiri dan diuji sendiri tanpa game loop.
 */
export interface MatchHooks {
  readonly onStart: (room: Room, io: GameServer) => void;
  readonly onClick: (room: Room, playerId: string, pixelId: string) => void;
  readonly onPlayerLeft: (room: Room, playerId: string) => void;
  readonly scoresOf: (room: Room) => ReadonlyMap<string, { score: number; combo: number }>;
  /** Potret papan untuk pemain yang kembali; `null` kalau tidak ada match jalan. */
  readonly snapshotOf: (room: Room) => ResyncPayload | null;
}

export interface HandlerDeps {
  readonly io: GameServer;
  readonly rooms: RoomManager;
  readonly match: MatchHooks;
  readonly sessions: SessionRegistry;
  /** Tidak ada berarti server ini tidak melayani cari lawan. */
  readonly matchmaker?: Matchmaker;
  /**
   * Penunda pengeluaran pemain yang koneksinya putus. Bisa disuntik supaya
   * masa tenggang bisa diuji tanpa benar-benar menunggu 45 detik.
   */
  readonly schedule?: (fn: () => void, ms: number) => NodeJS.Timeout;
}

/**
 * Kursi pemain terikat ke socket, bukan sebaliknya.
 *
 * `socket.data` adalah satu-satunya tempat yang umurnya persis sama dengan
 * koneksinya, jadi id kursi disimpan di sini alih-alih di peta global yang
 * harus dibersihkan sendiri.
 */
interface SocketData {
  playerId?: string;
  pingTimer?: NodeJS.Timeout;
  /**
   * Kapan ping terakhir dikirim; `undefined` berarti tidak ada yang menunggu
   * balasan. Dipakai supaya hanya ada SATU ping di udara per socket — koneksi
   * lambat yang belum sempat membalas tidak boleh ditumpuki ping berikutnya,
   * karena antreannya sendiri akan membuat sampel setelahnya makin buruk.
   */
  pingSentAt?: number;
  /** Ambil satu sampel sekarang; dipakai timer berkala dan saat baru duduk. */
  measurePing?: () => void;
  /** Batas waktu sampel yang sedang berjalan; dibersihkan saat socket tutup. */
  pingTimeout?: NodeJS.Timeout;
}

const seatOf = (socket: GameSocket): string | undefined => (socket.data as SocketData).playerId;

/**
 * Ikat socket ke sebuah kursi.
 *
 * `socket.join(playerId)` itu yang membuat seluruh `io.to(playerId).emit(...)`
 * di Match tetap benar tanpa diubah sama sekali: dulu itu bekerja karena
 * `socket.id` otomatis menjadi room di Socket.IO, dan sekarang kursinya
 * dijadikan room secara eksplisit. Tanpa baris ini, setiap pesan pribadi
 * (klik ditolak, tereliminasi) akan terkirim ke ruang kosong.
 */
export function bindSeat(socket: GameSocket, playerId: string): void {
  const data = socket.data as SocketData;
  data.playerId = playerId;
  void socket.join(playerId);
  // Diukur begitu duduk, tidak menunggu giliran timer: penyetaraan ping butuh
  // angka ini sejak ronde pertama, dan lobby terlihat mati tanpa angka.
  setImmediate(() => data.measurePing?.());
}

/** Latensi dalam langkah 10 ms, seteliti yang berguna ditampilkan. */
function latencyStep(room: Room, playerId: string): number | null {
  const ms = room.get(playerId)?.latencyMs ?? null;
  return ms === null ? null : Math.round(ms / 10);
}

/**
 * Masih layak didudukkan setelah menunggu pemeriksaan token?
 *
 * Pemeriksaan itu asinkron, dan koneksi bisa putus persis di selanya. Peristiwa
 * `disconnect`-nya sudah lewat, jadi kursi yang dibuat sesudahnya tidak akan
 * pernah dibersihkan siapa pun: room-nya berisi pemain yang tidak pernah ada.
 */
function stillHere(socket: GameSocket, deps: HandlerDeps): boolean {
  if (!socket.connected) return false;
  // Dua permintaan yang berdempetan sama-sama lolos dari pembersihan pertama.
  leaveCurrentRoom(socket, deps);
  return true;
}

/**
 * Timer pengeluaran per kursi, dipakai bersama seluruh koneksi.
 *
 * Modul-level dan bukan per-socket dengan sengaja: yang menunggu adalah KURSI,
 * dan justru socket yang memasangnya sudah mati. Socket baru yang datang harus
 * bisa menemukan lalu membatalkan timer itu.
 */
const evictions = new Map<string, NodeJS.Timeout>();

/**
 * Batas kirim chat per pemain, dipakai bersama seluruh koneksi.
 *
 * Modul-level seperti `evictions` dan untuk alasan yang sama: yang dibatasi
 * adalah pemainnya, dan reconnect tidak boleh menjadi cara mengosongkan
 * hitungannya.
 */
const chatLimiter = new RateLimiter(CHAT_RATE_MAX, CHAT_RATE_WINDOW_MS);
const reactionLimiter = new RateLimiter(REACTION_RATE_MAX, REACTION_RATE_WINDOW_MS);
const emoteLimiter = new RateLimiter(EMOTE_RATE_MAX, EMOTE_RATE_WINDOW_MS);
const faceLimiter = new RateLimiter(5, 60_000);
const reportLimiter = new RateLimiter(CHAT_REPORT_MAX, CHAT_REPORT_WINDOW_MS);

const isReaction = (emote: EmoteId): emote is ReactionId =>
  (REACTION_IDS as readonly string[]).includes(emote);

/**
 * Siarkan satu emot ke seisi room.
 *
 * Aplikasi 1.4.0 ke bawah hanya mendengar `match:reaction`, dan hanya punya
 * tempat menampilkannya di layar hasil. Yang baru mengabaikan event lama itu.
 */
function sendEmote(io: GameServer, room: Room, playerId: string, emote: EmoteId, face: boolean) {
  io.to(room.code).emit('match:emote', { playerId, emote, face });
  if (isReaction(emote) && room.currentStatus === 'finished') {
    io.to(room.code).emit('match:reaction', { playerId, reaction: emote });
  }
}

/** Kapan bot di room ini terakhir membalas; satu bot yang cerewet itu mengganggu. */
const botRepliedAt = new WeakMap<Room, number>();

/** Melawan bot tidak harus terasa seperti bicara dengan tembok. */
function letBotReply(io: GameServer, rooms: RoomManager, room: Room): void {
  const bots = room.allPlayers().filter((player) => player.bot !== null);
  const bot = bots[Math.floor(Math.random() * bots.length)];
  if (bot === undefined || Math.random() < 0.35) return;
  if (Date.now() - (botRepliedAt.get(room) ?? 0) < EMOTE_RATE_WINDOW_MS / 2) return;
  botRepliedAt.set(room, Date.now());
  const emote = BOT_EMOTE_IDS[Math.floor(Math.random() * BOT_EMOTE_IDS.length)]!;
  setTimeout(() => {
    if (rooms.byCode(room.code) !== room || room.currentStatus === 'waiting') return;
    sendEmote(io, room, bot.id, emote, false);
  }, BOT_REACTION_DELAY_MS);
}

/**
 * Pasang handler yang tidak bisa menjatuhkan proses.
 *
 * Satu proses melayani SEMUA room. Tanpa batas kesalahan di sini, satu
 * exception dari satu pemain akan mengakhiri setiap match yang sedang berjalan
 * di server itu — bukan hanya miliknya. Zod sudah menyaring bentuk payload,
 * tapi ia tidak menjamin tidak ada bug di jalur setelahnya.
 *
 * Yang gagal hanya SATU aksi: pemainnya tidak mendapat balasan (atau mendapat
 * error), dan semua orang lain terus bermain.
 */
function on<E extends keyof ClientToServerEvents>(
  socket: GameSocket,
  event: E,
  handler: ClientToServerEvents[E],
): void {
  const guarded = (...args: unknown[]): void => {
    try {
      (handler as (...a: unknown[]) => void)(...args);
    } catch (error) {
      console.error(`[game-server] handler ${String(event)} gagal`, error);
      // Argumen terakhir adalah ack kalau event ini punya. Pemain yang menunggu
      // balasan tidak boleh menggantung selamanya karena ada bug di sini.
      const ack = args.at(-1);
      if (typeof ack === 'function') (ack as (result: unknown) => void)(fail('INVALID_PAYLOAD'));
    }
  };

  // Socket.IO tidak bisa menyatukan overload `on` untuk parameter tipe generik,
  // jadi pemasangannya dilakukan lewat tipe yang dilonggarkan. Keamanan tipe
  // yang sesungguhnya sudah dijaga di parameter `handler` di atas.
  (socket.on as (event: string, listener: (...args: unknown[]) => void) => void)(
    event as string,
    guarded,
  );
}

export function registerHandlers(socket: GameSocket, deps: HandlerDeps): void {
  const { io, rooms, match, sessions, schedule = setTimeout } = deps;

  const broadcastState = (room: Room): void => {
    io.to(room.code).emit('room:state', stateOf(room, match));
  };

  startPingLoop(socket, deps, broadcastState);

  on(socket, 'room:create', (payload, ack) => {
    const parsed = createRoomSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    // Satu socket hanya boleh berada di satu room; tinggalkan yang lama dulu.
    leaveCurrentRoom(socket, deps);

    void identify(parsed.data.playerToken).then((account) => {
      if (!stillHere(socket, deps)) return;
      const seat = sessions.open();
      const room = rooms.create(
        seat.playerId,
        // Nama dari TOKEN menang atas nickname yang dikirim client. Kalau tidak,
        // pemain bisa login sebagai satu akun tapi tercatat di riwayat dengan
        // nama lain — dan papan skor jadi tidak cocok dengan riwayatnya.
        account?.username ?? parsed.data.nickname,
        account?.avatar ?? parsed.data.avatar,
        parsed.data.settings,
        account?.userId ?? null,
      );
      bindSeat(socket, seat.playerId);
      void socket.join(room.code);
      ack(
        succeed({
          roomCode: room.code,
          playerId: seat.playerId,
          roomState: stateOf(room, match),
          sessionKey: seat.sessionKey,
          chat: room.recentChat(),
          faces: room.allFaces(),
        }),
      );
      broadcastState(room);
    });
  });

  on(socket, 'room:join', (payload, ack) => {
    const parsed = joinRoomSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    leaveCurrentRoom(socket, deps);

    void identify(parsed.data.playerToken).then((account) => {
      if (!stillHere(socket, deps)) return;
      const seat = sessions.open();
      const result = rooms.join(
        parsed.data.roomCode,
        seat.playerId,
        account?.username ?? parsed.data.nickname,
        account?.avatar ?? parsed.data.avatar,
        account?.userId ?? null,
      );
      if (!result.ok) {
        // Kursi yang gagal dipakai harus ditutup, kalau tidak registry-nya
        // tumbuh setiap kali ada orang salah memasukkan kode room.
        sessions.close(seat.playerId);
        ack(fail(result.code));
        return;
      }

      bindSeat(socket, seat.playerId);
      void socket.join(result.room.code);
      ack(
        succeed({
          roomCode: result.room.code,
          playerId: seat.playerId,
          roomState: stateOf(result.room, match),
          sessionKey: seat.sessionKey,
          chat: result.room.recentChat(),
          faces: result.room.allFaces(),
        }),
      );
      broadcastState(result.room);
    });
  });

  /**
   * Cari lawan acak.
   *
   * Balasannya hanya berarti "kamu sudah di antrean". Kursinya baru ada saat
   * lawannya ketemu, dan itu dikabarkan lewat `queue:matched`.
   */
  on(socket, 'queue:join', (payload, ack) => {
    const parsed = joinQueueSchema.safeParse(payload);
    if (!parsed.success || !deps.matchmaker) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    leaveCurrentRoom(socket, deps);

    void identify(parsed.data.playerToken).then((account) => {
      if (!stillHere(socket, deps)) return;
      const status = deps.matchmaker?.join({
        key: socket.id,
        socket,
        userId: account?.userId ?? null,
        nickname: account?.username ?? parsed.data.nickname,
        avatar: account?.avatar ?? parsed.data.avatar,
        level: parsed.data.level ?? 1,
      });
      ack(status ? succeed(status) : fail('ALREADY_IN_QUEUE'));
    });
  });

  on(socket, 'queue:leave', () => {
    deps.matchmaker?.leave(socket);
  });

  /**
   * Klaim kembali kursi yang masih ditahan.
   *
   * Perhatikan apa yang TIDAK diperiksa di sini: room penuh, dan match sudah
   * berjalan. Keduanya menolak pendatang baru, tapi pemain ini bukan pendatang
   * — kursinya sudah dihitung di kapasitas room dan skornya masih ada di match.
   * Menerapkan pemeriksaan itu di jalur ini akan menolak tepat orang yang
   * seharusnya diterima.
   */
  on(socket, 'room:reconnect', (payload, ack) => {
    const parsed = reconnectSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = sessions.resolve(parsed.data.sessionKey);
    const room = playerId === undefined ? undefined : rooms.roomOf(playerId);
    if (playerId === undefined || !room || !room.has(playerId)) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }

    // Kursi diselamatkan sebelum masa tenggangnya habis.
    const pending = evictions.get(playerId);
    if (pending !== undefined) {
      clearTimeout(pending);
      evictions.delete(playerId);
    }

    room.setConnected(playerId, true);
    bindSeat(socket, playerId);
    void socket.join(room.code);

    ack(
      succeed({
        roomCode: room.code,
        playerId,
        roomState: stateOf(room, match),
        sessionKey: parsed.data.sessionKey,
        chat: room.recentChat(),
        faces: room.allFaces(),
      }),
    );
    broadcastState(room);
  });

  on(socket, 'game:requestResync', (ack) => {
    const playerId = seatOf(socket);
    const room = playerId === undefined ? undefined : rooms.roomOf(playerId);
    if (!room) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    ack(succeed(match.snapshotOf(room)));
  });

  on(socket, 'match:react', (payload) => {
    const parsed = reactSchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || playerId === undefined || room?.currentStatus !== 'finished') return;
    if (!reactionLimiter.allow(playerId, Date.now())) return;
    sendEmote(io, room, playerId, parsed.data.reaction, false);
    letBotReply(io, rooms, room);
  });

  on(socket, 'match:emote', (payload) => {
    const parsed = emoteSchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || playerId === undefined || !room) return;
    // Di lobby sudah ada obrolan; emot baru berarti begitu match-nya mulai.
    if (room.currentStatus === 'waiting') return;
    if (!emoteLimiter.allow(playerId, Date.now())) return;
    const { emote, face } = parsed.data;
    const withFace =
      face === true &&
      room.faceOf(playerId) !== undefined &&
      (FACE_EMOTE_IDS as readonly string[]).includes(emote);
    sendEmote(io, room, playerId, emote, withFace);
    letBotReply(io, rooms, room);
  });

  on(socket, 'player:face', (payload, ack) => {
    const parsed = faceSchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || playerId === undefined || !room) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    if (!faceLimiter.allow(playerId, Date.now())) {
      ack(fail('RATE_LIMITED'));
      return;
    }
    if (!room.setFace(playerId, parsed.data.face)) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    socket.to(room.code).emit('player:face', { playerId, face: parsed.data.face });
    ack(succeed(null));
  });

  on(socket, 'face:report', (payload, ack) => {
    const parsed = reportFaceSchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    const target = parsed.success ? room?.get(parsed.data.playerId) : undefined;
    const face = target && room?.faceOf(target.id);
    if (!room || !target || face === undefined || target.id === playerId || !playerId) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    if (!reportLimiter.allow(playerId, Date.now())) {
      ack(fail('RATE_LIMITED'));
      return;
    }
    void reportChat({
      message: randomUUID(),
      nickname: target.nickname,
      // Awalannya yang membedakan laporan muka dari laporan pesan.
      text: `${FACE_REPORT_PREFIX}${face}`,
      sentAt: Date.now(),
      author: target.userId,
      reporter: room.get(playerId)?.userId ?? null,
    }).then((stored) => ack(stored ? succeed(null) : fail('INVALID_PAYLOAD')));
  });

  on(socket, 'chat:send', (payload, ack) => {
    const parsed = chatSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    const player = playerId === undefined ? undefined : room?.get(playerId);
    if (!room || playerId === undefined || !player) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    // Aturannya ditegakkan DI SINI, bukan cuma di UI: tombol yang dinonaktifkan
    // di client sekadar petunjuk, dan siapa pun bisa mengirim event ini langsung.
    const verdict = room.canChat();
    if (verdict !== 'ok') {
      ack(fail(verdict === 'playing' ? 'GAME_IN_PROGRESS' : 'NOT_ENOUGH_PLAYERS'));
      return;
    }
    if (!chatLimiter.allow(playerId, Date.now())) {
      ack(fail('RATE_LIMITED'));
      return;
    }

    const message = {
      id: randomUUID(),
      playerId,
      nickname: player.nickname,
      avatar: player.avatar,
      text: parsed.data.text,
      // Jam SERVER. Kalau jam pengirim yang dipakai, HP yang tanggalnya salah
      // akan membuat pesannya melompat ke urutan yang aneh bagi semua orang.
      at: Date.now(),
    };
    room.addChatMessage(message);
    io.to(room.code).emit('chat:message', message);
    ack(succeed(null));
  });

  on(socket, 'chat:report', (payload, ack) => {
    const parsed = reportChatSchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || playerId === undefined || !room) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    const message = room.chatMessage(parsed.data.messageId);
    if (!message || message.playerId === playerId) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }
    if (!reportLimiter.allow(playerId, Date.now())) {
      ack(fail('RATE_LIMITED'));
      return;
    }
    void reportChat({
      message: message.id,
      nickname: message.nickname,
      text: message.text,
      sentAt: message.at,
      author: room.get(message.playerId)?.userId ?? null,
      reporter: room.get(playerId)?.userId ?? null,
    }).then((stored) => ack(stored ? succeed(null) : fail('INVALID_PAYLOAD')));
  });

  /**
   * Isi kursi kosong dengan lawan buatan.
   *
   * Host saja dan hanya di lobby — sama seperti `room:updateSettings`, dan
   * untuk alasan yang sama: menambah peserta di tengah match berarti masuk
   * dengan skor awal yang tidak sebanding.
   */
  on(socket, 'room:addBot', (payload, ack) => {
    const parsed = addBotSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    if (!room.isHost(playerId)) {
      ack(fail('NOT_HOST'));
      return;
    }
    if (room.currentStatus !== 'waiting') {
      ack(fail('GAME_IN_PROGRESS'));
      return;
    }
    if (room.isFull) {
      ack(fail('ROOM_FULL'));
      return;
    }

    if (rooms.addBot(room, parsed.data.difficulty) === null) {
      ack(fail('ROOM_FULL'));
      return;
    }
    ack(succeed(stateOf(room, match)));
    broadcastState(room);
  });

  on(socket, 'room:removeBot', (payload, ack) => {
    const parsed = removeBotSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    if (!room.isHost(playerId)) {
      ack(fail('NOT_HOST'));
      return;
    }
    if (room.currentStatus !== 'waiting') {
      ack(fail('GAME_IN_PROGRESS'));
      return;
    }
    // `removeBot` menolak id yang bukan bot, jadi event ini tidak bisa dipakai
    // sebagai cara host menendang pemain manusia lewat pintu belakang.
    if (!rooms.removeBot(room, parsed.data.botId)) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    ack(succeed(stateOf(room, match)));
    broadcastState(room);
  });

  on(socket, 'room:leave', () => {
    leaveCurrentRoom(socket, deps);
  });

  on(socket, 'room:backToLobby', () => {
    const room = roomOfSocket(socket, rooms);
    // Room cari lawan tidak punya lobby: isinya orang asing yang sudah selesai.
    if (!room || room.quickMatch || room.currentStatus !== 'finished') return;

    room.setStatus('waiting');
    room.resetReady();
    broadcastState(room);
  });

  on(socket, 'room:updateSettings', (payload, ack) => {
    const parsed = updateSettingsSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    if (!room.isHost(playerId)) {
      ack(fail('NOT_HOST'));
      return;
    }
    if (room.currentStatus !== 'waiting') {
      ack(fail('GAME_IN_PROGRESS'));
      return;
    }

    room.updateSettings(parsed.data.settings);
    const state = stateOf(room, match);
    ack(succeed(state));
    broadcastState(room);
  });

  /**
   * Pindah regu. Setiap pemain untuk dirinya sendiri, bukan hak host.
   *
   * Sengaja BUKAN hak host, tidak seperti pengaturan room dan bot. Di lobby HP,
   * host yang harus menyeret delapan orang ke tempatnya berarti tujuh orang
   * menunggu satu orang mengetuk — dan penyeimbangan otomatis sudah menaruh
   * semua orang di tempat yang wajar sejak mereka masuk. Tombol ini hanya untuk
   * yang ingin main bareng teman tertentu.
   */
  on(socket, 'room:setTeam', (payload, ack) => {
    const parsed = setTeamSchema.safeParse(payload);
    if (!parsed.success) {
      ack(fail('INVALID_PAYLOAD'));
      return;
    }

    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    if (room.currentStatus !== 'waiting') {
      ack(fail('GAME_IN_PROGRESS'));
      return;
    }
    const hasil = room.setTeam(playerId, parsed.data.team);
    if (hasil === 'rejected') {
      ack(fail('TEAM_FULL'));
      return;
    }

    // Kesiapan dibatalkan HANYA kalau ia benar-benar berpindah. Susunan regu
    // adalah bagian dari apa yang dia setujui saat menekan "siap", jadi pindah
    // sisi setelah itu berarti match bisa dimulai dalam susunan yang belum
    // pernah dia lihat. Tapi "pindah" ke regu yang sudah ditempati tidak
    // mengubah apa pun, dan membatalkan kesiapan di situ hanya membuat lobby
    // yang sudah siap semua kembali menunggu tanpa sebab yang terlihat.
    if (hasil === 'moved') room.setReady(playerId, false);
    ack(succeed(stateOf(room, match)));
    broadcastState(room);
  });

  on(socket, 'player:ready', (payload) => {
    const parsed = readySchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || !room || playerId === undefined) return;

    room.setReady(playerId, parsed.data.ready);
    broadcastState(room);
  });

  on(socket, 'game:start', (ack) => {
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) {
      ack(fail('NOT_IN_ROOM'));
      return;
    }
    if (!room.isHost(playerId)) {
      ack(fail('NOT_HOST'));
      return;
    }
    if (room.currentStatus !== 'waiting') {
      ack(fail('GAME_IN_PROGRESS'));
      return;
    }
    // Alasannya dibedakan, bukan satu NOT_ENOUGH_PLAYERS untuk semuanya:
    // lobby 3v1 yang sudah penuh akan menampilkan "kurang pemain", dan tidak
    // ada seorang pun yang akan menebak bahwa yang harus dilakukan adalah
    // pindah sisi.
    const blocker = room.startBlocker();
    if (blocker !== 'ok') {
      ack(fail(blocker === 'unevenTeams' ? 'UNEVEN_TEAMS' : 'NOT_ENOUGH_PLAYERS'));
      return;
    }

    ack(succeed(null));
    match.onStart(room, io);
  });

  on(socket, 'game:click', (payload) => {
    const parsed = clickSchema.safeParse(payload);
    if (!parsed.success) {
      socket.emit('error', socketError('INVALID_PAYLOAD'));
      return;
    }
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!room || playerId === undefined) return;

    match.onClick(room, playerId, parsed.data.pixelId);
  });

  on(socket, 'player:away', (payload) => {
    const parsed = awaySchema.safeParse(payload);
    const playerId = seatOf(socket);
    const room = roomOfSocket(socket, rooms);
    if (!parsed.success || !room || playerId === undefined) return;

    // Selama match kabarnya ikut `game:tick`; hanya lobby yang perlu disiarkan.
    if (room.setAway(playerId, parsed.data.away) && room.currentStatus !== 'playing') {
      broadcastState(room);
    }
  });

  /**
   * Koneksi putus BUKAN berarti pemainnya keluar.
   *
   * Ini perubahan perilaku terpenting di patch ini. Dulu disconnect langsung
   * memanggil `leaveCurrentRoom`, jadi kehilangan sinyal sedetik pun sama
   * artinya dengan menyerah: kursi hilang, skor hilang, dan satu-satunya jalan
   * kembali adalah masuk room baru dari awal — yang bahkan tidak mungkin
   * selagi match masih berjalan.
   *
   * Sekarang kursinya ditahan dan pengeluarannya dijadwalkan. Kalau pemain
   * kembali sebelum tenggangnya habis, jadwal itu dibatalkan.
   */
  socket.on('disconnect', () => {
    deps.matchmaker?.leave(socket);
    const playerId = seatOf(socket);
    const room = playerId === undefined ? undefined : rooms.roomOf(playerId);
    if (playerId === undefined || !room) return;

    room.setConnected(playerId, false);
    io.to(room.code).emit('room:state', stateOf(room, match));

    evictions.set(
      playerId,
      schedule(() => {
        evictions.delete(playerId);
        // Diperiksa lagi karena keadaan bisa berubah selama menunggu: pemain
        // mungkin sudah kembali lewat socket lain, atau room-nya sudah bubar.
        const current = rooms.roomOf(playerId);
        if (!current || current.get(playerId)?.connected === true) return;
        evict(playerId, deps);
      }, RECONNECT_GRACE_MS),
    );
  });
}

/**
 * Ukur latensi pemain secara berkala, dari sisi SERVER.
 *
 * Server mengirim paket kosong dan menghitung berapa lama ack-nya kembali.
 * Arahnya sengaja begini dan bukan client yang melapor: di papan rebutan,
 * latensi menentukan siapa yang menang klik, jadi ia adalah hal yang paling
 * masuk akal untuk dibohongi. Angka yang dilaporkan client hanyalah klaim —
 * yang ini adalah pengukuran.
 *
 * Hasilnya disiarkan ulang hanya SAAT DI LOBBY. Selama match, `game:tick` sudah
 * membawa `latencyMs` di scoreboard-nya empat kali sedetik; menyiarkan
 * `room:state` di atasnya berarti mengirim dua kali data yang sama.
 */
function startPingLoop(
  socket: GameSocket,
  { rooms }: HandlerDeps,
  broadcastState: (room: Room) => void,
): void {
  const data = socket.data as SocketData;

  data.measurePing = () => {
    const playerId = seatOf(socket);
    const room = playerId === undefined ? undefined : rooms.roomOf(playerId);
    // Sebelum masuk room tidak ada yang perlu diukur: tidak ada lawan yang
    // ingin tahu, dan tidak ada tempat menyimpan angkanya.
    if (playerId === undefined || !room) return;
    if (data.pingSentAt !== undefined) return;

    const sentAt = Date.now();
    data.pingSentAt = sentAt;

    /**
     * Selesaikan sampel ini SEKALI saja, entah karena dibalas atau kehabisan
     * waktu. Penjaga `settled` yang membuat balasan telat diabaikan alih-alih
     * dipakai: HP yang bangun setelah 40 detik akan membalas dengan RTT 40
     * detik, dan itu bukan ukuran koneksinya — itu ukuran berapa lama layarnya
     * mati.
     */
    let settled = false;
    const settle = (rtt: number | null): void => {
      if (settled) return;
      settled = true;
      if (data.pingTimeout !== undefined) clearTimeout(data.pingTimeout);
      data.pingTimeout = undefined;
      data.pingSentAt = undefined;

      // Kursinya dibaca ULANG, tidak dipakai dari closure: balasan bisa tiba
      // setelah pemainnya keluar atau pindah room, dan menulis latensi ke kursi
      // lama berarti menaruh angka di pemain yang salah.
      const current = seatOf(socket);
      const currentRoom = current === undefined ? undefined : rooms.roomOf(current);
      if (current === undefined || !currentRoom) return;

      const before = latencyStep(currentRoom, current);
      if (rtt === null) currentRoom.clearLatency(current);
      else currentRoom.setLatency(current, rtt);
      // Lobby penuh berarti delapan sampel tiap tiga detik, dan masing-masing
      // dulu menyiarkan SELURUH keadaan room ke delapan orang walau angkanya
      // cuma bergeser semilidetik. Yang disiarkan hanya perubahan yang terlihat.
      if (currentRoom.currentStatus !== 'playing' && latencyStep(currentRoom, current) !== before) {
        broadcastState(currentRoom);
      }
    };

    // Batas waktu ini yang menutup bug "ping hilang sendiri". Tanpanya, satu
    // balasan yang tidak pernah datang menahan `pingSentAt` selamanya, dan
    // pengukuran untuk pemain itu berhenti untuk seterusnya — angkanya membeku
    // dan tidak pulih bahkan setelah koneksinya kembali normal.
    data.pingTimeout = setTimeout(() => settle(null), PING_TIMEOUT_MS);
    room.pingSent(playerId, sentAt);
    socket.emit('net:ping', () => {
      // Jawaban yang telat tidak dipakai sebagai ukuran ping, tapi tetap berarti
      // pemainnya terdengar lagi.
      if (seatOf(socket) === playerId) rooms.roomOf(playerId)?.heard(playerId);
      settle(Date.now() - sentAt);
    });
  };
  data.pingTimer = setInterval(data.measurePing, PING_INTERVAL_MS);

  socket.on('disconnect', () => {
    if (data.pingTimer !== undefined) clearInterval(data.pingTimer);
    if (data.pingTimeout !== undefined) clearTimeout(data.pingTimeout);
    data.pingTimer = undefined;
    data.measurePing = undefined;
    data.pingTimeout = undefined;
    data.pingSentAt = undefined;
  });
}

/** Room tempat socket ini duduk, lewat kursinya. */
function roomOfSocket(socket: GameSocket, rooms: RoomManager): Room | undefined {
  const playerId = seatOf(socket);
  return playerId === undefined ? undefined : rooms.roomOf(playerId);
}

/** Keluarkan pemain sungguhan: dari match, dari room, dan dari registry kursi. */
function evict(playerId: string, { io, rooms, match, sessions }: HandlerDeps): void {
  const room = rooms.roomOf(playerId);
  if (!room) {
    sessions.close(playerId);
    return;
  }

  match.onPlayerLeft(room, playerId);
  const remaining = rooms.leave(playerId);
  sessions.close(playerId);
  // Tanpa ini, setiap pemain yang pernah mengirim satu pesan meninggalkan
  // entri di limiter selamanya. Server yang hidup berhari-hari melayani ribuan
  // pemain — itu kebocoran memori yang tumbuh selama prosesnya hidup.
  chatLimiter.forget(playerId);
  reactionLimiter.forget(playerId);
  emoteLimiter.forget(playerId);
  faceLimiter.forget(playerId);
  reportLimiter.forget(playerId);

  if (remaining) {
    io.to(remaining.code).emit('room:state', stateOf(remaining, match));
  }
}

/**
 * Keluar atas kemauan sendiri — langsung, tanpa masa tenggang.
 *
 * Menekan "keluar" adalah pernyataan yang jelas; menahan kursinya 45 detik
 * setelah itu hanya akan membuat pemain lain menunggu orang yang sudah pamit.
 */
function leaveCurrentRoom(socket: GameSocket, deps: HandlerDeps): void {
  deps.matchmaker?.leave(socket);
  const playerId = seatOf(socket);
  if (playerId === undefined) return;

  const room = deps.rooms.roomOf(playerId);
  if (room) void socket.leave(room.code);

  const pending = evictions.get(playerId);
  if (pending !== undefined) {
    clearTimeout(pending);
    evictions.delete(playerId);
  }

  void socket.leave(playerId);
  (socket.data as SocketData).playerId = undefined;
  evict(playerId, deps);
}

export function stateOf(room: Room, match: MatchHooks): RoomState {
  return room.toState(match.scoresOf(room));
}
