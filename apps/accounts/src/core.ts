import type { webcrypto } from 'node:crypto';
import { ACCOUNT_TOKEN_PREFIX, parseReplay, replayRound } from '@pixelmatrix/shared';
import type { Pace, ReplayRejection } from '@pixelmatrix/shared';
import { checkName, isAvatar, nameKey, PASSWORD_MAX, PASSWORD_MIN } from './names';
import type { NameProblem } from './names';
import { dayKey, dayNumber, isPlayableDay, weekEndsAt, weekKey } from './periods';
import { hashPassword, newToken, NOBODY_HASH, sha256, verifyPassword } from './secrets';

/** Satu-satunya hal yang diketahui berkas ini tentang database. */
export interface Database {
  query<T>(text: string, params?: readonly unknown[]): Promise<T[]>;
}

export interface Deps {
  readonly db: Database;
  readonly now: () => number;
  /** Alamat server main bareng; sumber kunci publik penanda tangan hasil match. */
  readonly gameServerUrl: string;
  readonly fetch: typeof fetch;
}

type ErrorCode =
  | NameProblem
  | ReplayRejection
  | 'badRequest'
  | 'nameTaken'
  | 'passwordLength'
  | 'invalidCredentials'
  | 'signedOut'
  | 'tooMany'
  | 'staleDay'
  | 'usedReplay'
  | 'badSignature'
  | 'notFound'
  | 'server';

class Refusal extends Error {
  constructor(
    readonly code: ErrorCode,
    readonly status: number,
  ) {
    super(code);
  }
}

interface PlayerRow {
  readonly id: string;
  readonly name: string;
  readonly avatar: string;
  readonly has_password: boolean;
}

const PLAYER_COLUMNS = `p.id, p.name, p.avatar, p.password_hash is not null as has_password`;

const present = (row: PlayerRow) => ({
  id: row.id,
  name: row.name,
  avatar: row.avatar,
  hasPassword: row.has_password,
});

/** Terbuka untuk semua asal: tidak ada cookie, jadi tidak ada sesi yang bisa ditumpangi. */
const CORS = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': 'authorization, content-type',
  'access-control-allow-methods': 'GET, POST',
};

const json = (body: object, status = 200): Response =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json', 'cache-control': 'no-store', ...CORS },
  });

/** Ronde terpanjang yang masih diterima, dengan ruang lebih, tetap di bawah ini. */
const MAX_BODY_BYTES = 200_000;
const BOARD_SIZE = 100;
/** Kemenangan atas orang yang itu-itu juga dalam sehari yang masih dihitung. */
const SAME_RIVALS_DAILY = 5;
const RESULT_MAX_AGE_MS = 10 * 60 * 1000;

export async function handle(request: Request, deps: Deps): Promise<Response> {
  if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });
  try {
    return json(await route(request, deps));
  } catch (error) {
    if (error instanceof Refusal) return json({ ok: false, error: error.code }, error.status);
    console.error('[akun]', error);
    return json({ ok: false, error: 'server' }, 500);
  }
}

async function route(request: Request, deps: Deps): Promise<object> {
  const url = new URL(request.url);
  // Di Supabase alamatnya /<nama fungsi>/signup; yang dipakai hanya bagian akhirnya.
  const action = `${request.method} ${url.pathname.split('/').filter(Boolean).at(-1) ?? ''}`;
  switch (action) {
    case 'GET health':
      await deps.db.query('select 1');
      return { ok: true };
    case 'POST signup':
      return signup(await body(request), addressOf(request), deps);
    case 'POST login':
      return login(await body(request), addressOf(request), deps);
    case 'GET me':
      return { ok: true, player: present(await authed(request, deps)) };
    case 'POST profile':
      return updateProfile(await authed(request, deps), await body(request), deps);
    case 'POST password':
      return setPassword(await authed(request, deps), await body(request), deps);
    case 'POST logout':
      return logout(request, deps);
    case 'POST delete':
      return deleteAccount(request, deps);
    case 'POST scores':
      return submitScore(await authed(request, deps), await body(request), deps);
    case 'GET board':
      return board(request, url.searchParams, deps);
    case 'POST report-name':
      return reportName(await authed(request, deps), await body(request), deps);
    case 'GET identity':
      return identity(await authed(request, deps));
    case 'POST online-result':
      return onlineResult(await body(request), deps);
    case 'POST chat-report':
      return chatReport(await body(request), deps);
    default:
      throw new Refusal('notFound', 404);
  }
}

// ------------------------------------------------------------------ bantuan

async function body(request: Request): Promise<Record<string, unknown>> {
  const text = await request.text();
  if (text.length > MAX_BODY_BYTES) throw new Refusal('badRequest', 413);
  try {
    const value: unknown = text === '' ? {} : JSON.parse(text);
    if (typeof value === 'object' && value !== null && !Array.isArray(value)) {
      return value as Record<string, unknown>;
    }
  } catch {
    // Jatuh ke penolakan di bawah.
  }
  throw new Refusal('badRequest', 400);
}

const addressOf = (request: Request): string =>
  request.headers.get('x-forwarded-for')?.split(',')[0]?.trim() || 'unknown';

function tokenOf(request: Request): string {
  const token = request.headers.get('authorization')?.replace(/^Bearer /, '') ?? '';
  if (!token.startsWith(ACCOUNT_TOKEN_PREFIX)) throw new Refusal('signedOut', 401);
  return token;
}

async function authed(request: Request, { db }: Deps): Promise<PlayerRow> {
  const [row] = await db.query<PlayerRow & { stale: boolean }>(
    `select ${PLAYER_COLUMNS}, s.used_at < now() - interval '1 day' as stale
       from game.sessions s join game.players p on p.id = s.player_id
      where s.token_hash = $1`,
    [sha256(tokenOf(request))],
  );
  if (!row) throw new Refusal('signedOut', 401);
  // Sekali sehari cukup; menulis di setiap permintaan hanya membebani database.
  if (row.stale) {
    await db.query(`update game.sessions set used_at = now() where token_hash = $1`, [
      sha256(tokenOf(request)),
    ]);
    await db.query(`update game.players set seen_at = now() where id = $1`, [row.id]);
  }
  return row;
}

/**
 * Batas laju lewat satu baris per kunci, bukan di memori: fungsi ini bisa hidup
 * di beberapa mesin sekaligus dan mati kapan saja.
 *
 * Alamat IP disimpan sebagai hash bersama tanggalnya, jadi tidak bisa dirangkai
 * jadi riwayat, dan barisnya dibuang begitu jendelanya lewat.
 */
async function limit(kind: string, who: string, max: number, seconds: number, deps: Deps) {
  const key = `${kind}:${sha256(`${dayNumber(deps.now())}:${who}`).slice(0, 32)}`;
  const [row] = await deps.db.query<{ hits: number }>(
    `insert into game.rate_limits as r (key, resets_at, hits)
     values ($1, now() + make_interval(secs => $2), 1)
     on conflict (key) do update set
       hits = case when r.resets_at < now() then 1 else r.hits + 1 end,
       resets_at = case when r.resets_at < now() then excluded.resets_at else r.resets_at end
     returning hits`,
    [key, seconds],
  );
  if (row!.hits > max) throw new Refusal('tooMany', 429);
  // Bersih-bersih menumpang permintaan orang, sesekali saja.
  if (row!.hits === 1) {
    await deps.db.query(`delete from game.rate_limits where resets_at < now() - interval '1 hour'`);
  }
}

async function openSession(playerId: string, { db }: Deps): Promise<string> {
  const token = newToken();
  await db.query(`insert into game.sessions (token_hash, player_id) values ($1, $2)`, [
    sha256(token),
    playerId,
  ]);
  return token;
}

function requireName(value: unknown): string {
  if (typeof value !== 'string') throw new Refusal('badRequest', 400);
  const problem = checkName(value);
  if (problem !== null) throw new Refusal(problem, 400);
  return value.trim();
}

function requirePassword(value: unknown): string {
  if (typeof value !== 'string') throw new Refusal('badRequest', 400);
  if (value.length < PASSWORD_MIN || value.length > PASSWORD_MAX) {
    throw new Refusal('passwordLength', 400);
  }
  return value;
}

const isUniqueViolation = (error: unknown): boolean =>
  typeof error === 'object' && error !== null && (error as { code?: unknown }).code === '23505';

async function orNameTaken<T>(work: Promise<T>): Promise<T> {
  try {
    return await work;
  } catch (error) {
    if (isUniqueViolation(error)) throw new Refusal('nameTaken', 409);
    throw error;
  }
}

// --------------------------------------------------------------------- akun

/** Cukup nama. Password menyusul kalau pemainnya mau akunnya bisa dibawa pindah HP. */
async function signup(input: Record<string, unknown>, address: string, deps: Deps) {
  const name = requireName(input.name);
  if (!isAvatar(input.avatar)) throw new Refusal('badRequest', 400);
  const password =
    input.password === undefined ? null : await hashPassword(requirePassword(input.password));
  await limit('signup', address, 20, 3600, deps);

  const [row] = await orNameTaken(
    deps.db.query<PlayerRow>(
      `insert into game.players as p (name, name_key, avatar, password_hash)
       values ($1, $2, $3, $4) returning ${PLAYER_COLUMNS}`,
      [name, nameKey(name), input.avatar, password],
    ),
  );
  return { ok: true, token: await openSession(row!.id, deps), player: present(row!) };
}

async function byPassword(
  input: Record<string, unknown>,
  address: string,
  deps: Deps,
): Promise<PlayerRow> {
  const { name, password } = input;
  if (typeof name !== 'string' || typeof password !== 'string' || password.length > PASSWORD_MAX) {
    throw new Refusal('badRequest', 400);
  }
  // Dibatasi per nama DAN per alamat: satu orang menebak satu akun, atau satu
  // orang mencoba satu password ke banyak akun.
  await limit('login-name', nameKey(name), 15, 900, deps);
  await limit('login-address', address, 40, 900, deps);

  const [row] = await deps.db.query<PlayerRow & { password_hash: string | null }>(
    `select ${PLAYER_COLUMNS}, p.password_hash from game.players p where p.name_key = $1`,
    [nameKey(name)],
  );
  const matches = await verifyPassword(password, row?.password_hash ?? NOBODY_HASH);
  if (!row || row.password_hash === null || !matches) throw new Refusal('invalidCredentials', 401);
  return row;
}

async function login(input: Record<string, unknown>, address: string, deps: Deps) {
  const row = await byPassword(input, address, deps);
  return { ok: true, token: await openSession(row.id, deps), player: present(row) };
}

async function updateProfile(player: PlayerRow, input: Record<string, unknown>, deps: Deps) {
  const name = input.name === undefined ? player.name : requireName(input.name);
  const avatar = input.avatar === undefined ? player.avatar : input.avatar;
  if (!isAvatar(avatar)) throw new Refusal('badRequest', 400);
  if (name !== player.name) await limit('rename', player.id, 5, 86_400, deps);

  const [row] = await orNameTaken(
    deps.db.query<PlayerRow>(
      `update game.players p set name = $2, name_key = $3, avatar = $4 where p.id = $1
       returning ${PLAYER_COLUMNS}`,
      [player.id, name, nameKey(name), avatar],
    ),
  );
  return { ok: true, player: present(row!) };
}

async function setPassword(player: PlayerRow, input: Record<string, unknown>, deps: Deps) {
  await limit('password', player.id, 10, 3600, deps);
  const hash = await hashPassword(requirePassword(input.password));
  await deps.db.query(`update game.players set password_hash = $2 where id = $1`, [
    player.id,
    hash,
  ]);
  return { ok: true, player: { ...present(player), hasPassword: true } };
}

async function logout(request: Request, { db }: Deps) {
  await db.query(`delete from game.sessions where token_hash = $1`, [sha256(tokenOf(request))]);
  return { ok: true };
}

/**
 * Hapus akun beserta semua skornya.
 *
 * Dua jalan: dari aplikasi dengan sesinya, atau dari halaman web dengan nama dan
 * password. Google Play mewajibkan yang kedua, untuk orang yang aplikasinya
 * sudah dihapus.
 */
async function deleteAccount(request: Request, deps: Deps) {
  const player = request.headers.has('authorization')
    ? await authed(request, deps)
    : await byPassword(await body(request), addressOf(request), deps);
  await deps.db.query(`delete from game.players where id = $1`, [player.id]);
  return { ok: true };
}

const identity = (player: PlayerRow) => ({
  ok: true,
  player: { userId: player.id, username: player.name, avatar: player.avatar },
});

// ---------------------------------------------------------------- peringkat

const SAVE_BEST = `
  insert into game.scores as s (player_id, mode, period, score, level, combo)
  select $1, $2, period, $4, $5, $6 from unnest($3::text[]) as period
  on conflict (player_id, mode, period) do update
    set score = excluded.score, level = excluded.level, combo = excluded.combo, reached_at = now()
    where excluded.score > s.score`;

/**
 * Klasik tempo 2 (aplikasi 1.4.0) punya papannya sendiri, mulai dari nol: skornya
 * datang jauh lebih cepat, jadi tidak adil dijajarkan dengan skor tempo 1. Papan
 * lama tidak dihapus; aplikasi yang belum diperbarui masih memakainya.
 */
const seasonOf = (pace: Pace): string => (pace === 2 ? 's2-' : '');

async function submitScore(player: PlayerRow, input: Record<string, unknown>, deps: Deps) {
  const replay = parseReplay(input.replay);
  if (replay === null) throw new Refusal('malformed', 400);
  if (replay.mode === 'harian' && !isPlayableDay(replay.day, deps.now())) {
    throw new Refusal('staleDay', 422);
  }
  await limit('score', player.id, 60, 600, deps);

  const verdict = replayRound(replay);
  if (!verdict.ok) throw new Refusal(verdict.reason, 422);
  const { score, level, bestCombo } = verdict.result;
  const season = seasonOf(replay.pace);
  const periods =
    replay.mode === 'harian'
      ? [dayKey(replay.day)]
      : [`${season}all`, season + weekKey(deps.now())];

  if (score > 0) {
    const hash = sha256(JSON.stringify([replay.mode + season, replay.seed, replay.actions]));
    const [owner] = await deps.db.query<{ player_id: string }>(
      `insert into game.used_replays as u (hash, player_id) values ($1, $2)
       on conflict (hash) do update set hash = excluded.hash returning u.player_id`,
      [hash, player.id],
    );
    // Milik sendiri boleh datang dua kali: HP mengirim ulang kalau balasannya hilang.
    if (owner!.player_id !== player.id) throw new Refusal('usedReplay', 409);
    await deps.db.query(SAVE_BEST, [player.id, replay.mode, periods, score, level, bestCombo]);
  }

  const period = periods.at(-1)!;
  return { ok: true, score, period, me: await standing(player.id, replay.mode, period, deps) };
}

interface Standing {
  readonly rank: number;
  readonly score: number;
}

async function standing(
  playerId: string,
  mode: string,
  period: string,
  { db }: Deps,
): Promise<Standing | null> {
  const [row] = await db.query<Standing>(
    `select mine.score, 1 + (
       select count(*)::int from game.scores other
        where other.mode = mine.mode and other.period = mine.period
          and (other.score > mine.score
            or (other.score = mine.score and other.reached_at < mine.reached_at))
     ) as rank
     from game.scores mine where mine.player_id = $1 and mine.mode = $2 and mine.period = $3`,
    [playerId, mode, period],
  );
  return row ? { rank: row.rank, score: row.score } : null;
}

async function board(request: Request, search: URLSearchParams, deps: Deps) {
  const mode = search.get('mode') ?? 'klasik';
  if (!['klasik', 'harian', 'kilat', 'online'].includes(mode)) throw new Refusal('badRequest', 400);
  const now = deps.now();
  const season = seasonOf(mode === 'klasik' && search.get('pace') === '2' ? 2 : 1);
  let period: string;
  let endsAt: number | null = null;
  if (mode === 'harian') {
    const day = Number(search.get('day') ?? dayNumber(now));
    if (!Number.isInteger(day)) throw new Refusal('badRequest', 400);
    period = dayKey(day);
  } else if (search.get('period') === 'all') period = `${season}all`;
  else {
    period = season + weekKey(now);
    endsAt = weekEndsAt(now);
  }

  // Papan bisa dilihat tanpa akun; dengan akun, posisi sendiri ikut dikirim.
  const player = request.headers.has('authorization') ? await authed(request, deps) : null;
  const rows = await deps.db.query<{ id: string; name: string; avatar: string; score: number }>(
    `select p.id, p.name, p.avatar, s.score
       from game.scores s join game.players p on p.id = s.player_id
      where s.mode = $1 and s.period = $2
      order by s.score desc, s.reached_at limit ${BOARD_SIZE}`,
    [mode, period],
  );
  const [count] = await deps.db.query<{ total: number }>(
    `select count(*)::int as total from game.scores where mode = $1 and period = $2`,
    [mode, period],
  );
  return {
    ok: true,
    mode,
    period,
    endsAt,
    total: count!.total,
    rows: rows.map((row, index) => ({
      rank: index + 1,
      name: row.name,
      avatar: row.avatar,
      score: row.score,
      you: row.id === player?.id,
    })),
    me: player ? await standing(player.id, mode, period, deps) : null,
  };
}

async function reportName(player: PlayerRow, input: Record<string, unknown>, deps: Deps) {
  if (typeof input.name !== 'string') throw new Refusal('badRequest', 400);
  await limit('report', player.id, 20, 86_400, deps);
  await deps.db.query(
    `insert into game.name_reports (player_id, reporter_id)
     select id, $2 from game.players where name_key = $1 and id <> $2
     on conflict do nothing`,
    [nameKey(input.name), player.id],
  );
  return { ok: true };
}

// --------------------------------------------------------- hasil main bareng

/** Kunci server yang sedang hidup. Berganti tiap kali server itu mulai ulang. */
let matchKey: { readonly id: string; readonly key: webcrypto.CryptoKey } | null = null;

const ED25519 = { name: 'Ed25519' };
const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;

async function serverKey(id: string, deps: Deps): Promise<webcrypto.CryptoKey> {
  if (matchKey?.id === id) return matchKey.key;
  // Kuncinya diambil dari alamat server itu sendiri. Pemain bisa membuat kunci
  // sendiri, tapi tidak bisa membuat server ini menjawab dengan kunci itu.
  await limit('match-key', 'server', 30, 60, deps);
  const response = await deps.fetch(`${deps.gameServerUrl}/match-key`, {
    signal: AbortSignal.timeout(5_000),
  });
  const current = (await response.json()) as { id: string; jwk: webcrypto.JsonWebKey };
  if (current.id !== id) throw new Refusal('badSignature', 401);
  const key = await crypto.subtle.importKey('jwk', current.jwk, ED25519, false, ['verify']);
  matchKey = { id, key };
  return key;
}

const uuids = (value: unknown): string[] =>
  Array.isArray(value) && value.length <= 8 && value.every((id) => UUID.test(String(id)))
    ? [...new Set(value as string[])]
    : [];

/** Isi pesan yang benar-benar ditandatangani server main bareng. */
async function fromServer(input: Record<string, unknown>, deps: Deps) {
  const { key, body: signed, signature } = input;
  if (typeof key !== 'string' || typeof signed !== 'string' || typeof signature !== 'string') {
    throw new Refusal('badRequest', 400);
  }
  const genuine = await crypto.subtle.verify(
    ED25519,
    await serverKey(key, deps),
    Uint8Array.from(atob(signature), (char) => char.charCodeAt(0)),
    new TextEncoder().encode(signed),
  );
  if (!genuine) throw new Refusal('badSignature', 401);
  return JSON.parse(signed) as Record<string, unknown>;
}

const isRecent = (at: unknown, deps: Deps): boolean =>
  Math.abs(deps.now() - Number(at)) < RESULT_MAX_AGE_MS;

async function chatReport(input: Record<string, unknown>, deps: Deps) {
  const report = await fromServer(input, deps);
  if (!UUID.test(String(report.message)) || !isRecent(report.reportedAt, deps)) {
    throw new Refusal('badRequest', 400);
  }
  const [author, reporter] = [uuids([report.author])[0], uuids([report.reporter])[0]];
  await deps.db.query(
    `insert into game.chat_reports (message_id, nickname, message, sent_at, author_id, reporter_id)
     values ($1, $2, $3, to_timestamp($4::float8 / 1000),
             (select id from game.players where id = $5), (select id from game.players where id = $6))
     on conflict (message_id) do update set reports = game.chat_reports.reports + 1`,
    [
      report.message,
      String(report.nickname).slice(0, 40),
      // Laporan muka pixel (`wajah:...`) lebih panjang dari pesan mana pun.
      String(report.text).slice(0, 14_000),
      Number(report.sentAt),
      author ?? null,
      reporter ?? null,
    ],
  );
  await deps.db.query(`delete from game.chat_reports where sent_at < now() - interval '90 days'`);
  return { ok: true };
}

async function onlineResult(input: Record<string, unknown>, deps: Deps) {
  const result = await fromServer(input, deps);
  const players = uuids(result.players);
  const winners = uuids(result.winners).filter((id) => players.includes(id));
  if (!UUID.test(String(result.match)) || !isRecent(result.endedAt, deps)) {
    throw new Refusal('badRequest', 400);
  }

  let counted = 0;
  for (const winner of winners) {
    const rivals = players.filter((id) => !winners.includes(id)).sort();
    if (rivals.length === 0) continue;
    const added = await deps.db.query(
      `insert into game.online_wins (match_id, player_id, rivals)
       select $1, p.id, $3 from game.players p
        where p.id = $2 and (
          select count(*) from game.online_wins w
           where w.player_id = $2 and w.rivals = $3 and w.won_at > now() - interval '1 day'
        ) < ${SAME_RIVALS_DAILY}
       on conflict do nothing returning 1`,
      [result.match, winner, rivals.join(',')],
    );
    if (added.length === 0) continue;
    counted += 1;
    await deps.db.query(
      `insert into game.scores as s (player_id, mode, period, score)
       select $1, 'online', period, 1 from unnest($2::text[]) as period
       on conflict (player_id, mode, period) do update
         set score = s.score + 1, reached_at = now()`,
      [winner, ['all', weekKey(deps.now())]],
    );
  }
  await deps.db.query(`delete from game.online_wins where won_at < now() - interval '7 days'`);
  return { ok: true, counted };
}
