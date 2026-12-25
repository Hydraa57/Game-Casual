-- Akun dan papan peringkat Pixel Matrix.
--
-- Skema tersendiri, bukan `public`: Supabase membuka isi `public` lewat REST
-- memakai kunci yang memang disebar ke umum. Skema ini tidak pernah terbuka, jadi
-- satu-satunya jalan masuk adalah Edge Function di folder ini.
create schema if not exists game;

create table if not exists game.players (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  -- Huruf kecil, supaya "Budi" dan "budi" tidak bisa hidup berdampingan. Dijaga
  -- database, bukan aplikasi: dua pendaftaran bersamaan bisa lolos cek berdua.
  name_key text not null unique,
  avatar text not null,
  -- scrypt "salt:hash". Kosong berarti akunnya hanya hidup di HP yang membuatnya.
  password_hash text,
  created_at timestamptz not null default now(),
  seen_at timestamptz not null default now()
);

create table if not exists game.sessions (
  -- SHA-256 dari kuncinya. Kunci aslinya hanya ada di HP pemain.
  token_hash text primary key,
  player_id uuid not null references game.players (id) on delete cascade,
  created_at timestamptz not null default now(),
  used_at timestamptz not null default now()
);
create index if not exists sessions_player on game.sessions (player_id);

-- Satu baris per pemain per papan: hanya nilai terbaiknya yang disimpan.
-- `period`: 'all', 'w<hari Senin>', atau 'd<hari>'; berawalan 's2-' untuk Klasik
-- sejak aplikasi 1.4.0.
create table if not exists game.scores (
  player_id uuid not null references game.players (id) on delete cascade,
  mode text not null check (mode in ('klasik', 'harian', 'kilat', 'online')),
  period text not null,
  score integer not null check (score > 0),
  level integer not null default 1,
  combo integer not null default 0,
  reached_at timestamptz not null default now(),
  primary key (player_id, mode, period)
);
-- Seri dimenangkan yang lebih dulu sampai.
create index if not exists scores_board on game.scores (mode, period, score desc, reached_at);

-- Catatan ronde yang sudah dipakai, supaya ronde bagus milik teman tidak bisa
-- dikirim ulang atas nama sendiri.
create table if not exists game.used_replays (
  hash text primary key,
  player_id uuid not null references game.players (id) on delete cascade,
  used_at timestamptz not null default now()
);
create index if not exists used_replays_player on game.used_replays (player_id);

create table if not exists game.online_wins (
  match_id uuid not null,
  player_id uuid not null references game.players (id) on delete cascade,
  -- Id lawan, terurut dan disatukan; untuk membatasi kemenangan atas orang yang sama.
  rivals text not null,
  won_at timestamptz not null default now(),
  primary key (match_id, player_id)
);
create index if not exists online_wins_player on game.online_wins (player_id, won_at);

create table if not exists game.name_reports (
  player_id uuid not null references game.players (id) on delete cascade,
  reporter_id uuid not null references game.players (id) on delete cascade,
  reported_at timestamptz not null default now(),
  primary key (player_id, reporter_id)
);
create index if not exists name_reports_reporter on game.name_reports (reporter_id);

-- Pesan lobby yang dilaporkan. Hanya yang dilaporkan yang pernah sampai ke sini;
-- chat lainnya hilang bersama room-nya. Dihapus sendiri setelah 90 hari.
create table if not exists game.chat_reports (
  message_id uuid primary key,
  nickname text not null,
  message text not null,
  sent_at timestamptz not null,
  author_id uuid references game.players (id) on delete set null,
  reporter_id uuid references game.players (id) on delete set null,
  reports integer not null default 1,
  reported_at timestamptz not null default now()
);
create index if not exists chat_reports_author on game.chat_reports (author_id);
create index if not exists chat_reports_reporter on game.chat_reports (reporter_id);

create table if not exists game.rate_limits (
  key text primary key,
  resets_at timestamptz not null,
  hits integer not null
);

-- Lapis kedua kalau suatu hari skemanya terlanjur dibuka: RLS menyala tanpa
-- policy berarti tidak ada satu baris pun yang keluar.
alter table game.players enable row level security;
alter table game.sessions enable row level security;
alter table game.scores enable row level security;
alter table game.used_replays enable row level security;
alter table game.online_wins enable row level security;
alter table game.name_reports enable row level security;
alter table game.chat_reports enable row level security;
alter table game.rate_limits enable row level security;
