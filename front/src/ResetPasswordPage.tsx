import { FormEvent, useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { completePasswordReset, isLive } from './api';

export function ResetPasswordPage({ t, onReset }: { t: (key: string) => string; onReset: () => void }) {
    const location = useLocation();
    const navigate = useNavigate();
    const [token, setToken] = useState('');
    const [next, setNext] = useState('');
    const [confirm, setConfirm] = useState('');
    const [message, setMessage] = useState('');
    const [busy, setBusy] = useState(false);
    const [done, setDone] = useState(false);

    useEffect(() => {
        if (!location.search) return;
        const supplied = new URLSearchParams(location.search).get('token') ?? '';
        setToken(/^[A-Za-z0-9_-]{43}$/.test(supplied) ? supplied : '');
        // Don't leave the recovery secret in the address bar or browser history.
        navigate('/reinitialiser', { replace: true });
    }, [location.search, navigate]);

    async function submit(event: FormEvent) {
        event.preventDefault();
        if (busy || !token) return;
        if (next !== confirm || next.length < 8 || next.length > 72 || !next.trim()) {
            setMessage('reset_mismatch');
            return;
        }
        setBusy(true);
        const status = await completePasswordReset(token, next);
        setBusy(false);
        if (status === 204) {
            setNext(''); setConfirm(''); setToken(''); setDone(true); setMessage('reset_done'); onReset();
        } else {
            setMessage(status === 429 ? 'reset_limited' : status === 400 ? 'reset_invalid' : 'reset_unavailable');
        }
    }

    return <section className="bl-card" style={{ maxWidth: 560, margin: '0 auto' }}>
        <h1 className="bl-h2">{t('reset_title')}</h1>
        {isLive && token && !done ? <form onSubmit={submit}>
            <label className="bl-f"><span>{t('pw_new')}</span><input type="password" autoComplete="new-password" dir="ltr" required minLength={8} maxLength={72} value={next} onChange={e => setNext(e.target.value)} /></label>
            <label className="bl-f"><span>{t('reset_confirm')}</span><input type="password" autoComplete="new-password" dir="ltr" required minLength={8} maxLength={72} value={confirm} onChange={e => setConfirm(e.target.value)} /></label>
            <button type="submit" className="bl-btn" disabled={busy}>{t('pw_btn')}</button>
        </form> : null}
        {(message || (!token && !location.search)) && <p role="status">{t(message || 'reset_invalid')}</p>}
        <p><Link className="bl-link" to="/connexion">{t('navLogin')}</Link></p>
    </section>;
}
