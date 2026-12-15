import { ReactNode } from 'react';

export const Field = ({ label, err, children }: { label: string; err?: string; children: ReactNode }) =>
    <label className={'bl-f' + (err ? ' bad' : '')}><span>{label}</span>{children}{err && <small>{err}</small>}</label>;

export type Tone = 'ok' | 'wait' | 'bad';
export const Notice = ({ tone, title, children }: { tone: Tone; title: string; children?: ReactNode }) =>
    <div className={'bl-notice ' + tone} role="status" aria-live="polite"><i /><div><b>{title}</b>{children}</div></div>;
