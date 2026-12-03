import { GOVS } from './regions';
export const TYPES = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'];
export const BLOOD_RE = /^(A|B|AB|O)[+-]$/;
export const PHONE_RE = /^\+?[0-9]{8,15}$/;
export const MSG = {
    blood: 'bloodType must be A, B, AB or O followed by + or -',
    phone: 'phone must contain 8 to 15 digits, optional leading +',
};
export type Donor = { id: number; code?: string; city?: string; fullName: string; email: string; phone?: string; bloodType: string; lastDonation?: string; cin?: string; birthDate?: string };
export type Appt = { id: number; donorId: number; bankName: string; scheduledAt: string; status: 'BOOKED' | 'CANCELLED' };
export type Req = { id: number; hospitalCode?: string; hospitalName: string; bloodType: string; units: number; status: string; stockKnown: boolean | null; degraded: boolean; externalRef?: number; createdAt: string };
export type Stock = { bloodType: string; units: number; threshold: number };
export type Res<T = any> = { status: number; body?: T; fields?: Record<string, string>; note?: string; extra?: any; ms: number; method: string; path: string };

export const seedDonors: Donor[] = [];
export const seedStock: Stock[] = [];
export const seedAppts: Appt[] = [];

export type City = { n: string; lat: number; lon: number };
export const CITIES: City[] = GOVS.map(g => ({ n: g.n, lat: g.lat, lon: g.lon }));
export const cityOf = (n?: string) => CITIES.find(c => c.n === n);
export type Place = { code: string; name: string; city: string; email: string };
export const seedHospitals: Place[] = [];
export const seedBanks: Place[] = [];
export type Role = 'donor' | 'hospital' | 'bank';
export type Account = { role: Role; code: string; name: string; email: string; city: string; donorId?: number; cin?: string };
export const km = (a: { lat: number; lon: number }, b: { lat: number; lon: number }) => {
    const r = (x: number) => x * Math.PI / 180, dl = r(b.lat - a.lat), dn = r(b.lon - a.lon);
    const h = Math.sin(dl / 2) ** 2 + Math.cos(r(a.lat)) * Math.cos(r(b.lat)) * Math.sin(dn / 2) ** 2;
    return 6371 * 2 * Math.asin(Math.sqrt(h));
};

/* Créneaux de rendez-vous (exemple) : toutes les 30 minutes. */
export const SLOTS = ['09:00', '09:30', '10:00', '10:30', '11:00', '11:30', '14:00', '14:30', '15:00', '15:30', '16:00', '16:30'];
