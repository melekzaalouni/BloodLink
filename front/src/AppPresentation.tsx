import React from 'react';
import { Lang, LOCALE } from './i18n';
import { Notice } from './FormUi';

export const I18n = React.createContext<{ lang: Lang; t: (k: string, v?: Record<string, any>) => string }>({ lang: 'fr', t: (k: string) => k });
export const useT = () => React.useContext(I18n);
export const useFmt = () => { const { lang } = useT(); return (s?: string, long = true) => s ? new Date(s).toLocaleDateString(LOCALE[lang], { day: 'numeric', month: long ? 'long' : 'short', year: 'numeric' }) : '—'; };
export const Bt = ({ t }: { t: string }) => <span className={'bl-bt' + (t.endsWith('-') ? ' r' : '')} dir="ltr">{t}</span>;
export const Down = () => { const { t } = useT(); return <Notice tone="bad" title={t('e_down')}>{t('e_downText')}</Notice>; };
