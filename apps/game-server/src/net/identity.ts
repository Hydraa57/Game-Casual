import { ACCOUNT_API_HEADERS, ACCOUNT_TOKEN_PREFIX, verifyPlayerToken } from '@pixelmatrix/shared';
import type { PlayerIdentity } from '@pixelmatrix/shared';
import { accountApi } from '../persistence/accountApi';

/** Pemain tidak menunggu lebih lama dari ini hanya untuk membuktikan namanya. */
const LOOKUP_TIMEOUT_MS = 4_000;

/**
 * Identitas terbukti dari token, atau `null` untuk guest.
 *
 * Ada dua jenis token. Dari web: bertanda tangan, dicek di sini dengan
 * AUTH_SECRET. Dari aplikasi Android: kunci sesi akun, yang hanya bisa
 * dibuktikan layanan akun, jadi ditanyakan ke sana.
 *
 * Kegagalan apa pun berarti guest. Layanan akun yang sedang mati tidak boleh
 * membuat orang tidak bisa bermain.
 */
export async function identify(
  token: string | undefined,
  request: typeof fetch = fetch,
): Promise<PlayerIdentity | null> {
  if (token === undefined) return null;
  if (!token.startsWith(ACCOUNT_TOKEN_PREFIX)) {
    const secret = process.env.AUTH_SECRET;
    return secret ? verifyPlayerToken(token, secret) : null;
  }

  const api = accountApi();
  if (api === null) return null;
  try {
    const response = await request(`${api}/identity`, {
      headers: { ...ACCOUNT_API_HEADERS, authorization: `Bearer ${token}` },
      signal: AbortSignal.timeout(LOOKUP_TIMEOUT_MS),
    });
    if (!response.ok) return null;
    const body = (await response.json()) as { ok?: boolean; player?: PlayerIdentity };
    const player = body.player;
    if (body.ok !== true || typeof player?.userId !== 'string') return null;
    return { userId: player.userId, username: player.username, avatar: player.avatar };
  } catch {
    return null;
  }
}
