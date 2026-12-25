import { createPublicKey, verify } from 'node:crypto';
import type { JsonWebKey } from 'node:crypto';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { identify } from '../net/identity';
import { publicMatchKey, reportOnlineResult, signedReport } from './accountApi';

const reply = (body: unknown, status = 200) =>
  (() => Promise.resolve(new Response(JSON.stringify(body), { status }))) as typeof fetch;

describe('hubungan dengan layanan akun', () => {
  beforeEach(() => {
    process.env.ACCOUNT_API_URL = 'https://akun.uji/';
  });
  afterEach(() => {
    delete process.env.ACCOUNT_API_URL;
  });

  it('laporan hasil bisa dibuktikan dengan kunci publiknya', () => {
    const report = signedReport({ winners: ['a'], players: ['a', 'b'] }) as {
      key: string;
      body: string;
      signature: string;
    };
    const { id, jwk } = publicMatchKey();
    const key = createPublicKey({ key: jwk as JsonWebKey, format: 'jwk' });
    const check = (body: string) =>
      verify(null, Buffer.from(body), key, Buffer.from(report.signature, 'base64'));
    expect(report.key).toBe(id);
    expect(check(report.body)).toBe(true);
    expect(check(report.body.replace('"a"', '"b"'))).toBe(false);
  });

  it('hanya melaporkan kemenangan atas akun lain', async () => {
    const ok = reply({ ok: true });
    expect(await reportOnlineResult({ winners: ['a'], players: ['a', 'b'] }, ok)).toBe(true);
    // Sendirian lawan bot, bot yang menang, dan semua orang menang.
    expect(await reportOnlineResult({ winners: ['a'], players: ['a'] }, ok)).toBe(false);
    expect(await reportOnlineResult({ winners: [], players: ['a', 'b'] }, ok)).toBe(false);
    expect(await reportOnlineResult({ winners: ['a', 'b'], players: ['a', 'b'] }, ok)).toBe(false);
  });

  it('layanan akun yang mati tidak melempar', async () => {
    const down = (() => Promise.reject(new Error('mati'))) as typeof fetch;
    expect(await reportOnlineResult({ winners: ['a'], players: ['a', 'b'] }, down)).toBe(false);
    expect(await identify('pma_abc', down)).toBeNull();
  });

  it('kunci sesi akun dibuktikan lewat layanan akun', async () => {
    const player = { userId: 'u1', username: 'Budi', avatar: 'owl' };
    expect(await identify('pma_abc', reply({ ok: true, player }))).toEqual(player);
    expect(await identify('pma_abc', reply({ ok: false }, 401))).toBeNull();
  });
});
