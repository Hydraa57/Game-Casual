import { generateKeyPairSync, randomUUID, sign } from 'node:crypto';
import { ACCOUNT_API_HEADERS, ACCOUNT_API_URL } from '@pixelmatrix/shared';

/**
 * Alamat layanan akun, atau `null` kalau fitur akunnya memang belum dipasang.
 *
 * Bukan rahasia, jadi nilai bakunya ikut di kode. Env hanya untuk mengarahkan ke
 * layanan lain saat menguji.
 */
export function accountApi(): string | null {
  const url = process.env.ACCOUNT_API_URL ?? ACCOUNT_API_URL;
  return url === '' ? null : url.replace(/\/+$/, '');
}

/**
 * Kunci tanda tangan milik proses ini, dibuat baru tiap kali server menyala.
 *
 * Layanan akun harus tahu bahwa laporan "si A menang" benar dari server ini dan
 * bukan dari pemain yang menebak alamatnya. Cara biasanya adalah satu rahasia
 * yang disimpan di dua tempat. Di sini tidak ada rahasia yang perlu disimpan:
 * bagian publiknya dibaca layanan akun langsung dari alamat server ini lewat
 * HTTPS, dan hanya server ini yang bisa menjawab di alamat itu.
 */
const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const KEY_ID = randomUUID();

export function publicMatchKey(): { readonly id: string; readonly jwk: object } {
  return { id: KEY_ID, jwk: publicKey.export({ format: 'jwk' }) };
}

export interface OnlineResult {
  /** Akun yang menang; lebih dari satu kalau beregu. */
  readonly winners: readonly string[];
  /** Semua akun yang ikut, termasuk yang menang. */
  readonly players: readonly string[];
}

export function signedReport(result: OnlineResult, now: number = Date.now()): object {
  return signed({ match: randomUUID(), endedAt: now, ...result });
}

function signed(content: object): object {
  const body = JSON.stringify(content);
  return {
    key: KEY_ID,
    body,
    signature: sign(null, Buffer.from(body), privateKey).toString('base64'),
  };
}

/**
 * Laporkan pemenang match ke papan peringkat.
 *
 * Hanya kalau yang bertanding minimal dua akun: mengalahkan bot atau tamu tanpa
 * akun tidak membuktikan apa pun ke pemain lain. Tidak ditunggu dan tidak pernah
 * melempar, dengan alasan yang sama seperti `saveMatch`.
 */
export async function reportOnlineResult(
  result: OnlineResult,
  request: typeof fetch = fetch,
): Promise<boolean> {
  const api = accountApi();
  if (api === null || result.players.length < 2 || result.winners.length === 0) return false;
  // Semua orang menang berarti tidak ada yang dikalahkan.
  if (result.winners.length >= result.players.length) return false;
  try {
    const response = await request(`${api}/online-result`, {
      method: 'POST',
      headers: { ...ACCOUNT_API_HEADERS, 'content-type': 'application/json' },
      body: JSON.stringify(signedReport(result)),
      signal: AbortSignal.timeout(8_000),
    });
    if (!response.ok) console.error('[akun] hasil match ditolak:', response.status);
    return response.ok;
  } catch (error) {
    console.error('[akun] hasil match gagal dikirim:', error);
    return false;
  }
}

export interface ChatReport {
  readonly message: string;
  readonly nickname: string;
  readonly text: string;
  readonly sentAt: number;
  /** Akun pengirim dan pelapornya; `null` untuk tamu. */
  readonly author: string | null;
  readonly reporter: string | null;
}

/** Simpan pesan yang dilaporkan supaya bisa diperiksa sesudah room-nya bubar. */
export async function reportChat(
  report: ChatReport,
  request: typeof fetch = fetch,
): Promise<boolean> {
  const api = accountApi();
  if (api === null) return false;
  try {
    const response = await request(`${api}/chat-report`, {
      method: 'POST',
      headers: { ...ACCOUNT_API_HEADERS, 'content-type': 'application/json' },
      body: JSON.stringify(signed({ ...report, reportedAt: Date.now() })),
      signal: AbortSignal.timeout(8_000),
    });
    if (!response.ok) console.error('[chat] laporan ditolak:', response.status);
    return response.ok;
  } catch (error) {
    console.error('[chat] laporan gagal dikirim:', error);
    return false;
  }
}
