import { DatabaseSync } from 'node:sqlite';
import { mkdirSync, lstatSync, chmodSync, openSync, closeSync, constants } from 'node:fs';
import { join, resolve } from 'node:path';
import { homedir } from 'node:os';

export function openReviewStore(demo) {
  const dir = resolve(process.env.RECEPTIONIST_DATA_DIR || join(homedir(), '.ai-surfer-receptionist'));
  mkdirSync(dir, { recursive: true, mode: 0o700 });
  const info = lstatSync(dir);
  if (!info.isDirectory() || info.isSymbolicLink() || (info.mode & 0o077)) throw new Error('Use a private data directory (0700)');
  if (process.getuid && info.uid !== process.getuid()) throw new Error('Data directory must be owner controlled');
  const path = join(dir, demo ? 'demo.sqlite' : 'review.sqlite');
  const fd = openSync(path, constants.O_CREAT | constants.O_RDWR | constants.O_NOFOLLOW, 0o600);
  closeSync(fd);
  const fileInfo = lstatSync(path);
  if (!fileInfo.isFile() || (process.getuid && fileInfo.uid !== process.getuid())) throw new Error('Unsafe database file');
  chmodSync(path, 0o600);
  const db = new DatabaseSync(path);
  db.exec(`
    PRAGMA busy_timeout=5000;
    PRAGMA journal_mode=WAL;
    PRAGMA synchronous=FULL;
    CREATE TABLE IF NOT EXISTS calls(id INTEGER PRIMARY KEY, request_id TEXT UNIQUE, data TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS dispatches(event_key TEXT PRIMARY KEY, state TEXT NOT NULL, data TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
  `);
  const decode = r => JSON.parse(r.data);
  return {
    seed(fixtures) {
      db.exec('BEGIN IMMEDIATE');
      try {
        if (!db.prepare("SELECT 1 FROM meta WHERE key='seeded'").get()) {
          const insert = db.prepare('INSERT INTO calls(id,data) VALUES (?,?)');
          for (const f of fixtures) insert.run(f.id, JSON.stringify(f));
          db.prepare("INSERT INTO meta VALUES ('seeded','1')").run();
        }
        db.exec('COMMIT');
      } catch(e) { db.exec('ROLLBACK'); throw e; }
    },
    calls: () => db.prepare('SELECT data FROM calls ORDER BY id DESC').all().map(decode),
    createCall(call, requestId) {
      db.exec('BEGIN IMMEDIATE');
      try {
        const existing = requestId && db.prepare('SELECT data FROM calls WHERE request_id=?').get(requestId);
        if (existing) {
          const prior = decode(existing);
          if (["callerName","callerNumber","customerQuestion","durationSeconds"].some(k => prior[k] !== call[k]))
            throw new Error("Request ID already used with different input");
          db.exec('COMMIT'); return prior;
        }
        const max = db.prepare('SELECT coalesce(max(id),0) AS id FROM calls').get().id;
        const last = Number(db.prepare("SELECT value FROM meta WHERE key='last_call_id'").get()?.value || 0);
        call.id = Math.max(Date.now(), max + 1, last + 1);
        db.prepare("INSERT INTO meta VALUES ('last_call_id',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value").run(String(call.id));
        db.prepare('INSERT INTO calls VALUES (?,?,?)').run(call.id, requestId || null, JSON.stringify(call));
        db.exec('COMMIT'); return call;
      } catch(e) { db.exec('ROLLBACK'); throw e; }
    },
    updateCall(call) { db.prepare('UPDATE calls SET data=? WHERE id=?').run(JSON.stringify(call), call.id); },
    deleteCall(id) { db.prepare('DELETE FROM calls WHERE id=?').run(id); },
    dispatches: () => db.prepare('SELECT data FROM dispatches ORDER BY rowid DESC').all().map(decode),
    claim(key, record) {
      db.exec('BEGIN IMMEDIATE');
      try {
        const old = db.prepare('SELECT state,data FROM dispatches WHERE event_key=?').get(key);
        if (old && old.state !== 'failed') {
          db.exec('COMMIT');
          const receipt = decode(old);
          // Sending may be in progress, or a previous process may have died after forwarding.
          // Never replay a sending/unknown event automatically.
          return { claimed: false, record: receipt };
        }
        db.prepare("INSERT INTO dispatches VALUES (?, 'sending', ?) ON CONFLICT(event_key) DO UPDATE SET state='sending',data=excluded.data").run(key, JSON.stringify(record));
        db.exec('COMMIT'); return { claimed: true, record };
      } catch(e) { db.exec('ROLLBACK'); throw e; }
    },
    finish(key,state,record) {
      db.prepare('UPDATE dispatches SET state=?,data=? WHERE event_key=? AND state=?').run(state,JSON.stringify(record),key,'sending');
    },
  };
}
