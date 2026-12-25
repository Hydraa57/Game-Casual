/**
 * Alamat layanan akun dan papan peringkat (`apps/accounts`). Kosong berarti
 * fiturnya belum dipasang, dan semua orang bermain sebagai tamu.
 *
 * Alamat ini memang publik: aplikasi Android membawanya juga.
 */
export const ACCOUNT_API_URL: string = 'https://fbolgalkjvhfcafuwyme.supabase.co/functions/v1/game';

/**
 * Minta Supabase menjalankan fungsinya di sebelah databasenya (Singapura). Tanpa
 * ini fungsinya jalan di dekat pemanggil, dan tiap pertanyaan ke database harus
 * menyeberang laut sendiri-sendiri: 1,2 detik, bukan 0,3.
 */
export const ACCOUNT_API_HEADERS = { 'x-region': 'ap-southeast-1' } as const;

/** Awalan kunci sesi akun, supaya server bisa membedakannya dari token web. */
export const ACCOUNT_TOKEN_PREFIX = 'pma_';
