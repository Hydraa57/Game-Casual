import {
  ALLOWED_TARGET_SCORES,
  BOT_DIFFICULTIES,
  CHAT_MAX_LENGTH,
  AVATAR_IDS,
  ALLOWED_TIME_LIMITS_SEC,
  MAX_PLAYERS_LIMIT,
  MIN_PLAYERS_TO_START,
  NICKNAME_MAX_LENGTH,
  NICKNAME_MIN_LENGTH,
  TEAM_IDS,
  EMOTE_IDS,
  FACE_LENGTH,
  FACE_MOUTH_MAX,
  FACE_MOUTH_MIN,
  FACE_VERSION,
  REACTION_IDS,
  maskWords,
} from '@pixelmatrix/shared';
// Bentuk `* as z` yang membuat bagian zod yang tidak dipakai (puluhan bahasa pesan
// galat) bisa dibuang saat server disatukan jadi satu berkas.
import * as z from 'zod';

/**
 * Validasi setiap payload yang masuk dari client.
 *
 * Server otoritatif berarti tidak ada satu pun nilai dari client yang dipakai
 * apa adanya — termasuk bentuk objeknya. Tanpa lapisan ini, satu payload cacat
 * bisa melempar exception di dalam game loop dan mematikan match orang lain.
 */

const nickname = z
  .string()
  .trim()
  .min(NICKNAME_MIN_LENGTH)
  .max(NICKNAME_MAX_LENGTH)
  // Tanpa karakter kontrol supaya nickname tidak bisa merusak tampilan HUD.
  .regex(/^[\p{L}\p{N} _.-]+$/u);

/**
 * Avatar dibatasi ke daftar yang dikenal, bukan string bebas. Kalau tidak,
 * client bisa mengirim teks apa pun dan teks itu akan dicap di papan pemain
 * lain — jalan pintas paling gampang untuk merusak tampilan orang.
 */
const avatar = z.enum(AVATAR_IDS);

const settings = z
  .object({
    maxPlayers: z.number().int().min(MIN_PLAYERS_TO_START).max(MAX_PLAYERS_LIMIT).optional(),
    targetScore: z.literal(ALLOWED_TARGET_SCORES).optional(),
    timeLimitSec: z.literal(ALLOWED_TIME_LIMITS_SEC).optional(),
    teamMode: z.enum(['ffa', 'teams']).optional(),
  })
  .optional();

/** Token identitas dari web. Panjangnya dibatasi supaya payload raksasa tidak
 *  ikut diproses; isinya tetap diverifikasi tanda tangannya. */
const playerToken = z.string().max(2048).optional();

export const createRoomSchema = z.object({ nickname, avatar, settings, playerToken });

export const joinRoomSchema = z.object({
  // Panjangnya lebih longgar dari 6 karena kode dinormalisasi dulu (spasi/tanda
  // hubung dibuang) sebelum diuji sah atau tidak.
  roomCode: z.string().trim().min(1).max(24),
  nickname,
  avatar,
  playerToken,
});

export const joinQueueSchema = z.object({
  nickname,
  avatar,
  playerToken,
  level: z.number().int().min(1).max(999).optional(),
});

export const updateSettingsSchema = z.object({
  settings: z.object({
    maxPlayers: z.number().int().min(MIN_PLAYERS_TO_START).max(MAX_PLAYERS_LIMIT).optional(),
    targetScore: z.literal(ALLOWED_TARGET_SCORES).optional(),
    timeLimitSec: z.literal(ALLOWED_TIME_LIMITS_SEC).optional(),
    teamMode: z.enum(['ffa', 'teams']).optional(),
  }),
});

export const readySchema = z.object({ ready: z.boolean() });

export const awaySchema = z.object({ away: z.boolean() });

export const setTeamSchema = z.object({ team: z.enum(TEAM_IDS) });

export const reactSchema = z.object({ reaction: z.enum(REACTION_IDS) });

export const emoteSchema = z.object({ emote: z.enum(EMOTE_IDS), face: z.boolean().optional() });

/** Panjangnya harus persis: gambar yang ukurannya lain bukan buatan aplikasinya. */
export const faceSchema = z.object({
  face: z
    .string()
    .length(FACE_LENGTH)
    .regex(/^[A-Za-z0-9+/]+$/)
    .refine((face) => {
      const [version, voice, mouth = 0] = Buffer.from(face.slice(0, 4), 'base64');
      return (
        version === FACE_VERSION &&
        (voice === 0 || voice === 1) &&
        mouth >= FACE_MOUTH_MIN &&
        mouth <= FACE_MOUTH_MAX
      );
    })
    .nullable(),
});

export const reportFaceSchema = z.object({ playerId: z.string().min(1).max(64) });

/**
 * Kunci sesi untuk mengklaim ulang kursi.
 *
 * Panjangnya dibatasi ketat: kunci yang sah selalu 48 karakter heksadesimal
 * (24 byte acak), jadi tidak ada alasan memproses string yang lebih panjang.
 * Bentuknya juga diperiksa supaya percobaan menebak dengan payload aneh
 * berhenti di sini, bukan di pencarian peta.
 */
export const reconnectSchema = z.object({
  sessionKey: z
    .string()
    .length(48)
    .regex(/^[0-9a-f]+$/),
});

/**
 * Pesan chat.
 *
 * Karakter kontrol dibuang, bukan ditolak: `\n` dan `\t` yang ikut ter-paste
 * dari tempat lain adalah kecelakaan yang wajar, dan menolak seluruh pesan
 * karenanya lebih menjengkelkan daripada membersihkannya. Yang TIDAK boleh
 * lolos adalah efeknya di layar orang lain — satu pesan berisi puluhan baris
 * baru bisa mendorong seluruh lobby keluar dari viewport.
 *
 * `trim` lalu `min(1)` menutup pesan yang isinya cuma spasi.
 */
export const chatSchema = z.object({
  text: z
    .string()
    .max(CHAT_MAX_LENGTH)
    // eslint-disable-next-line no-control-regex -- karakter kontrol memang yang disasar di sini
    .transform((value) => value.replace(/[\u0000-\u001f\u007f]/g, ' ').trim())
    .refine((value) => value.length >= 1)
    .transform(maskWords),
});

export const reportChatSchema = z.object({ messageId: z.uuid() });

export const addBotSchema = z.object({ difficulty: z.enum(BOT_DIFFICULTIES) });

/** Id bot selalu dibuat server (`bot-<uuid>`); panjangnya dibatasi seperlunya. */
export const removeBotSchema = z.object({ botId: z.string().min(1).max(64) });

export const clickSchema = z.object({
  pixelId: z.string().min(1).max(32),
  clientTs: z.number().finite(),
});
