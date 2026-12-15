import React, { useEffect, useRef, useState } from 'react';
import { NavLink, Link, Route, Routes, useLocalState } from '@instinct/files';
import { Lang, LANGS, LOCALE, tr, GIVE, RECEIVE } from './i18n';
import { LiveMap } from './LiveMap';
import { BankAppointments } from './BankAppointments';
import { ResetPasswordPage } from './ResetPasswordPage';
import { Field, Notice, type Tone } from './FormUi';
import { Profile } from './Profile';
import { AdminPage } from './AdminPage';
import { Bt, Down, I18n, useFmt, useT } from './AppPresentation';
import { GOVS, FACILITIES } from './regions';
import { MAP_W, MAP_H, TN_PATH, project } from './map';
import { TYPES, CITIES, SLOTS, cityOf, km, Donor, Appt, Req, Stock, Res, Account, Role, Place } from './data';
import { isLive, clearToken, call, getStocks, updateStock, drift, isUrgent, login, accountOf, listHospitals, listBanks, listDonors, listOpenRequests, bookedSlots, OpenReq, resetPassword, teamList, teamInvite, teamRevoke, teamApprove, requestAccount, listInstitutions, staffSignup, myWorkCode, Institution, StaffRow, Granted, createBankRequest, listBankRequests, bankRequestAction, getBankStockOf, BankReq, listDonorBanks, BankNeed, cancelAppointment, moveAppointment, STOCK_CAP } from './api';

const Drop = ({ s = 26 }: { s?: number }) => <svg width={s} height={s} viewBox="0 0 32 32" aria-hidden><path d="M16 2.5C16 2.5 6 13 6 19.5a10 10 0 0020 0C26 13 16 2.5 16 2.5z" fill="#E63946" /><path d="M11 20a5 5 0 004.5 4.8" stroke="#fff" strokeWidth="2" strokeLinecap="round" fill="none" opacity=".85" /></svg>;

function HeroArt() {
    return <svg viewBox="0 0 480 330" aria-hidden>
        <g fill="none" stroke="var(--ink)" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round">
            <path d="M6 168 L196 224" /><path d="M6 216 L176 262" />
            <path d="M474 168 L284 224" /><path d="M474 216 L304 262" />
            <path d="M196 224 q22 -16 44 -4 q22 -12 44 4" /><path d="M176 262 q64 28 128 0" />
            <path d="M206 236 l14 20 M226 232 l12 22 M246 232 l10 22 M266 234 l8 20" strokeWidth="2.5" />
        </g>
        <g fill="var(--surface)" stroke="var(--ink)" strokeWidth="3" strokeLinejoin="round">
            <rect x="52" y="168" width="40" height="54" rx="12" transform="rotate(18 72 195)" /><rect x="388" y="168" width="40" height="54" rx="12" transform="rotate(-18 408 195)" />
        </g>
        <g fill="var(--b3)"><circle cx="64" cy="186" r="2.2" /><circle cx="82" cy="192" r="2.2" /><circle cx="68" cy="206" r="2.2" /><circle cx="86" cy="212" r="2.2" /></g>
        <g className="bl-beat">
            <path className="bl-draw" fill="none" stroke="#E63946" strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" pathLength="900" d="M92 196 C160 204 205 192 240 160 C300 105 350 92 342 56 C336 22 282 20 252 54 C246 62 242 70 240 78 C238 70 234 62 228 54 C198 20 144 22 138 56 C130 92 180 105 240 160 C275 192 320 204 388 196" />
        </g>
    </svg>;
}

function Bag({ ratio, urgent }: { ratio: number; urgent: boolean }) {
    const r = Math.max(0.04, Math.min(1, ratio)); const top = 22 + (1 - r) * 52;
    const id = useRef('c' + Math.random().toString(36).slice(2, 7)).current;
    return <svg className="bl-bag" viewBox="0 0 54 84" aria-hidden>
        <defs><clipPath id={id}><path d="M8 18h38a4 4 0 014 4v46a8 8 0 01-8 8H12a8 8 0 01-8-8V22a4 4 0 014-4z" /></clipPath></defs>
        <rect x="20" y="3" width="14" height="9" rx="3" fill="none" stroke="var(--ink)" strokeWidth="2" />
        <path d="M8 18h38a4 4 0 014 4v46a8 8 0 01-8 8H12a8 8 0 01-8-8V22a4 4 0 014-4z" fill="var(--b3)" stroke="var(--ink)" strokeWidth="2" />
        <g clipPath={`url(#${id})`}><rect className="lv" x="0" width="54" y={top} height={84 - top} fill={urgent ? '#E63946' : '#3A6FF0'} /></g>
        <path d="M40 28h6M40 38h6M40 48h6M40 58h6" stroke="var(--ink)" strokeWidth="1.6" strokeLinecap="round" opacity=".5" />
    </svg>;
}

function Num({ v }: { v: number }) {
    const [n, setN] = useState(0);
    useEffect(() => {
        let raf = 0; const t0 = performance.now(); const from = n;
        const tick = (t: number) => { const k = Math.min(1, (t - t0) / 700); setN(Math.round(from + (v - from) * (1 - Math.pow(1 - k, 3)))); if (k < 1) raf = requestAnimationFrame(tick); };
        raf = requestAnimationFrame(tick); return () => cancelAnimationFrame(raf);
    }, [v]);
    return <>{n}</>;
}

const Auth = React.createContext<{ acct: Account | null; ready: boolean; signIn: (a: Account) => void; signOut: () => void }>({ acct: null, ready: false, signIn: () => { }, signOut: () => { } });
const useAuth = () => React.useContext(Auth);
function Chips({ value, onChange }: { value: string; onChange: (v: string) => void }) {
    return <div className="bl-chips" role="group" dir="ltr">{TYPES.map(t => <button type="button" key={t} aria-pressed={value === t} onClick={() => onChange(t)}>{t}</button>)}</div>;
}

const Ty = ({ t }: { t: string }) => <bdi dir="ltr">{t}</bdi>;
const U = (t: (k: string, v?: any) => string, n: number) => t(n === 1 ? 'h_unit1' : n === 2 ? 'h_unit2' : n >= 11 ? 'h_units11' : 'h_units', { n });
const useFe = () => { const { t } = useT(); return (r: Res | null) => { const o: Record<string, string> = {}; Object.keys(r?.fields || {}).forEach(k => o[k] = t('fe_' + k) === 'fe_' + k ? t('fe_other') : t('fe_' + k)); return o; }; };
/* Couleur du badge de statut d'une demande hôpital -> banque (v6). */
const SCOL: Record<string, string> = { SENT: '#F59E0B', ACCEPTED: '#3A6FF0', REFUSED: '#E63946', DELIVERED: '#28C76F' };

/* ---------- Accueil ---------- */
const Art = {
    donor: <svg viewBox="0 0 120 90" aria-hidden><path d="M60 78C28 58 20 38 34 24c10-9 22-4 26 6 4-10 16-15 26-6 14 14 6 34-26 54z" fill="#E63946" /><path d="M42 30c4-4 10-4 14 0" stroke="#fff" strokeWidth="3" strokeLinecap="round" fill="none" opacity=".7" /><path d="M8 62c14 0 22 6 30 14M112 62c-14 0-22 6-30 14" stroke="var(--ink)" strokeWidth="3" strokeLinecap="round" fill="none" /></svg>,
    hospital: <svg viewBox="0 0 120 90" aria-hidden><rect x="24" y="22" width="72" height="56" rx="6" fill="var(--b3)" stroke="var(--ink)" strokeWidth="3" /><path d="M54 36h12v10h10v12H66v10H54V58H44V46h10z" fill="#E63946" transform="translate(0 -6)" /><rect x="50" y="62" width="20" height="16" rx="3" fill="var(--ink)" /><path d="M10 78h100" stroke="var(--ink)" strokeWidth="3" strokeLinecap="round" /></svg>,
    bank: <svg viewBox="0 0 120 90" aria-hidden><rect x="24" y="14" width="30" height="62" rx="8" fill="var(--b3)" stroke="var(--ink)" strokeWidth="3" /><rect x="24" y="44" width="30" height="32" rx="8" fill="#3A6FF0" /><rect x="66" y="26" width="30" height="50" rx="8" fill="var(--b3)" stroke="var(--ink)" strokeWidth="3" /><rect x="66" y="54" width="30" height="22" rx="8" fill="#E63946" /><path d="M10 82h100" stroke="var(--ink)" strokeWidth="3" strokeLinecap="round" /></svg>,
};

function Checker() {
    const { t } = useT(); const [bt, setBt] = useState('');
    const give = bt ? GIVE[bt] : [], get = bt ? RECEIVE(bt) : [];
    const Pills = ({ list, tone }: { list: string[]; tone: string }) => <div className="bl-pills" dir="ltr">{list.map((x, i) => <span key={x + bt} className={'bl-pill ' + tone} style={{ animationDelay: `${i * 45}ms` }}>{x}</span>)}</div>;
    return <section className="bl-comp" aria-labelledby="comp-h">
        <div><div className="bl-eyebrow">{t('compPick')}</div><h2 className="bl-h2" id="comp-h">{t('compTitle')}</h2><p className="bl-sub" style={{ marginBottom: 18 }}>{t('compSub')}</p><Chips value={bt} onChange={setBt} /></div>
        <div className="bl-comp-out">
            {!bt ? <p className="bl-muted" style={{ margin: 0 }}>{t('compNone')}</p> : <>
                <div className="bl-card bl-res2"><h4>{t('compGive')}</h4><Pills list={give} tone="give" /><p className="bl-small">{give.length} {t('compCount')}{bt === 'O-' ? ' · ' + t('compUniDonor') : ''}</p></div>
                <div className="bl-card bl-res2"><h4>{t('compGet')}</h4><Pills list={get} tone="get" /><p className="bl-small">{get.length} {t('compCount')}{bt === 'AB+' ? ' · ' + t('compUniRecv') : ''}</p></div></>}
        </div>
    </section>;
}

function Home() {
    const { t } = useT(); const [stock, setStock] = useState<Stock[]>([]);
    useEffect(() => { getStocks().then(setStock); }, []);
    const total = stock.reduce((a, s) => a + s.units, 0), urg = stock.filter(isUrgent).length;
    const roles: [string, string, string, string, React.ReactNode, string][] = [['01', t('role1'), t('role1d'), '/donneur', Art.donor, t('role1c')], ['02', t('role2'), t('role2d'), '/hopital', Art.hospital, t('role2c')], ['03', t('role3'), t('role3d'), '/banque', Art.bank, t('role3c')]];
    return <>
        <section className="bl-hero">
            <div>
                <div className="bl-eyebrow">{t('eyebrowHome')}</div>
                <h1 className="bl-h1">{t('heroA')} <em>{t('heroB')}</em></h1>
                <p className="bl-lead">{t('heroLead')}</p>
                <Link className="bl-btn" to="/donneur">{t('ctaDonate')}</Link>{' '}
                <Link className="bl-btn ghost" to="/hopital">{t('ctaRequest')}</Link>
            </div>
            <HeroArt />
        </section>
        <nav className="bl-roles" aria-label={t('chooseSpace')}>
            {roles.map(([n, ti, d, to, art, cta], i) => <Link key={n} className="bl-role" to={to} style={{ animationDelay: `${i * 90}ms` }}><div className="bl-art">{art}</div><span className="n">{n}</span><h3>{ti}</h3><p>{d}</p><span className="bl-cta">{cta} <span className="bl-arrow">→</span></span></Link>)}
        </nav>
        <Checker />
        <div className="bl-strip">
            <div><b><Num v={total} /></b><span>{t('statStock')}</span></div>
            <div><b style={{ color: 'var(--red)' }}><Num v={urg} /></b><span>{t('statUrgent')}</span></div>
            <div><b><Num v={stock.length} /></b><span>{t('statTypes')}</span></div>
            <div><b>{t('stat56')}</b><span>{t('stat56d')}</span></div>
        </div>
        <p className="bl-small" style={{ marginTop: 22, textAlign: 'center' }}><Link className="bl-link" to="/demande">{t('ra_link')}</Link></p>
    </>;
}

/* ---------- Connexion ---------- */
const SPACE: Record<Role, string> = { donor: '/donneur', hospital: '/hopital', bank: '/banque' };
const ROLES: Role[] = ['donor', 'hospital', 'bank'];

function Login({ want }: { want?: Role }) {
    const { t } = useT(); const { acct, signIn, signOut } = useAuth();
    const [role, setRole] = useState<Role>(want || 'donor'); const [code, setCode] = useState(''); const [email, setEmail] = useState(''); const [pwd, setPwd] = useState(''); const [cin, setCin] = useState(''); const [forgot, setForgot] = useState(false); const [tmp, setTmp] = useState<string | null>(null); const [noAcc, setNoAcc] = useState(false);
    const [limited, setLimited] = useState(false); const [bad, setBad] = useState(false); const [pend, setPend] = useState(false); const [errs, setErrs] = useState<Record<string, string>>({}); const [busy, setBusy] = useState(false); const [reg, setReg] = useState(false); const [created, setCreated] = useState<Donor | null>(null);
    if (acct) return <div style={{ maxWidth: 560 }}>
        <div className="bl-eyebrow">{t('lg_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('lg_hi', { name: acct.name })}</h1>
        {want && want !== acct.role ? <p className="bl-sub">{t('lg_wrong')}</p> : <p className="bl-sub">{t('lg_already')}</p>}
        <Link className="bl-btn" to={SPACE[acct.role]}>{t('lg_open')}</Link>{' '}<button className="bl-btn ghost" onClick={signOut}>{t('logout')}</button>
    </div>;
    const codeOptional = isLive && role !== 'donor';
    const submit = async () => {
        const e: Record<string, string> = {}; if (role !== 'donor' && !code.trim() && !codeOptional) e.code = t('fe_code'); if (!email.trim()) e.email = t('fe_email'); if (!pwd) e.pwd = t('fe_pw');
        setErrs(e); setBad(false); setPend(false); setLimited(false); if (Object.keys(e).length) return;
        setBusy(true); const a = await login(role, code, email, pwd, cin); setBusy(false);
        if (a === 'limited') { setLimited(true); return; }
        if (a === 'pending') setPend(true); else if (a) signIn(a); else setBad(true);
    };
    const sendReset = async () => {
        const e: Record<string, string> = {}; if (role !== 'donor' && !code.trim() && !isLive) e.code = t('fe_code'); if (!email.trim()) e.email = t('fe_email');
        setErrs(e); setNoAcc(false); setTmp(null); if (Object.keys(e).length) return;
        setBusy(true); const r = await resetPassword(role, code, email); setBusy(false);
        if (r) setTmp(r); else setNoAcc(true);
    };
    const enterNew = async (d: Donor) => { const a = await accountOf('donor', d.code!); if (a) signIn(a); };
    return <div className="bl-cols">
        <div>
            <div className="bl-eyebrow">{t('lg_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('lg_title')}</h1>
            <p className="bl-sub">{want ? t('lg_need') : t('lg_sub')}</p>
            <div className="bl-tabs" role="tablist">{ROLES.map(r => <button key={r} role="tab" aria-selected={role === r} onClick={() => { setRole(r); setBad(false); setErrs({}); setReg(false); setForgot(false); setTmp(null); setNoAcc(false); }}>{t('lg_r_' + r)}</button>)}</div>
            {!reg ? <div className="bl-card">
                {role !== 'donor' && <Field label={codeOptional ? t('lg_codeOpt') : t('lg_code')} err={errs.code}><input dir="ltr" value={code} onChange={x => setCode(x.target.value)} placeholder={role === 'hospital' ? 'H-2001' : 'B-3001'} autoComplete="off" /></Field>}
                <Field label={t('f_email')} err={errs.email}><input type="email" dir="ltr" value={email} onChange={x => setEmail(x.target.value)} /></Field>
                {isLive && role === 'donor' && !forgot && <Field label={t('lg_cinOpt')} err={errs.cin}><input dir="ltr" inputMode="numeric" maxLength={8} value={cin} onChange={x => setCin(x.target.value.replace(/[^0-9]/g, ''))} placeholder="00000000" autoComplete="off" /></Field>}
                {!forgot && <Field label={t('lg_pw')} err={errs.pwd}><input type="password" dir="ltr" value={pwd} onChange={x => setPwd(x.target.value)} autoComplete="current-password" /></Field>}
                {!forgot ? <button className="bl-btn" disabled={busy} onClick={submit}>{busy ? t('wait') : t('lg_btn')}</button>
                    : <button className="bl-btn" disabled={busy} onClick={sendReset}>{busy ? t('wait') : t(isLive ? 'reset_send' : 'lg_sendNew')}</button>}
                <div style={{ marginTop: 16 }}>{limited && !forgot && <Notice tone="bad" title={t('reset_limited')} />}{pend && !forgot && <Notice tone="bad" title={t('lg_pendTitle')}>{t('lg_pendText')}</Notice>}{bad && !forgot && <Notice tone="bad" title={t('lg_bad')}>{t('lg_badText')}</Notice>}
                    {forgot && noAcc && <Notice tone="bad" title={t('lg_bad')}>{t(isLive ? 'reset_unavailable' : 'lg_badText2')}</Notice>}
                    {forgot && tmp && <Notice tone="ok" title={t(isLive ? 'reset_requested' : 'lg_sent')}>{isLive ? t('lg_sentText2') : <>{t('lg_sentText')} <b dir="ltr">{tmp}</b></>}</Notice>}</div>
                <p className="bl-small" style={{ marginTop: 14 }}><button className="bl-link" onClick={() => { setForgot(!forgot); setTmp(null); setNoAcc(false); setBad(false); setErrs({}); }}>{forgot ? t('lg_back') : t('lg_forgot')}</button></p>
                {role === 'donor' ? <p className="bl-small" style={{ marginTop: 14 }}><button className="bl-link" onClick={() => setReg(true)}>{t('lg_first')}</button></p> : <><p className="bl-small" style={{ marginTop: 14 }}><button className="bl-link" onClick={() => setReg(true)}>{t(role === 'hospital' ? 'lg_docLink' : 'lg_mgrLink')}</button></p>
                <p className="bl-small" style={{ marginTop: 6 }}><Link className="bl-link" to="/demande">{t('ra_link')}</Link></p></>}
            </div> : <div>
                {role === 'donor' ? <DonorForm onCreated={setCreated} /> : <StaffSignupPage embed={role} />}
                {created && <p style={{ marginTop: 14 }}><button className="bl-btn" onClick={() => enterNew(created)}>{t('lg_enter')}</button></p>}
                <p className="bl-small" style={{ marginTop: 14 }}><button className="bl-link" onClick={() => { setReg(false); setCreated(null); }}>{t('lg_have')}</button></p>
            </div>}
        </div>
    </div>;
}

function Guard({ role, children }: { role: Role; children: React.ReactNode }) {
    const { acct, ready, signOut } = useAuth(); const { t } = useT();
    if (!ready) return <p className="bl-muted">{t('loading')}</p>;
    if (!acct) return <Login want={role} />;
    if (acct.role !== role) return <div style={{ maxWidth: 560 }}><h1 className="bl-h2 bl-title">{t('lg_wrongTitle')}</h1><p className="bl-sub">{t('lg_wrong')}</p><Link className="bl-btn" to={SPACE[acct.role]}>{t('lg_open')}</Link>{' '}<button className="bl-btn ghost" onClick={signOut}>{t('logout')}</button></div>;
    return <>{children}</>;
}

/* ---------- Donneur ---------- */
const empty = { fullName: '', email: '', phone: '', bloodType: '', city: '', lastDonation: '', password: '', password2: '', cin: '', birthDate: '' };
function DonorForm({ onCreated }: { onCreated?: (d: Donor) => void }) {
    const { t } = useT(); const fe = useFe();
    const [f, setF] = useState({ ...empty });
    const [res, setRes] = useState<Res | null>(null); const [busy, setBusy] = useState(false);
    const set = (k: string, v: string) => setF((o: any) => ({ ...o, [k]: v }));
    const submit = async () => {
        if (f.password !== f.password2) { setRes({ status: 400, fields: { password2: 'x' } } as any); return; }
        setBusy(true);
        const r = await call('POST', '/api/v1/donors', { password: f.password, fullName: f.fullName, email: f.email, phone: f.phone || undefined, bloodType: f.bloodType, city: f.city, lastDonation: f.lastDonation || undefined, cin: f.cin || undefined, birthDate: f.birthDate || undefined });
        setRes(r); setBusy(false);
        if (r.status === 201) { setF({ ...empty }); onCreated?.(r.body); }
    };
    const e = fe(res);
    return <div className="bl-card">
        <Field label={t('f_name')} err={e.fullName}><input value={f.fullName} maxLength={100} onChange={x => set('fullName', x.target.value)} placeholder={t('f_namePh')} /></Field>
        <div className="bl-row2">
            <Field label={t('f_email')} err={e.email}><input type="email" dir="ltr" value={f.email} onChange={x => set('email', x.target.value)} /></Field>
            <Field label={t('f_phone')} err={e.phone}><input dir="ltr" value={f.phone} onChange={x => set('phone', x.target.value)} placeholder="+216 …" /></Field>
        </div>
        <div className="bl-row2">
            <Field label={t('f_cin')} err={e.cin}><input dir="ltr" inputMode="numeric" maxLength={8} value={f.cin} onChange={x => set('cin', x.target.value.replace(/[^0-9]/g, ''))} placeholder="00000000" /></Field>
            <Field label={t('f_birth')} err={e.birthDate}><input type="date" value={f.birthDate} onChange={x => set('birthDate', x.target.value)} /></Field>
        </div>
        <Field label={t('f_blood')} err={e.bloodType}><Chips value={f.bloodType} onChange={v => set('bloodType', v)} /></Field>
        <Field label={t('f_city')} err={e.city}><select value={f.city} onChange={x => set('city', x.target.value)}><option value="">{t('f_cityPick')}</option>{CITIES.map(c => <option key={c.n} value={c.n}>{t('c_' + c.n)}</option>)}</select></Field>
        <div className="bl-row2">
            <Field label={t('f_pwNew')} err={e.password}><input type="password" autoComplete="new-password" dir="ltr" value={f.password} onChange={x => set('password', x.target.value)} /><small className="bl-muted">{t('f_pwHint')}</small></Field>
            <Field label={t('f_pw2')} err={e.password2}><input type="password" autoComplete="new-password" dir="ltr" value={f.password2} onChange={x => set('password2', x.target.value)} /></Field>
        </div>
        <Field label={t('f_last')} err={e.lastDonation}><input type="date" value={f.lastDonation} onChange={x => set('lastDonation', x.target.value)} /></Field>
        <button className="bl-btn" disabled={busy} onClick={submit}>{busy ? t('wait') : t('f_create')}</button>
        <div style={{ marginTop: 16 }}>
            {res?.status === 201 && <Notice tone="ok" title={t('ok_created')}>{t('ok_created_d', { id: res.body.id })}</Notice>}
            {res?.status === 409 && <Notice tone="bad" title={t('e_dupTitle')}>{t('e_dupText')}</Notice>}
            {res?.status === 400 && <Notice tone="bad" title={t('e_fix')}>{t('e_fixText')}</Notice>}
            {res?.status === 0 && <Down />}
        </div>
    </div>;
}

type Loc = { lat: number; lon: number; gps: boolean };

const pad = (n: number) => String(n).padStart(2, '0');
const dayKey = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const next14 = () => Array.from({ length: 14 }, (_, i) => { const x = new Date(); x.setDate(x.getDate() + i + 1); return x; });

/* Banques triées par distance, avec l'état du stock pour le groupe du donneur. */
type BankRow = { b: BankNeed; d: number; mine?: { units: number; urgent: boolean }; needs: string[]; full: boolean };
const bankRows = (banks: BankNeed[], bt: string, can: string[], loc: Loc): BankRow[] =>
    banks.map(b => {
        const mine = b.stock.find(s => s.bloodType === bt);
        return { b, d: km(loc, cityOf(b.city)!), mine, needs: b.stock.filter(s => s.urgent && can.includes(s.bloodType)).map(s => s.bloodType), full: !!mine && mine.units >= STOCK_CAP };
    }).sort((x, y) => x.d - y.d);

/* Étapes 2 et 3 : choix du créneau, puis confirmation. Étape 1 = la banque. */
function Book({ acct, loc, pre, goRdv }: { acct: Account; loc: Loc; pre: string; goRdv: () => void }) {
    const { t, lang } = useT(); const fd = useFmt(); const id = acct.donorId!;
    const [d, setD] = useState<Donor | null>(null); const [bt, setBt] = useState('');
    const [banks, setBanks] = useState<BankNeed[] | null>(null); const [bank, setBank] = useState(pre || '');
    const [step, setStep] = useState(pre ? 2 : 1);
    const days = next14();
    const [day, setDay] = useState(dayKey(days[0])); const [slot, setSlot] = useState(''); const [taken, setTaken] = useState<{ at: string; mine: boolean }[]>([]);
    const [res, setRes] = useState<Res | null>(null); const [pick, setPick] = useState(false); const [busy, setBusy] = useState(false); const [done, setDone] = useState<Appt | null>(null);
    useEffect(() => { call('GET', `/api/v1/donors/${id}`).then(r => { if (r.status === 200) { setD(r.body); setBt(r.body.bloodType); } }); listDonorBanks().then(setBanks); }, [id]);
    useEffect(() => { bank ? bookedSlots(bank, id).then(setTaken) : setTaken([]); setSlot(''); }, [bank]);
    const can = bt ? GIVE[bt] : [];
    const rows = banks ? bankRows(banks, bt, can, loc) : [];
    const next = d?.lastDonation ? new Date(new Date(d.lastDonation).getTime() + 56 * 864e5).toISOString() : '';
    const state = (h: string) => taken.find(x => x.at === `${day}T${h}`);
    const dl = (x: Date) => x.toLocaleDateString(LOCALE[lang], { weekday: 'short', day: 'numeric', month: 'short' });
    const book = async () => {
        if (!slot) { setPick(true); setRes(null); return; } setPick(false); setBusy(true);
        const r = await call('POST', `/api/v1/donors/${id}/appointments`, { bankName: bank, scheduledAt: `${day}T${slot}` }); setBusy(false); setRes(r);
        if (r.status === 201) { setDone(r.body); setStep(3); }
    };
    const full422 = res?.status === 422 && String(res.note || '').toLowerCase().includes('stock sufficient');
    return <div>
        <div className="bl-stepbar" aria-hidden><span className={step === 1 ? 'on' : 'done'}>{t('b_step1')}</span><span className={step === 2 ? 'on' : step > 2 ? 'done' : ''}>{t('b_step2')}</span><span className={step === 3 ? 'on' : ''}>{t('b_step3')}</span></div>
        {step === 1 && <div>
            <p className="bl-small" style={{ marginBottom: 14 }}>{t('b_pickBank')}</p>
            {banks === null || !bt ? <p className="bl-muted">{t('loading')}</p> : rows.length === 0 ? <p className="bl-muted">{t('nb_none')}</p> :
                <ul className="bl-hist bl-near">{rows.map(({ b, d: dist, mine, needs, full }) => <li key={b.code}>
                    <span className="bl-kind bank" aria-hidden /><span style={{ flex: 1 }}><b>{b.name}</b>{needs.length > 0 && <> {' '}<span className="bl-urgent-tag">{t('urgentTag')}</span></>}<br />
                        <span className="bl-muted">{t('c_' + b.city)} · {t('n_away', { n: Math.max(1, Math.round(dist)) })}</span>
                        {needs.length > 0 && <><br /><span className="bl-small">{t('nb_need', { types: needs.join(' ') })}</span></>}
                        {full && <><br /><span className="bl-fullbadge">{t('nb_full')}</span></>}
                        {!full && mine && <><br /><span className="bl-small">{t('nb_mine', { type: bt, n: mine.units })}</span></>}</span>
                    <button className="bl-btn sm" disabled={full} onClick={() => { setBank(b.name); setStep(2); setRes(null); }}>{t('nb_pick')}</button>
                </li>)}</ul>}
        </div>}
        {step === 2 && <div className="bl-card" style={{ maxWidth: 560 }}>
            <p style={{ margin: '0 0 14px' }}><b>{bank}</b> <button className="bl-link" onClick={() => { setStep(1); setRes(null); }}>{t('b_change')}</button></p>
            {d?.lastDonation && <p className="bl-small" style={{ margin: '0 0 14px' }}>{t('b_last', { d: fd(d.lastDonation), n: fd(next) })}</p>}
            <div className="bl-f"><span>{t('b_day')}</span>
                <div className="bl-days" role="group">{days.map(x => <button type="button" key={dayKey(x)} aria-pressed={day === dayKey(x)} onClick={() => { setDay(dayKey(x)); setSlot(''); setPick(false); }}>{dl(x)}</button>)}</div></div>
            <div className="bl-f"><span>{t('b_time')}</span>
                <div className="bl-slots" role="group" dir="ltr">{SLOTS.map(h => { const st = state(h); return <button type="button" key={h} className={st ? 'taken' : ''} disabled={!!st} aria-pressed={slot === h} onClick={() => { setSlot(h); setPick(false); }}>
                    <b>{h}</b><small>{st ? (st.mine ? t('b_mineSlot') : t('b_taken')) : ''}</small></button>; })}</div></div>
            <button className="bl-btn" disabled={busy} onClick={book}>{busy ? t('wait') : t('b_btn')}</button>
            <div style={{ marginTop: 16 }}>
                {pick && <Notice tone="wait" title={t('b_pickSlot')} />}
                {full422 && <Notice tone="wait" title={t('b_full')}>{t('b_fullText')}</Notice>}
                {res?.status === 409 && <Notice tone="wait" title={t('b_takenErr')} />}
                {res?.status === 422 && !full422 && <Notice tone="wait" title={t('b_early')}>{t('b_earlyText', { n: fd(next) })}</Notice>}
                {res?.status === 400 && <Notice tone="bad" title={t('b_missing')}>{t('e_fixText')}</Notice>}
                {res?.status === 404 && <Notice tone="bad" title={t('b_nodonor')} />}
                {res?.status === 0 && <Down />}
            </div>
        </div>}
        {step === 3 && done && <div className="bl-card" style={{ maxWidth: 560, textAlign: 'center' }}>
            <div style={{ display: 'flex', justifyContent: 'center', marginBottom: 8 }}><Drop s={44} /></div>
            <h3 style={{ margin: '0 0 8px' }}>{t('b_ok')}</h3>
            <p className="bl-sub" style={{ marginBottom: 20 }}>{t('b_confirmText', { day: fd(done.scheduledAt), time: done.scheduledAt.slice(11, 16), bank: done.bankName })}</p>
            <button className="bl-btn" onClick={goRdv}>{t('b_seeRdv')}</button>{' '}
            <button className="bl-btn ghost" onClick={() => { setDone(null); setRes(null); setSlot(''); setBank(''); setStep(1); }}>{t('b_another')}</button>
        </div>}
    </div>;
}

/* Mes rendez-vous : voir, déplacer, annuler. En dessous, l'historique. */
function MyAppointments({ acct }: { acct: Account }) {
    const { t, lang } = useT(); const fd = useFmt(); const id = acct.donorId!;
    const [list, setList] = useState<Appt[] | null>(null); const [msg, setMsg] = useState<[Tone, string] | null>(null);
    const [ask, setAsk] = useState(0); const [edit, setEdit] = useState(0); const [busy, setBusy] = useState(false);
    const days = next14();
    const [eday, setEday] = useState(dayKey(days[0])); const [eslot, setEslot] = useState(''); const [taken, setTaken] = useState<{ at: string; mine: boolean }[]>([]);
    const [err, setErr] = useState<'' | 'taken' | 'early' | 'full' | 'down'>('');
    const load = () => call('GET', `/api/v1/donors/${id}/appointments`).then(r => { if (r.status === 200) setList(r.body); });
    useEffect(() => { load(); }, [id]);
    const now = dayKey(new Date()) + 'T' + pad(new Date().getHours()) + ':' + pad(new Date().getMinutes());
    const up = (list || []).filter(a => a.status === 'BOOKED' && a.scheduledAt >= now).sort((a, b) => a.scheduledAt.localeCompare(b.scheduledAt));
    const past = (list || []).filter(a => !(a.status === 'BOOKED' && a.scheduledAt >= now)).sort((a, b) => b.scheduledAt.localeCompare(a.scheduledAt));
    const dl = (x: Date) => x.toLocaleDateString(LOCALE[lang], { weekday: 'short', day: 'numeric', month: 'short' });
    const startEdit = (a: Appt) => { setEdit(a.id); setAsk(0); setErr(''); const k = a.scheduledAt.slice(0, 10); setEday(k >= dayKey(days[0]) ? k : dayKey(days[0])); setEslot(''); bookedSlots(a.bankName, id).then(setTaken); };
    const cancel = async (a: Appt) => { setBusy(true); const r = await cancelAppointment(id, a.id); setBusy(false); setAsk(0); if (r.status === 200) { setMsg(['ok', t('r_cancelledOk')]); load(); } else setMsg(['bad', t('e_srvTitle')]); };
    const save = async (a: Appt) => {
        if (!eslot) { setErr('taken'); return; } setBusy(true); setErr('');
        const r = await moveAppointment(id, a.id, a.bankName, `${eday}T${eslot}`); setBusy(false);
        if (r.status === 200) { setEdit(0); setMsg(['ok', t('r_movedOk')]); load(); }
        else if (r.status === 409) setErr('taken');
        else if (r.status === 422) setErr(String(r.note || '').toLowerCase().includes('stock sufficient') ? 'full' : 'early');
        else if (r.status === 0) setErr('down'); else setErr('taken');
    };
    if (list === null) return <p className="bl-muted">{t('loading')}</p>;
    return <div style={{ maxWidth: 640 }}>
        <h3 style={{ margin: '0 0 8px' }}>{t('r_upcoming')}</h3>
        {msg && <div style={{ marginBottom: 14 }}><Notice tone={msg[0]} title={msg[1]} /></div>}
        {up.length === 0 ? <p className="bl-muted">{t('r_noneUp')}</p> : <ul className="bl-hist">{up.map(a => <li key={a.id} style={{ flexWrap: 'wrap' }}>
            <span className="bl-bt bl-ok">{t('b_booked')}</span>
            <span style={{ flex: 1, minWidth: 180 }}><b>{a.bankName}</b><br /><span className="bl-muted" dir="ltr">{fd(a.scheduledAt, false)} · {a.scheduledAt.slice(11, 16)}</span></span>
            {edit !== a.id && ask !== a.id && <span style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <button className="bl-btn ghost sm" disabled={busy} onClick={() => startEdit(a)}>{t('r_modify')}</button>
                <button className="bl-btn ghost sm" disabled={busy} onClick={() => { setAsk(a.id); setEdit(0); }}>{t('r_cancel')}</button></span>}
            {ask === a.id && <span style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}><span className="bl-small">{t('r_askCancel')}</span>
                <button className="bl-btn red sm" disabled={busy} onClick={() => cancel(a)}>{t('r_yes')}</button>
                <button className="bl-btn ghost sm" disabled={busy} onClick={() => setAsk(0)}>{t('r_no')}</button></span>}
            {edit === a.id && <div style={{ flexBasis: '100%', marginTop: 12 }}>
                <p className="bl-small" style={{ margin: '0 0 10px' }}>{t('r_newSlot', { bank: a.bankName })}</p>
                <div className="bl-days" role="group">{days.map(x => <button type="button" key={dayKey(x)} aria-pressed={eday === dayKey(x)} onClick={() => { setEday(dayKey(x)); setEslot(''); setErr(''); }}>{dl(x)}</button>)}</div>
                <div className="bl-slots" role="group" dir="ltr" style={{ marginTop: 10 }}>{SLOTS.map(h => { const st = taken.find(y => y.at === `${eday}T${h}`); const isCur = `${eday}T${h}` === a.scheduledAt; return <button type="button" key={h} className={st && !isCur ? 'taken' : ''} disabled={(!!st && !isCur) || isCur} aria-pressed={eslot === h} onClick={() => { setEslot(h); setErr(''); }}>
                    <b>{h}</b><small>{isCur ? t('b_mineSlot') : st ? (st.mine ? t('b_mineSlot') : t('b_taken')) : ''}</small></button>; })}</div>
                <div style={{ marginTop: 12, display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                    <button className="bl-btn sm" disabled={busy || !eslot} onClick={() => save(a)}>{busy ? t('wait') : t('r_save')}</button>
                    <button className="bl-btn ghost sm" disabled={busy} onClick={() => { setEdit(0); setErr(''); }}>{t('r_close')}</button></div>
                <div style={{ marginTop: 10 }}>
                    {err === 'taken' && <Notice tone="wait" title={t('b_takenErr')} />}
                    {err === 'early' && <Notice tone="wait" title={t('b_early')} />}
                    {err === 'full' && <Notice tone="wait" title={t('b_full')}>{t('b_fullText')}</Notice>}
                    {err === 'down' && <Down />}
                </div>
            </div>}
        </li>)}</ul>}
        <h3 style={{ margin: '26px 0 8px' }}>{t('r_history')}</h3>
        {past.length === 0 ? <p className="bl-muted">{t('b_none')}</p> : <ul className="bl-hist">{past.map(a => <li key={a.id}>
            <span className={'bl-bt' + (a.status === 'BOOKED' ? '' : '')}>{a.status === 'BOOKED' ? t('r_past') : t('b_cancelled')}</span>
            <span style={{ flex: 1 }}><b>{a.bankName}</b><br /><span className="bl-muted" dir="ltr">{fd(a.scheduledAt, false)} · {a.scheduledAt.slice(11, 16)}</span></span></li>)}</ul>}
    </div>;
}

type MapPt = { key: string; kind: 'hospital' | 'bank'; name: string; city: string; d: number; note: string };
function NearMap(p: { loc: Loc; pts: MapPt[]; sel: string; onSel: (k: string) => void }) {
    const { t } = useT(); const [fail, setFail] = useState(false);
    return fail ? <NearMapSvg {...p} /> : <LiveMap loc={p.loc} pts={p.pts} sel={p.sel} onSel={p.onSel} label={t('m_title')} onFail={() => setFail(true)} />;
}
function NearMapSvg({ loc, pts, sel, onSel }: { loc: Loc; pts: MapPt[]; sel: string; onSel: (k: string) => void }) {
    const { t } = useT(); const me = project(loc.lat, loc.lon);
    const place = (p: MapPt, i: number) => { const c = cityOf(p.city)!; const b = project(c.lat, c.lon); const n = pts.filter(q => q.city === p.city); const k = n.indexOf(p); const a = (k / Math.max(1, n.length)) * 2 * Math.PI; const r = n.length > 1 ? 24 : 0; return { x: b.x + Math.cos(a) * r, y: b.y + Math.sin(a) * r }; };
    return <svg className="bl-mapsvg" viewBox={`0 0 ${MAP_W} ${MAP_H}`} role="img" aria-label={t('m_title')}>
        <path d={TN_PATH} className="bl-land" />
        {CITIES.map(c => { const p = project(c.lat, c.lon); return <text key={c.n} x={p.x + 8} y={p.y + 4} className="bl-cityname">{t('c_' + c.n)}</text>; })}
        {pts.map((p, i) => { const q = place(p, i); const on = sel === p.key; return <g key={p.key} className={'bl-pt ' + p.kind + (on ? ' on' : '')} role="button" tabIndex={0} aria-label={p.name} data-key={p.key}
            onClick={() => onSel(p.key)} onKeyDown={e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onSel(p.key); } }}>
            <circle cx={q.x} cy={q.y} r={on ? 18 : 15} />{p.kind === 'hospital' ? <path d={`M${q.x - 6.5} ${q.y}H${q.x + 6.5}M${q.x} ${q.y - 6.5}V${q.y + 6.5}`} /> : <rect x={q.x - 6} y={q.y - 6} width="12" height="12" rx="1.5" />}</g>; })}
        <g className="bl-me"><circle cx={me.x} cy={me.y} r="22" className="halo" /><circle cx={me.x} cy={me.y} r="9" /></g>
    </svg>;
}

function Near({ acct, loc, setLoc, go }: { acct: Account; loc: Loc; setLoc: (l: Loc) => void; go: (bank?: string) => void }) {
    const { t } = useT(); const [reqs, setReqs] = useState<OpenReq[] | null>(null); const [gmsg, setGmsg] = useState<[Tone, string] | null>(null);
    const [bt, setBt] = useState(''); const [banks, setBanks] = useState<BankNeed[] | null>(null); const [sel, setSel] = useState('');
    const home = cityOf(acct.city)!;
    const region = (() => { let b = home, bd = Infinity; for (const c of CITIES) { const d = km(loc, c); if (d < bd) { bd = d; b = c; } } return bd <= 120 ? b : home; })();
    useEffect(() => { listOpenRequests().then(setReqs); listDonorBanks().then(setBanks); call('GET', `/api/v1/donors/${acct.donorId}`).then(r => r.status === 200 && setBt(r.body.bloodType)); }, []);
    const gps = () => {
        if (!navigator.geolocation) { setGmsg(['wait', t('n_gpsFail', { city: t('c_' + acct.city) })]); return; }
        try {
            navigator.geolocation.getCurrentPosition(p => { const q = { lat: p.coords.latitude, lon: p.coords.longitude }; if (Math.min(...CITIES.map(c => km(q, c))) > 120) { setLoc({ lat: home.lat, lon: home.lon, gps: false }); setGmsg(['wait', t('n_gpsFail', { city: t('c_' + acct.city) })]); return; } setLoc({ ...q, gps: true }); setGmsg(['ok', t('n_gpsOk')]); },
                () => { setLoc({ lat: home.lat, lon: home.lon, gps: false }); setGmsg(['wait', t('n_gpsFail', { city: t('c_' + acct.city) })]); }, { timeout: 8000, maximumAge: 60000 });
        } catch (_) { setGmsg(['wait', t('n_gpsFail', { city: t('c_' + acct.city) })]); }
    };
    useEffect(() => { if (!loc.gps) gps(); }, []);
    const can = bt ? GIVE[bt] : [];
    const rows = banks ? bankRows(banks, bt, can, loc) : [];
    const urgentTypes = TYPES.filter(ty => can.includes(ty) && rows.some(r => r.b.stock.some(s => s.bloodType === ty && s.urgent)));
    const hrows = (reqs || []).filter(r => can.includes(r.bloodType) && r.city === region.n).map(r => ({ r, d: km(loc, cityOf(r.city)!) })).sort((a, b) => a.d - b.d);
    const pts: MapPt[] = [
        ...hrows.map(({ r, d }) => ({ key: 'h' + r.id, kind: 'hospital' as const, name: r.hospitalName, city: r.city, d, note: `${r.bloodType} · ${U(t, r.units)}` })),
        ...rows.map(({ b, d, needs, mine }) => ({ key: 'b' + b.code, kind: 'bank' as const, name: b.name, city: b.city, d, note: needs.length ? t('nb_need', { types: needs.join(' ') }) : mine ? t('nb_mine', { type: bt, n: mine.units }) : t('nb_ok') })),
    ];
    const cur = pts.find(p => p.key === sel);
    const ready = reqs !== null && banks !== null && !!bt;
    return <div>
        {ready && urgentTypes.length > 0 && <div className="bl-banner" role="alert"><b>{t('urg_banner', { types: urgentTypes.join('  ') })}</b><span>{t('urg_bannerSub')}</span></div>}
        <p className="bl-small" style={{ marginBottom: 14 }}>{bt ? t('n_intro4', { type: bt }) : t('n_intro')}</p>
        <div className="bl-locbar">
            <span className="bl-small">{t('n_from', { where: loc.gps ? t('n_fromGps') : t('n_fromCity', { city: t('c_' + acct.city) }) })}</span>
            <span className="bl-small"><b>{t('n_region', { city: t('c_' + region.n) })}</b></span>
            <button className="bl-btn ghost sm" onClick={gps}>{t('n_gps')}</button>
            {loc.gps && <button className="bl-btn ghost sm" onClick={() => { setLoc({ lat: home.lat, lon: home.lon, gps: false }); setGmsg(null); }}>{t('n_useCity')}</button>}
        </div>
        {gmsg && <div style={{ marginBottom: 14 }}><Notice tone={gmsg[0]} title={gmsg[1]} /></div>}
        {!ready ? <p className="bl-muted">{t('loading')}</p> : <div className="bl-mapcols">
            <div className="bl-map"><NearMap loc={loc} pts={pts} sel={sel} onSel={setSel} />
                <div className="bl-legend"><span><i className="me" />{t('m_you')}</span><span><i className="hospital" />{t('m_hosp')}</span><span><i className="bank" />{t('m_bank')}</span></div></div>
            <div>
                <div className="bl-mapinfo" aria-live="polite">{cur ? <><b>{cur.name}</b><br /><span className="bl-muted">{t('c_' + cur.city)} · {t('n_away', { n: Math.max(1, Math.round(cur.d)) })}</span><br /><span>{cur.note}</span>
                    {cur.kind === 'bank' && <div style={{ marginTop: 10 }}><button className="bl-btn sm" onClick={() => go(cur.name)}>{t('n_book')}</button></div>}</> : <span className="bl-muted">{t('m_pick')}</span>}</div>
                {rows.length === 0 && pts.length === 0 ? <Notice tone="ok" title={t('nb_none')} /> :
                    <ul className="bl-hist bl-near">{rows.map(({ b, d, needs, mine, full }) => <li key={b.code} className={sel === 'b' + b.code ? 'sel' : ''} onClick={() => setSel('b' + b.code)}>
                        <span className="bl-kind bank" aria-hidden /><span style={{ flex: 1 }}><b>{b.name}</b>{needs.length > 0 && <>{' '}<span className="bl-urgent-tag">{t('urgentTag')}</span></>}<br />
                            <span className="bl-muted">{t('m_bankShort')} · {t('c_' + b.city)} · {t('n_away', { n: Math.max(1, Math.round(d)) })}</span>
                            {needs.length > 0 && <><br /><span className="bl-small">{t('nb_need', { types: needs.join(' ') })}</span></>}
                            {full ? <><br /><span className="bl-fullbadge">{t('nb_full')}</span></> : mine && <><br /><span className="bl-small">{t('nb_mine', { type: bt, n: mine.units })}</span></>}</span>
                        <button className="bl-btn sm" disabled={full} onClick={e => { e.stopPropagation(); go(b.name); }}>{t('n_book')}</button>
                    </li>)}
                    {hrows.map(({ r, d }) => <li key={'h' + r.id} className={sel === 'h' + r.id ? 'sel' : ''} onClick={() => setSel('h' + r.id)}>
                        <span className="bl-kind hospital" aria-hidden /><span style={{ flex: 1 }}><b>{r.hospitalName}</b>{' '}<span className="bl-urgent-tag">{t('urgentTag')}</span><br />
                            <span className="bl-muted">{t('m_hospShort')} · {t('c_' + r.city)} · {t('n_away', { n: Math.max(1, Math.round(d)) })}</span><br />
                            <span className="bl-small">{r.bloodType} · {U(t, r.units)}</span></span>
                    </li>)}</ul>}
            </div></div>}
    </div>;
}

function Donneur() {
    const { t } = useT(); const { acct, signIn, signOut } = useAuth(); const a = acct!; const [tab, setTab] = useState('near'); const [pre, setPre] = useState('');
    const home = cityOf(a.city)!; const [loc, setLoc] = useState<Loc>({ lat: home.lat, lon: home.lon, gps: false });
    const tabs: [string, string][] = [['near', t('d_tabNear')], ['book', t('d_tabBook')], ['rdv', t('b_mine')], ['me', t('d_tabMe')]];
    return <>
        <div className="bl-eyebrow">{t('d_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('lg_hi', { name: a.name })}</h1>
        <p className="bl-sub">{t('d_sub2')}</p>
        <div className="bl-tabs" role="tablist">{tabs.map(([k, l]) => <button key={k} role="tab" aria-selected={tab === k} onClick={() => setTab(k)}>{l}</button>)}</div>
        {tab === 'near' && <Near acct={a} loc={loc} setLoc={setLoc} go={b => { setPre(b || ''); setTab('book'); }} />}
        {tab === 'book' && <Book key={pre} acct={a} loc={loc} pre={pre} goRdv={() => setTab('rdv')} />}
        {tab === 'rdv' && <MyAppointments acct={a} />}
        {tab === 'me' && <Profile acct={a} t={t} signIn={signIn} signOut={signOut} />}
    </>;
}

/* ---------- Annuaire (lecture seule) ---------- */
function Directory({ acct }: { acct: Account }) {
    const { t } = useT(); const fd = useFmt(); const hosp_ = true;
    const [donors, setDonors] = useState<Donor[]>([]); const [hosp, setHosp] = useState<Place[]>([]); const [banks, setBanks] = useState<Place[]>([]); const [region, setRegion] = useState(acct.city);
    useEffect(() => { listDonors().then(x => setDonors(hosp_ ? x.filter(d => d.city === acct.city) : x)); }, []);
    useEffect(() => { listHospitals(region).then(setHosp); listBanks(region).then(setBanks); }, [region]);
    return <div>
        <p className="bl-small" style={{ marginBottom: 14 }}>{t('dir_intro')}<> {t('dir_scope4', { city: t('c_' + acct.city) })}</></p>
        <h3 style={{ margin: '0 0 8px' }}>{t('dir_donors')} <span className="bl-muted" style={{ fontSize: 14 }}>({donors.length})</span></h3>
        <table className="bl-tbl"><thead><tr><th>{t('th_donor')}</th><th>{t('th_blood')}</th><th>{t('f_city')}</th><th className="hide">{t('th_last')}</th></tr></thead>
            <tbody>{donors.map(d => <tr key={d.id}><td><b>{d.fullName}</b></td><td><Bt t={d.bloodType} /></td><td>{t('c_' + d.city)}</td><td className="hide">{d.lastDonation ? fd(d.lastDonation, false) : t('neverDonated')}</td></tr>)}</tbody></table>
        <div style={{ marginTop: 26, maxWidth: 360 }}><Field label={t('dir_region')}><select value={region} onChange={x => setRegion(x.target.value)}>{GOVS.map(g => <option key={g.n} value={g.n}>{t('c_' + g.n)}</option>)}</select></Field></div>
        <div className="bl-cols" style={{ marginTop: 6 }}>
            {<div><h3 style={{ margin: '0 0 8px' }}>{t('dir_hospitals')}</h3>{hosp.length === 0 && <p className="bl-muted">{t('dir_none')}</p>}<ul className="bl-hist bl-dirhosp">{hosp.map(h => <li key={h.code}><span style={{ flex: 1 }}><b>{h.name}</b></span><span className="bl-muted">{t('c_' + h.city)}</span></li>)}</ul></div>}
            <div><h3 style={{ margin: '0 0 8px' }}>{t('dir_banks')}</h3>{banks.length === 0 && <p className="bl-muted">{t('dir_none')}</p>}<ul className="bl-hist bl-dirbank">{banks.map(h => <li key={h.code}><span style={{ flex: 1 }}><b>{h.name}</b></span><span className="bl-muted">{t('c_' + h.city)}</span></li>)}</ul></div>
        </div>
    </div>;
}

/* ---------- Hôpital ---------- */
/* Hôpital : demande adressée à une banque de sang précise (v6). */
function Hopital() {
    const { t } = useT(); const { acct, signIn, signOut } = useAuth(); const a = acct!; const mgr = useIsManager(); const [tab, setTab] = useState('req');
    const [bt, setBt] = useState(''); const [units, setUnits] = useState(4); const [busy, setBusy] = useState(false);
    const [banks, setBanks] = useState<Place[]>([]); const [bankCode, setBankCode] = useState(''); const [bstock, setBstock] = useState<Stock[]>([]);
    const [reqs, setReqs] = useState<BankReq[]>([]); const [out, setOut] = useState<'' | 'ok' | 'bad' | 'down'>(''); const [sentTo, setSentTo] = useState('');
    const refresh = () => listBankRequests().then(r => setReqs(r.status === 200 && Array.isArray(r.body) ? r.body : []));
    useEffect(() => { listBanks().then(setBanks); refresh(); }, []);
    useEffect(() => { setBstock([]); if (bankCode) getBankStockOf(bankCode).then(r => { if (r.status === 200 && Array.isArray(r.body)) setBstock(r.body.map((s: any) => ({ bloodType: s.bloodType, units: s.units, threshold: s.threshold }))); }); }, [bankCode]);
    const send = async () => {
        setOut(''); setBusy(true); const r = await createBankRequest(bankCode, bt, units); setBusy(false);
        if (r.status === 201) { setOut('ok'); setSentTo(r.body.bankName); refresh(); }
        else setOut(r.status === 0 ? 'down' : 'bad');
    };
    return <>
        <div className="bl-eyebrow">{t('h_eyebrow')}</div><h1 className="bl-h2 bl-title">{a.name}</h1>
        <p className="bl-sub">{t('h_for', { email: a.email })}</p>
        <div className="bl-tabs" role="tablist">{[['req', t('h_tabReq')], ['dir', t('h_tabDir')], ...(mgr ? [['team', t('tm_tab')]] : []), ['me', t('d_tabMe')]].map(([k, l]) => <button key={k} role="tab" aria-selected={tab === k} onClick={() => setTab(k)}>{l}</button>)}</div>
        {tab === 'me' ? <Profile acct={a} t={t} signIn={signIn} signOut={signOut} /> : tab === 'dir' ? <Directory acct={a} /> : tab === 'team' ? <Team /> : <>
        <p className="bl-sub">{t('h_intro')}</p>
        <div className="bl-cols">
            <div className="bl-card">
                <Field label={t('h_bank')}><select value={bankCode} onChange={x => setBankCode(x.target.value)}><option value="">{t('h_bankPick')}</option>{banks.map(b => <option key={b.code} value={b.code}>{b.name} · {t('c_' + b.city)}</option>)}</select></Field>
                {bankCode && (bstock.length > 0 ? <div style={{ marginBottom: 14 }}><p className="bl-small" style={{ margin: '0 0 8px' }}>{t('h_bankStock')}</p><div className="bl-pills" dir="ltr">{bstock.map(s => <span key={s.bloodType} className="bl-pill" style={{ background: s.units < s.threshold ? '#E63946' : '#28C76F' }}>{s.bloodType} · {s.units}</span>)}</div></div> : <p className="bl-muted">{t('h_bankNone')}</p>)}
                <Field label={t('h_blood')}><Chips value={bt} onChange={setBt} /></Field>
                <Field label={t(units > 1 ? 'h_qtyN' : 'h_qty1', { n: units })}><input type="range" min={1} max={50} value={units} onChange={x => setUnits(+x.target.value)} className="bl-range" /></Field>
                <button className="bl-btn red" disabled={busy || !bankCode || !bt} onClick={send}>{busy ? t('h_checking') : t('h_toBank')}</button>
                <div style={{ marginTop: 16 }}>
                    {out === 'ok' && <Notice tone="ok" title={t('h_sent', { bank: sentTo })}>{t('s_SENT_d')}</Notice>}
                    {out === 'bad' && <Notice tone="bad" title={t('e_srvTitle')}>{t('e_srvText')}</Notice>}
                    {out === 'down' && <Down />}
                </div>
            </div>
            <div>
                <h3 style={{ margin: '0 0 8px' }}>{t('h_mine')} <button className="bl-link" onClick={refresh}>{t('h_refresh')}</button></h3>
                {reqs.length === 0 ? <p className="bl-muted">{t('h_nothing')}</p> : <ul className="bl-hist">{reqs.map(r => <li key={r.id}><span className="bl-bt">{t('h_n', { id: r.id })}</span><Bt t={r.bloodType} /><span style={{ flex: 1 }}>{U(t, r.units)} · {r.bankName}</span><span className="bl-st" style={{ background: SCOL[r.status] }}>{t('s_' + r.status)}</span></li>)}</ul>}
            </div>
        </div></>}
    </>;
}


/* ---------- Demande de compte (hôpital / banque), administrateur, équipe ---------- */
const emailOk = (e: string) => /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(e.trim());
const serverFieldErrs = (body: any, t: (k: string) => string): Record<string, string> => {
    const m = typeof body?.message === 'string' ? body.message.toLowerCase() : '';
    const e: Record<string, string> = {};
    if (!m) return e;
    if (m.includes('password')) e.password = t('su_e_pwLen');
    if (m.includes('email')) e.email = t('fe_email');
    if (m.includes('city')) e.city = t('fe_city');
    if (m.includes('institutionname')) e.institutionName = t('ra_e_inst');
    if (m.includes('contactname')) e.contactName = t('ra_e_contact');
    if (m.includes('proofnumber')) e.proofNumber = t('ra_e_proof');
    return e;
};
function RequestAccountPage() {
    const { t } = useT();
    const empty = { kind: 'hospital', institutionName: '', city: '', contactName: '', email: '', proofNumber: '', password: '', password2: '' };
    const [f, setF] = useState(empty); const [errs, setErrs] = useState<Record<string, string>>({}); const [busy, setBusy] = useState(false); const [out, setOut] = useState<'' | 'ok' | 'dup' | 'bad' | 'srv' | 'down'>('');
    const set = (k: string, v: string) => { setF({ ...f, [k]: v }); setOut(''); };
    const send = async () => {
        const e: Record<string, string> = {};
        if (f.institutionName.trim().length < 3) e.institutionName = t('ra_e_inst'); if (!f.city) e.city = t('fe_city'); if (f.contactName.trim().length < 3) e.contactName = t('ra_e_contact');
        if (!emailOk(f.email)) e.email = t('fe_email'); if (f.proofNumber.trim().length < 3) e.proofNumber = t('ra_e_proof');
        if (f.password.length < 8) e.password = t('su_e_pw'); else if (f.password.length > 72) e.password = t('su_e_pwMax'); else if (f.password !== f.password2) e.password2 = t('su_e_pw2');
        setErrs(e); setOut(''); if (Object.keys(e).length) return;
        setBusy(true); const r = await requestAccount({ kind: f.kind.toUpperCase(), institutionName: f.institutionName, city: f.city, contactName: f.contactName, email: f.email, proofNumber: f.proofNumber, password: f.password }); setBusy(false);
        if (r.status === 201) { setOut('ok'); setF(empty); return; }
        if (r.status === 409) { setOut('dup'); return; } if (r.status === 0) { setOut('down'); return; }
        const se = r.status === 400 ? serverFieldErrs(r.body, t) : {}; if (Object.keys(se).length) { setErrs(se); setOut('bad'); } else setOut('srv');
    };
    return <div style={{ maxWidth: 620 }}>
        <div className="bl-eyebrow">{t('ra_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('ra_title')}</h1><p className="bl-sub">{t('ra_sub')}</p>
        <div className="bl-card" style={{ marginTop: 18 }}>
            <Field label={t('ra_kind')}><select value={f.kind} onChange={x => set('kind', x.target.value)}><option value="hospital">{t('ra_k_hospital')}</option><option value="bank">{t('ra_k_bank')}</option></select></Field>
            <Field label={t('ra_inst')} err={errs.institutionName}><input value={f.institutionName} maxLength={120} onChange={x => set('institutionName', x.target.value)} /></Field>
            <Field label={t('f_city')} err={errs.city}><select value={f.city} onChange={x => set('city', x.target.value)}><option value="">{t('f_cityPick')}</option>{CITIES.map(c => <option key={c.n} value={c.n}>{t('c_' + c.n)}</option>)}</select></Field>
            <Field label={t('ra_contact')} err={errs.contactName}><input value={f.contactName} maxLength={120} onChange={x => set('contactName', x.target.value)} /></Field>
            <Field label={t('ra_email')} err={errs.email}><input type="email" dir="ltr" value={f.email} maxLength={150} onChange={x => set('email', x.target.value)} /></Field>
            <Field label={t('ra_proof')} err={errs.proofNumber}><input dir="ltr" value={f.proofNumber} maxLength={60} onChange={x => set('proofNumber', x.target.value)} /></Field>
            <div className="bl-row2"><Field label={t('su_pw')} err={errs.password}><input type="password" dir="ltr" autoComplete="new-password" value={f.password} onChange={x => set('password', x.target.value)} /></Field>
            <Field label={t('su_pw2')} err={errs.password2}><input type="password" dir="ltr" autoComplete="new-password" value={f.password2} onChange={x => set('password2', x.target.value)} /></Field></div>
            <p className="bl-small">{t('ra_note')}</p>
            <p style={{ marginTop: 14 }}><button className="bl-btn" disabled={busy} onClick={send}>{busy ? t('wait') : t('ra_send')}</button></p>
            <div style={{ marginTop: 14 }}>
                {out === 'ok' && <Notice tone="ok" title={t('ra_okTitle')}>{t('ra_okText')}</Notice>}
                {out === 'dup' && <Notice tone="bad" title={t('ra_dupTitle')}>{t('ra_dupText')}</Notice>}
                {out === 'bad' && <Notice tone="bad" title={t('e_fix')}>{t('e_fixText')}</Notice>}
                {out === 'srv' && <Notice tone="bad" title={t('e_srvTitle')}>{t('e_srvText')}</Notice>}
                {out === 'down' && <Down />}
            </div>
        </div>
        <p className="bl-small" style={{ marginTop: 14 }}><Link className="bl-link" to="/connexion">{t('ra_back')}</Link></p>
    </div>;
}

const normName = (x: string) => x.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/\b(hopital|hospital|polyclinique|clinique|clinic|centre|de|du|la|le|des|d|l)\b/g, '').replace(/[^a-z0-9\u0600-\u06ff]+/g, '');
function StaffSignupPage({ embed }: { embed?: Role }) {
    const { t, lang } = useT();
    const q = typeof window !== 'undefined' ? new URLSearchParams((window.location.hash.split('?')[1] || window.location.search.replace(/^\?/, ''))).get('type') : null;
    const empty = { kind: embed ? (embed === 'bank' ? 'bank' : 'hospital') : q === 'bank' ? 'bank' : 'hospital', region: '', placeCode: '', name: '', email: '', password: '', password2: '', workCode: '', cin: '' };
    const [f, setF] = useState(empty); const [list, setList] = useState<Institution[] | null>(null); const [errs, setErrs] = useState<Record<string, string>>({}); const [busy, setBusy] = useState(false);
    const [out, setOut] = useState<'' | 'wait' | 'active' | 'dup' | 'bad' | 'srv' | 'down' | 'lock'>('');
    useEffect(() => { setList(null); listInstitutions(f.kind.toUpperCase() as 'HOSPITAL' | 'BANK').then(r => setList(r.status === 200 ? r.body : [])); }, [f.kind]);
    const set = (k: string, v: string) => { setF({ ...f, [k]: v }); setOut(''); };
    const gi = GOVS.findIndex(g => g.n === f.region);
    const regIn = (list || []).filter(p => p.city === f.region);
    /* Hôpital : tous les hôpitaux et cliniques de la région (OpenStreetMap), ceux déjà sur BloodLink d'abord. Banque : les banques de sang inscrites sur BloodLink. */
    const others = f.kind === 'hospital' && gi >= 0 ? FACILITIES.map((x, i) => ({ x, i })).filter(({ x }) => x.g === gi && !regIn.some(p => normName(p.name) === normName(x.n) || (x.a && normName(p.name) === normName(x.a)))) : [];
    const notReg = f.placeCode.startsWith('osm:');
    const send = async () => {
        const e: Record<string, string> = {};
        if (!f.region) e.region = t('su_e_region'); else if (!f.placeCode) e.placeCode = t('su_e_place'); else if (notReg) e.placeCode = t('su_notRegText');
        if (f.workCode.trim().length !== 8) e.workCode = t('su_e_wc8'); if (!/^[0-9]{8}$/.test(f.cin.trim())) e.cin = t('fe_cin'); if (f.name.trim().length < 3) e.name = t('tm_e_name'); if (!emailOk(f.email)) e.email = t('fe_email');
        if (f.password.length < 8) e.password = t('su_e_pw'); else if (f.password.length > 72) e.password = t('su_e_pwMax'); else if (f.password !== f.password2) e.password2 = t('su_e_pw2');
        setErrs(e); setOut(''); if (Object.keys(e).length) return;
        setBusy(true); const r = await staffSignup({ kind: f.kind.toUpperCase(), placeCode: f.placeCode, name: f.name.trim(), email: f.email.trim(), password: f.password, workCode: f.workCode.trim(), cin: f.cin.trim() }); setBusy(false);
        if (r.status === 201) { setOut(r.body?.status === 'ACTIVE' ? 'active' : 'wait'); setF({ ...empty, kind: f.kind }); } else if (r.status === 409) setOut('dup'); else if (r.status === 403) { setErrs({ workCode: t('su_e_wcBad') }); setOut('bad'); } else if (r.status === 429) setOut('lock'); else if (r.status === 0) setOut('down'); else { const se = r.status === 400 ? serverFieldErrs(r.body, t) : {}; if (Object.keys(se).length) { setErrs(se); setOut('bad'); } else setOut('srv'); }
    };
    return <div style={{ maxWidth: 620 }}>
        {!embed && <><div className="bl-eyebrow">{t('ra_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('su_title')}</h1><p className="bl-sub">{t('su_sub')}</p></>}
        <div className="bl-card" style={{ marginTop: embed ? 0 : 18 }}>
            {!embed && <Field label={t('ra_kind')}><select value={f.kind} onChange={x => setF({ ...f, kind: x.target.value, placeCode: '' })}><option value="hospital">{t('ra_k_hospital')}</option><option value="bank">{t('ra_k_bank')}</option></select></Field>}
            <Field label={t('su_region')} err={errs.region}><select value={f.region} onChange={x => setF({ ...f, region: x.target.value, placeCode: '' })}><option value="">{t('su_regionPick')}</option>{GOVS.map(g => <option key={g.n} value={g.n}>{t('c_' + g.n)}</option>)}</select></Field>
            <Field label={f.kind === 'hospital' ? t('su_fac') : t('su_place')} err={errs.placeCode}><select disabled={!f.region} value={f.placeCode} onChange={x => set('placeCode', x.target.value)}><option value="">{list === null ? t('loading') : t('su_placePick')}</option>
                {regIn.map(p => <option key={p.code} value={p.code}>{p.name} ✓</option>)}
                {others.map(({ x, i }) => <option key={'o' + i} value={'osm:' + i}>{lang === 'ar' && x.a ? x.a : x.n} ({t('su_notReg')})</option>)}</select></Field>
            {f.region && list !== null && regIn.length === 0 && <p className="bl-small" style={{ marginBottom: 14 }}>{t('su_noPlace')}</p>}
            {f.kind === 'hospital' && f.region && <p className="bl-small" style={{ marginBottom: 14 }}>{t('su_osmNote')}</p>}
            {notReg && <p style={{ marginBottom: 14 }}><Link className="bl-link" to="/demande">{t('ra_link')}</Link></p>}
            <Field label={t('su_wc')} err={errs.workCode}><input dir="ltr" value={f.workCode} maxLength={8} autoComplete="off" placeholder="XXXXXXXX" onChange={x => set('workCode', x.target.value)} /></Field>
            <p className="bl-small" style={{ marginBottom: 14 }}>{t('su_wcHelp')}</p>
            <Field label={t('tm_name')} err={errs.name}><input value={f.name} maxLength={120} onChange={x => set('name', x.target.value)} /></Field>
            <Field label={t('ra_email')} err={errs.email}><input type="email" dir="ltr" value={f.email} maxLength={150} onChange={x => set('email', x.target.value)} /></Field>
            <Field label={t('f_cin')} err={errs.cin}><input dir="ltr" inputMode="numeric" maxLength={8} value={f.cin} autoComplete="off" placeholder="00000000" onChange={x => set('cin', x.target.value.replace(/[^0-9]/g, ''))} /></Field>
            <p className="bl-small" style={{ marginBottom: 14 }}>{t('su_cinHelp')}</p>
            <div className="bl-row2"><Field label={t('su_pw')} err={errs.password}><input type="password" dir="ltr" autoComplete="new-password" value={f.password} onChange={x => set('password', x.target.value)} /></Field>
            <Field label={t('su_pw2')} err={errs.password2}><input type="password" dir="ltr" autoComplete="new-password" value={f.password2} onChange={x => set('password2', x.target.value)} /></Field></div>
            <p className="bl-small">{t('su_note')}</p>
            <p style={{ marginTop: 14 }}><button className="bl-btn" disabled={busy} onClick={send}>{busy ? t('wait') : t('su_send')}</button></p>
            <div style={{ marginTop: 14 }}>
                {out === 'wait' && <Notice tone="ok" title={t('su_okTitle')}>{t('su_okText')}</Notice>}
                {out === 'active' && <Notice tone="ok" title={t('su_okTitle')}>{t('su_okActive')}</Notice>}
                {out === 'dup' && <Notice tone="bad" title={t('su_dupTitle')}>{t('su_dupText')}</Notice>}
                {out === 'bad' && <Notice tone="bad" title={t('e_fix')}>{t('e_fixText')}</Notice>}
                {out === 'srv' && <Notice tone="bad" title={t('e_srvTitle')}>{t('e_srvText')}</Notice>}
                {out === 'lock' && <Notice tone="bad" title={t('su_lockTitle')}>{t('su_lockText')}</Notice>}
                {out === 'down' && <Down />}
            </div>
        </div>
        {!embed && <p className="bl-small" style={{ marginTop: 14 }}><Link className="bl-link" to="/connexion">{t('ra_back')}</Link></p>}
    </div>;
}

function Team() {
    const { t } = useT();
    const [rows, setRows] = useState<StaffRow[] | null>(null); const [name, setName] = useState(''); const [email, setEmail] = useState(''); const [errs, setErrs] = useState<Record<string, string>>({});
    const [busy, setBusy] = useState(false); const [granted, setGranted] = useState<(Granted & { name: string }) | null>(null); const [msg, setMsg] = useState<'' | 'dup' | 'bad' | 'down'>('');
    const load = () => teamList().then(r => setRows(r.status === 200 ? r.body : []));
    const [wc, setWc] = useState('');
    useEffect(() => { load(); myWorkCode().then(setWc); }, []);
    const invite = async () => {
        const e: Record<string, string> = {}; if (name.trim().length < 3) e.name = t('tm_e_name'); if (!emailOk(email)) e.email = t('fe_email'); setErrs(e); setMsg(''); setGranted(null); if (Object.keys(e).length) return;
        setBusy(true); const r = await teamInvite(name.trim(), email.trim()); setBusy(false);
        if (r.status === 201) { setGranted(r.body); setName(''); setEmail(''); load(); } else setMsg(r.status === 409 ? 'dup' : r.status === 0 ? 'down' : 'bad');
    };
    const revoke = async (c: string) => { await teamRevoke(c); load(); };
    const validate = async (c: string) => { await teamApprove(c); load(); };
    return <div style={{ maxWidth: 640 }}>
        <p className="bl-small" style={{ marginBottom: 14 }}>{t('tm_intro')}</p>
        {wc && <div className="bl-card" style={{ marginBottom: 14 }}><b>{t('tm_wc')}</b> <span dir="ltr" style={{ fontFamily: 'monospace', fontSize: 18, marginInlineStart: 8 }}>{wc}</span><p className="bl-small" style={{ margin: '8px 0 0' }}>{t('tm_wcHelp')}</p></div>}
        <div className="bl-card">
            <Field label={t('tm_name')} err={errs.name}><input value={name} maxLength={120} onChange={x => { setName(x.target.value); setMsg(''); }} /></Field>
            <Field label={t('ra_email')} err={errs.email}><input type="email" dir="ltr" value={email} maxLength={150} onChange={x => { setEmail(x.target.value); setMsg(''); }} /></Field>
            <p style={{ marginTop: 12 }}><button className="bl-btn" disabled={busy} onClick={invite}>{t('tm_invite')}</button></p>
            <div style={{ marginTop: 12 }}>
                {msg === 'dup' && <Notice tone="bad" title={t('tm_dup')} />}{msg === 'bad' && <Notice tone="bad" title={t('e_fix')}>{t('e_fixText')}</Notice>}{msg === 'down' && <Down />}
                {granted && <Notice tone="ok" title={t('tm_okTitle', { name: granted.name })}>
                    <span className="bl-small" style={{ display: 'block' }}>{t('tm_okText')}</span>
                    <span style={{ display: 'block', marginTop: 8 }}>{t('lg_code')} : <b dir="ltr">{granted.code}</b></span>
                    <span style={{ display: 'block' }}>{t('ra_email')} : <b dir="ltr">{granted.email}</b></span>
                    <span style={{ display: 'block' }}>{t('lg_pw')} : <b dir="ltr">{granted.initialPassword}</b></span></Notice>}
            </div>
        </div>
        <h3 style={{ margin: '20px 0 8px' }}>{t('tm_list')}</h3>
        {!rows ? <p className="bl-muted">{t('loading')}</p> : rows.length === 0 ? <p className="bl-muted">{t('tm_none')}</p> :
            <ul className="bl-hist">{rows.map(s => <li key={s.code}><span className="bl-bt" dir="ltr">{s.code}</span><span style={{ flex: 1 }}><b>{s.name}</b><br /><span className="bl-muted" dir="ltr">{s.email}</span>{s.status === 'PENDING' ? <><br /><span className="bl-small">{t('tm_pending')}</span></> : null}</span>{s.status === 'PENDING' && <button className="bl-btn sm" onClick={() => validate(s.code)}>{t('ad_approve')}</button>}<button className="bl-btn ghost sm" onClick={() => revoke(s.code)}>{t('tm_remove')}</button></li>)}</ul>}
    </div>;
}
function useIsManager() { const [m, setM] = useState(false); useEffect(() => { teamList().then(r => setM(r.status === 200)); }, []); return m; }

/* ---------- Banque de sang ---------- */
function Banque() {
    const { t, lang } = useT(); const { acct, signIn, signOut } = useAuth(); const a = acct!; const mgr = useIsManager(); const [tab, setTab] = useState('stock');
    const [stock, setStock] = useState<Stock[]>([]); const [stream, setStream] = useState(false); const [msg, setMsg] = useState<[Tone, string] | null>(null);
    const [reqs, setReqs] = useState<BankReq[]>([]); const [rmsg, setRmsg] = useState<[Tone, string] | null>(null);
    const refresh = () => getStocks().then(setStock);
    const loadReqs = () => listBankRequests().then(r => setReqs(r.status === 200 && Array.isArray(r.body) ? r.body : []));
    useEffect(() => { refresh(); loadReqs(); }, []);
    useEffect(() => { if (!stream) return; const i = setInterval(() => { drift(); refresh(); }, 2000); return () => clearInterval(i); }, [stream]);
    const upd = async (ty: string, d: number) => { const r: any = await updateStock(ty, d); setMsg(r.error ? ['bad', r.available !== undefined ? t('k_shortAccept', { n: r.available, t: ty }) : t('k_fail', { t: ty })] : ['ok', t('k_updated', { t: ty, n: r.stock.units })]); refresh(); };
    /* Réponse à une demande d'hôpital : accepter (le stock est réservé), refuser, puis marquer livrée. */
    const answer = async (id: number, act: 'accept' | 'refuse' | 'deliver') => {
        setRmsg(null); const r = await bankRequestAction(id, act);
        if (r.status === 200) { setRmsg(['ok', t(act === 'accept' ? 'k_accepted' : act === 'refuse' ? 'k_refused' : 'k_delivered')]); loadReqs(); refresh(); }
        else if (r.status === 409 && r.body?.available !== undefined) setRmsg(['bad', t('k_shortAccept', { n: r.body.available, t: r.body.bloodType })]);
        else setRmsg(['bad', t('e_srvTitle')]);
    };
    const urg = stock.filter(isUrgent);
    return <>
        <div className="bl-eyebrow">{t('k_eyebrow')}</div><h1 className="bl-h2 bl-title">{a.name}</h1>
        <p className="bl-sub">{t('k_for', { email: a.email })}</p>
        <div className="bl-tabs" role="tablist">{[['stock', t('k_tabStock')], ['req', t('k_tabReq')], ['rdv', t('ba_tab')], ['dir', t('h_tabDir')], ...(mgr ? [['team', t('tm_tab')]] : []), ['me', t('d_tabMe')]].map(([k, l]) => <button key={k} role="tab" aria-selected={tab === k} onClick={() => setTab(k)}>{l}</button>)}</div>
        {tab === 'me' ? <Profile acct={a} t={t} signIn={signIn} signOut={signOut} /> : tab === 'dir' ? <Directory acct={a} /> : tab === 'rdv' ? <BankAppointments t={t} locale={LOCALE[lang]} /> : tab === 'team' ? <Team /> : tab === 'req' ? <>
        <p className="bl-sub">{t('k_intro')}</p>
        {reqs.length === 0 ? <p className="bl-muted">{t('k_reqNone')}</p> : <ul className="bl-hist">{reqs.map(r => <li key={r.id}>
            <span className="bl-bt">{t('h_n', { id: r.id })}</span><Bt t={r.bloodType} /><span style={{ flex: 1 }}>{U(t, r.units)} · {r.hospitalName}</span>
            {r.status === 'SENT' && <><button className="bl-btn sm" onClick={() => answer(r.id, 'accept')}>{t('k_accept')}</button>{' '}<button className="bl-btn ghost sm" onClick={() => answer(r.id, 'refuse')}>{t('k_refuse')}</button></>}
            {r.status === 'ACCEPTED' && <button className="bl-btn sm" onClick={() => answer(r.id, 'deliver')}>{t('k_deliver')}</button>}
            {(r.status === 'REFUSED' || r.status === 'DELIVERED') && <span className="bl-st" style={{ background: SCOL[r.status] }}>{t('s_' + r.status)}</span>}
        </li>)}</ul>}
        <p className="bl-small" style={{ marginTop: 12 }}><button className="bl-link" onClick={loadReqs}>{t('h_refresh')}</button></p>
        <div style={{ marginTop: 8 }}>{rmsg && <Notice tone={rmsg[0]} title={rmsg[1]} />}</div>
        </> : <>
        {urg.length > 0 && <div className="bl-hint"><b>{t('k_short')}</b>{urg.map(u => <span key={u.bloodType} className="bl-urgent-tag" style={{ fontSize: 13, padding: '3px 12px' }}><Ty t={u.bloodType} /> · {t('k_left', { n: u.units })}</span>)}</div>}
        {!isLive && <div style={{ display: 'flex', gap: 14, alignItems: 'center', marginBottom: 18, flexWrap: 'wrap' }}>
            <button className="bl-btn ghost sm" aria-pressed={stream} onClick={() => setStream(s => !s)}>{stream ? t('k_liveStop') : t('k_live')}</button>
            {stream && <span className="bl-live"><i />{t('k_liveOn')}</span>}
        </div>}
        <div className="bl-stock">{stock.map((s, i) => <div key={s.bloodType} style={{ animation: `bl-in .5s ${i * 50}ms both` }} className={'bl-tile' + (isUrgent(s) ? ' urgent' : '')}>
            <h4><Ty t={s.bloodType} />{isUrgent(s) && <span className="flag">{t('u_flag')}</span>}</h4>
            <Bag ratio={s.units / (s.threshold * 2)} urgent={isUrgent(s)} />
            <div className="u"><span>{t('k_units')}</span><b><Num v={s.units} /></b></div><div className="u"><span>{t('k_thr')}</span><span>{s.threshold}</span></div>
            <div className="ctl" dir="ltr"><button onClick={() => upd(s.bloodType, -1)} aria-label={t('k_minus', { t: s.bloodType })}>− 1</button><button onClick={() => upd(s.bloodType, 5)} aria-label={t('k_plus', { t: s.bloodType })}>+ 5</button></div>
        </div>)}</div>
        <div style={{ marginTop: 16, minHeight: 56 }}>{msg && <Notice tone={msg[0]} title={msg[1]} />}</div>
        </>}
    </>;
}

/* ---------- Shell ---------- */
type Prefs = { lang: Lang; theme: 'light' | 'dark' | 'night' };
const Sun = <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden><circle cx="12" cy="12" r="4" /><path d="M12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" /></svg>;
const Moon = <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden><path d="M20 14.5A8 8 0 019.5 4a8 8 0 1010.5 10.5z" /></svg>;
const Night = <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden><path d="M19 15.5A7 7 0 018.5 5a7 7 0 1010.5 10.5z" /><path d="M17 3v3M15.5 4.5h3" /></svg>;

export function App() {
    const [p, setP, saved] = useLocalState<Prefs>('bloodlink.prefs.v1', { lang: 'fr', theme: 'light' });
    const [ss, setSs, savedS] = useLocalState<{ role: string; code: string }>('bloodlink.session.v1', { role: '', code: '' });
    const [acct, setAcct] = useState<Account | null>(null); const [ready, setReady] = useState(false);
    useEffect(() => { if (!savedS.ready) return; if (!ss?.role) { setAcct(null); setReady(true); return; } accountOf(ss.role as Role, ss.code).then(a => { setAcct(a); setReady(true); }); }, [savedS.ready, ss?.role, ss?.code]);
    const signIn = (a: Account) => { setAcct(a); setSs({ role: a.role, code: a.code }); };
    const signOut = () => { clearToken(); setAcct(null); setSs({ role: '', code: '' }); };
    const lang: Lang = (['fr', 'en', 'ar'] as Lang[]).includes(p?.lang) ? p.lang : 'fr'; const theme = ['light', 'dark', 'night'].includes(p?.theme) ? p.theme : 'light';
    const t = (k: string, v?: Record<string, any>) => tr(lang, k, v);
    const set = (patch: Partial<Prefs>) => setP({ lang, theme, ...patch });
    useEffect(() => { document.documentElement.lang = lang; document.documentElement.dir = lang === 'ar' ? 'rtl' : 'ltr'; document.body.style.background = theme === 'light' ? '#F3F7FE' : theme === 'dark' ? '#0F1830' : '#080C18'; }, [lang, theme]);
    const themes: [Prefs['theme'], string, React.ReactNode][] = [['light', t('themeLight'), Sun], ['dark', t('themeDark'), Moon], ['night', t('themeNight'), Night]];
    return <I18n.Provider value={{ lang, t }}><Auth.Provider value={{ acct, ready, signIn, signOut }}><div className="bl-app" data-theme={theme} dir={lang === 'ar' ? 'rtl' : 'ltr'} lang={lang}>
        <header className="bl-top">
            <Link className="bl-brand" to="/"><Drop />BloodLink</Link>
            <nav className="bl-nav" aria-label={t('navLabel')}><NavLink to="/" end>{t('navHome')}</NavLink>{acct ? <NavLink to={SPACE[acct.role]}>{t('navMy')}</NavLink> : <NavLink to="/connexion">{t('navLogin')}</NavLink>}</nav>
            <div className="bl-prefs">
                {acct && <button className="bl-who" onClick={signOut} title={t('logout')}><span>{acct.name}</span><b>{t('logout')}</b></button>}
                <div className="bl-seg2" role="group" aria-label={t('langLabel')}>{LANGS.map(l => <button key={l.k} aria-pressed={lang === l.k} title={l.name} lang={l.k} disabled={!saved.ready} onClick={() => set({ lang: l.k })}>{l.label}</button>)}</div>
                <div className="bl-seg2" role="group" aria-label={t('themeLabel')}>{themes.map(([k, n, ic]) => <button key={k} aria-pressed={theme === k} title={n} aria-label={n} disabled={!saved.ready} onClick={() => set({ theme: k })}>{ic}</button>)}</div>
            </div>
        </header>
        <main className="bl-wrap">
            <Routes><Route path="/" element={<Home />} /><Route path="/connexion" element={<Login />} /><Route path="/reinitialiser" element={<ResetPasswordPage t={t} onReset={signOut} />} /><Route path="/demande" element={<RequestAccountPage />} /><Route path="/inscription" element={<StaffSignupPage />} /><Route path="/admin" element={<AdminPage />} /><Route path="/donneur" element={<Guard role="donor"><Donneur /></Guard>} /><Route path="/hopital" element={<Guard role="hospital"><Hopital /></Guard>} /><Route path="/banque" element={<Guard role="bank"><Banque /></Guard>} /></Routes>
            <footer className="bl-foot"><span>{t('foot')}</span> <Link className="bl-link" to="/admin">{t('ad_link')}</Link></footer>
        </main>
    </div></Auth.Provider></I18n.Provider>;
                }
