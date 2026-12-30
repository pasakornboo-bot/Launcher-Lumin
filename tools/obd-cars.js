// Makes app/src/main/assets/obd-cars.txt from the open OBDb data (github.com/OBDb, CC BY-SA 4.0). Run: node tools/obd-cars.js
// Only questions that read a value are taken: anything that needs a special diagnostic session is left out.
const fs = require('fs'), path = require('path');
const CARS = {
  Honda: { Civic: 'Civic', City: 'City', Jazz: 'Jazz Fit', 'HR-V': 'HR-V', 'CR-V': 'CR-V', 'CR-V e:HEV': 'CR-V-Hybrid', Accord: 'Accord', 'Accord e:HEV': 'Accord-Hybrid' },
  Toyota: { Yaris: 'Yaris', Vios: 'Vios', 'Corolla Altis': 'Corolla', 'Altis Hybrid': 'Corolla-Hybrid', 'Corolla Cross': 'Corolla-Cross', 'Yaris Cross': 'Yaris-Cross', 'C-HR': 'C-HR', Camry: 'Camry', 'Camry Hybrid': 'Camry-Hybrid', 'Hilux Revo': 'Hilux', Fortuner: 'Fortuner', Veloz: 'Veloz', Commuter: 'Hiace', Prius: 'Prius', bZ4X: 'bZ4X' },
  Isuzu: {},
  Mitsubishi: { Triton: 'Triton', 'Pajero Sport': 'Montero-Sport', 'Outlander PHEV': 'Outlander-PHEV' },
  Nissan: { Kicks: 'Kicks', 'X-Trail': 'X-Trail', Almera: 'Versa', Teana: 'Altima', Navara: 'Navara', Leaf: 'Leaf', March: 'Micra' },
  Mazda: { 'Mazda 2': '2', 'Mazda 3': '3', 'CX-3': 'CX-3', 'CX-30': 'CX-30', 'CX-5': 'CX-5', 'BT-50': 'BT50' },
  Ford: { Ranger: 'Ranger', Everest: 'Everest', Focus: 'Focus', Fiesta: 'Fiesta' },
  MG: { ZS: 'ZS', 'ZS EV': 'ZS-EV', HS: 'HS', MG3: 'MG3', MG4: 'MG4', MG5: 'MG5' },
  BYD: { 'Atto 3': 'Atto-3', 'Sealion 6': 'Sealion-6' },
  GWM: { 'Haval H6 HEV': 'Haval/H6-HEV', 'Haval Jolion HEV': 'Haval/Jolion-HEV' },
  Suzuki: { Swift: 'Swift', Jimny: 'Jimny', XL7: 'XL7' },
  Chevrolet: { Colorado: 'Colorado', Trailblazer: 'Trailblazer' },
  Hyundai: { Staria: 'Staria', 'IONIQ 5': 'IONIQ-5', Tucson: 'Tucson' },
  Kia: { Carnival: 'Carnival', EV9: 'EV9' },
  Subaru: { Forester: 'Forester', XV: 'Crosstrek', Outback: 'Outback' },
  Volkswagen: { Scirocco: 'Scirocco', Golf: 'Golf' },
  Changan: { 'Deepal S07': 'Changan/Deepal-S07' },
};
// What each value may be called. Other batteries, single cells and the spot behind the torque converter are different things.
const KINDS = {
  G: [/celsius|fahrenheit/, /^(automatic )?(transmission|transaxle)( fluid| oil)? temperature(,? (pan|filtered|\d|variant \d+|pan var.*|pipe|v6|ECU .*))*$/i],
  O: [/kilometers|scalar/, /^(vehicle )?odometer(,? (\(?instrument (panel|cluster)\)?|in the cluster's unit|metric|engine|variation 3|meter group 1|vehicle control unit|(body control|brake|power steering|stability control) module))?$/i],
  S: [/percent/, /^(((high voltage|hybrid|HV) battery (pack nominal )?|high voltage battery, )?(state of charge|SOC)|(high voltage|HV) battery (raw )?charge)(, (actual|battery ECU|as the dash shows it|high resolution|dashboard|displayed))?$/i],
  T: [/celsius|fahrenheit/, /^((max(imum)? )?(HV|hybrid|high voltage|traction) battery( pack average| pack 1| module 01 max| maximum)? temperature(,? (1|maximum|\(max\)))?|battery (pack average |max )?temperature( 01)?|temperature of battery 1)$/i],
  L: [/celsius|fahrenheit/, /^(calculated )?(engine )?oil temperature(,* (variant|variation) \d| variant|, alternate| 2)?$/i],
};
const years = f => !f ? '' : [f.from || '', f.to || '', (f.years || []).join(' ')].join(',');
const flat = v => +(+v).toPrecision(9);

function rows(sets) {
  const all = [];
  for (const j of sets) for (const c of j.commands || []) {
    if (c.din || c.eax || c.tst || c.proto || !c.hdr || c.hdr === 'DB33') continue;
    if (c.hdr === '7DF') { // Asked of everyone and answered by one: ask that one.
      if (!/^7E[89A-F]$/.test(c.rax || '')) continue;
      c.hdr = (parseInt(c.rax, 16) - 8).toString(16).toUpperCase();
    }
    const service = Object.keys(c.cmd)[0];
    if (service !== '21' && service !== '22') continue;
    for (const s of c.signals || []) for (const k in KINDS) {
      const f = s.fmt, unit = f.unit || '';
      if (!KINDS[k][0].test(unit) || !KINDS[k][1].test(s.name)) continue;
      const own = /cluster's unit/.test(s.name);
      if (unit === 'scalar' && !own) continue;
      let mul = (f.mul || 1) / (f.div || 1), add = f.add || 0;
      if (unit === 'fahrenheit') { add = (add - 32) / 1.8; mul /= 1.8; }
      all.push({ k, q: service + c.cmd[service], name: s.name, dbg: !!c.dbg,
        row: [k, c.hdr, c.rax || '', c.fcm1 ? 1 : 0, service + c.cmd[service], f.bix || 0, f.len, (f.blsb ? 'l' : '') + (f.sign ? 's' : '') + (own ? 'u' : ''), flat(mul), flat(add), f.nullmax ?? '', years(c.filter), c.dbg ? '*' : years(c.dbgfilter)] });
    }
  }
  // Several guesses at one unproven answer: any of them could look right and be wrong.
  const clear = all.filter(a => !a.dbg || !all.some(b => b !== a && b.k === a.k && b.row[1] === a.row[1] && b.q === a.q && b.row[5] !== a.row[5]));
  const seen = new Set();
  return clear.sort((a, b) => a.dbg - b.dbg).filter(a => { // One value from one question, the first named.
    const id = a.k + a.row[1] + a.q + a.row[11] + a.row[12];
    return !seen.has(id) && seen.add(id);
  }).map(a => a.row);
}

(async () => {
  const get = async (make, m) => {
    const r = await fetch(`https://raw.githubusercontent.com/OBDb/${m.includes('/') ? m.replace('/', '-') : make + '-' + m}/main/signalsets/v3/default.json`);
    if (!r.ok) throw new Error(make + ' ' + m + ': ' + r.status);
    return r.json();
  };
  const out = ['# Questions that read a value from a car, by make and model. Made by tools/obd-cars.js from the OBDb project, github.com/OBDb,',
    '# with only the values CarOps shows, in a shorter form. This file is licensed CC BY-SA 4.0, like the original: creativecommons.org/licenses/by-sa/4.0',
    '# > make | model, then: kind, module, answers from, flow control, question, first bit, bits, flags, times, plus, empty from, years it is for, years not proven'];
  for (const make in CARS) {
    const models = Object.keys(CARS[make]), lists = await Promise.all(models.map(async m => rows(await Promise.all(CARS[make][m].split(' ').map(x => get(make, x))))));
    // For a model that is not listed: what works in most cars of the make, never as proven.
    const votes = new Map();
    for (const l of lists) for (const id of new Set(l.map(r => r.slice(0, 11).join('|')))) {
      const proven = l.some(r => r.slice(0, 11).join('|') === id && r[12] !== '*');
      votes.set(id, (votes.get(id) || 0) + (proven ? 1 : .1));
    }
    out.push(`>${make}|`);
    for (const k in KINDS) out.push(...[...votes].filter(v => v[0][0] === k && v[1] >= 1).sort((a, b) => b[1] - a[1]).slice(0, 6).map(v => v[0] + '||*'));
    models.forEach((m, i) => out.push(`>${make}|${m}`, ...lists[i].map(r => r.join('|'))));
    console.log(make, models.map((m, i) => m + ' ' + Object.keys(KINDS).map(k => k + lists[i].filter(r => r[0] === k).length + '/' + lists[i].filter(r => r[0] === k && r[12] !== '*').length).join(' ')).join('\n   '));
  }
  const file = path.join(__dirname, '../app/src/main/assets/obd-cars.txt');
  fs.writeFileSync(file, out.join('\n') + '\n');
  console.log(out.length + ' lines, ' + fs.statSync(file).size + ' bytes');
})();
