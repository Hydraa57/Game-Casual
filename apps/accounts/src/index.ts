import postgres from 'postgres';
import { handle } from './core';
import type { Database } from './core';

/**
 * Titik masuk di Supabase Edge Functions.
 *
 * SUPABASE_DB_URL disediakan Supabase sendiri di dalam fungsi, jadi tidak ada
 * satu pun rahasia yang perlu disimpan di repo atau diisi tangan.
 */
const sql = postgres(Deno.env.get('SUPABASE_DB_URL')!, {
  // Satu fungsi melayani satu permintaan pada satu waktu.
  max: 2,
  prepare: false,
  idle_timeout: 20,
});

const db: Database = {
  query: async <T>(text: string, params: readonly unknown[] = []) =>
    [...(await sql.unsafe(text, params as never[]))] as T[],
};

Deno.serve((request) =>
  handle(request, {
    db,
    now: () => Date.now(),
    gameServerUrl:
      Deno.env.get('GAME_SERVER_URL') ?? 'https://pixelmatrix-game-server.onrender.com',
    fetch,
  }),
);
