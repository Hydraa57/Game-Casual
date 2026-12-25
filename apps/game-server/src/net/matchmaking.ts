import { NICKNAME_MAX_LENGTH, QUEUE_INTRO_MS, QUEUE_ROOM_SETTINGS } from '@pixelmatrix/shared';
import type { AvatarId, BotDifficulty, QueueStatusPayload } from '@pixelmatrix/shared';
import { MatchQueue } from '../rooms/MatchQueue';
import type { Waiting } from '../rooms/MatchQueue';
import type { Room } from '../rooms/Room';
import { bindSeat, stateOf } from './handlers';
import type { GameServer, GameSocket, HandlerDeps } from './handlers';

export interface Challenger extends Waiting {
  readonly socket: GameSocket;
  readonly nickname: string;
  readonly avatar: AvatarId;
  /** Pangkat di HP-nya, untuk memilih bot. */
  readonly level: number;
}

export interface Matchmaker {
  join(person: Challenger): QueueStatusPayload | null;
  leave(socket: GameSocket): void;
  readonly size: number;
  close(): void;
}

/** Pemain baru harus bisa menang; yang sudah lama butuh lawan yang menyulitkan. */
export function botFor(level: number): BotDifficulty {
  if (level < 5) return 'easy';
  return level < 12 ? 'medium' : 'hard';
}

/**
 * Mempertemukan orang yang menunggu, lalu memulai match-nya tanpa lobby.
 *
 * Room-nya room biasa: papan, bot, reconnect, dan hasil semuanya memakai jalur
 * yang sama. Yang berbeda hanya cara room itu lahir, dan tidak ada yang perlu
 * menekan "siap" karena menekan "cari lawan" sudah menyatakan itu.
 */
export function createMatchmaker(
  io: GameServer,
  { rooms, match, sessions }: Pick<HandlerDeps, 'rooms' | 'match' | 'sessions'>,
  introMs: number = QUEUE_INTRO_MS,
): Matchmaker {
  function start(room: Room, botLevel: number): void {
    // Tiga detik cukup untuk semua orang pergi, atau untuk room-nya bubar.
    if (rooms.byCode(room.code) !== room || room.currentStatus !== 'waiting') return;
    if (room.connectedPlayers().length < 2) rooms.addBot(room, botFor(botLevel));
    for (const player of room.connectedPlayers()) room.setReady(player.id, true);
    if (room.canStart()) match.onStart(room, io);
  }

  function seat(group: readonly Challenger[]): void {
    const present = group.filter((person) => person.socket.connected);
    const [first, ...others] = present;
    if (first === undefined) return;

    const firstSeat = sessions.open();
    const room = rooms.create(
      firstSeat.playerId,
      first.nickname,
      first.avatar,
      QUEUE_ROOM_SETTINGS,
      first.userId,
    );
    room.quickMatch = true;
    const seated = [{ person: first, seat: firstSeat }];

    for (const person of others) {
      const opened = sessions.open();
      const result = rooms.join(
        room.code,
        opened.playerId,
        freeName(room, person.nickname),
        person.avatar,
        person.userId,
        true,
      );
      if (result.ok) seated.push({ person, seat: opened });
      else sessions.close(opened.playerId);
    }
    // Bot-nya sudah duduk sejak perkenalan, supaya pemain melihat siapa lawannya
    // dan bukan kursi kosong yang tiba-tiba terisi.
    if (seated.length === 1) rooms.addBot(room, botFor(first.level));
    for (const player of room.allPlayers()) room.setReady(player.id, true);

    for (const { person, seat: opened } of seated) {
      bindSeat(person.socket, opened.playerId);
      void person.socket.join(room.code);
      person.socket.emit('queue:matched', {
        roomCode: room.code,
        playerId: opened.playerId,
        roomState: stateOf(room, match),
        sessionKey: opened.sessionKey,
        chat: [],
      });
    }
    setTimeout(() => start(room, first.level), introMs);
  }

  const queue = new MatchQueue<Challenger>({
    onChange: (waiting, status) => {
      for (const person of waiting) person.socket.emit('queue:status', status);
    },
    onReady: seat,
  });

  return {
    join: (person) => (queue.join(person) ? queue.status() : null),
    leave: (socket) => void queue.leave(socket.id),
    get size() {
      return queue.size;
    },
    close: () => queue.close(),
  };
}

/** Dua orang asing boleh bernama sama; di papan skor mereka harus bisa dibedakan. */
export function freeName(room: Room, wanted: string): string {
  if (!room.hasNickname(wanted)) return wanted;
  for (let number = 2; ; number += 1) {
    const suffix = ` ${number}`;
    const candidate = wanted.slice(0, NICKNAME_MAX_LENGTH - suffix.length).trimEnd() + suffix;
    if (!room.hasNickname(candidate)) return candidate;
  }
}
