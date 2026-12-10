import React, { useEffect, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { cityOf } from './data';

export type LivePt = { key: string; kind: 'hospital' | 'bank'; name: string; city: string };
type Props = { loc: { lat: number; lon: number }; pts: LivePt[]; sel: string; onSel: (k: string) => void; label: string; onFail: () => void };

const pin = (kind: 'hospital' | 'bank', on: boolean) => L.divIcon({
  className: 'bl-pt ' + kind + (on ? ' on' : ''), iconSize: [36, 36], iconAnchor: [18, 18],
  html: `<svg width="36" height="36" viewBox="-18 -18 36 36"><circle r="${on ? 15 : 13}"/>${kind === 'hospital' ? '<path d="M-6 0H6M0 -6V6"/>' : '<rect x="-5.5" y="-5.5" width="11" height="11" rx="1.5"/>'}</svg>`,
});
const meIcon = L.divIcon({ className: 'bl-me', iconSize: [44, 44], iconAnchor: [22, 22], html: '<svg width="44" height="44" viewBox="-22 -22 44 44"><circle class="halo" r="20"/><circle r="8"/></svg>' });

/* Vraie carte OpenStreetMap (Leaflet). Si les tuiles ne se chargent pas (hors ligne), onFail() affiche la carte simplifiée. */
export function LiveMap({ loc, pts, sel, onSel, label, onFail }: Props) {
  const el = useRef<HTMLDivElement>(null); const map = useRef<L.Map | null>(null); const layer = useRef<L.LayerGroup | null>(null); const me = useRef<L.Marker | null>(null);
  const [ok, setOk] = useState(false);
  useEffect(() => {
    const m = L.map(el.current!, { zoomControl: true, attributionControl: true }).setView([loc.lat, loc.lon], 9);
    let errs = 0, loaded = 0;
    const tiles = L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 18, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' }).addTo(m);
    tiles.on('tileload', () => { loaded++; setOk(true); });
    tiles.on('tileerror', () => { errs++; if (errs >= 4 && loaded === 0) onFail(); });
    layer.current = L.layerGroup().addTo(m); map.current = m;
    return () => { m.remove(); map.current = null; };
  }, []);
  useEffect(() => {
    const m = map.current; if (!m) return;
    if (me.current) me.current.remove();
    me.current = L.marker([loc.lat, loc.lon], { icon: meIcon, keyboard: false, zIndexOffset: 1000, interactive: false }).addTo(m);
    m.setView([loc.lat, loc.lon], m.getZoom());
  }, [loc.lat, loc.lon]);
  useEffect(() => {
    const g = layer.current; if (!g) return; g.clearLayers();
    pts.forEach(p => {
      const c = cityOf(p.city); if (!c) return;
      const n = pts.filter(q => q.city === p.city); const k = n.indexOf(p); const a = (k / Math.max(1, n.length)) * 2 * Math.PI; const r = n.length > 1 ? 0.04 : 0;
      const mk = L.marker([c.lat + Math.sin(a) * r, c.lon + Math.cos(a) * r], { icon: pin(p.kind, sel === p.key), title: p.name, alt: p.name, riseOnHover: true });
      mk.on('click', () => onSel(p.key)); mk.addTo(g);
    });
  }, [pts, sel]);
  return <div ref={el} className="bl-live" role="region" aria-label={label} data-ready={ok ? '1' : '0'} />;
}
