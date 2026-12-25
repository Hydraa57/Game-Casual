import { AVATAR_IDS, NICKNAME_MAX_LENGTH } from '@pixelmatrix/shared';
import type { AvatarId } from '@pixelmatrix/shared';

export const NAME_MIN = 3;
/** Sama dengan batas nama di room, supaya nama akun muat di papan skor match. */
export const NAME_MAX = NICKNAME_MAX_LENGTH;
export const PASSWORD_MIN = 6;
/** scrypt tidak peduli panjang, tapi mengurai teks raksasa tetap pekerjaan. */
export const PASSWORD_MAX = 200;

export type NameProblem = 'nameLength' | 'nameChars' | 'nameNotAllowed';

/** Dicari di mana pun dalam nama. Hanya kata yang tidak muncul di dalam kata biasa. */
const BLOCKED_ANYWHERE = [
  'kontol', 'memek', 'ngentot', 'ngewe', 'jembut', 'bangsat', 'bajingan', 'lonte', 'pelacur',
  'jancok', 'jancuk', 'anjing', 'goblok', 'tolol', 'pukimak', 'fuck', 'nigger', 'nigga', 'bitch',
  'pussy', 'porn', 'bokep', 'hitler', 'cunt', 'whore', 'faggot', 'pedofil', 'pemerkosa',
]; // prettier-ignore

/** Kata pendek yang juga potongan kata biasa ("asu" di "asuka"), jadi harus persis. */
const BLOCKED_EXACT = [
  'asu', 'tai', 'babi', 'bego', 'dick', 'cock', 'sex', 'anal', 'peler', 'perek', 'pepek', 'kafir',
  'nazi', 'slut', 'rape', 'titit',
]; // prettier-ignore

/** Nama yang membuat orang mengira pemiliknya pengurus game atau bot. */
const RESERVED = [
  'admin',
  'administrator',
  'moderator',
  'pixelmatrix',
  'official',
  'system',
  'support',
];

const LEET: Record<string, string> = { '0': 'o', '1': 'i', '3': 'e', '4': 'a', '5': 's', '7': 't' };

export function nameKey(name: string): string {
  return name.trim().toLowerCase();
}

export function checkName(name: string): NameProblem | null {
  const trimmed = name.trim();
  if (trimmed.length < NAME_MIN || trimmed.length > NAME_MAX) return 'nameLength';
  if (!/^[a-zA-Z0-9_]+$/.test(trimmed)) return 'nameChars';

  const plain = nameKey(trimmed).replaceAll('_', '');
  const read = plain.replace(/[013457]/g, (digit) => LEET[digit]!);
  if (/^bot\d*$/.test(plain) || RESERVED.includes(read)) return 'nameNotAllowed';
  if (BLOCKED_EXACT.includes(read)) return 'nameNotAllowed';
  return BLOCKED_ANYWHERE.some((word) => read.includes(word)) ? 'nameNotAllowed' : null;
}

export function isAvatar(value: unknown): value is AvatarId {
  return (AVATAR_IDS as readonly unknown[]).includes(value);
}
