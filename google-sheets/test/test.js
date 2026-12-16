// Sync script tests: node test.js
const assert = require('assert');
const { createContext, addSheet } = require('./mock');

const A = { key: 'k', deviceId: 'dev-a', deviceName: 'Téléphone A' };
const B = { key: 'k', deviceId: 'dev-b', deviceName: 'Téléphone B' };
const mv = (uid, updatedAt, data, op = 'upsert') => ({ table: 'mouvements', uid, op, updatedAt, data });
const data = { date: '2026-12-01', libelle: 'Rakitra', type: 'IN', entree: 18900, sortie: '', classification: 'Rakitra',
  classification_uid: 'cls-rakitra', activite: '', activite_uid: '', cree_ms: 5 };

let n = 0;
function test(name, fn) { fn(); n++; console.log('ok -', name); }
const fresh = () => createContext('k');
const d = (s) => new Date(s + 'T12:00:00Z');

test('invalid key rejected', () => {
  assert.strictEqual(fresh().post({ ...A, key: 'bad', changes: [] }).ok, false);
});

test('created on A, received by B with dates kept as text', () => {
  const app = fresh();
  const r1 = app.post({ ...A, since: 0, changes: [mv('m1', 1000, data)] });
  assert.ok(r1.ok); assert.strictEqual(r1.applied, 1);
  assert.strictEqual(r1.rows.mouvements.length, 0, 'no echo to the sender');
  const row = app.post({ ...B, since: 0, changes: [] }).rows.mouvements[0];
  assert.strictEqual(row.date, '2026-12-01');
  assert.strictEqual(row.entree, 18900);
  assert.strictEqual(row.appareil, 'Téléphone A');
});

test('most recent version wins; deletions propagate', () => {
  const app = fresh();
  app.post({ ...A, since: 0, changes: [mv('m1', 5000, data)] });
  const r = app.post({ ...B, since: 0, changes: [mv('m1', 4000, { ...data, entree: 1 })] });
  assert.strictEqual(r.rejected, 1);
  assert.strictEqual(r.rows.mouvements[0].entree, 18900);
  const r2 = app.post({ ...B, since: r.rev, changes: [mv('m1', 6000, null, 'delete')] });
  assert.strictEqual(r2.applied, 1);
  const seen = app.post({ ...A, since: 1, changes: [] }).rows.mouvements[0];
  assert.strictEqual(seen.supprime, true);
});

test('cursor: only newer rows are returned', () => {
  const app = fresh();
  const r1 = app.post({ ...A, since: 0, changes: [mv('m1', 1000, data)] });
  assert.strictEqual(app.post({ ...B, since: r1.rev, changes: [] }).rows.mouvements.length, 0);
});

test('setup seeds the default classifications once, with the app uids', () => {
  const app = fresh();
  app.ctx.installSheet_();
  app.ctx.installSheet_();
  const rows = app.post({ ...A, since: 0, changes: [] }).rows.classifications;
  assert.strictEqual(rows.length, 11);
  assert.ok(rows.some((r) => r.uid === 'cls-rakitra' && r.type === 'IN' && r.maj_ms === 1));
});

test('legacy import: dates fixed, classifications matched, balance kept, idempotent', () => {
  const app = fresh();
  addSheet(app, 'Caisse 31déc2023', [
    ['', 'Solde au 31/12/2022', '', '', 1000000],
    [d('2023-01-28'), 'Agenda cadeau', '', 100000, 900000],
    [d('2023-01-29'), 'Rakitra Samedi (Sitraka)', 18900, '', 918900],
    [d('2023-01-29'), 'T-shirt Cristina', 18000, '', 936900], // same date via "=A3" in the sheet
    ['O8/O4/2023', 'Achat charbon (Onja)', '', 20000, 916900],
    [d('2021-04-21'), 'Tshirt (typo)', 50000, '', 966900],
    ['30/072023', 'Vokatra 30/07/2023', 1214100, '', 2181000],
    ['', '', '', '', 2181000],
    ['', '', 1301000, 120000, ''], // totals line
    ['', 'Epargne compte Jobily = 4.220.372', '', '', ''],
  ]);
  addSheet(app, 'Caisse triée', [
    ['Date', 'Solde', 'Classification entrée', 'Classification sortie', 'Entrée', 'Sortie', 1000000],
    [d('2023-05-13'), ' charbon (Onja)', '', 'Fanadiovana', '', 20000, 0],
    [d('2023-05-13'), 'Rakitra Samedi (Sitraka)', 'RAKITRA', '', 18900, '', 0],
    [d('2023-05-13'), 'T-shirt Cristina', 'T SHIRT', '', 18000, '', 0],
    [d('2023-05-13'), 'Vokatra 30/07/2023', 'vokatra', '', 1214100, '', 0],
    [d('2023-05-13'), 'Agenda cadeau', '', '', '', 100000, 0],
  ]);
  app.ctx.installSheet_();
  const r = app.ctx.importLegacy_();
  assert.strictEqual(r.imported, 7);
  assert.strictEqual(r.classified, 4);
  assert.strictEqual(r.unclassified, 2);
  assert.strictEqual(r.balance, 2181000);
  assert.strictEqual(r.expectedBalance, 2181000);
  assert.strictEqual(JSON.stringify(r.suspicious), JSON.stringify(['ligne 6 : 21/04/2021 « Tshirt (typo) »']));
  const rows = app.post({ ...A, since: 0, changes: [] }).rows.mouvements;
  const byLabel = Object.fromEntries(rows.map((x) => [x.libelle, x]));
  assert.strictEqual(byLabel['Solde au 31/12/2022'].type, 'OPENING');
  assert.strictEqual(byLabel['Solde au 31/12/2022'].date, '2022-12-31');
  assert.strictEqual(byLabel['Achat charbon (Onja)'].date, '2023-04-08');
  assert.strictEqual(byLabel['Achat charbon (Onja)'].classification_uid, 'cls-fanadiovana');
  assert.strictEqual(byLabel['Vokatra 30/07/2023'].date, '2023-07-30');
  assert.strictEqual(byLabel['T-shirt Cristina'].classification_uid, 'cls-tshirt');
  assert.strictEqual(byLabel['Rakitra Samedi (Sitraka)'].classification, 'Rakitra');
  assert.strictEqual(byLabel['Agenda cadeau'].classification_uid, '');
  assert.strictEqual(byLabel['Agenda cadeau'].sortie, 100000);
  // Running it again adds nothing.
  const again = app.ctx.importLegacy_();
  assert.strictEqual(again.imported, 0);
  assert.strictEqual(again.skipped, 7);
});

console.log(`\n${n} tests passed`);
