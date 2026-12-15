import React, { useEffect, useState } from 'react';
import { GOVS } from './regions';
import { LOCALE } from './i18n';
import { TYPES } from './data';
import { MAP_W, MAP_H, TN_PATH, project } from './map';
import { Field, Notice } from './FormUi';
import { Bt, Down, useFmt, useT } from './AppPresentation';
import {
    adminLogin, adminList, adminApprove, adminReject, adminLoggedIn, adminLogout,
    adminStaff, adminStaffApprove, adminStaffRemove, adminStats, adminDonors, adminDonorDetail,
    adminPlaces, adminPlaceDetail, type AccountReq, type Granted, type Stats, type Cnt,
    type AdminStaffRow, type AdminDonorRow, type AdminDonorDetail, type AdminPlaceRow,
    type AdminPlaceDetail, type AdminVisit,
} from './api';

function Bars({ rows, tr }: { rows: Cnt[]; tr?: (k: string) => string }) {
    const mx = Math.max(1, ...rows.map(r => r.count));
    return <div className="bl-bars">{rows.map(r => <div className="bl-bar" key={r.key}><span dir="auto">{tr ? tr(r.key) : r.key}</span><span><i style={{ width: Math.max(1, Math.round(100 * r.count / mx)) + '%' }} /></span><em dir="ltr">{r.count}</em></div>)}</div>;
}
function StatsViewOld({ tab, s }: { tab: string; s: Stats | null }) {
    const { t } = useT(); const fd = useFmt();
    if (!s) return <p className="bl-muted">{t('loading')}</p>;
    const T = s.totals; const city = (c: string) => { const x = t('c_' + c); return x === 'c_' + c ? c : x; };
    const kpi = (k: string, v: number) => <div className="bl-kpi" key={k}><b dir="ltr">{v}</b><span>{t('as_k_' + k)}</span></div>;
    if (tab === 'over') return <div>
        <p className="bl-small" style={{ marginTop: 12 }}>{t('as_asof', { d: fd(s.generatedAt) })}</p>
        <h3 style={{ margin: '14px 0 0' }}>{t('as_h_people')}</h3><div className="bl-kpis">{['donors', 'donorsWithAccount', 'donorsEligibleToday', 'staffActive'].map(k => kpi(k, T[k]))}</div>
        <h3 style={{ margin: '18px 0 0' }}>{t('as_h_inst')}</h3><div className="bl-kpis">{['hospitals', 'banks', 'institutionRequestsPending', 'staffPending'].map(k => kpi(k, T[k]))}</div>
        <h3 style={{ margin: '18px 0 0' }}>{t('as_h_act')}</h3><div className="bl-kpis">{['bloodRequests', 'unitsRequested', 'appointmentsBooked', 'appointmentsCancelled'].map(k => kpi(k, T[k]))}</div>
        {s.requestsByBloodType.length > 0 && <><h3 style={{ margin: '18px 0 0' }}>{t('as_reqType')}</h3><Bars rows={s.requestsByBloodType} /></>}
        <p className="bl-small" style={{ marginTop: 14 }}>{t('as_na')}{s.unmatched.bloodRequests + s.unmatched.appointments > 0 ? ' ' + t('as_unm', { n: s.unmatched.bloodRequests + s.unmatched.appointments }) : ''}</p>
    </div>;
    const num = (v: any) => <td className="num" dir="ltr">{v}</td>;
    if (tab === 'reg') return s.regions.length === 0 ? <p className="bl-muted">{t('as_none')}</p> : <div className="bl-scroll"><table className="bl-tbl" style={{ marginTop: 12 }}><thead><tr><th>{t('f_city')}</th><th className="num">{t('as_c_donors')}</th><th className="num">{t('as_c_hos')}</th><th className="num">{t('as_c_ban')}</th><th className="num">{t('as_c_staff')}</th><th className="num">{t('as_c_req')}</th><th className="num">{t('as_c_units')}</th><th className="num">{t('as_c_appt')}</th></tr></thead>
        <tbody>{s.regions.map(r => <tr key={r.city}><td><b>{city(r.city)}</b></td>{num(r.donors)}{num(r.hospitals)}{num(r.banks)}{num(r.staff)}{num(r.bloodRequests)}{num(r.unitsRequested)}{num(r.appointmentsBooked)}</tr>)}</tbody></table></div>;
    if (tab === 'ban') return s.banks.length === 0 ? <p className="bl-muted">{t('as_none')}</p> : <div className="bl-scroll"><table className="bl-tbl" style={{ marginTop: 12 }}><thead><tr><th>{t('as_c_name')}</th><th>{t('f_city')}</th><th className="num">{t('as_c_staff')}</th><th className="num">{t('as_c_appt')}</th><th className="num">{t('as_c_cancel')}</th></tr></thead>
        <tbody>{s.banks.map(h => <tr key={h.code}><td><b>{h.name}</b><br /><span className="bl-small" dir="ltr">{h.code}</span></td><td>{city(h.city)}</td>{num(h.staff)}{num(h.appointmentsBooked)}{num(h.appointmentsCancelled)}</tr>)}</tbody></table></div>;
    return null;
}

/* ---------- Tableau de bord administrateur : graphiques SVG, chiffres comptés dans la base uniquement ---------- */
const PAL = ['#3A6FF0', '#E63946', '#28C76F', '#F59E0B', '#7DB8FF', '#8B5CF6', '#14B8A6', '#EC4899'];
const pct = (a: number, b: number) => b > 0 ? Math.round(100 * a / b) : 0;
function Donut({ rows, colors, center }: { rows: { k: string; v: number }[]; colors?: string[]; center?: string }) {
    const tot = rows.reduce((a, r) => a + r.v, 0); const R = 52, C = 2 * Math.PI * R; let off = 0;
    return <div className="bl-donut"><svg viewBox="0 0 140 140" aria-hidden><circle cx="70" cy="70" r={R} fill="none" stroke="var(--line)" strokeWidth="18" />
        {tot > 0 && rows.map((r, i) => { const len = C * r.v / tot; const el = <circle key={r.k} cx="70" cy="70" r={R} fill="none" stroke={(colors || PAL)[i % 8]} strokeWidth="18" strokeDasharray={`${len} ${C - len}`} strokeDashoffset={-off} transform="rotate(-90 70 70)"><title>{r.k}: {r.v}</title></circle>; off += len; return el; })}
        <text x="70" y="68" textAnchor="middle" className="bl-dn">{tot}</text><text x="70" y="86" textAnchor="middle" className="bl-dl">{center}</text></svg>
        <ul>{rows.map((r, i) => <li key={r.k}><i style={{ background: (colors || PAL)[i % 8] }} /><span dir="auto">{r.k}</span><em dir="ltr">{r.v} · {pct(r.v, tot)}%</em></li>)}</ul></div>;
}
function Area({ rows, color, label, wide }: { rows: Cnt[]; color: string; label: (k: string) => string; wide?: boolean }) {
    const W = wide ? 760 : 480, H = 170, L = 30, B = 24, T = 12, mx = Math.max(1, ...rows.map(r => r.count)); const step = (W - L - 8) / Math.max(1, rows.length - 1);
    const x = (i: number) => L + i * step, y = (v: number) => T + (H - T - B) * (1 - v / mx);
    const pts = rows.map((r, i) => `${x(i)},${y(r.count)}`); const id = 'g' + color.replace('#', '');
    return <svg viewBox={`0 0 ${W} ${H}`} className="bl-area" role="img"><defs><linearGradient id={id} x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor={color} stopOpacity=".35" /><stop offset="1" stopColor={color} stopOpacity="0" /></linearGradient></defs>
        {(mx < 3 ? [0, 1] : [0, .5, 1]).map(f => <g key={f}><line x1={L} x2={W - 8} y1={y(mx * f)} y2={y(mx * f)} stroke="var(--line)" strokeDasharray="3 4" /><text x={L - 6} y={y(mx * f) + 4} textAnchor="end" className="bl-ax">{Math.round(mx * f)}</text></g>)}
        <polygon points={`${x(0)},${y(0)} ${pts.join(' ')} ${x(rows.length - 1)},${y(0)}`} fill={`url(#${id})`} /><polyline points={pts.join(' ')} fill="none" stroke={color} strokeWidth="2.5" strokeLinejoin="round" />
        {rows.map((r, i) => <g key={r.key}><circle cx={x(i)} cy={y(r.count)} r="3.5" fill="var(--surface)" stroke={color} strokeWidth="2"><title>{label(r.key)}: {r.count}</title></circle><text x={x(i)} y={H - 6} textAnchor="middle" className="bl-ax">{label(r.key)}</text></g>)}</svg>;
}
function Cols({ rows, color, label }: { rows: Cnt[]; color: string; label: (k: string) => string }) {
    const mx = Math.max(1, ...rows.map(r => r.count));
    return <div className="bl-cols2">{rows.map(r => <div key={r.key} title={`${label(r.key)}: ${r.count}`}><em dir="ltr">{r.count}</em><i style={{ height: Math.max(2, 100 * r.count / mx) + '%', background: color }} /><span>{label(r.key)}</span></div>)}</div>;
}
function Panel({ title, sub, children, wide }: { title: string; sub?: string; children: React.ReactNode; wide?: boolean }) {
    return <section className={'bl-panel' + (wide ? ' wide' : '')}><h4>{title}</h4>{sub && <p className="bl-small">{sub}</p>}{children}</section>;
}
const ICO: Record<string, string> = { people: 'M16 19v-1.5a3.5 3.5 0 00-3.5-3.5h-5A3.5 3.5 0 004 17.5V19M10 11a3 3 0 100-6 3 3 0 000 6zM20 19v-1.5a3.5 3.5 0 00-2.5-3.3M15.5 5.2a3 3 0 010 5.6', check: 'M5 12.5l4.5 4.5L19 7.5', drop: 'M12 3s6 6.5 6 11a6 6 0 01-12 0c0-4.5 6-11 6-11z', flask: 'M9 3h6M10 3v6l-5 9a2 2 0 001.8 3h10.4a2 2 0 001.8-3l-5-9V3', cal: 'M5 6h14v14H5zM5 10h14M9 3v4M15 3v4', hosp: 'M4 20V8l8-4 8 4v12M9 20v-6h6v6M12 8v3M10.5 9.5h3', bank: 'M12 21s-7-5.5-7-10.5a4 4 0 017-2.5 4 4 0 017 2.5C19 15.5 12 21 12 21z', staff: 'M12 12a4 4 0 100-8 4 4 0 000 8zM5 21a7 7 0 0114 0' };
function Kpi({ k, v, label, note, tone, d }: { k: string; v: number; label: string; note?: string; tone: string; d?: number }) {
    return <div className="bl-kpi2" style={{ ['--tone' as any]: tone }}><span className="ic" aria-hidden><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke={tone} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round"><path d={ICO[k]} /></svg></span><b dir="ltr">{v}</b><span className="lb">{label}</span>
        {d !== undefined && <em className={d > 0 ? 'up' : d < 0 ? 'dn' : ''} dir="ltr">{d > 0 ? '▲ +' : d < 0 ? '▼ ' : '= '}{d}</em>}{note && <small>{note}</small>}</div>;
}
function Dashboard({ s }: { s: Stats }) {
    const { t, lang } = useT(); const fd = useFmt(); const T = s.totals; const any = s as any; const tr = any.trends || {}; const city = (c: string) => { const x = t('c_' + c); return x === 'c_' + c ? c : x; };
    const mon = (k: string) => { const [y, m] = k.split('-'); return new Intl.DateTimeFormat(LOCALE[lang], { month: 'short' }).format(new Date(+y, +m - 1, 1)); };
    const wd = (k: string) => new Intl.DateTimeFormat(LOCALE[lang], { weekday: 'short' }).format(new Date(2024, 0, 1 + (+k - 1)));
    const last = (r?: Cnt[]) => (r && r.length ? r[r.length - 1].count : 0), prev = (r?: Cnt[]) => (r && r.length > 1 ? r[r.length - 2].count : 0);
    const bt: any[] = [...(any.bloodTypes || [])].sort((a, b) => TYPES.indexOf(a.type) - TYPES.indexOf(b.type)); const mxBt = Math.max(1, ...bt.map(b => Math.max(b.eligible, b.units)));
    const regs = [...s.regions].sort((a, b) => (b.donors + b.hospitals + b.banks) - (a.donors + a.hospitals + a.banks)); const topReg = regs.slice(0, 8);
    const mxReg = Math.max(1, ...s.regions.map(r => r.donors));
    const st = (r?: Cnt[]) => (r || []).map(x => ({ k: x.key.replace(/_/g, ' ').toLowerCase(), v: x.count }));
    const stColor = (r?: Cnt[]) => (r || []).map(x => /APPROVED|BOOKED/.test(x.key) ? '#28C76F' : /REJECT|CANCEL/.test(x.key) ? '#E63946' : /PENDING/.test(x.key) ? '#F59E0B' : '#3A6FF0');
    const none = <p className="bl-muted">{t('d_none')}</p>;
    const hosTop = [...s.hospitals].sort((a, b) => b.unitsRequested - a.unitsRequested).slice(0, 6), banTop = [...s.banks].sort((a, b) => b.appointmentsBooked - a.appointmentsBooked).slice(0, 6);
    const hosMx = Math.max(1, ...hosTop.map(h => h.unitsRequested)), banMx = Math.max(1, ...banTop.map(h => h.appointmentsBooked));
    const hours: Cnt[] = (tr.appointmentsByHour || []).sort((a: Cnt, b: Cnt) => a.key.localeCompare(b.key)); const wdays: Cnt[] = [1, 2, 3, 4, 5, 6, 7].map(n => ({ key: String(n), count: ((tr.appointmentsByWeekday || []) as Cnt[]).find(x => x.key === String(n))?.count || 0 }));
    return <div className="bl-dash">
        <p className="bl-small" style={{ marginTop: 12 }}>{t('as_asof', { d: fd(s.generatedAt) })}</p>
        <div className="bl-kpis2">
            <Kpi k="people" tone="#3A6FF0" v={T.donors} label={t('as_k_donors')} note={t('d_withAcc', { n: T.donorsWithAccount })} d={last(tr.newDonorsByMonth)} />
            <Kpi k="check" tone="#28C76F" v={T.donorsEligibleToday} label={t('as_k_donorsEligibleToday')} note={t('d_eligRate', { p: pct(T.donorsEligibleToday, T.donors) })} />
            <Kpi k="drop" tone="#E63946" v={T.bloodRequests} label={t('as_k_bloodRequests')} note={t('d_vsPrev')} d={last(tr.bloodRequestsByMonth) - prev(tr.bloodRequestsByMonth)} />
            <Kpi k="flask" tone="#E63946" v={T.unitsRequested} label={t('as_k_unitsRequested')} note={t('d_vsPrev')} d={last(tr.unitsRequestedByMonth) - prev(tr.unitsRequestedByMonth)} />
            <Kpi k="cal" tone="#8B5CF6" v={T.appointmentsBooked} label={t('as_k_appointmentsBooked')} note={t('d_cancelRate', { p: pct(T.appointmentsCancelled, T.appointmentsBooked + T.appointmentsCancelled) })} />
            <Kpi k="hosp" tone="#14B8A6" v={T.hospitals} label={t('as_k_hospitals')} />
            <Kpi k="bank" tone="#F59E0B" v={T.banks} label={t('as_k_banks')} />
            <Kpi k="staff" tone="#7DB8FF" v={T.staffActive} label={t('as_k_staffActive')} note={t('d_staffPend', { n: T.staffPending + T.institutionRequestsPending })} />
        </div>
        <div className="bl-grid">
            <Panel wide title={t('d_reqTrend')} sub={t('d_last12')}><Area wide rows={tr.bloodRequestsByMonth || []} color="#E63946" label={mon} /></Panel>
            <Panel title={t('d_donTrend')} sub={t('d_last12')}><Area rows={tr.newDonorsByMonth || []} color="#3A6FF0" label={mon} /></Panel>
            <Panel title={t('d_unitsTrend')} sub={t('d_last12')}><Area rows={tr.unitsRequestedByMonth || []} color="#F59E0B" label={mon} /></Panel>
            <Panel title={t('d_apptTrend')} sub={t('d_last12')}><Area rows={tr.appointmentsByMonth || []} color="#8B5CF6" label={mon} /></Panel>
            <Panel title={t('d_btDonut')}>{s.people.donorsByBloodType.length ? <Donut rows={s.people.donorsByBloodType.map(x => ({ k: x.key, v: x.count }))} center={t('d_total')} /> : none}</Panel>
            <Panel title={t('d_reqStatus')}>{s.requestsByStatus.length ? <Donut rows={st(s.requestsByStatus)} colors={stColor(s.requestsByStatus)} center={t('d_total')} /> : none}</Panel>
            <Panel title={t('d_apptStatus')}>{any.appointmentsByStatus?.length ? <Donut rows={st(any.appointmentsByStatus)} colors={stColor(any.appointmentsByStatus)} center={t('d_total')} /> : none}</Panel>
            <Panel wide title={t('d_supply')}>{bt.length ? <div className="bl-gbars">{bt.map(b => <div key={b.type} className="g"><div className="bars"><i title={`${t('d_eligible')}: ${b.eligible}`} style={{ height: 100 * b.eligible / mxBt + '%', background: '#28C76F' }} /><i title={`${t('d_units')}: ${b.units}`} style={{ height: 100 * b.units / mxBt + '%', background: '#E63946' }} /></div><span dir="ltr">{b.type}</span><small dir="ltr">{b.eligible} / {b.units}</small></div>)}
                <div className="lg"><span><i style={{ background: '#28C76F' }} />{t('d_eligible')}</span><span><i style={{ background: '#E63946' }} />{t('d_units')}</span></div></div> : none}</Panel>
            <Panel title={t('d_map')} sub={t('d_mapSub')}><svg viewBox={`0 0 ${MAP_W} ${MAP_H}`} className="bl-tnmap" role="img"><path d={TN_PATH} fill="var(--b3)" stroke="var(--line)" strokeWidth="2" />
                {GOVS.map(g => { const r = s.regions.find(x => x.city === g.n); const p = project(g.lat, g.lon); const n = r ? r.donors : 0; return <g key={g.n}><circle cx={p.x} cy={p.y} r={n > 0 ? 6 + 26 * Math.sqrt(n / mxReg) : 3} fill={n > 0 ? '#E63946' : 'var(--gr)'} fillOpacity={n > 0 ? .55 : .5} stroke="#fff" strokeWidth="1"><title>{city(g.n)}: {n} · {r ? r.hospitals : 0} / {r ? r.banks : 0}</title></circle>{n > 0 && <text x={p.x} y={p.y + 4} textAnchor="middle" className="bl-mapn">{n}</text>}</g>; })}</svg></Panel>
            <Panel title={t('d_topReg')} sub={t('d_topRegSub')}>{topReg.length ? <div className="bl-bars">{topReg.map(r => <div className="bl-bar" key={r.city}><span>{city(r.city)}</span><span><i style={{ width: Math.max(2, 100 * r.donors / mxReg) + '%' }} /></span><em dir="ltr">{r.donors} · {r.hospitals}/{r.banks}</em></div>)}</div> : none}</Panel>
            <Panel title={t('d_wd')}><Cols rows={wdays} color="#14B8A6" label={wd} /></Panel>
            <Panel title={t('d_hr')}>{hours.length ? <Cols rows={hours} color="#7DB8FF" label={k => k + 'h'} /> : none}</Panel>
            <Panel title={t('d_topHos')}>{hosTop.length ? <div className="bl-bars">{hosTop.map(h => <div className="bl-bar" key={h.code}><span dir="auto">{h.name}</span><span><i style={{ width: Math.max(2, 100 * h.unitsRequested / hosMx) + '%', background: '#E63946' }} /></span><em dir="ltr">{h.unitsRequested}</em></div>)}</div> : none}</Panel>
            <Panel title={t('d_topBan')}>{banTop.length ? <div className="bl-bars">{banTop.map(h => <div className="bl-bar" key={h.code}><span dir="auto">{h.name}</span><span><i style={{ width: Math.max(2, 100 * h.appointmentsBooked / banMx) + '%', background: '#F59E0B' }} /></span><em dir="ltr">{h.appointmentsBooked}</em></div>)}</div> : none}</Panel>
        </div>
        <p className="bl-small" style={{ marginTop: 14 }}>{t('as_na')}{s.unmatched.bloodRequests + s.unmatched.appointments > 0 ? ' ' + t('as_unm', { n: s.unmatched.bloodRequests + s.unmatched.appointments }) : ''} {t('as_privacy')}</p>
    </div>;
}
function StatsView({ tab, s }: { tab: string; s: Stats | null }) {
    const { t } = useT();
    if (!s) return <p className="bl-muted">{t('loading')}</p>;
    return tab === 'over' ? <Dashboard s={s} /> : <StatsViewOld tab={tab} s={s} />;
}

/* ---------- Annuaire administrateur : donneurs, hôpitaux, banques du sang (lecture seule) ---------- */
const cityName = (t: (k: string) => string, c?: string) => !c ? '—' : (t('c_' + c) === 'c_' + c ? c : t('c_' + c));

function AdminDonors() {
    const { t } = useT(); const fd = useFmt();
    const [region, setRegion] = useState(''); const [rows, setRows] = useState<AdminDonorRow[] | null>(null); const [det, setDet] = useState<AdminDonorDetail | null>(null);
    useEffect(() => { setDet(null); setRows(null); adminDonors(region || undefined).then(r => setRows(r.status === 200 && Array.isArray(r.body) ? r.body : [])); }, [region]);
    const open = (id: number) => adminDonorDetail(id).then(r => { if (r.status === 200) setDet(r.body); });
    const stateOf = (v: AdminVisit) => v.outcome ? t('ba_s_' + v.outcome) : v.status;
    if (det) return <div>
        <p><button className="bl-link" onClick={() => setDet(null)}>{t('ad_back')}</button></p>
        <div className="bl-card">
            <h3 style={{ margin: '0 0 10px' }}>{det.fullName} <Bt t={det.bloodType} /></h3>
            <div className="bl-small" style={{ display: 'grid', gap: 4 }}>
                <span>{t('f_cin')} : <b dir="ltr">{det.cin || '—'}</b></span>
                <span>{t('f_email')} : <bdi dir="ltr">{det.email || '—'}</bdi></span>
                <span>{t('f_phone')} : <bdi dir="ltr">{det.phone || '—'}</bdi></span>
                <span>{t('ad_age')} : {det.age != null ? det.age : '—'}{det.birthDate ? <> · <span dir="ltr">{det.birthDate}</span></> : null}</span>
                <span>{t('f_city')} : {cityName(t, det.region)}</span>
                <span>{t('th_last')} : {det.lastDonation ? fd(det.lastDonation, false) : t('neverDonated')}</span>
                <span>{t('ad_donationsCount')} : <b dir="ltr">{det.donationsCount}</b></span>
            </div>
            <h4 style={{ margin: '16px 0 6px' }}>{t('ad_donations', { n: det.donationsCount })}</h4>
            {det.donations.length === 0 ? <p className="bl-muted">{t('ad_noAppts')}</p> : <ul className="bl-hist">{det.donations.map(v => <li key={v.appointmentId}><span className="bl-bt">{fd(v.scheduledAt)}</span><span style={{ flex: 1 }}>{v.bank}</span></li>)}</ul>}
            <h4 style={{ margin: '16px 0 6px' }}>{t('ad_appts')}</h4>
            {det.appointments.length === 0 ? <p className="bl-muted">{t('ad_noAppts')}</p> : <ul className="bl-hist">{det.appointments.map(v => <li key={v.appointmentId}><span className="bl-bt">{fd(v.scheduledAt)}</span><span style={{ flex: 1 }}>{v.bank}</span><span className="bl-muted">{stateOf(v)}</span></li>)}</ul>}
        </div>
    </div>;
    return <div>
        <p className="bl-small">{t('ad_donorHint')}</p>
        <div style={{ maxWidth: 360, marginBottom: 12 }}><Field label={t('dir_region')}><select value={region} onChange={x => setRegion(x.target.value)}><option value="">{t('ad_allRegions')}</option>{GOVS.map(g => <option key={g.n} value={g.n}>{t('c_' + g.n)}</option>)}</select></Field></div>
        {rows === null ? <p className="bl-muted">{t('loading')}</p> : rows.length === 0 ? <p className="bl-muted">{t('ad_noDonors')}</p> : <div className="bl-scroll"><table className="bl-tbl"><thead><tr><th>{t('th_donor')}</th><th>{t('f_cin')}</th><th className="num">{t('ad_age')}</th><th>{t('th_blood')}</th><th>{t('f_city')}</th></tr></thead>
            <tbody>{rows.map(d => <tr key={d.id}><td><button className="bl-link" onClick={() => open(d.id)}><b>{d.fullName}</b></button></td><td dir="ltr">{d.cin || '—'}</td><td className="num" dir="ltr">{d.age != null ? d.age : '—'}</td><td><Bt t={d.bloodType} /></td><td>{cityName(t, d.region)}</td></tr>)}</tbody></table></div>}
    </div>;
}

function AdminPlaces({ kind }: { kind: 'HOSPITAL' | 'BANK' }) {
    const { t } = useT();
    const [region, setRegion] = useState(''); const [rows, setRows] = useState<AdminPlaceRow[] | null>(null); const [det, setDet] = useState<AdminPlaceDetail | null>(null);
    useEffect(() => { setDet(null); setRows(null); adminPlaces(kind, region || undefined).then(r => setRows(r.status === 200 && Array.isArray(r.body) ? r.body : [])); }, [kind, region]);
    const open = (code: string) => adminPlaceDetail(kind, code).then(r => { if (r.status === 200) setDet(r.body); });
    if (det) return <div>
        <p><button className="bl-link" onClick={() => setDet(null)}>{t('ad_back')}</button></p>
        <div className="bl-card">
            <h3 style={{ margin: '0 0 4px' }}>{det.name}</h3>
            <p className="bl-small">{cityName(t, det.city)} · <bdi dir="ltr">{det.code}</bdi>{det.contactEmail ? <> · <bdi dir="ltr">{det.contactEmail}</bdi></> : null}</p>
            <div className="bl-kpis" style={{ marginTop: 8 }}>
                <div className="bl-kpi"><b dir="ltr">{det.staff.length}</b><span>{t('ad_staffList')}</span></div>
                <div className="bl-kpi"><b dir="ltr">{det.requestsTotal}</b><span>{t('ad_reqTotal')}</span></div>
                {det.kind === 'BANK' && <><div className="bl-kpi"><b dir="ltr">{det.appointmentsTotal}</b><span>{t('ad_apptsTotal')}</span></div>
                    <div className="bl-kpi"><b dir="ltr">{det.donationsValidated}</b><span>{t('ad_donValidated')}</span></div></>}
            </div>
            <h4 style={{ margin: '16px 0 6px' }}>{t('ad_staffList')}</h4>
            {det.staff.length === 0 ? <p className="bl-muted">{t('ad_noStaff')}</p> : <ul className="bl-hist">{det.staff.map(s => <li key={s.code}><span style={{ flex: 1 }}><b>{s.fullName}</b>{s.cin ? <> · <span dir="ltr" className="bl-muted">{s.cin}</span></> : null}<br /><span className="bl-small"><bdi dir="ltr">{s.email}</bdi></span></span><span className="bl-bt">{s.status}</span></li>)}</ul>}
            {det.kind === 'BANK' && <><h4 style={{ margin: '16px 0 6px' }}>{t('ad_stock')}</h4>
                {det.stock.length === 0 ? <p className="bl-muted">{t('ad_noStock')}</p> : <div className="bl-scroll"><table className="bl-tbl"><thead><tr><th>{t('th_blood')}</th><th className="num">{t('k_units')}</th><th className="num">{t('k_thr')}</th></tr></thead>
                    <tbody>{det.stock.map(s => <tr key={s.bloodType}><td><Bt t={s.bloodType} /></td><td className="num" dir="ltr">{s.units}</td><td className="num" dir="ltr">{s.threshold}</td></tr>)}</tbody></table></div>}</>}
        </div>
    </div>;
    return <div>
        <p className="bl-small">{t('ad_placeHint')}</p>
        <div style={{ maxWidth: 360, marginBottom: 12 }}><Field label={t('dir_region')}><select value={region} onChange={x => setRegion(x.target.value)}><option value="">{t('ad_allRegions')}</option>{GOVS.map(g => <option key={g.n} value={g.n}>{t('c_' + g.n)}</option>)}</select></Field></div>
        {rows === null ? <p className="bl-muted">{t('loading')}</p> : rows.length === 0 ? <p className="bl-muted">{t('ad_noPlaces')}</p> : <ul className="bl-hist">{rows.map(p => <li key={p.code}><span style={{ flex: 1 }}><button className="bl-link" onClick={() => open(p.code)}><b>{p.name}</b></button></span><span className="bl-muted">{cityName(t, p.city)}</span><span className="bl-bt">{t('ad_staffList')} · {p.staffCount}</span></li>)}</ul>}
    </div>;
}

export function AdminPage() {
    const { t } = useT(); const fd = useFmt();
    const [on, setOn] = useState(adminLoggedIn()); const [pw, setPw] = useState(''); const [aem, setAem] = useState(''); const [bad, setBad] = useState<'' | 'wrong' | 'off' | 'lock' | 'down'>(''); const [busy, setBusy] = useState(false);
    const [rows, setRows] = useState<AccountReq[] | null>(null); const [granted, setGranted] = useState<(Granted & { name: string }) | null>(null); const [fail, setFail] = useState(false);
    const [rej, setRej] = useState<number | null>(null); const [note, setNote] = useState(''); const [stf, setStf] = useState<AdminStaffRow[]>([]); const [stats, setStats] = useState<Stats | null>(null); const [tab, setTab] = useState('over');
    const load = () => { adminStats().then(r => { if (r.status === 200) setStats(r.body); }); adminStaff().then(r => { if (r.status === 200) setStf(r.body); }); return adminList().then(r => { if (r.status === 200) { setRows(r.body); setFail(false); } else if (r.status === 401 || r.status === 403) { adminLogout(); setOn(false); } else setFail(true); }); };
    useEffect(() => { if (on) load(); }, [on]);
    const enter = async () => { setBusy(true); const s = await adminLogin(aem, pw); setBusy(false); setPw(''); if (s === 200) { setBad(''); setOn(true); } else setBad(s === 503 ? 'off' : s === 429 ? 'lock' : s === 0 ? 'down' : 'wrong'); };
    const approve = async (r: AccountReq) => { setBusy(true); const x = await adminApprove(r.id); setBusy(false); if (x.status === 200) { setGranted({ ...x.body, name: r.institutionName }); load(); } else setFail(true); };
    const stApprove = async (c: string) => { setBusy(true); const x = await adminStaffApprove(c); setBusy(false); if (x.status === 200) load(); else setFail(true); };
    const stRemove = async (c: string) => { setBusy(true); const x = await adminStaffRemove(c); setBusy(false); if (x.status === 200) load(); else setFail(true); };
    const reject = async (r: AccountReq) => { setBusy(true); const x = await adminReject(r.id, note); setBusy(false); setRej(null); setNote(''); if (x.status === 200) load(); else setFail(true); };
    if (!on) return <div style={{ maxWidth: 460 }}>
        <div className="bl-eyebrow">{t('ad_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('ad_title')}</h1><p className="bl-sub">{t('ad_loginSub')}</p>
        <div className="bl-card" style={{ marginTop: 18 }}>
            <Field label={t('f_email')}><input type="email" dir="ltr" autoComplete="username" value={aem} onChange={x => { setAem(x.target.value); setBad(''); }} /></Field>
            <Field label={t('lg_pw')}><input type="password" autoComplete="current-password" value={pw} onChange={x => { setPw(x.target.value); setBad(''); }} onKeyDown={x => { if (x.key === 'Enter' && pw && aem) enter(); }} /></Field>
            <p style={{ marginTop: 14 }}><button className="bl-btn" disabled={busy || !pw || !aem} onClick={enter}>{t('lg_btn')}</button></p>
            <div style={{ marginTop: 14 }}>{bad === 'wrong' && <Notice tone="bad" title={t('ad_wrong')} />}{bad === 'off' && <Notice tone="bad" title={t('ad_off')} />}{bad === 'lock' && <Notice tone="bad" title={t('ad_lock')} />}{bad === 'down' && <Down />}</div>
        </div>
    </div>;
    const pend = (rows || []).filter(r => r.status === 'PENDING'), done = (rows || []).filter(r => r.status !== 'PENDING');
    return <div>
        <div className="bl-eyebrow">{t('ad_eyebrow')}</div><h1 className="bl-h2 bl-title">{t('ad_title')}</h1><p className="bl-sub">{t('ad_sub')}</p>
        <p><button className="bl-btn ghost sm" onClick={() => { adminLogout(); setOn(false); setRows(null); setGranted(null); }}>{t('logout')}</button></p>
        {granted && <div style={{ margin: '14px 0' }}><Notice tone="ok" title={t('ad_grantedTitle', { name: granted.name })}>
            <span className="bl-small" style={{ display: 'block' }}>{t('ad_grantedText')}</span>
            <span style={{ display: 'block', marginTop: 8 }}>{t('lg_code')} : <b dir="ltr">{granted.code}</b></span>
            <span style={{ display: 'block' }}>{t('ra_email')} : <b dir="ltr">{granted.email}</b></span>
            {granted.initialPassword ? <span style={{ display: 'block' }}>{t('lg_pw')} : <b dir="ltr">{granted.initialPassword}</b></span> : <span className="bl-small" style={{ display: 'block', marginTop: 6 }}>{t('ad_ownPw')}</span>}</Notice></div>}
        {fail && <Down />}
        <div className="bl-tabs bl-tabs-wrap" role="tablist">{[['over', t('as_over')], ['reg', t('as_reg')], ['ban', t('as_ban')], ['adon', t('ad_donors')], ['ahos', t('ad_hosp')], ['aban', t('ad_banks')], ['req', t('as_req') + (pend.length + stf.filter(s => s.status === 'PENDING').length ? ' (' + (pend.length + stf.filter(s => s.status === 'PENDING').length) + ')' : '')]].map(([k, l]) => <button key={k} role="tab" aria-selected={tab === k} onClick={() => setTab(k)}>{l}</button>)}</div>
        {tab === 'adon' ? <AdminDonors /> : tab === 'ahos' ? <AdminPlaces kind="HOSPITAL" /> : tab === 'aban' ? <AdminPlaces kind="BANK" /> : tab !== 'req' ? <StatsView tab={tab} s={stats} /> : !rows ? <p className="bl-muted">{t('loading')}</p> : <>
            <h3 style={{ margin: '18px 0 8px' }}>{t('ad_pending', { n: pend.length })}</h3>
            {pend.length === 0 ? <p className="bl-muted">{t('ad_none')}</p> : <ul className="bl-hist">{pend.map(r => <li key={r.id} style={{ display: 'block' }}>
                <b>{r.institutionName}</b> <span className="bl-bt">{t(r.kind === 'HOSPITAL' ? 'ra_k_hospital' : 'ra_k_bank')}</span>
                <div className="bl-small">{t('c_' + r.city)} · {r.contactName} · <bdi dir="ltr">{r.email}</bdi></div>
                <div className="bl-small">{t('ra_proof')} : <bdi dir="ltr">{r.proofNumber}</bdi> · {fd(r.createdAt)}</div>
                {rej === r.id ? <div style={{ marginTop: 8 }}><Field label={t('ad_noteLabel')}><input value={note} maxLength={300} onChange={x => setNote(x.target.value)} /></Field>
                    <button className="bl-btn sm" disabled={busy} onClick={() => reject(r)}>{t('ad_confirmReject')}</button>{' '}<button className="bl-btn ghost sm" onClick={() => setRej(null)}>{t('ad_cancel')}</button></div>
                    : <div style={{ marginTop: 8 }}><button className="bl-btn sm" disabled={busy} onClick={() => approve(r)}>{t('ad_approve')}</button>{' '}<button className="bl-btn ghost sm" onClick={() => { setRej(r.id); setNote(''); }}>{t('ad_reject')}</button></div>}
            </li>)}</ul>}
            <h3 style={{ margin: '22px 0 8px' }}>{t('ad_staffPend', { n: stf.filter(s => s.status === 'PENDING').length })}</h3>
            {stf.filter(s => s.status === 'PENDING').length === 0 ? <p className="bl-muted">{t('ad_staffNone')}</p> : <ul className="bl-hist">{stf.filter(s => s.status === 'PENDING').map(s => <li key={s.code} style={{ display: 'block' }}>
                <b>{s.name}</b> <span className="bl-bt">{t(s.role === 'HOSPITAL' ? 'ra_k_hospital' : 'ra_k_bank')}</span>
                <div className="bl-small">{s.placeName} · <bdi dir="ltr">{s.email}</bdi> · {fd(s.createdAt)}</div>
                <div style={{ marginTop: 8 }}><button className="bl-btn sm" disabled={busy} onClick={() => stApprove(s.code)}>{t('ad_approve')}</button>{' '}<button className="bl-btn ghost sm" disabled={busy} onClick={() => stRemove(s.code)}>{t('ad_reject')}</button></div>
            </li>)}</ul>}
            {done.length > 0 && <><h3 style={{ margin: '22px 0 8px' }}>{t('ad_done')}</h3>
                <ul className="bl-hist">{done.map(r => <li key={r.id}><span className={'bl-bt ' + (r.status === 'APPROVED' ? 'bl-ok' : '')}>{t(r.status === 'APPROVED' ? 'ad_approved' : 'ad_rejected')}</span><span><b>{r.institutionName}</b> · {t('c_' + r.city)}{r.placeCode ? <> · <bdi dir="ltr">{r.placeCode}</bdi></> : null}{r.note ? <><br /><span className="bl-muted">{r.note}</span></> : null}</span></li>)}</ul></>}
        </>}
    </div>;
}
