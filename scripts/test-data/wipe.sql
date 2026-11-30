-- Efface UNIQUEMENT les donnees de test de seed.sql (tout ce qui est en @test.bloodlink.tn, H-T.., B-T.., "TEST").
DELETE FROM appointments WHERE donor_id IN (SELECT id FROM donors WHERE email LIKE '%@test.bloodlink.tn');
DELETE FROM credentials WHERE role = 'DONOR' AND code IN (SELECT p.code FROM donor_profiles p JOIN donors d ON d.id = p.donor_id WHERE d.email LIKE '%@test.bloodlink.tn');
DELETE FROM donor_profiles WHERE donor_id IN (SELECT id FROM donors WHERE email LIKE '%@test.bloodlink.tn');
DELETE FROM donors WHERE email LIKE '%@test.bloodlink.tn';
DELETE FROM credentials WHERE (role = 'HOSPITAL' AND code LIKE 'H-T%') OR (role = 'BANK' AND code LIKE 'B-T%');
DELETE FROM places WHERE (kind = 'HOSPITAL' AND code LIKE 'H-T%') OR (kind = 'BANK' AND code LIKE 'B-T%');
DELETE FROM blood_requests WHERE hospital_name LIKE 'Hôpital TEST %';
DELETE FROM credentials WHERE role = 'HOSPITAL' AND code LIKE 'H-T%-S%';
DELETE FROM staff_members WHERE email LIKE '%@test.bloodlink.tn';
DELETE FROM account_requests WHERE email LIKE '%@test.bloodlink.tn' OR proof_number LIKE 'TEST-%';
