import { useEffect, useState } from 'react';
import { Account, CITIES } from './data';
import { changePassword, getProfile, isLive, saveProfile, Profile as ProfileData } from './api';
import { Field, Notice } from './FormUi';

export function Profile({ acct, t, signIn, signOut }: {
    acct: Account; t: (key: string) => string; signIn: (account: Account) => void; signOut: () => void;
}) {
    const [v, setV] = useState<ProfileData | null>(null); const [errs, setErrs] = useState<Record<string, string>>({}); const [msg, setMsg] = useState(''); const [busy, setBusy] = useState(false);
    const [emailPassword, setEmailPassword] = useState(''); const [cur, setCur] = useState(''); const [nw, setNw] = useState(''); const [pm, setPm] = useState<['ok' | 'bad', string] | null>(null);
    const [hadCin, setHadCin] = useState(false);
    useEffect(() => { getProfile(acct).then(p => { setV(p); setHadCin(!!p.cin); }); }, []);
    if (!v) return <p className="bl-muted">{t('loading')}</p>;
    const don = acct.role === 'donor'; const set = (k: string, x: string) => { setV({ ...v, [k]: x }); setMsg(''); };
    const emailChanged = isLive && v.email.trim().toLowerCase() !== acct.email.toLowerCase();
    const msgOf = (k: string) => k === 'wrong' ? t('pw_wrong') : k === 'limited' ? t('reset_limited') : k === 'used' ? t('pf_used') : t('pf_bad_' + k);
    const save = async () => { setBusy(true); const r = await saveProfile(acct, hadCin ? { ...v, cin: undefined } : v, emailChanged ? emailPassword : undefined); setBusy(false); setErrs(Object.fromEntries(Object.entries(r.fields).map(([k, x]) => [k, k === 'cin' ? (x === 'used' ? t('pf_usedCin') : t('pf_bad_cin')) : msgOf(x)]))); if (r.ok && r.acct) { setEmailPassword(''); signIn(r.acct); setMsg(t('pf_saved')); if (v.cin) setHadCin(true); } };
    const chg = async () => { setBusy(true); const r = await changePassword(acct, cur, nw); setBusy(false); if (r === 'ok') { if (isLive) { signOut(); return; } setPm(['ok', t('pw_ok')]); setCur(''); setNw(''); } else setPm(['bad', r === 'wrong' ? t('pw_wrong') : t('pw_short')]); };
    return <div className="bl-cols">
        <div className="bl-card">
            <h3 style={{ margin: '0 0 10px' }}>{t('pf_title')}</h3>
            {!don && <p className="bl-small" style={{ marginBottom: 12 }}>{t('lg_code')} : <b dir="ltr">{acct.code}</b></p>}
            {don ? <Field label={t('f_name')} err={errs.name}><input value={v.name} maxLength={120} onChange={x => set('name', x.target.value)} /></Field> : <p style={{ marginBottom: 12 }}><b>{v.name}</b></p>}
            <Field label={t('f_email')} err={errs.email}><input type="email" dir="ltr" value={v.email} onChange={x => set('email', x.target.value)} /></Field>
            {emailChanged && <Field label={t('pw_cur')} err={errs.currentPassword}><input type="password" dir="ltr" autoComplete="current-password" value={emailPassword} onChange={x => setEmailPassword(x.target.value)} /></Field>}
            {don && <Field label={t('f_phone')} err={errs.phone}><input dir="ltr" value={v.phone} onChange={x => set('phone', x.target.value)} placeholder="+216 …" /></Field>}
            {don && (hadCin
                ? <p style={{ marginBottom: 12 }}>{t('f_cin')} : <b dir="ltr">{v.cin}</b></p>
                : <Field label={t('f_cinOpt')} err={errs.cin}><input dir="ltr" inputMode="numeric" maxLength={8} value={v.cin || ''} onChange={x => set('cin', x.target.value.replace(/[^0-9]/g, ''))} placeholder="00000000" /><small className="bl-muted">{t('pf_cinHint')}</small></Field>)}
            <Field label={t('f_city')} err={errs.city}><select value={v.city} onChange={x => set('city', x.target.value)}><option value="">{t('f_cityPick')}</option>{CITIES.map(c => <option key={c.n} value={c.n}>{t('c_' + c.n)}</option>)}</select></Field>
            <button className="bl-btn" disabled={busy || (emailChanged && !emailPassword)} onClick={save}>{t('pf_save')}</button>
            <div style={{ marginTop: 14 }}>{msg && <Notice tone="ok" title={msg} />}</div>
        </div>
        <div className="bl-card">
            <h3 style={{ margin: '0 0 10px' }}>{t('pw_title')}</h3>
            <Field label={t('pw_cur')}><input type="password" dir="ltr" value={cur} onChange={x => { setCur(x.target.value); setPm(null); }} autoComplete="current-password" /></Field>
            <Field label={t('pw_new')}><input type="password" dir="ltr" value={nw} onChange={x => { setNw(x.target.value); setPm(null); }} autoComplete="new-password" /></Field>
            <button className="bl-btn" disabled={busy} onClick={chg}>{t('pw_btn')}</button>
            <div style={{ marginTop: 14 }}>{pm && <Notice tone={pm[0]} title={pm[1]} />}</div>
        </div>
    </div>;
}
