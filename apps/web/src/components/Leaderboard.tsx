'use client';

import { useEffect, useState } from 'react';
import { useTranslations } from 'next-intl';
import { ACCOUNT_API_URL, AVATAR_GLYPH, DEFAULT_AVATAR } from '@pixelmatrix/shared';
import type { AvatarId } from '@pixelmatrix/shared';

const BOARDS = ['klasik', 'harian', 'kilat', 'online'] as const;
type Board = (typeof BOARDS)[number];

interface Row {
  readonly rank: number;
  readonly name: string;
  readonly avatar: string;
  readonly score: number;
}

type State =
  { status: 'loading' } | { status: 'ready'; rows: readonly Row[] } | { status: 'error' };

/** Nomor hari menurut kalender pengunjung; papan harian berganti tengah malam di tempatnya. */
function localDay(): number {
  const now = new Date();
  return Math.floor(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()) / 86_400_000);
}

/** Papan peringkat yang sama dengan di aplikasi Android, langsung dari layanan akunnya. */
export function Leaderboard() {
  const t = useTranslations('leaderboard');
  const [board, setBoard] = useState<Board>('klasik');
  const [allTime, setAllTime] = useState(false);
  const [state, setState] = useState<State>({ status: 'loading' });

  useEffect(() => {
    const abort = new AbortController();
    const query = new URLSearchParams({ mode: board });
    if (board === 'harian') query.set('day', String(localDay()));
    else if (allTime) query.set('period', 'all');

    setState({ status: 'loading' });
    void fetch(`${ACCOUNT_API_URL}/board?${query}`, { signal: abort.signal })
      .then((response) => response.json() as Promise<{ ok: boolean; rows?: Row[] }>)
      .then((data) => {
        setState(data.ok && data.rows ? { status: 'ready', rows: data.rows } : { status: 'error' });
      })
      .catch(() => {
        if (!abort.signal.aborted) setState({ status: 'error' });
      });
    return () => abort.abort();
  }, [board, allTime]);

  return (
    <>
      <div className="authTabs">
        {BOARDS.map((candidate) => (
          <button
            key={candidate}
            type="button"
            className={`chip${candidate === board ? ' chip--active' : ''}`}
            aria-pressed={candidate === board}
            onClick={() => setBoard(candidate)}
          >
            {t(`boards.${candidate}`)}
          </button>
        ))}
      </div>
      {board === 'harian' ? (
        <p className="hint">{t('dailyNote')}</p>
      ) : (
        <div className="authTabs">
          {[false, true].map((candidate) => (
            <button
              key={String(candidate)}
              type="button"
              className={`chip${candidate === allTime ? ' chip--active' : ''}`}
              aria-pressed={candidate === allTime}
              onClick={() => setAllTime(candidate)}
            >
              {t(candidate ? 'allTime' : 'thisWeek')}
            </button>
          ))}
        </div>
      )}

      {state.status === 'loading' && <p className="hint">{t('loading')}</p>}
      {state.status === 'error' && (
        <p className="hint hint--warn" role="alert">
          {t('error')}
        </p>
      )}
      {state.status === 'ready' && state.rows.length === 0 && <p className="hint">{t('empty')}</p>}
      {state.status === 'ready' && state.rows.length > 0 && (
        <ol className="leaderboard">
          {state.rows.map((row) => (
            <li key={row.name} className={`leaderboard__row leaderboard__row--${podium(row.rank)}`}>
              <span className="leaderboard__rank">{row.rank}</span>
              <span className="avatarMark" aria-hidden="true">
                {AVATAR_GLYPH[row.avatar as AvatarId] ?? AVATAR_GLYPH[DEFAULT_AVATAR]}
              </span>
              <span className="leaderboard__name">{row.name}</span>
              <span className="leaderboard__score">
                {board === 'online' ? t('wins', { count: row.score }) : row.score}
              </span>
            </li>
          ))}
        </ol>
      )}
    </>
  );
}

function podium(rank: number): string {
  return rank <= 3 ? `top${rank}` : 'rest';
}
