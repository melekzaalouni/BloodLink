import { BLOOD_RE, PHONE_RE, MSG, Donor, Appt, Req, Stock, Res, Account, Role, Place, seedDonors, seedStock, seedAppts, seedHospitals, seedBanks, cityOf } from './data';

export const flags = { hospitalDown: false, stockDown: false };
declare global { interface Window { BLOODLINK_API?: string } }
/* Adresse du serveur BloodLink (gateway), lue dans config.js au démarrage. Vide : le site n'est pas relié au serveur. */
const apiBase = (typeof window !== 'undefined' && window.BLOODLINK_API ? window.BLOODLINK_API : '').replace(/\/$/, '');
export const isLive = apiBase !== '';
export const cfg = { mode: (isLive ? 'live' : 'demo') as 'demo' | 'live', base: apiBase };
const db = {
    donors: seedDonors.map(d => ({ ...d })) as Donor[],
    hospitals: seedHospitals.map(p => ({ ...p })) as Place[],
    banks: seedBanks.map(p => ({ ...p })) as Place[],
    appts: seedAppts.map(a => ({ ...a })) as Appt[],
    reqs: [] as Req[],
    stock: seedStock.map(s => ({ ...s })) as Stock[],
    bankStocks: {} as Record<string, Stock[]>,
    nd: 1, na: 1, nr: 1,
};
/* v7 : au-dessus de ce stock pour un groupe, une banque n'a plus besoin de donneurs de ce groupe (« Stock suffisant »). */
export const STOCK_CAP = 50;
const demoCap = (bankName: string, bloodType?: string) => { const b = db.banks.find(b => b.name === bankName); const s = b && bloodType ? (db.bankStocks[b.code] || []).find(s => s.bloodType === bloodType) : undefined; return s ? s.units >= STOCK_CAP : false; };
export const demoStock = () => db.stock;
export const isUrgent = (s: Stock) => s.units < s.threshold;
const wait = (ms: number) => new Promise(r => setTimeout(r, ms));
const done = (method: string, path: string, t0: number, r: Partial<Res>): Res => ({ method, path, ms: Math.round(performance.now() - t0), status: 200, ...r });

function donorErrors(b: any) {
    const f: Record<string, string> = {};
    if (!b.fullName?.trim()) f.fullName = 'must not be blank';
    else if (b.fullName.length > 100) f.fullName = 'size must be between 0 and 100';
    if (!b.email?.trim()) f.email = 'must not be blank';
    else if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(b.email)) f.email = 'must be a well-formed email address';
    if (b.phone && !PHONE_RE.test(b.phone)) f.phone = MSG.phone;
    if (!b.bloodType) f.bloodType = 'must not be blank';
    else if (!BLOOD_RE.test(b.bloodType)) f.bloodType = MSG.blood;
    if (b.lastDonation && b.lastDonation > new Date().toISOString().slice(0, 10)) f.lastDonation = 'must be a date in the past or in the present';
    return f;
}

async function demo(method: string, path: string, body?: any): Promise<Res> {
    const t0 = performance.now();
    await wait(180 + Math.random() * 220);
    const m = (re: RegExp) => path.match(re);
    let x;
    if (method === 'POST' && path === '/api/v1/donors') {
        const f = donorErrors(body);
        if (!cityOf(body.city)) f.city = 'must not be blank';
        if (Object.keys(f).length) return done(method, path, t0, { status: 400, fields: f });
        if (db.donors.some(d => d.email.toLowerCase() === body.email.toLowerCase())) return done(method, path, t0, { status: 409, note: 'Email already used (R2)' });
        if (!body.password || String(body.password).length < 8) return done(method, path, t0, { status: 400, fields: { password: 'size must be at least 8' } });
        const nid = db.nd++;
        pw['donor' + ('D-' + (1000 + nid))] = String(body.password);
        const d: Donor = { id: nid, code: 'D-' + (1000 + nid), city: body.city, fullName: body.fullName, email: body.email, phone: body.phone || undefined, bloodType: body.bloodType, lastDonation: body.lastDonation || undefined };
        db.donors.push(d);
        return done(method, path, t0, { status: 201, body: d });
    }
    if (method === 'GET' && (x = m(/^\/api\/v1\/donors\?page=(\d+)&size=(\d+)$/))) {
        const p = +x[1], s = +x[2];
        return done(method, path, t0, { body: { content: db.donors.slice(p * s, p * s + s), page: { size: s, number: p, totalElements: db.donors.length, totalPages: Math.max(1, Math.ceil(db.donors.length / s)) } } });
    }
    if ((x = m(/^\/api\/v1\/donors\/(\d+)$/))) {
        const d = db.donors.find(d => d.id === +x![1]);
        if (!d) return done(method, path, t0, { status: 404, note: 'Donor not found' });
        if (method === 'GET') return done(method, path, t0, { body: d });
        if (method === 'DELETE') { db.donors = db.donors.filter(e => e !== d); db.appts = db.appts.filter(a => a.donorId !== d.id); return done(method, path, t0, { status: 204 }); }
        if (method === 'PUT') {
            const f = donorErrors(body);
            if (Object.keys(f).length) return done(method, path, t0, { status: 400, fields: f });
            if (db.donors.some(o => o.id !== d.id && o.email.toLowerCase() === body.email.toLowerCase())) return done(method, path, t0, { status: 409, note: 'Email already used (R2)' });
            Object.assign(d, { fullName: body.fullName, email: body.email, phone: body.phone || undefined, bloodType: body.bloodType, lastDonation: body.lastDonation || undefined });
            return done(method, path, t0, { body: d });
        }
    }
    if ((x = m(/^\/api\/v1\/donors\/(\d+)\/appointments$/))) {
        const d = db.donors.find(d => d.id === +x![1]);
        if (!d) return done(method, path, t0, { status: 404, note: 'Donor not found' });
        if (method === 'GET') return done(method, path, t0, { body: db.appts.filter(a => a.donorId === d.id) });
        const f: Record<string, string> = {};
        if (!body.bankName?.trim()) f.bankName = 'must not be blank';
        if (!body.scheduledAt) f.scheduledAt = 'must not be null';
        if (Object.keys(f).length) return done(method, path, t0, { status: 400, fields: f });
        if (d.lastDonation) {
            const days = (new Date(body.scheduledAt).getTime() - new Date(d.lastDonation).getTime()) / 864e5;
            if (days < 56) return done(method, path, t0, { status: 422, note: `Less than 56 days since the last donation (R3): ${Math.floor(days)} days` });
        }
        if (demoCap(body.bankName, d.bloodType)) return done(method, path, t0, { status: 422, note: `Stock sufficient at this blood bank for blood type ${d.bloodType} (${STOCK_CAP}+ units)` });
        if (db.appts.some(o => o.status === 'BOOKED' && o.bankName === body.bankName && o.scheduledAt === body.scheduledAt)) return done(method, path, t0, { status: 409, note: 'Slot already booked' });
        const a: Appt = { id: db.na++, donorId: d.id, bankName: body.bankName, scheduledAt: body.scheduledAt, status: 'BOOKED' };
        db.appts.push(a);
        return done(method, path, t0, { status: 201, body: a });
    }
    /* v7 : déplacer ou annuler un rendez-vous (démonstration). */
    if ((x = m(/^\/api\/v1\/donors\/(\d+)\/appointments\/(\d+)(\/cancel)?$/))) {
        const d = db.donors.find(d => d.id === +x![1]);
        if (!d) return done(method, path, t0, { status: 404, note: 'Donor not found' });
        const a = db.appts.find(a => a.id === +x![2] && a.donorId === d.id);
        if (!a) return done(method, path, t0, { status: 404, note: 'Appointment not found' });
        if (method === 'POST' && x![3]) { a.status = 'CANCELLED'; return done(method, path, t0, { body: a }); }
        if (method === 'PUT') {
            const f: Record<string, string> = {};
            if (!body.bankName?.trim()) f.bankName = 'must not be blank';
            if (!body.scheduledAt) f.scheduledAt = 'must not be null';
            if (Object.keys(f).length) return done(method, path, t0, { status: 400, fields: f });
            if (a.status === 'CANCELLED') return done(method, path, t0, { status: 422, note: 'A cancelled appointment cannot be changed' });
            if (d.lastDonation) {
                const days = (new Date(body.scheduledAt).getTime() - new Date(d.lastDonation).getTime()) / 864e5;
                if (days < 56) return done(method, path, t0, { status: 422, note: `Less than 56 days since the last donation (R3): ${Math.floor(days)} days` });
            }
            if (demoCap(body.bankName, d.bloodType)) return done(method, path, t0, { status: 422, note: `Stock sufficient at this blood bank for blood type ${d.bloodType} (${STOCK_CAP}+ units)` });
            if (db.appts.some(o => o.id !== a.id && o.status === 'BOOKED' && o.bankName === body.bankName && o.scheduledAt === body.scheduledAt)) return done(method, path, t0, { status: 409, note: 'Slot already booked' });
            a.bankName = body.bankName; a.scheduledAt = body.scheduledAt;
            return done(method, path, t0, { body: a });
        }
    }
    if (method === 'GET' && path === '/api/v1/needs/urgent') {
        if (flags.stockDown) return done(method, path, t0, { body: [], note: 'Stock injoignable : la liste est vide (repli).' });
        return done(method, path, t0, { body: db.stock.filter(isUrgent).map(s => ({ bloodType: s.bloodType, units: s.units, urgent: true, found: true, degraded: false })) });
    }
    if (method === 'POST' && path === '/api/v1/blood-requests') {
        const f: Record<string, string> = {};
        if (!body.hospitalName?.trim()) f.hospitalName = 'must not be blank';
        if (!BLOOD_RE.test(body.bloodType || '')) f.bloodType = MSG.blood;
        if (!(body.units >= 1)) f.units = 'must be greater than or equal to 1';
        else if (body.units > 50) f.units = 'must be less than or equal to 50';
        if (Object.keys(f).length) return done(method, path, t0, { status: 400, fields: f });
        let stockKnown: boolean | null = true, stockDeg = false;
        const s = db.stock.find(s => s.bloodType === body.bloodType)!;
        if (flags.stockDown) { stockKnown = false; stockDeg = true; }
        else if (s.units < body.units) return done(method, path, t0, { status: 409, extra: { available: s.units } });
        let status = body.units <= 20 ? 'APPROVED' : 'REJECTED', ext: number | undefined = 1000 + db.nr, hdeg = false;
        if (flags.hospitalDown) { status = 'PENDING_VERIFICATION'; ext = undefined; hdeg = true; }
        const r: Req = { id: db.nr++, hospitalCode: body.hospitalCode, hospitalName: body.hospitalName, bloodType: body.bloodType, units: body.units, status, stockKnown, degraded: stockDeg || hdeg, externalRef: ext, createdAt: new Date().toISOString() };
        db.reqs.push(r);
        const { id, hospitalName, bloodType, units, status: st, stockKnown: sk, degraded } = r;
        return done(method, path, t0, { status: degraded ? 202 : 201, body: { id, hospitalName, bloodType, units, status: st, stockKnown: sk, degraded } });
    }
    if (method === 'GET' && (x = m(/^\/api\/v1\/blood-requests\/(\d+)$/))) {
        const r = db.reqs.find(r => r.id === +x![1]);
        return r ? done(method, path, t0, { body: r }) : done(method, path, t0, { status: 404, note: 'Blood request not found' });
    }
    return done(method, path, t0, { status: 404 });
}

async function live(method: string, path: string, body?: any): Promise<Res> {
    const t0 = performance.now();
    try {
        const headers: Record<string, string> = {};
        if (body) headers['Content-Type'] = 'application/json';
        const token = tok();
        if (token && !(method === 'POST' && path === '/api/v1/donors')) headers.Authorization = `Bearer ${token}`;
        const r = await fetch(cfg.base + path, { method, headers, body: body ? JSON.stringify(body) : undefined });
        let b: any; try { b = await r.json(); } catch { /* no body */ }
        let fields: Record<string, string> | undefined;
        if (r.status === 400 && Array.isArray(b?.details)) { fields = {}; b.details.forEach((x: string) => { const k = String(x).split(' : ')[0].trim(); if (k) fields![k] = String(x); }); }
        return done(method, path, t0, { status: r.status, body: r.ok ? b : undefined, fields, note: r.ok ? undefined : b?.message });
    } catch (e: any) {
        return done(method, path, t0, { status: 0, note: `Pas de réponse de ${cfg.base} (${e?.message || 'réseau'}). Le gateway tourne-t-il, et autorise-t-il cette origine (CORS) ?` });
    }
}

/* The server creates the donor and credential in one transaction. */
async function liveSignup(body: any): Promise<Res> {
    const t0 = performance.now();
    const r = await live('POST', '/api/v1/donors', body);
    if (r.status !== 201) return r;
    await liveLogin('donor', r.body.code, body.email, body.password, body.cin);
    return done('POST', '/api/v1/donors', t0, { status: 201, body: { ...r.body, fullName: body.fullName, email: body.email } });
}
export const call = (method: string, path: string, body?: any) => (cfg.mode === 'demo' ? demo(method, path, body) : method === 'POST' && path === '/api/v1/donors' ? liveSignup(body) : live(method, path, body));

// Stock de la banque. En mode réel : le stock propre de la banque connectée (donor-service, /api/v1/bank-stock).
export async function getStocks(): Promise<Stock[]> {
    if (isLive) { const r = await acc('GET', '/api/v1/bank-stock'); return r.status === 200 && Array.isArray(r.body) ? r.body.map((s: any) => ({ bloodType: s.bloodType, units: s.units, threshold: s.threshold })) : []; }
    await wait(150); return db.stock.map(s => ({ ...s }));
}
export async function updateStock(bloodType: string, delta: number) {
    if (isLive) {
        const r = await acc('POST', '/api/v1/bank-stock/' + encodeURIComponent(bloodType), { delta });
        if (r.status === 200) return { stock: { bloodType: r.body.bloodType, units: r.body.units, threshold: r.body.threshold } as Stock };
        return { error: String(r.body?.message || 'indisponible'), available: r.body?.available };
    }
    await wait(120);
    const s = db.stock.find(s => s.bloodType === bloodType)!;
    if (s.units + delta < 0) return { error: 'FAILED_PRECONDITION : le stock ne peut pas passer sous 0' };
    s.units += delta; return { stock: { ...s } };
}
export function drift() {
    if (isLive || db.stock.length === 0) return;
    const s = db.stock[Math.floor(Math.random() * 8)];
    const d = Math.random() < .5 ? -1 : 1;
    if (s.units + d >= 0) s.units += d;
}

/* Comptes, mots de passe, annuaires : appels au backend (module access) quand config.js donne son adresse. */
const pw: Record<string, string> = {};
const pwOf = (role: Role, code: string) => pw[role + code.toUpperCase()];

/* ---------- Appels au backend (mode réel) ---------- */
const TOK = 'bl.token';
const tok = () => { try { return sessionStorage.getItem(TOK) || ''; } catch { return ''; } };
export const clearToken = () => { try { sessionStorage.removeItem(TOK); } catch { /* rien */ } };
async function acc(method: string, path: string, body?: any): Promise<{ status: number; body?: any }> {
    try {
        const h: Record<string, string> = {}; if (body) h['Content-Type'] = 'application/json'; if (tok()) h['Authorization'] = 'Bearer ' + tok();
        const r = await fetch(apiBase + path, { method, headers: h, body: body ? JSON.stringify(body) : undefined });
        let b: any; try { b = await r.json(); } catch { /* pas de corps */ }
        return { status: r.status, body: b };
    } catch { return { status: 0 }; }
}
const toAccount = (me: any): Account => ({ role: String(me.role).toLowerCase() as Role, code: me.code, name: me.name, email: me.email, city: me.city, donorId: me.donorId ?? undefined, cin: me.cin ?? undefined });
async function liveLogin(role: Role, code: string, email: string, password: string, cin?: string): Promise<Account | 'pending' | 'limited' | null> {
    const r = await acc('POST', '/api/v1/access/login', { role: role.toUpperCase(), code: code.trim(), email: email.trim(), password, cin: cin && cin.trim() ? cin.trim() : undefined });
    if (r.status === 403) return 'pending';
    if (r.status === 429) return 'limited';
    if (r.status !== 200 || !r.body?.token) return null;
    try { sessionStorage.setItem(TOK, r.body.token); } catch { /* rien */ }
    const me = await acc('GET', '/api/v1/access/me');
    return me.status === 200 ? toAccount(me.body) : null;
}
export async function login(role: Role, code: string, email: string, password: string, cin?: string): Promise<Account | 'pending' | 'limited' | null> {
    if (isLive) return liveLogin(role, code, email, password, cin);
    await wait(250);
    if (role === 'donor') { const d = db.donors.find(d => d.email.toLowerCase() === email.trim().toLowerCase()); return d && pwOf('donor', d.code!) === password ? { role, code: d.code!, name: d.fullName, email: d.email, city: d.city || 'Tunis', donorId: d.id } : null; }
    const a = await accountOf(role, code);
    return a && a.email.toLowerCase() === email.trim().toLowerCase() && pwOf(role, a.code) === password ? a : null;
}
export async function accountOf(role: Role, code: string): Promise<Account | null> {
    if (isLive) { if (!tok()) return null; const me = await acc('GET', '/api/v1/access/me'); return me.status === 200 && String(me.body.role).toLowerCase() === role && String(me.body.code).toUpperCase() === code.trim().toUpperCase() ? toAccount(me.body) : null; }
    const c = code.trim().toUpperCase();
    if (role === 'donor') { const d = db.donors.find(d => (d.code || '').toUpperCase() === c); return d ? { role, code: d.code!, name: d.fullName, email: d.email, city: d.city || 'Tunis', donorId: d.id } : null; }
    const p = (role === 'hospital' ? db.hospitals : db.banks).find(p => p.code === c);
    return p ? { role, code: p.code, name: p.name, email: p.email, city: p.city } : null;
}
const placeOf = (p: any): Place => ({ code: p.code, name: p.name, city: p.city, email: '' });
const livePlaces = async (kind: string, region?: string): Promise<Place[]> => { const r = await acc('GET', '/api/v1/directory/' + kind + (region ? '?region=' + encodeURIComponent(region) : '')); return r.status === 200 && Array.isArray(r.body) ? r.body.map(placeOf) : []; };
export const listHospitals = async (region?: string): Promise<Place[]> => { if (isLive) return livePlaces('hospitals', region); await wait(120); return db.hospitals.filter(p => !region || p.city === region).map(p => ({ ...p })); };
export const listBanks = async (region?: string): Promise<Place[]> => { if (isLive) return livePlaces('banks', region); await wait(120); return db.banks.filter(p => !region || p.city === region).map(p => ({ ...p })); };
export const listDonors = async (): Promise<Donor[]> => { if (isLive) { const r = await acc('GET', '/api/v1/directory/donors'); return r.status === 200 && Array.isArray(r.body) ? r.body.map((d: any, i: number) => ({ id: i + 1, fullName: d.fullName, email: '', bloodType: d.bloodType, city: d.city, lastDonation: d.lastDonation || undefined })) : []; } await wait(150); return db.donors.map(d => ({ ...d })); };
export type Profile = { name: string; email: string; phone: string; city: string; cin?: string };
export async function getProfile(a: Account): Promise<Profile> {
    if (isLive) { const r = await acc('GET', '/api/v1/access/me'); const m = r.body || {}; return { name: m.name || a.name, email: m.email || a.email, phone: m.phone || '', city: m.city || a.city, cin: m.cin || undefined }; }
    await wait(100);
    if (a.role === 'donor') { const d = db.donors.find(d => d.id === a.donorId)!; return { name: d.fullName, email: d.email, phone: d.phone || '', city: d.city || '' }; }
    return { name: a.name, email: a.email, phone: '', city: a.city };
}
/* Modifier son profil. Hôpital et banque : e-mail et ville seulement (le nom vient du registre). */
export async function saveProfile(a: Account, v: Profile, currentPassword?: string): Promise<{ ok: boolean; fields: Record<string, string>; acct?: Account }> {
    if (isLive) {
        const r = await acc('PUT', '/api/v1/access/me', { name: v.name, email: v.email, phone: v.phone, city: v.city, cin: v.cin && v.cin.trim() ? v.cin.trim() : undefined, currentPassword });
        if (r.status === 200) return { ok: true, fields: {}, acct: toAccount(r.body) };
        const f: Record<string, string> = {}; const msg = String(r.body?.message || '').toLowerCase();
        if (r.status === 401) f.currentPassword = 'wrong'; else if (r.status === 429) f.currentPassword = 'limited'; else if (msg.includes('cin')) f.cin = r.status === 409 ? 'used' : 'cin'; else if (r.status === 403) f.email = 'staff'; else if (r.status === 409) f.email = 'used'; else if (msg.includes('phone')) f.phone = 'phone'; else if (msg.includes('name')) f.name = 'name'; else if (msg.includes('city')) f.city = 'city'; else f.email = 'email';
        return { ok: false, fields: f };
    }
    await wait(250); const f: Record<string, string> = {};
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(v.email || '')) f.email = 'email';
    if (!cityOf(v.city)) f.city = 'city';
    if (a.role === 'donor') {
        if (!v.name.trim()) f.name = 'name';
        if (v.phone && !PHONE_RE.test(v.phone)) f.phone = 'phone';
        if (!f.email && db.donors.some(o => o.id !== a.donorId && o.email.toLowerCase() === v.email.toLowerCase())) f.email = 'used';
    }
    if (Object.keys(f).length) return { ok: false, fields: f };
    if (a.role === 'donor') Object.assign(db.donors.find(d => d.id === a.donorId)!, { fullName: v.name.trim(), email: v.email.trim(), phone: v.phone || undefined, city: v.city });
    else Object.assign((a.role === 'hospital' ? db.hospitals : db.banks).find(p => p.code === a.code)!, { email: v.email.trim(), city: v.city });
    return { ok: true, fields: {}, acct: (await accountOf(a.role, a.code))! };
}
export async function changePassword(a: Account, cur: string, next: string): Promise<'ok' | 'wrong' | 'short'> {
    if (isLive) { const r = await acc('POST', '/api/v1/access/password/change', { current: cur, next }); return r.status === 204 ? 'ok' : r.status === 400 ? 'short' : 'wrong'; }
    await wait(250);
    if (pwOf(a.role, a.code) !== cur) return 'wrong';
    if (next.length < 8) return 'short';
    pw[a.role + a.code.toUpperCase()] = next; return 'ok';
}
export async function completePasswordReset(token: string, next: string): Promise<number> {
    if (!isLive) return 400;
    // Do not attach a session or store the recovery secret.
    try {
        const r = await fetch(apiBase + '/api/v1/access/password/reset', {
            method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ token, next }),
        });
        return r.status;
    } catch { return 0; }
}

/* En mode réel, le serveur envoie un lien. La démo ne contacte aucun serveur. */
export async function resetPassword(role: Role, code: string, email: string): Promise<string | null> {
    if (isLive) { const r = await acc('POST', '/api/v1/access/password/forgot', { role: role.toUpperCase(), code: code.trim(), email: email.trim() }); return r.status === 202 ? '-' : null; }
    await wait(300);
    if (role === 'donor') {
        const d = db.donors.find(d => d.email.toLowerCase() === email.trim().toLowerCase());
        if (!d) return null;
        const tmpd = 'Temp' + Math.floor(1000 + Math.random() * 9000);
        pw['donor' + d.code!.toUpperCase()] = tmpd; return tmpd;
    }
    const a = await accountOf(role, code);
    if (!a || a.email.toLowerCase() !== email.trim().toLowerCase()) return null;
    const tmp = 'Temp' + Math.floor(1000 + Math.random() * 9000);
    pw[role + a.code.toUpperCase()] = tmp; return tmp;
}

/* ---------- Demandes hôpital -> banque de sang (v6, mode réel) ---------- */
export type BankReq = { id: number; hospitalCode: string; hospitalName: string; hospitalCity: string; bankCode: string; bankName: string; bankCity: string; bloodType: string; units: number; status: 'SENT' | 'ACCEPTED' | 'REFUSED' | 'DELIVERED'; createdAt: string };
export const createBankRequest = (bankCode: string, bloodType: string, units: number) => acc('POST', '/api/v1/bank-requests', { bankCode, bloodType, units });
export const listBankRequests = () => acc('GET', '/api/v1/bank-requests');
export const bankRequestAction = (id: number, action: 'accept' | 'refuse' | 'deliver') => acc('POST', `/api/v1/bank-requests/${id}/${action}`, {});
/* Stock d'une banque, visible par un hôpital avant d'envoyer sa demande. */
export const getBankStockOf = (code: string) => acc('GET', '/api/v1/directory/banks/' + encodeURIComponent(code) + '/stock');
export type OpenReq = Req & { city: string };
export async function listOpenRequests(): Promise<OpenReq[]> {
    if (isLive) { const r = await acc('GET', '/api/v1/open-requests?radiusKm=1000'); return r.status === 200 && Array.isArray(r.body) ? r.body.map((o: any) => ({ id: o.id, hospitalName: o.hospitalName, bloodType: o.bloodType, units: o.units, status: o.status, stockKnown: true, degraded: false, createdAt: '', city: o.city })) : []; }
    await wait(150);
    return db.reqs.filter(r => r.status !== 'REJECTED').map(r => ({ ...r, city: db.hospitals.find(h => h.code === r.hospitalCode)?.city || 'Tunis' }));
}

/* v7 : banques avec leurs besoins (stock par groupe), pour l'espace donneur. */
export type BankNeed = { code: string; name: string; city: string; stock: (Stock & { urgent: boolean })[] };
export async function listDonorBanks(): Promise<BankNeed[]> {
    if (isLive) { const r = await acc('GET', '/api/v1/donor-banks'); return r.status === 200 && Array.isArray(r.body) ? r.body.map((b: any) => ({ code: b.code, name: b.name, city: b.city, stock: (b.stock || []).map((s: any) => ({ bloodType: s.bloodType, units: s.units, threshold: s.threshold, urgent: !!s.urgent })) })) : []; }
    await wait(150);
    return db.banks.map(b => ({ code: b.code, name: b.name, city: b.city, stock: (db.bankStocks[b.code] || db.stock).map(s => ({ ...s, urgent: s.units < s.threshold })) }));
}
/* v7 : annuler ou déplacer un rendez-vous. */
export const cancelAppointment = (donorId: number, id: number) => call('POST', `/api/v1/donors/${donorId}/appointments/${id}/cancel`, {});
export const moveAppointment = (donorId: number, id: number, bankName: string, scheduledAt: string) => call('PUT', `/api/v1/donors/${donorId}/appointments/${id}`, { bankName, scheduledAt });

/* Créneaux pris dans un centre, par tous les utilisateurs (sans nom). */
export async function bookedSlots(bankName: string, donorId: number): Promise<{ at: string; mine: boolean }[]> {
    if (isLive) { const r = await acc('GET', '/api/v1/slots?days=16&bank=' + encodeURIComponent(bankName)); return r.status === 200 && Array.isArray(r.body) ? r.body.map((s: any) => ({ at: String(s.at).slice(0, 16), mine: !!s.mine })) : []; }
    await wait(120);
    return db.appts.filter(a => a.status === 'BOOKED' && a.bankName === bankName).map(a => ({ at: a.scheduledAt, mine: a.donorId === donorId }));
}

/* ---------- Demandes de compte, espace administrateur, équipe (mode réel) ---------- */
const ATOK = 'bl.admin';
const atok = () => { try { return sessionStorage.getItem(ATOK) || ''; } catch { return ''; } };
export const adminLoggedIn = () => atok() !== '';
export const adminLogout = () => { try { sessionStorage.removeItem(ATOK); } catch { /* rien */ } };
async function adm(method: string, path: string, body?: any): Promise<{ status: number; body?: any }> {
    if (!isLive) return { status: 0 };
    try {
        const h: Record<string, string> = {}; if (body !== undefined) h['Content-Type'] = 'application/json'; if (atok()) h['Authorization'] = 'Bearer ' + atok();
        const r = await fetch(apiBase + path, { method, headers: h, body: body !== undefined ? JSON.stringify(body) : undefined });
        let b: any; try { b = await r.json(); } catch { /* pas de corps */ }
        return { status: r.status, body: b };
    } catch { return { status: 0 }; }
}
export type AccountReq = { id: number; kind: 'HOSPITAL' | 'BANK'; institutionName: string; city: string; contactName: string; email: string; proofNumber: string; status: 'PENDING' | 'APPROVED' | 'REJECTED'; note?: string; placeCode?: string; createdAt: string };
export type Granted = { code: string; initialPassword?: string; email: string };
export type StaffRow = { code: string; name: string; email: string; status: 'ACTIVE' | 'PENDING' };
export type AdminStaffRow = StaffRow & { role: 'HOSPITAL' | 'BANK'; placeCode: string; placeName: string; createdAt: string };
export type Institution = { code: string; name: string; city: string };
export const requestAccount = (f: { kind: string; institutionName: string; city: string; contactName: string; email: string; proofNumber: string; password: string }) => acc('POST', '/api/v1/access/requests', f);
export const listInstitutions = (kind: 'HOSPITAL' | 'BANK') => acc('GET', '/api/v1/access/institutions?kind=' + kind);
export const myWorkCode = async (): Promise<string> => { if (!isLive) return ''; const r = await acc('GET', '/api/v1/access/me'); return r.status === 200 && r.body?.workCode ? String(r.body.workCode) : ''; };
export const staffSignup = (f: { kind: string; placeCode: string; name: string; email: string; password: string; workCode: string; cin?: string }) => acc('POST', '/api/v1/access/staff-signup', f);
export async function adminLogin(email: string, password: string): Promise<number> {
    const r = await adm('POST', '/api/v1/access/admin/login', { email: email.trim(), password });
    if (r.status === 200 && r.body?.token) { try { sessionStorage.setItem(ATOK, r.body.token); } catch { /* rien */ } }
    return r.status;
}
export const adminList = () => adm('GET', '/api/v1/admin/requests');
export const adminApprove = (id: number) => adm('POST', `/api/v1/admin/requests/${id}/approve`, {});
export const adminReject = (id: number, note: string) => adm('POST', `/api/v1/admin/requests/${id}/reject`, { note });
export type Cnt = { key: string; count: number };
export type Stats = { generatedAt: string; totals: Record<string, number>; regions: any[]; hospitals: any[]; banks: any[]; people: { donorsByBloodType: Cnt[]; donorsByCity: Cnt[]; donorsWithoutCity: number; newDonorsByMonth: Cnt[]; staffByInstitution: Cnt[] }; requestsByStatus: Cnt[]; requestsByBloodType: Cnt[]; unmatched: { bloodRequests: number; appointments: number }; notAvailable: string[] };
export const adminStats = () => adm('GET', '/api/v1/admin/stats');
export const adminStaff = () => adm('GET', '/api/v1/admin/staff');
export const adminStaffApprove = (code: string) => adm('POST', `/api/v1/admin/staff/${encodeURIComponent(code)}/approve`, {});
export const adminStaffRemove = (code: string) => adm('DELETE', `/api/v1/admin/staff/${encodeURIComponent(code)}`);
export const teamApprove = (code: string) => acc('POST', `/api/v1/staff/${encodeURIComponent(code)}/approve`, {});
export const teamList = () => acc('GET', '/api/v1/staff');
export const teamInvite = (name: string, email: string) => acc('POST', '/api/v1/staff', { name, email });
export const teamRevoke = (code: string) => acc('DELETE', '/api/v1/staff/' + encodeURIComponent(code));

// Rendez-vous de la banque + validation (donor-service, /api/v1/bank-appointments). Mode demo : données fictives en mémoire.
// Validation : le nom du donneur s'affiche, Valider / Rejeter uniquement le jour du rendez-vous ; un rendez-vous passé non validé devient « Manqué ».
export type BankAppt = { id: number; scheduledAt: string; donorName: string; donorCin?: string; bloodType: string; state: string; canValidate: boolean };
const demoAppts: BankAppt[] = (() => { const d = (n: number, h: number) => { const x = new Date(); x.setDate(x.getDate() + n); x.setHours(h, 0, 0, 0); const p = (v: number) => String(v).padStart(2, '0'); return `${x.getFullYear()}-${p(x.getMonth() + 1)}-${p(x.getDate())}T${p(x.getHours())}:00:00`; };
    return [{ id: 1, scheduledAt: d(0, 9), donorName: 'Amine Ben Salah', donorCin: '08401234', bloodType: 'A+', state: 'TO_VALIDATE', canValidate: true }, { id: 2, scheduledAt: d(-1, 10), donorName: 'Sarra Trabelsi', donorCin: '10245678', bloodType: 'O+', state: 'MISSED', canValidate: false }, { id: 3, scheduledAt: d(2, 9), donorName: 'Yassine Jlassi', donorCin: '09123456', bloodType: 'B+', state: 'UPCOMING', canValidate: false }]; })();
export async function listBankAppointments(): Promise<BankAppt[]> {
    if (isLive) { const r = await acc('GET', '/api/v1/bank-appointments'); return r.status === 200 && Array.isArray(r.body) ? r.body : []; }
    await wait(120); return demoAppts.map(a => ({ ...a }));
}
export async function validateBankAppointment(id: number, present: boolean): Promise<{ ok: boolean; status: number; note?: string }> {
    if (isLive) { const r = await acc('POST', '/api/v1/bank-appointments/' + id + '/validate', { present }); return { ok: r.status === 200, status: r.status, note: r.body?.message }; }
    await wait(150); const a = demoAppts.find(x => x.id === id);
    if (!a) return { ok: false, status: 404 };
    if (!a.canValidate) return { ok: false, status: 422 };
    if (present) { const s = db.stock.find(s => s.bloodType === a.bloodType); if (s) s.units += 1; }
    a.state = present ? 'PRESENT' : 'ABSENT'; a.canValidate = false; return { ok: true, status: 200 };
}

/* ---------- Annuaire administrateur : donneurs, hôpitaux, banques (lecture seule) ---------- */
export type AdminDonorRow = { id: number; fullName: string; cin?: string; age?: number; bloodType: string; region?: string };
export type AdminVisit = { appointmentId: number; bank: string; scheduledAt: string; status: string; outcome?: string };
export type AdminDonorDetail = AdminDonorRow & { code?: string; email?: string; phone?: string; birthDate?: string; lastDonation?: string; createdAt?: string; donationsCount: number; donations: AdminVisit[]; appointments: AdminVisit[] };
export type AdminPlaceRow = { code: string; name: string; city: string; staffCount: number };
export type AdminPlaceDetail = { kind: string; code: string; name: string; city: string; contactEmail?: string; staff: { code: string; fullName: string; cin?: string; email: string; status: string }[]; stock: Stock[]; appointmentsTotal: number; donationsValidated: number; requestsTotal: number };
export const adminDonors = (region?: string) => adm('GET', '/api/v1/admin/donors' + (region ? '?region=' + encodeURIComponent(region) : ''));
export const adminDonorDetail = (id: number) => adm('GET', '/api/v1/admin/donors/' + id);
export const adminPlaces = (kind: 'HOSPITAL' | 'BANK', region?: string) => adm('GET', '/api/v1/admin/places?kind=' + kind + (region ? '&region=' + encodeURIComponent(region) : ''));
export const adminPlaceDetail = (kind: 'HOSPITAL' | 'BANK', code: string) => adm('GET', '/api/v1/admin/places/' + kind + '/' + encodeURIComponent(code));
