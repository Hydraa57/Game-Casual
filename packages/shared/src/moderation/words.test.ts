import { describe, expect, it } from 'vitest';
import { maskWords } from './words';

describe('maskWords', () => {
  it('kata kasar ditutup, sisa pesannya utuh', () => {
    expect(maskWords('dasar goblok, ayo lagi!')).toBe('dasar g*****, ayo lagi!');
    expect(maskWords('GOBLOKKK')).toBe('G*******');
    expect(maskWords('g0bl0k lu')).toBe('g***** lu');
    expect(maskWords('anjingnya kntl')).toBe('a******** k***');
  });

  it('kata biasa yang kebetulan memuat kata pendek tidak ikut ditutup', () => {
    for (const text of [
      'masuk asuransi',
      'perekat di kelas',
      'lantai 2',
      'grape therapist',
      'skor gua 1174, target 1500',
      'gas bro, siap belum?',
      'Nigeria lawan Jepang',
    ]) {
      expect(maskWords(text)).toBe(text);
    }
  });
});
