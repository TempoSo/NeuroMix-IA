-- Modelo equivalente del estado local de NeuroMix IA.
-- NO se ejecuta: la app persiste en SharedPreferences (neuromix_library).
-- Se documenta aquí para futura exportación / migración a SQLite.

create table tracks (
  id            text primary key,        -- uri.toString()
  name          text not null,
  added_at      timestamptz not null default now(),
  favorite      boolean not null default false,
  bpm           real,
  duration_sec  real,
  drop_sec      real,
  envelope      text                     -- JSON del analysis, no se persiste hoy
);

create table queue_items (
  track_id  text not null references tracks(id) on delete cascade,
  position  integer not null,
  primary key (track_id, position)
);
create index on queue_items (position);

create table history (
  track_id  text not null references tracks(id) on delete cascade,
  played_at timestamptz not null default now()
);
create index on history (played_at desc);

create table transition_config (
  id              integer primary key check (id = 1),
  style           text not null,
  duration_mode   text not null check (duration_mode in ('auto','seconds','bars')),
  beats           integer not null check (beats between 4 and 32),
  tempo_mode      text not null,
  auto_sync       boolean not null,
  start_before_end integer not null check (start_before_end between 0 and 15),
  shuffle         boolean not null,
  repeat          boolean not null
);

-- Restricciones duras que ya implementa Library.java en memoria:
--  * no duplicar tracks por URI
--  * next(excludeA, excludeB) no devuelve la pista que suena
--  * history acotado a 100, recent a 20
