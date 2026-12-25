import { createServer } from 'node:http';
import express from 'express';
import { Server } from 'socket.io';
import type { ClientToServerEvents, ServerToClientEvents } from '@pixelmatrix/shared';
import { Match } from './game/Match';
import { registerHandlers } from './net/handlers';
import { createShutdown, guardProcess } from './net/lifecycle';
import { createMatchmaker } from './net/matchmaking';
import type { MatchHooks } from './net/handlers';
import { accountApi, publicMatchKey } from './persistence/accountApi';
import { hasDatabase, openDatabase } from './persistence/database';
import { RoomManager } from './rooms/RoomManager';
import { SessionRegistry } from './rooms/sessions';
import type { Room } from './rooms/Room';

const PORT = Number(process.env.PORT ?? 3001);
/**
 * Di development sengaja permisif supaya bisa dibuka dari HP di jaringan yang
 * sama. Di produksi WAJIB diisi origin web-nya lewat env — lihat
 * ARCHITECTURE.md §6.
 */
const CORS_ORIGIN = process.env.CORS_ORIGIN ?? '*';

const rooms = new RoomManager();
/**
 * Kursi pemain, terpisah dari koneksinya. Hidup selama proses server berjalan;
 * satu entri dihapus begitu pemainnya benar-benar keluar dari room.
 */
const sessions = new SessionRegistry();
/** Match yang sedang berjalan, satu per kode room. */
const matches = new Map<string, Match>();

const app = express();
app.get('/health', (_req, res) => {
  res.json({
    ok: true,
    rooms: rooms.roomCount,
    players: rooms.playerCount,
    seats: sessions.size,
    matches: matches.size,
    // Terlihat di /health supaya tidak perlu menebak apakah env-nya sudah
    // terpasang benar di hosting. `false` bukan error — game tetap jalan.
    persistence: hasDatabase(),
    waiting: matchmaker.size,
    accounts: accountApi() !== null,
  });
});

/** Kunci publik penanda tangan hasil match; dibaca layanan akun. Lihat accountApi.ts. */
app.get('/match-key', (_req, res) => {
  res.json(publicMatchKey());
});

const httpServer = createServer(app);
const io = new Server<ClientToServerEvents, ServerToClientEvents>(httpServer, {
  cors: { origin: CORS_ORIGIN },
  // Tidak ada yang mengambil pustaka client dari sini; web membawa salinannya
  // sendiri. Dimatikan supaya berkasnya tidak ikut dimuat.
  serveClient: false,
  /**
   * Pesan terbesar yang sah adalah `player:face`, 13,4 KB (lihat `FACE_LENGTH`).
   * Bawaan Socket.IO 1 MB, artinya siapa pun bisa memaksa proses ini mengurai
   * JSON satu megabyte berkali-kali per detik, dan satu proses ini melayani
   * semua room.
   */
  maxHttpBufferSize: 16 * 1024,
  /**
   * Disetel untuk jaringan seluler, bukan untuk LAN.
   *
   * Default Socket.IO (ping 25 dtk, timeout 20 dtk) menganggap koneksi mati
   * lebih cepat daripada yang wajar di HP: berpindah dari WiFi ke seluler saja
   * bisa menahan paket beberapa detik. Deteksi yang terlalu cepat membuat
   * pemain ditandai "terputus" padahal ia masih main.
   *
   * Perhitungannya bertingkat dengan RECONNECT_GRACE_MS: deteksi 25 dtk +
   * tenggang 45 dtk = kursinya ditahan paling lama ~70 detik. Itu longgar untuk
   * yang kembali, dan masih jauh di bawah durasi match terpendek (90 dtk) jadi
   * tidak pernah ada kursi hantu yang bertahan melewati match-nya sendiri.
   */
  pingInterval: 20_000,
  pingTimeout: 25_000,
});

function endMatch(room: Room): void {
  matches.get(room.code)?.stop();
  matches.delete(room.code);
}

const match: MatchHooks = {
  onStart: (room) => {
    endMatch(room);
    const created = new Match(room, io, endMatch);
    matches.set(room.code, created);
    created.start();
  },

  onClick: (room, playerId, pixelId) => {
    matches.get(room.code)?.handleClick(playerId, pixelId);
  },

  onPlayerLeft: (room, playerId) => {
    const running = matches.get(room.code);
    if (!running) return;

    running.removePlayer(playerId);
    // Room yang ditinggalkan semua orang tidak boleh meninggalkan interval hidup.
    if (room.playerCount <= 1) endMatch(room);
  },

  scoresOf: (room) => matches.get(room.code)?.scores() ?? new Map(),

  snapshotOf: (room) => matches.get(room.code)?.snapshot() ?? null,
};

const matchmaker = createMatchmaker(io, { rooms, match, sessions });

io.on('connection', (socket) => {
  registerHandlers(socket, { io, rooms, match, sessions, matchmaker });
});

httpServer.listen(PORT, '0.0.0.0', () => {
  console.log(
    `[game-server] listening on http://0.0.0.0:${PORT} (${Math.round(performance.now())} ms)`,
  );
  // Dimuat setelah server menerima tamu, bukan sebelumnya: match pertama paling
  // cepat selesai satu menit lagi, sedangkan pemainnya menunggu sekarang.
  if (hasDatabase()) {
    void openDatabase().catch((error: unknown) =>
      console.error('[persistence] klien database gagal dimuat:', error),
    );
  }
});

// Satu exception dari satu pemain tidak boleh mengakhiri match semua orang.
guardProcess((message, error) => console.error(message, error));

const shutdown = createShutdown({
  notifyClients: () => {
    // Dikirim selagi koneksinya masih hidup. Tanpa ini pemain hanya melihat
    // koneksi mati begitu saja dan mengira gamenya rusak, padahal server cuma
    // sedang diperbarui.
    io.emit('server:shutdown');
  },
  stopMatches: () => {
    matchmaker.close();
    for (const running of matches.values()) running.stop();
    matches.clear();
  },
  closeServers: async () => {
    await io.close();
    await new Promise<void>((resolve) => httpServer.close(() => resolve()));
  },
});

/**
 * SIGTERM datang dari host setiap kali service ini di-deploy ulang; SIGINT dari
 * Ctrl-C saat development. Sebelum ini keduanya tidak ditangani sama sekali:
 * interval game loop terus berjalan, prosesnya tidak pernah keluar sendiri, dan
 * akhirnya dibunuh paksa di tengah match orang.
 */
for (const signal of ['SIGTERM', 'SIGINT'] as const) {
  process.on(signal, () => {
    console.log(`[game-server] ${signal} diterima, menutup dengan rapi`);
    void shutdown().then(() => process.exit(0));
  });
}
