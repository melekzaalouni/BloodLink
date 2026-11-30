-- BloodLink : DONNEES DE TEST (a ne jamais utiliser en production).
-- Tout est marque TEST : e-mails en @test.bloodlink.tn, codes H-T.., B-T.., noms "TEST".
-- Les mots de passe sont stockes sous forme de hash (PBKDF2, genere avec la classe PasswordHasher du module access).
-- Mots de passe en clair : voir README-test.md. Rejouable sans doublon. Effacer : wipe.sql.
-- A lancer APRES le premier demarrage de donor-service (c'est lui qui cree les tables).

-- 1) Hopitaux et banques (table places) -------------------------------------------
INSERT INTO places (kind, code, name, city, latitude, longitude, contact_email)
SELECT v.kind, v.code, v.name, v.city, v.lat, v.lon, v.email FROM (VALUES
 ('HOSPITAL','H-T01','Hôpital TEST Sousse','Sousse',35.8256,10.6084,'medecin.sousse@test.bloodlink.tn'),
 ('HOSPITAL','H-T02','Hôpital TEST Tunis','Tunis',36.8065,10.1815,'medecin.tunis@test.bloodlink.tn'),
 ('HOSPITAL','H-T03','Hôpital TEST Sfax','Sfax',34.7406,10.7603,'medecin.sfax@test.bloodlink.tn'),
 ('BANK','B-T01','Banque de sang TEST Sousse','Sousse',35.8256,10.6084,'banque.sousse@test.bloodlink.tn'),
 ('BANK','B-T02','Banque de sang TEST Tunis','Tunis',36.8065,10.1815,'banque.tunis@test.bloodlink.tn'),
 ('BANK','B-T03','Banque de sang TEST Sfax','Sfax',34.7406,10.7603,'banque.sfax@test.bloodlink.tn')
) AS v(kind, code, name, city, lat, lon, email)
WHERE NOT EXISTS (SELECT 1 FROM places p WHERE p.kind = v.kind AND p.code = v.code);

INSERT INTO credentials (role, code, password_hash)
SELECT v.role, v.code, v.h FROM (VALUES
 ('HOSPITAL','H-T01','120000:7QmNIBw3QKGhVLmzU0xlXQ==:A31ZKL1R8RPwN5F3XDDOt+4jxoumZrK0b6DdLXGR3/I='),('HOSPITAL','H-T02','120000:7QmNIBw3QKGhVLmzU0xlXQ==:A31ZKL1R8RPwN5F3XDDOt+4jxoumZrK0b6DdLXGR3/I='),('HOSPITAL','H-T03','120000:7QmNIBw3QKGhVLmzU0xlXQ==:A31ZKL1R8RPwN5F3XDDOt+4jxoumZrK0b6DdLXGR3/I='),
 ('BANK','B-T01','120000:7MPSurQbDh6Z6bmcx2tRMA==:AZU0jee1IlxdjobNMkDjqmPwUW6D/zuMCHTGxSVWO4A='),('BANK','B-T02','120000:7MPSurQbDh6Z6bmcx2tRMA==:AZU0jee1IlxdjobNMkDjqmPwUW6D/zuMCHTGxSVWO4A='),('BANK','B-T03','120000:7MPSurQbDh6Z6bmcx2tRMA==:AZU0jee1IlxdjobNMkDjqmPwUW6D/zuMCHTGxSVWO4A=')
) AS v(role, code, h)
WHERE NOT EXISTS (SELECT 1 FROM credentials c WHERE c.role = v.role AND c.code = v.code);

-- 2) Donneurs (table donors) : 2 a Sousse, 2 a Tunis, 2 a Sfax ---------------------
INSERT INTO donors (full_name, email, phone, blood_type, last_donation, created_at)
SELECT v.n, v.e, v.p, v.b, CAST(v.d AS DATE), CURRENT_TIMESTAMP FROM (VALUES
 ('Donneur TEST Sousse 1','donneur.sousse1@test.bloodlink.tn','+21620000001','O+','2026-06-01'),
 ('Donneur TEST Sousse 2','donneur.sousse2@test.bloodlink.tn','+21620000002','A+',NULL),
 ('Donneur TEST Tunis 1','donneur.tunis1@test.bloodlink.tn','+21620000003','B+',NULL),
 ('Donneur TEST Tunis 2','donneur.tunis2@test.bloodlink.tn','+21620000004','O-','2026-05-10'),
 ('Donneur TEST Sfax 1','donneur.sfax1@test.bloodlink.tn','+21620000005','AB+',NULL),
 ('Donneur TEST Sfax 2','donneur.sfax2@test.bloodlink.tn','+21620000006','A-',NULL)
) AS v(n, e, p, b, d)
WHERE NOT EXISTS (SELECT 1 FROM donors x WHERE x.email = v.e);

-- Profil de connexion : code personnel = D- + (1000 + numero du donneur), comme dans l'application.
INSERT INTO donor_profiles (donor_id, code, city, latitude, longitude)
SELECT d.id, 'D-' || CAST(1000 + d.id AS VARCHAR(10)), v.city, v.lat, v.lon
FROM donors d JOIN (VALUES
 ('donneur.sousse1@test.bloodlink.tn','Sousse',35.8256,10.6084),('donneur.sousse2@test.bloodlink.tn','Sousse',35.8256,10.6084),
 ('donneur.tunis1@test.bloodlink.tn','Tunis',36.8065,10.1815),('donneur.tunis2@test.bloodlink.tn','Tunis',36.8065,10.1815),
 ('donneur.sfax1@test.bloodlink.tn','Sfax',34.7406,10.7603),('donneur.sfax2@test.bloodlink.tn','Sfax',34.7406,10.7603)
) AS v(email, city, lat, lon) ON v.email = d.email
WHERE NOT EXISTS (SELECT 1 FROM donor_profiles p WHERE p.donor_id = d.id);

INSERT INTO credentials (role, code, password_hash)
SELECT 'DONOR', p.code, '120000:Vpov4URIHvutcaBiL9AvIA==:KTKvtyECAbQzXiHhvjtvE/o6lvb/KC9IKSsThy7v3Yg='
FROM donor_profiles p JOIN donors d ON d.id = p.donor_id
WHERE d.email LIKE '%@test.bloodlink.tn'
  AND NOT EXISTS (SELECT 1 FROM credentials c WHERE c.role = 'DONOR' AND c.code = p.code);

-- 3) Demandes de sang (table blood_requests) : le nom doit etre celui de l'hopital -----
INSERT INTO blood_requests (hospital_name, blood_type, units, status, created_at)
SELECT v.h, v.b, v.u, 'PENDING', CURRENT_TIMESTAMP FROM (VALUES
 ('Hôpital TEST Sousse','O+',4),('Hôpital TEST Sousse','A+',2),
 ('Hôpital TEST Tunis','B+',3),('Hôpital TEST Sfax','AB+',1)
) AS v(h, b, u)
WHERE NOT EXISTS (SELECT 1 FROM blood_requests r WHERE r.hospital_name = v.h AND r.blood_type = v.b);

-- 4) Demandes de compte en attente (table account_requests) : visibles dans l'espace administrateur ----
INSERT INTO account_requests (kind, institution_name, city, contact_name, email, proof_number, status, created_at)
SELECT v.k, v.n, v.c, v.p, v.e, v.r, 'PENDING', CURRENT_TIMESTAMP FROM (VALUES
 ('HOSPITAL','Hôpital TEST Gabès','Gabès','Responsable TEST Gabès','demande.gabes@test.bloodlink.tn','TEST-RNE-0001'),
 ('BANK','Banque de sang TEST Gafsa','Gafsa','Responsable TEST Gafsa','demande.gafsa@test.bloodlink.tn','TEST-RNE-0002')
) AS v(k, n, c, p, e, r)
WHERE NOT EXISTS (SELECT 1 FROM account_requests a WHERE a.email = v.e);

-- 5) Un docteur invite par l'hopital H-T01 (table staff_members) : connexion avec le role Hopital, code H-T01-S1 ----
INSERT INTO staff_members (role, place_code, code, full_name, email, created_at)
SELECT 'HOSPITAL', 'H-T01', 'H-T01-S1', 'Docteur TEST Sousse', 'docteur.sousse@test.bloodlink.tn', CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM staff_members s WHERE s.code = 'H-T01-S1');
INSERT INTO credentials (role, code, password_hash)
SELECT 'HOSPITAL', 'H-T01-S1', '120000:7QmNIBw3QKGhVLmzU0xlXQ==:A31ZKL1R8RPwN5F3XDDOt+4jxoumZrK0b6DdLXGR3/I='
WHERE NOT EXISTS (SELECT 1 FROM credentials c WHERE c.role = 'HOSPITAL' AND c.code = 'H-T01-S1');
