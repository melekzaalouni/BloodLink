import React, { useEffect, useState } from 'react';
import { BankAppt, listBankAppointments, validateBankAppointment } from './api';

const COL: Record<string, string> = { UPCOMING: '#4A6FA5', TO_VALIDATE: '#F4A261', PRESENT: '#28C76F', ABSENT: '#8D99AE', CANCELLED: '#8D99AE' };
const dayKey = (s: string) => s.slice(0, 10);

/* Onglet "Rendez-vous" de la banque : calendrier du mois + liste à valider (nom du donneur à retaper, Présent / Absent). */
export function BankAppointments({ t, locale }: { t: (k: string, v?: Record<string, any>) => string; locale: string }) {
    const [items, setItems] = useState<BankAppt[]>([]); const [names, setNames] = useState<Record<number, string>>({});
    const [msg, setMsg] = useState<string>(''); const [busy, setBusy] = useState(false);
    const [month, setMonth] = useState(() => { const d = new Date(); return new Date(d.getFullYear(), d.getMonth(), 1); });
    const load = () => listBankAppointments().then(setItems);
    useEffect(() => { load(); }, []);
    const act = async (a: BankAppt, present: boolean) => {
        setBusy(true); const r = await validateBankAppointment(a.id, names[a.id] || '', present); setBusy(false);
        setMsg(r.ok ? t('ba_done') : r.status === 422 ? t('ba_badName') : r.status === 409 ? t('ba_already') : t('ba_fail')); load();
    };
    const first = (month.getDay() + 6) % 7; // semaine commençant le lundi
    const days = new Date(month.getFullYear(), month.getMonth() + 1, 0).getDate();
    const key = (n: number) => `${month.getFullYear()}-${String(month.getMonth() + 1).padStart(2, '0')}-${String(n).padStart(2, '0')}`;
    const cells: (number | null)[] = [...Array(first).fill(null), ...Array.from({ length: days }, (_, i) => i + 1)];
    const todo = items.filter(a => a.canValidate); const fmt = (s: string) => new Date(s).toLocaleString(locale, { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' });
    return <>
        <p className="bl-sub">{t('ba_intro')}</p>
        {todo.length > 0 && <div className="bl-hint"><b>{t('ba_toValidate', { n: todo.length })}</b></div>}
        <div style={{ display: 'flex', gap: 12, alignItems: 'center', margin: '8px 0' }}>
            <button className="bl-btn ghost sm" onClick={() => setMonth(new Date(month.getFullYear(), month.getMonth() - 1, 1))}>‹</button>
            <b>{month.toLocaleDateString(locale, { month: 'long', year: 'numeric' })}</b>
            <button className="bl-btn ghost sm" onClick={() => setMonth(new Date(month.getFullYear(), month.getMonth() + 1, 1))}>›</button>
        </div>
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7,1fr)', gap: 4 }} dir="ltr">
            {cells.map((n, i) => { const list = n ? items.filter(a => dayKey(a.scheduledAt) === key(n)) : []; return <div key={i} style={{ minHeight: 64, border: n ? '1px solid #e5e5e5' : 'none', borderRadius: 8, padding: 4, fontSize: 12 }}>
                {n && <div style={{ opacity: .6 }}>{n}</div>}
                {list.map(a => <div key={a.id} title={a.donorName} style={{ background: COL[a.state], color: '#fff', borderRadius: 6, padding: '1px 5px', marginTop: 2, whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>{a.scheduledAt.slice(11, 16)} {a.donorName.split(' ')[0]}</div>)}
            </div>; })}
        </div>
        <h3 style={{ marginTop: 20 }}>{t('ba_list')}</h3>
        {items.length === 0 ? <p className="bl-muted">{t('ba_none')}</p> : <ul className="bl-hist">{items.map(a => <li key={a.id} style={{ flexWrap: 'wrap', gap: 8 }}>
            <span className="bl-bt">{fmt(a.scheduledAt)}</span><span className="bl-bt">{a.bloodType}</span><span style={{ flex: 1 }}>{a.donorName}</span>
            <span className="bl-st" style={{ background: COL[a.state] }}>{t('ba_s_' + a.state)}</span>
            {a.canValidate && <><input aria-label={t('ba_typeName')} placeholder={t('ba_typeName')} value={names[a.id] || ''} onChange={e => setNames({ ...names, [a.id]: e.target.value })} />
                <button className="bl-btn sm" disabled={busy || !(names[a.id] || '').trim()} onClick={() => act(a, true)}>{t('ba_present')}</button>
                <button className="bl-btn ghost sm" disabled={busy || !(names[a.id] || '').trim()} onClick={() => act(a, false)}>{t('ba_absent')}</button></>}
        </li>)}</ul>}
        <p className="bl-small" style={{ marginTop: 12 }}><button className="bl-link" onClick={load}>{t('h_refresh')}</button></p>
        {msg && <p role="status"><b>{msg}</b></p>}
    </>;
}
