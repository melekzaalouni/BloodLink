-- BloodLink : CIN de TEST pour les comptes de test (a lancer APRES seed.sql). Rejouable sans doublon.
-- Les comptes de test crees par seed.sql n'ont pas de CIN : ils se connectent encore avec e-mail + mot de passe.
-- Ce fichier leur ajoute un CIN (8 chiffres, faux) pour essayer la connexion CIN + e-mail + mot de passe
-- et l'affichage de l'age (date de naissance). Ne modifie rien si un CIN existe deja.
UPDATE donors d SET cin = v.cin, birth_date = CAST(v.b AS DATE) FROM (VALUES
 ('donneur.sousse1@test.bloodlink.tn','10000001','1994-03-12'),
 ('donneur.sousse2@test.bloodlink.tn','10000002','1999-07-25'),
 ('donneur.tunis1@test.bloodlink.tn','10000003','1987-11-02'),
 ('donneur.tunis2@test.bloodlink.tn','10000004','2001-05-30'),
 ('donneur.sfax1@test.bloodlink.tn','10000005','1996-09-18'),
 ('donneur.sfax2@test.bloodlink.tn','10000006','1990-01-08')
) AS v(email, cin, b) WHERE d.email = v.email AND d.cin IS NULL;

UPDATE staff_members s SET cin = '10000011' WHERE s.code = 'H-T01-S1' AND s.cin IS NULL;
