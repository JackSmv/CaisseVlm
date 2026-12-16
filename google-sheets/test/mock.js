// Minimal imitation of Google Apps Script to run Code.gs locally.
const fs = require('fs');
const vm = require('vm');
const path = require('path');

class Sheet {
  constructor(name) { this.name = name; this.getName = () => this.name; this.cells = []; this.maxRows = 1000; this.formats = {}; }
  getLastRow() { return this.cells.length; }
  getLastColumn() { return this.cells.reduce((m, r) => Math.max(m, r.length), 0); }
  getMaxColumns() { return this.maxCols || 26; }
  insertColumnsAfter(_after, n) { this.maxCols = this.getMaxColumns() + n; }
  getMaxRows() { return this.maxRows; }
  insertRowsAfter(_after, n) { this.maxRows += n; }
  setFrozenRows() {}
  getRange(row, col, nr = 1, nc = 1) {
    const sheet = this;
    if (row + nr - 1 > sheet.maxRows) throw new Error(`Range hors grille (${row + nr - 1} > ${sheet.maxRows})`);
    return {
      getValues() {
        const out = [];
        for (let r = 0; r < nr; r++) {
          const src = sheet.cells[row - 1 + r] || [];
          const line = [];
          for (let c = 0; c < nc; c++) line.push(src[col - 1 + c] === undefined ? '' : src[col - 1 + c]);
          out.push(line);
        }
        return out;
      },
      setValues(values) {
        if (values.length !== nr || values.some((l) => l.length !== nc)) throw new Error('Dimensions incorrectes');
        for (let r = 0; r < nr; r++) {
          const idx = row - 1 + r;
          while (sheet.cells.length <= idx) sheet.cells.push([]);
          for (let c = 0; c < nc; c++) {
            let v = values[r][c];
            const fmt = sheet.formats[col + c];
            // Like Sheets: a string that looks like a date becomes a date, unless formatted as text.
            if (fmt !== '@' && typeof v === 'string' && /^\d{4}-\d{2}(-\d{2})?$/.test(v)) v = new Date(v);
            sheet.cells[idx][col - 1 + c] = v;
          }
        }
      },
      setNumberFormat(f) { for (let c = 0; c < nc; c++) sheet.formats[col + c] = f; },
    };
  }
}

function createContext(secret = 'test-secret') {
  const sheets = {};
  const props = {};
  const ctx = {
    SpreadsheetApp: {
      getActiveSpreadsheet: () => ({
        getSheetByName: (n) => sheets[n] || null,
        insertSheet: (n) => (sheets[n] = new Sheet(n)),
        getSheets: () => Object.values(sheets),
      }),
    },
    PropertiesService: {
      getScriptProperties: () => ({ getProperty: (k) => (k in props ? props[k] : null), setProperty: (k, v) => { props[k] = v; } }),
    },
    LockService: { getScriptLock: () => ({ waitLock() {}, releaseLock() {} }) },
    ContentService: {
      MimeType: { JSON: 'application/json' },
      createTextOutput: (text) => ({ text, setMimeType() { return this; } }),
    },
    Session: { getScriptTimeZone: () => 'Indian/Antananarivo' },
    ScriptApp: { getService: () => ({ getUrl: () => ctx.deployedUrl || null }) },
    Utilities: {
      getUuid: () => require('crypto').randomUUID(),
      formatDate: (d, _tz, fmt) => {
        const iso = d.toISOString();
        if (fmt === 'dd/MM/yyyy') return iso.slice(8, 10) + '/' + iso.slice(5, 7) + '/' + iso.slice(0, 4);
        return fmt === 'yyyy-MM-dd' ? iso.slice(0, 10) : iso.slice(0, 7);
      },
    },
    JSON, Date, Number, String, Object, Array, encodeURIComponent,
  };
  vm.createContext(ctx);
  const code = fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8');
  vm.runInContext(code.replace(/const SECRET = '[^']*';/, `const SECRET = ${JSON.stringify(secret)};`), ctx);
  return { ctx, sheets, props, post: (body) => JSON.parse(ctx.doPost({ postData: { contents: JSON.stringify(body) } }).text) };
}

/** Adds a tab filled with [rows] (as getValues() would return them), like an existing sheet. */
function addSheet(app, name, rows) {
  const s = new Sheet(name);
  s.cells = rows.map((r) => r.slice());
  app.sheets[name] = s;
  return s;
}

module.exports = { createContext, addSheet };
