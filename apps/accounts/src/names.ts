import {
  AVATAR_IDS,
  BLOCKED_ANYWHERE,
  BLOCKED_EXACT,
  NICKNAME_MAX_LENGTH,
  readLeet,
} from '@pixelmatrix/shared';
import type { AvatarId } from '@pixelmatrix/shared';

export const NAME_MIN = 3;
/** Sama dengan batas nama di room, supaya nama akun muat di papan skor match. */
export const NAME_MAX = NICKNAME_MAX_LENGTH;
export const PASSWORD_MIN = 6;
/** scrypt tidak peduli panjang, tapi mengurai teks raksasa tetap pekerjaan. */
export const PASSWORD_MAX = 200;

export type NameProblem = 'nameLength' | 'nameChars' | 'nameNotAllowed';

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

export function nameKey(name: string): string {
  return name.trim().toLowerCase();
}

export function checkName(name: string): NameProblem | null {
  const trimmed = name.trim();
  if (trimmed.length < NAME_MIN || trimmed.length > NAME_MAX) return 'nameLength';
  if (!/^[a-zA-Z0-9_]+$/.test(trimmed)) return 'nameChars';

  const plain = nameKey(trimmed).replaceAll('_', '');
  const read = readLeet(plain);
  if (/^bot\d*$/.test(plain) || RESERVED.includes(read)) return 'nameNotAllowed';
  if (BLOCKED_EXACT.includes(read)) return 'nameNotAllowed';
  return BLOCKED_ANYWHERE.some((word) => read.includes(word)) ? 'nameNotAllowed' : null;
}

export function isAvatar(value: unknown): value is AvatarId {
  return (AVATAR_IDS as readonly unknown[]).includes(value);
}
