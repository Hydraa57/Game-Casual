import { Buffer } from 'node:buffer';
import { createHash, randomBytes, scrypt, timingSafeEqual } from 'node:crypto';
import { ACCOUNT_TOKEN_PREFIX } from '@pixelmatrix/shared';

const KEY_BYTES = 64;

const derive = (password: string, salt: string): Promise<Buffer> =>
  new Promise((resolve, reject) => {
    scrypt(password, salt, KEY_BYTES, (error, key) => (error ? reject(error) : resolve(key)));
  });

export async function hashPassword(password: string): Promise<string> {
  const salt = randomBytes(16).toString('hex');
  return `${salt}:${(await derive(password, salt)).toString('hex')}`;
}

export async function verifyPassword(password: string, stored: string): Promise<boolean> {
  const [salt, hash] = stored.split(':');
  if (salt === undefined || hash === undefined) return false;
  const expected = Buffer.from(hash, 'hex');
  const actual = await derive(password, salt);
  return expected.length === actual.length && timingSafeEqual(expected, actual);
}

/**
 * Hash milik tidak seorang pun. Dipakai saat namanya tidak ada, supaya lamanya
 * jawaban tidak membocorkan nama mana yang terdaftar.
 */
export const NOBODY_HASH = `${'0'.repeat(32)}:${'0'.repeat(KEY_BYTES * 2)}`;

export const newToken = (): string => ACCOUNT_TOKEN_PREFIX + randomBytes(32).toString('hex');
export const sha256 = (value: string): string => createHash('sha256').update(value).digest('hex');
