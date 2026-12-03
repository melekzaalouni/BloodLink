-- BloodLink : rendez-vous de TEST pour essayer la validation (page "Rendez-vous" de la banque).
-- A lancer APRES seed.sql. Rejouable sans doublon. Les dates sont relatives a aujourd'hui :
--   2 rendez-vous passes (a valider), 1 passe pour une 2e banque, 1 a venir (pas encore validable).
-- Connexion : banque B-T01 (voir README-test.md). Les noms a retaper sont ceux des donneurs TEST.
-- Pour tout effacer : DELETE FROM donation_validations WHERE bank_code LIKE 'B-T%';
--   puis DELETE FROM appointments WHERE bank_name LIKE 'Banque de sang TEST%';
INSERT INTO appointments (donor_id, bank_name, scheduled_at, status)
SELECT d.id, v.bank, CAST(CURRENT_DATE + v.dayshift AS TIMESTAMP) + CAST(v.hour || ' hours' AS INTERVAL), 'BOOKED'
FROM (VALUES
 ('donneur.sousse2@test.bloodlink.tn','Banque de sang TEST Sousse',-3,9),
 ('donneur.sousse1@test.bloodlink.tn','Banque de sang TEST Sousse',-1,10),
 ('donneur.tunis1@test.bloodlink.tn','Banque de sang TEST Tunis',-2,11),
 ('donneur.sfax1@test.bloodlink.tn','Banque de sang TEST Sousse',4,9)
) AS v(email, bank, dayshift, hour)
JOIN donors d ON d.email = v.email
WHERE NOT EXISTS (SELECT 1 FROM appointments a WHERE a.donor_id = d.id AND a.bank_name = v.bank AND a.scheduled_at = CAST(CURRENT_DATE + v.dayshift AS TIMESTAMP) + CAST(v.hour || ' hours' AS INTERVAL));
