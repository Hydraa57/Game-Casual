import { generateKeyPairSync, randomUUID, sign } from 'node:crypto';
import type { KeyObject } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { PGlite } from '@electric-sql/pglite';
import { beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { FACE_LENGTH, FACE_REPORT_PREFIX } from '../../../packages/shared/src/constants/game';
import { simulateReplay } from '../../../packages/shared/src/engine/replay.sim';
import { handle } from './core';
import type { Database, Deps } from './core';
import { dayNumber } from './periods';

/** Jumat, 25 Desember 2026, 09.00 WIB. */
const NOW = Date.UTC(2026, 11, 25, 2);
const TODAY = dayNumber(NOW);

/**
 * PostgreSQL sungguhan (dikompilasi ke WebAssembly), bukan tiruan: separuh aturan
 * layanan ini hidup di SQL-nya.
 */
let pg: PGlite;
let deps: Deps;
let serverKeys: { id: string; privateKey: KeyObject; publicKey: KeyObject };

beforeAll(async () => {
  pg = new PGlite();
  await pg.exec(readFileSync(new URL('../schema.sql', import.meta.url), 'utf8'));
});

beforeEach(async () => {
  await pg.exec('truncate game.players, game.rate_limits cascade');
  serverKeys = { id: randomUUID(), ...generateKeyPairSync('ed25519') };
  const db: Database = {
    query: async <T>(text: string, params: readonly unknown[] = []) =>
      (await pg.query<T>(text, [...params])).rows,
  };
  deps = {
    db,
    now: () => NOW,
    gameServerUrl: 'https://server.uji',
    fetch: () =>
      Promise.resolve(
        Response.json({ id: serverKeys.id, jwk: serverKeys.publicKey.export({ format: 'jwk' }) }),
      ),
  };
});

interface Reply {
  readonly status: number;
  readonly body: Record<string, any>; // eslint-disable-line @typescript-eslint/no-explicit-any
}

async function call(
  method: 'GET' | 'POST',
  path: string,
  options: { token?: string; body?: unknown; ip?: string } = {},
): Promise<Reply> {
  const response = await handle(
    new Request(`https://x.supabase.co/game/${path}`, {
      method,
      headers: {
        'x-forwarded-for': options.ip ?? '10.0.0.1',
        ...(options.token ? { authorization: `Bearer ${options.token}` } : {}),
      },
      ...(options.body === undefined ? {} : { body: JSON.stringify(options.body) }),
    }),
    deps,
  );
  return { status: response.status, body: (await response.json()) as Reply['body'] };
}

async function player(name: string, extra: object = {}): Promise<{ token: string; id: string }> {
  const { body, status } = await call('POST', 'signup', {
    body: { name, avatar: 'fox', ...extra },
  });
  expect(status, JSON.stringify(body)).toBe(200);
  return { token: body.token, id: body.player.id };
}

const play = (token: string, options: Parameters<typeof simulateReplay>[0]) =>
  call('POST', 'scores', { token, body: { replay: simulateReplay(options).replay } });

describe('akun', () => {
  it('cukup nama, dan namanya langsung dikenali', async () => {
    const { token } = await player('Budi_01');
    const me = await call('GET', 'me', { token });
    expect(me.body.player).toMatchObject({ name: 'Budi_01', avatar: 'fox', hasPassword: false });
  });

  it('nama kembar ditolak tanpa peduli besar-kecil huruf', async () => {
    await player('Budi');
    const again = await call('POST', 'signup', { body: { name: 'BUDI', avatar: 'cat' } });
    expect(again).toMatchObject({ status: 409, body: { error: 'nameTaken' } });
  });

  it.each([
    ['ab', 'nameLength'],
    ['terlalupanjang', 'nameLength'],
    ['ada spasi', 'nameChars'],
    ['<b>hai</b>', 'nameChars'],
    ['k0nt0l99', 'nameNotAllowed'],
    ['4su', 'nameNotAllowed'],
    ['Admin', 'nameNotAllowed'],
    ['Bot2', 'nameNotAllowed'],
  ])('nama %s ditolak: %s', async (name, error) => {
    const reply = await call('POST', 'signup', { body: { name, avatar: 'fox' } });
    expect(reply.body.error).toBe(error);
  });

  it('nama biasa yang kebetulan memuat kata pendek tetap boleh', async () => {
    for (const name of ['Asuka', 'Santai', 'Babirusa', 'Robotic']) await player(name);
  });

  it('akun tanpa password tidak bisa dimasuki lewat login', async () => {
    await player('Budi');
    for (const password of ['', 'rahasia', '0'.repeat(20)]) {
      const reply = await call('POST', 'login', { body: { name: 'Budi', password } });
      expect(reply).toMatchObject({ status: 401, body: { error: 'invalidCredentials' } });
    }
  });

  it('password dipasang belakangan, lalu akunnya bisa dibuka di HP lain', async () => {
    const { token } = await player('Budi');
    expect((await call('POST', 'password', { token, body: { password: 'abc' } })).body.error).toBe(
      'passwordLength',
    );
    const set = await call('POST', 'password', { token, body: { password: 'rahasia' } });
    expect(set.body.player.hasPassword).toBe(true);

    const wrong = await call('POST', 'login', { body: { name: 'budi', password: 'salah1' } });
    expect(wrong.status).toBe(401);
    const other = await call('POST', 'login', { body: { name: 'budi', password: 'rahasia' } });
    expect(other.body.player.name).toBe('Budi');
    expect(other.body.token).not.toBe(token);

    // Keluar di satu HP tidak mengeluarkan HP yang lain.
    await call('POST', 'logout', { token });
    expect((await call('GET', 'me', { token })).status).toBe(401);
    expect((await call('GET', 'me', { token: other.body.token })).status).toBe(200);
  });

  it('yang tersimpan di database hanya hash, bukan kunci atau password', async () => {
    const { token } = await player('Budi', { password: 'rahasia' });
    const dump = JSON.stringify([
      (await pg.query('select * from game.players')).rows,
      (await pg.query('select * from game.sessions')).rows,
      (await pg.query('select * from game.rate_limits')).rows,
    ]);
    expect(dump).not.toContain(token);
    expect(dump).not.toContain('rahasia');
    expect(dump).not.toContain('10.0.0.1');
  });

  it('menebak password dibatasi', async () => {
    await player('Budi', { password: 'rahasia' });
    const codes: number[] = [];
    for (let i = 0; i < 17; i += 1) {
      const body = { name: 'Budi', password: `tebak${i}` };
      codes.push((await call('POST', 'login', { body, ip: `10.0.0.${i}` })).status);
    }
    expect(codes.slice(0, 15).every((code) => code === 401)).toBe(true);
    expect(codes.slice(15)).toEqual([429, 429]);
  });

  it('ganti nama dan avatar', async () => {
    const { token } = await player('Budi');
    await player('Ani');
    const taken = await call('POST', 'profile', { token, body: { name: 'ani' } });
    expect(taken.body.error).toBe('nameTaken');
    // Mengubah besar-kecil huruf nama sendiri bukan bentrok.
    const reply = await call('POST', 'profile', { token, body: { name: 'BUDI', avatar: 'owl' } });
    expect(reply.body.player).toMatchObject({ name: 'BUDI', avatar: 'owl' });
  });

  it('hapus akun membuang semuanya dan membebaskan namanya', async () => {
    const { token } = await player('Budi', { password: 'rahasia' });
    await play(token, { mode: 'kilat', maxSeconds: 60 });
    const wrong = await call('POST', 'delete', { body: { name: 'Budi', password: 'salah1' } });
    expect(wrong.status).toBe(401);
    await call('POST', 'delete', { body: { name: 'Budi', password: 'rahasia' } });

    expect((await call('GET', 'me', { token })).status).toBe(401);
    const left = await pg.query(
      `select (select count(*) from game.players) + (select count(*) from game.sessions)
            + (select count(*) from game.scores) + (select count(*) from game.used_replays) as n`,
    );
    expect(left.rows).toEqual([{ n: 0 }]);
    await player('Budi');
  });

  it('permintaan cacat dijawab rapi, bukan meledak', async () => {
    expect((await call('GET', 'tidak-ada')).status).toBe(404);
    expect((await call('GET', 'me')).status).toBe(401);
    expect((await call('GET', 'me', { token: 'pma_palsu' })).status).toBe(401);
    expect((await call('POST', 'signup', { body: [1] })).status).toBe(400);
    expect((await call('POST', 'signup', { body: { name: 5, avatar: 'x' } })).status).toBe(400);
  });
});

describe('papan peringkat', () => {
  it('skor dihitung ulang dari ketukan, bukan dari pengakuan', async () => {
    const { token } = await player('Budi');
    const { replay, state } = simulateReplay({ mode: 'klasik', seed: 11 });
    const reply = await call('POST', 'scores', { token, body: { replay, score: 999_999 } });
    expect(reply.body).toMatchObject({ score: state.score.score, me: { rank: 1 } });

    const cheat = { ...replay, actions: [...replay.actions, 0, 1] };
    const refused = await call('POST', 'scores', { token, body: { replay: cheat } });
    expect(refused).toMatchObject({ status: 422, body: { error: 'impossibleAction' } });
  });

  it('urut dari yang tertinggi, dan posisi sendiri ikut dikirim', async () => {
    const people = [await player('Satu'), await player('Dua'), await player('Tiga')];
    const scores: number[] = [];
    for (const [index, { token }] of people.entries()) {
      const reply = await play(token, {
        mode: 'klasik',
        seed: 50 + index,
        maxSeconds: 30 + index * 25,
      });
      scores.push(reply.body.score as number);
    }
    const board = await call('GET', 'board?mode=klasik&period=all', { token: people[0]!.token });
    const rows = board.body.rows as { rank: number; score: number; you: boolean }[];
    expect(rows.map((row) => row.score)).toEqual([...scores].sort((a, b) => b - a));
    expect(rows.map((row) => row.rank)).toEqual([1, 2, 3]);
    expect(rows.filter((row) => row.you)).toHaveLength(1);
    expect(board.body.me).toEqual({
      rank: rows.find((row) => row.you)!.rank,
      score: scores[0],
    });
    expect(board.body.total).toBe(3);

    // Tanpa akun papannya tetap terbaca, hanya tanpa posisi sendiri.
    const open = await call('GET', 'board?mode=klasik&period=all');
    expect(open.body.rows).toHaveLength(3);
    expect(open.body.me).toBeNull();
    expect(JSON.stringify(open.body)).not.toContain(people[0]!.id);
  });

  it('yang disimpan hanya yang terbaik', async () => {
    const { token } = await player('Budi');
    const good = await play(token, { mode: 'klasik', seed: 7, maxSeconds: 90 });
    const bad = await play(token, { mode: 'klasik', seed: 8, maxSeconds: 20 });
    expect(bad.body.score).toBeLessThan(good.body.score);
    expect(bad.body.me.score).toBe(good.body.score);
  });

  it('papan mingguan mulai dari kosong tiap Senin, sepanjang masa tidak', async () => {
    const { token } = await player('Budi');
    await play(token, { mode: 'klasik', seed: 7 });
    const thisWeek = await call('GET', 'board?mode=klasik');
    expect(thisWeek.body.rows).toHaveLength(1);
    // Senin 28 Desember 2026 00.00 WIB.
    expect(thisWeek.body.endsAt).toBe(Date.UTC(2026, 11, 27, 17));

    deps = { ...deps, now: () => Date.UTC(2026, 11, 27, 17) };
    expect((await call('GET', 'board?mode=klasik')).body.rows).toHaveLength(0);
    expect((await call('GET', 'board?mode=klasik&period=all')).body.rows).toHaveLength(1);
  });

  it('klasik tempo 2 punya papannya sendiri, dan papan aplikasi lama tidak tersentuh', async () => {
    const lama = await player('Lama');
    const baru = await player('Baru');
    await play(lama.token, { mode: 'klasik', seed: 21 });
    const sent = await play(baru.token, { mode: 'klasik', pace: 2, seed: 21 });
    expect(sent.body.me).toMatchObject({ rank: 1, score: sent.body.score });

    const names = async (query: string) =>
      (await call('GET', `board?mode=klasik${query}`)).body.rows.map(
        (row: { name: string }) => row.name,
      );
    for (const period of ['', '&period=all']) {
      expect(await names(period)).toEqual(['Lama']);
      expect(await names(`${period}&pace=2`)).toEqual(['Baru']);
    }
    // Mode lain tidak punya tempo kedua, jadi parameternya tidak mengubah apa pun.
    await play(lama.token, { mode: 'kilat', seed: 21 });
    const kilat = await call('GET', 'board?mode=kilat&pace=2');
    expect(kilat.body.total).toBe(1);
  });

  it('harian dipisah per hari dan tidak menerima hari lain', async () => {
    const { token } = await player('Budi');
    expect((await play(token, { mode: 'harian', day: TODAY })).status).toBe(200);
    expect((await play(token, { mode: 'harian', day: TODAY + 1 })).status).toBe(200);
    expect((await play(token, { mode: 'harian', day: TODAY - 3 })).body.error).toBe('staleDay');
    expect((await call('GET', `board?mode=harian&day=${TODAY}`)).body.rows).toHaveLength(1);
    expect((await call('GET', `board?mode=harian&day=${TODAY - 1}`)).body.rows).toHaveLength(0);
  });

  it('ronde milik orang lain tidak bisa dikirim ulang', async () => {
    const [a, b] = [await player('Budi'), await player('Ani')];
    const round = { mode: 'klasik', seed: 70 } as const;
    expect((await play(a.token, round)).status).toBe(200);
    // Balasan pertama hilang di jalan, HP mengirim lagi.
    expect((await play(a.token, round)).status).toBe(200);
    expect(await play(b.token, round)).toMatchObject({
      status: 409,
      body: { error: 'usedReplay' },
    });
  });
});

/** Seperti yang dikirim server main bareng. */
function signed(content: object) {
  const body = JSON.stringify(content);
  const signature = sign(null, Buffer.from(body), serverKeys.privateKey).toString('base64');
  return { key: serverKeys.id, body, signature };
}

describe('laporan chat', () => {
  const laporan = (extra: object = {}) => ({
    message: randomUUID(),
    nickname: 'Naya',
    text: 'pesan yang tidak sopan',
    sentAt: Date.now(),
    author: null,
    reporter: null,
    reportedAt: NOW,
    ...extra,
  });
  const isi = async () =>
    (await pg.query<Record<string, unknown>>('select * from game.chat_reports')).rows;

  it('tersimpan sekali per pesan, dengan akunnya kalau ada', async () => {
    await pg.exec('truncate game.chat_reports');
    const [a, b] = [await player('Budi'), await player('Ani')];
    const satu = laporan({ author: a.id, reporter: b.id });
    for (const _ of [1, 2]) {
      expect((await call('POST', 'chat-report', { body: signed(satu) })).status).toBe(200);
    }
    expect((await call('POST', 'chat-report', { body: signed(laporan()) })).status).toBe(200);
    const rows = await isi();
    expect(rows).toHaveLength(2);
    expect(rows.find((row) => row.message_id === satu.message)).toMatchObject({
      author_id: a.id,
      reporter_id: b.id,
      reports: 2,
      message: 'pesan yang tidak sopan',
    });

    // Akunnya dihapus: laporannya tinggal, tautannya hilang.
    expect((await call('POST', 'delete', { token: a.token })).status).toBe(200);
    expect((await isi()).find((row) => row.message_id === satu.message)!.author_id).toBeNull();
  });

  it('laporan muka pixel tersimpan utuh', async () => {
    await pg.exec('truncate game.chat_reports');
    const text = `${FACE_REPORT_PREFIX}${'A'.repeat(FACE_LENGTH)}`;
    expect((await call('POST', 'chat-report', { body: signed(laporan({ text })) })).status).toBe(
      200,
    );
    expect((await isi())[0]!.message).toBe(text);
  });

  it('pemain tidak bisa mengirimnya sendiri, dan yang lewat 90 hari dibuang', async () => {
    await pg.exec('truncate game.chat_reports');
    const asli = signed(laporan());
    const palsu = { ...asli, body: asli.body.replace('Naya', 'Raka') };
    expect((await call('POST', 'chat-report', { body: palsu })).status).toBe(401);
    expect(
      (await call('POST', 'chat-report', { body: signed(laporan({ reportedAt: 0 })) })).status,
    ).toBe(400);
    const lama = laporan({ sentAt: Date.now() - 91 * 86_400_000 });
    await call('POST', 'chat-report', { body: signed(lama) });
    expect(await isi()).toHaveLength(0);
  });
});

describe('menang online', () => {
  const report = (result: { winners: string[]; players: string[] }, endedAt = NOW) =>
    signed({ match: randomUUID(), endedAt, ...result });

  it('kemenangan dari server tercatat, dan laporan yang sama tidak dihitung dua kali', async () => {
    const [a, b] = [await player('Budi'), await player('Ani')];
    const sent = report({ winners: [a.id], players: [a.id, b.id] });
    expect((await call('POST', 'online-result', { body: sent })).body.counted).toBe(1);
    expect((await call('POST', 'online-result', { body: sent })).body.counted).toBe(0);
    const board = await call('GET', 'board?mode=online', { token: a.token });
    expect(board.body.me).toEqual({ rank: 1, score: 1 });
    expect(board.body.rows).toHaveLength(1);
  });

  it('laporan palsu, basi, atau dengan kunci lain ditolak', async () => {
    const [a, b] = [await player('Budi'), await player('Ani')];
    const result = { winners: [a.id], players: [a.id, b.id] };
    const good = report(result);
    const forged = { ...good, body: good.body.replace(a.id, b.id) };
    expect((await call('POST', 'online-result', { body: forged })).status).toBe(401);
    expect(
      (await call('POST', 'online-result', { body: { ...good, key: randomUUID() } })).status,
    ).toBe(401);
    const old = report(result, NOW - 3_600_000);
    expect((await call('POST', 'online-result', { body: old })).status).toBe(400);
  });

  it('menang terus atas orang yang sama ada batasnya per hari', async () => {
    const [a, b, c] = [await player('Budi'), await player('Ani'), await player('Citra')];
    let counted = 0;
    for (let i = 0; i < 8; i += 1) {
      const body = report({ winners: [a.id], players: [a.id, b.id] });
      counted += (await call('POST', 'online-result', { body })).body.counted as number;
    }
    expect(counted).toBe(5);
    const other = report({ winners: [a.id], players: [a.id, c.id] });
    expect((await call('POST', 'online-result', { body: other })).body.counted).toBe(1);
  });

  it('identitas untuk server main bareng', async () => {
    const { token, id } = await player('Budi');
    expect((await call('GET', 'identity', { token })).body.player).toEqual({
      userId: id,
      username: 'Budi',
      avatar: 'fox',
    });
  });

  it('melaporkan nama hanya terhitung sekali per orang', async () => {
    const [a] = [await player('Budi'), await player('Ani')];
    for (let i = 0; i < 3; i += 1) {
      await call('POST', 'report-name', { token: a.token, body: { name: 'Ani' } });
    }
    await call('POST', 'report-name', { token: a.token, body: { name: 'Budi' } });
    expect((await pg.query('select 1 from game.name_reports')).rows).toHaveLength(1);
  });
});
