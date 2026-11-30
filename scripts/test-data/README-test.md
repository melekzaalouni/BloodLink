# Données de TEST BloodLink (base donor-db)

Fichiers : `seed.sql` (ajoute les données de test), `wipe.sql` (efface seulement ces données), ce guide.
Rien n'est lancé automatiquement par `docker compose up`. Tout est marqué TEST : e-mails en `@test.bloodlink.tn`, codes `H-T..`, `B-T..`, noms contenant « TEST ».

## 1. Démarrer
    cp .env.example .env
    docker compose up --build -d
    docker compose ps          (attendre que donor-service soit "healthy" : il crée les tables au premier démarrage)

## 2. Ajouter les données de test
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/seed.sql
(Si tu as changé DONOR_DB_USER / DONOR_DB_NAME dans .env, remplace `donor` et `donor_db`.) Rejouable sans doublon.
Variables du serveur (CORS, secret, administrateur) : voir README.md, section « Ajouts du backend ».
Pour l'espace administrateur, le serveur doit avoir BLOODLINK_ACCESS_ADMIN_PASSWORD (par exemple dans docker-compose.override.yml, jamais dans un fichier versionné).

## 3. Comptes de test
Mots de passe : hôpitaux et docteur `TestHopital2026`, banques `TestBanque2026`, donneurs `TestDonneur2026`. Administrateur : la valeur que tu as mise dans BLOODLINK_ACCESS_ADMIN_PASSWORD.

| Rôle | Code | E-mail | Ville |
|---|---|---|---|
| Hôpital (responsable) | H-T01 | medecin.sousse@test.bloodlink.tn | Sousse |
| Hôpital (responsable) | H-T02 | medecin.tunis@test.bloodlink.tn | Tunis |
| Hôpital (responsable) | H-T03 | medecin.sfax@test.bloodlink.tn | Sfax |
| Hôpital (docteur invité par H-T01) | H-T01-S1 | docteur.sousse@test.bloodlink.tn | Sousse |
| Banque | B-T01 | banque.sousse@test.bloodlink.tn | Sousse |
| Banque | B-T02 | banque.tunis@test.bloodlink.tn | Tunis |
| Banque | B-T03 | banque.sfax@test.bloodlink.tn | Sfax |
| Donneur | D-1001 | donneur.sousse1@test.bloodlink.tn | Sousse (O+) |
| Donneur | D-1002 | donneur.sousse2@test.bloodlink.tn | Sousse (A+) |
| Donneur | D-1003 | donneur.tunis1@test.bloodlink.tn | Tunis (B+) |
| Donneur | D-1004 | donneur.tunis2@test.bloodlink.tn | Tunis (O-) |
| Donneur | D-1005 | donneur.sfax1@test.bloodlink.tn | Sfax (AB+) |
| Donneur | D-1006 | donneur.sfax2@test.bloodlink.tn | Sfax (A-) |
Les codes donneur D-1001 à D-1006 valent si la base était vide avant le seed. Sinon :
    docker compose exec -T donor-db psql -U donor -d donor_db -c "select p.code, d.email from donor_profiles p join donors d on d.id=p.donor_id where d.email like '%@test.bloodlink.tn'"
Le seed ajoute aussi 4 demandes de sang de test et 2 demandes de compte en attente (Hôpital TEST Gabès, Banque de sang TEST Gafsa).

## 4. Quoi tester sur le site
- Donneur (D-1001) : « Près de moi », « Je réserve » (un même créneau réservé deux fois est refusé), « Mon profil ».
- Hôpital (H-T01) : ne voit que les donneurs de Sousse. Onglet « Mon équipe » : inviter un docteur (code et mot de passe provisoire affichés une seule fois), se connecter avec ce docteur (rôle Hôpital), puis retirer son accès.
- Docteur H-T01-S1 : mêmes données que H-T01, pas d'onglet « Mon équipe », ne peut pas modifier l'hôpital.
- Banque (B-T02) : donneurs de Tunis seulement ; toutes les banques et tous les hôpitaux.
- Demande de compte : page de connexion, rôle Hôpital ou Banque, lien « faire une demande ». Puis lien « Administration » en bas de page : voir la demande, la valider (le code et le mot de passe provisoire s'affichent une fois), se connecter avec ce compte ; refuser une autre demande.
- Mauvais mot de passe : message simple.

## 5. Tout effacer (données de test seulement)
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/wipe.sql
Les comptes créés par validation ou invitation pendant tes essais restent : pour repartir de zéro sur tout : `docker compose down -v`.

## À savoir
- Le stock n'est pas dans cette base (service stock, rempli par son propre code).
- Les mots de passe sont des empreintes (hash) créées avec la classe PasswordHasher du module.
- Ne pas charger ces données sur une base réelle.
