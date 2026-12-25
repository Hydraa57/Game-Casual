/**
 * Kata yang tidak boleh sampai ke pemain lain, di nama maupun di chat.
 *
 * Satu daftar untuk keduanya: kata yang ditolak sebagai nama tapi lolos sebagai
 * pesan cuma memindahkan masalahnya.
 */

/** Dicari di mana pun. Hanya kata yang tidak muncul di dalam kata biasa. */
export const BLOCKED_ANYWHERE: readonly string[] = [
  'kontol', 'memek', 'ngentot', 'ngewe', 'jembut', 'bangsat', 'bajingan', 'lonte', 'pelacur',
  'jancok', 'jancuk', 'anjing', 'goblok', 'tolol', 'pukimak', 'fuck', 'nigger', 'nigga', 'bitch',
  'pussy', 'porn', 'bokep', 'hitler', 'cunt', 'whore', 'faggot', 'pedofil', 'pemerkosa',
]; // prettier-ignore

/** Kata pendek yang juga potongan kata biasa ("asu" di "asuka"), jadi harus persis. */
export const BLOCKED_EXACT: readonly string[] = [
  'asu', 'tai', 'babi', 'bego', 'dick', 'cock', 'sex', 'anal', 'peler', 'perek', 'pepek', 'kafir',
  'nazi', 'slut', 'rape', 'titit',
]; // prettier-ignore

/** Singkatan yang lazim di chat. Di nama tidak dicari: terlalu pendek untuk dituduh. */
const BLOCKED_SHORT = new Set([
  'anjg', 'anjng', 'ajg', 'bgst', 'bngst', 'bangsad', 'kntl', 'kontl', 'mmk', 'ngntt', 'ngntot',
  'jncok', 'gblk', 'gblok', 'tll', 'fck', 'fuk',
]); // prettier-ignore

const LEET: Record<string, string> = {
  '0': 'o', '1': 'i', '3': 'e', '4': 'a', '5': 's', '7': 't', '@': 'a', $: 's',
}; // prettier-ignore

/** Angka yang dibaca sebagai huruf: "g0bl0k" dibaca "goblok". */
export const readLeet = (text: string): string =>
  text.toLowerCase().replace(/[013457@$]/g, (char) => LEET[char]!);

function isBlockedWord(word: string): boolean {
  // Angka murni bukan kata: "174" bukan singkatan apa pun.
  if (/^\d+$/.test(word)) return false;
  const read = readLeet(word);
  // "goblokkk" sama saja dengan "goblok".
  const short = read.replace(/(.)\1+/gu, '$1');
  return [read, short].some(
    (form) =>
      BLOCKED_EXACT.includes(form) ||
      BLOCKED_SHORT.has(form) ||
      BLOCKED_ANYWHERE.some((blocked) => form.includes(blocked)),
  );
}

/** Sisakan huruf pertamanya. Pesannya tetap terkirim, jadi obrolannya tidak terputus. */
export function maskWords(text: string): string {
  return text.replace(/[\p{L}\p{N}@$]+/gu, (word) =>
    isBlockedWord(word) ? [...word][0]! + '*'.repeat([...word].length - 1) : word,
  );
}
