'use client';

import { useTranslations } from 'next-intl';
import type { Presence } from '@pixelmatrix/shared';

/**
 * Kenapa lawan diam: lag, AFK, putus, atau sudah keluar.
 *
 * Tidak menggambar apa pun untuk yang sedang bermain; di situ pingnya sudah cukup.
 */
export function PresenceTag({ presence }: { readonly presence: Presence | undefined }) {
  const t = useTranslations('room');
  if (presence === undefined || presence === 'ok') return null;
  return <span className={`tagGone tagGone--${presence}`}>{t(`presence.${presence}`)}</span>;
}
