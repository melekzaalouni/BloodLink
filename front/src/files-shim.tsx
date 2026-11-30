/* Remplace le module "@instinct/files" (propre à la page de prévisualisation) pour un hébergement normal.
   Routage par "#" : marche sur GitHub Pages sans réglage. Les choix (langue, thème, session) restent dans le navigateur. */
import React, { useCallback, useState } from 'react';
import { HashRouter, NavLink as RNavLink, Link as RLink, Route as RRoute, Routes as RRoutes } from 'react-router-dom';

export const FileRouter = ({ children }: { children: React.ReactNode }) => <HashRouter>{children}</HashRouter>;
export const NavLink = RNavLink;
export const Link = RLink;
export const Route = RRoute;
export const Routes = RRoutes;

export function useLocalState<T>(key: string, initial: T): [T, (v: T | ((o: T) => T)) => void, { ready: boolean; saved: boolean }] {
  const [v, setV] = useState<T>(() => { try { const s = localStorage.getItem(key); return s ? (JSON.parse(s) as T) : initial; } catch { return initial; } });
  const set = useCallback((n: T | ((o: T) => T)) => {
    setV(o => { const x = typeof n === 'function' ? (n as (o: T) => T)(o) : n; try { localStorage.setItem(key, JSON.stringify(x)); } catch { /* stockage refusé : on garde en mémoire */ } return x; });
  }, [key]);
  return [v, set, { ready: true, saved: true }];
}
