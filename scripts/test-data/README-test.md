# Données de TEST BloodLink (base donor-db)

Fichiers (à placer dans `scripts/test-data/`) : `seed.sql` (ajoute les données de test), `wipe.sql` (efface seulement ces données), ce guide.
Rien n'est lancé automatiquement par `docker compose up` et rien n'est dans le dossier `front/`.
Tout est marqué TEST : e-mails en `@test.bloodlink.tn`, codes `H-T..` et `B-T..`, noms contenant « TEST ».

## 1. Démarrer
    cp .env.example .env
    docker compose up --build -d
    docker compose ps          (attendre que donor-service soit "healthy" : il crée les tables au premier démarrage)

## 2. Ajouter les données de test
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/seed.sql
(Si tu as changé DONOR_DB_USER / DONOR_DB_NAME dans .env, remplace `donor` et `donor_db`.)
Tu peux le relancer : il n'ajoute pas de doublons.
Variables du serveur (CORS, secret) : voir README-access-module.md.

## 3. Comptes de test
Mots de passe : hôpitaux `TestHopital2026`, banques `TestBanque2026`, donneurs `TestDonneur2026`.

| Rôle | Code | E-mail | Ville |
|---|---|---|---|
| Hôpital | H-T01 | medecin.sousse@test.bloodlink.tn | Sousse |
| Hôpital | H-T02 | medecin.tunis@test.bloodlink.tn | Tunis |
| Hôpital | H-T03 | medecin.sfax@test.bloodlink.tn | Sfax |
| Banque | B-T01 | banque.sousse@test.bloodlink.tn | Sousse |
| Banque | B-T02 | banque.tunis@test.bloodlink.tn | Tunis |
| Banque | B-T03 | banque.sfax@test.bloodlink.tn | Sfax |
| Donneur | D-1001 | donneur.sousse1@test.bloodlink.tn | Sousse (O+) |
| Donneur | D-1002 | donneur.sousse2@test.bloodlink.tn | Sousse (A+) |
| Donneur | D-1003 | donneur.tunis1@test.bloodlink.tn | Tunis (B+) |
| Donneur | D-1004 | donneur.tunis2@test.bloodlink.tn | Tunis (O-) |
| Donneur | D-1005 | donneur.sfax1@test.bloodlink.tn | Sfax (AB+) |
| Donneur | D-1006 | donneur.sfax2@test.bloodlink.tn | Sfax (A-) |
Les codes donneur D-1001 à D-1006 valent si la base était vide avant le seed (code = D- et 1000 + numéro du donneur). Sinon, regarde la liste :
    docker compose exec -T donor-db psql -U donor -d donor_db -c "select p.code, d.email from donor_profiles p join donors d on d.id=p.donor_id where d.email like '%@test.bloodlink.tn'"
Il y a aussi 4 demandes de sang de test (O+ et A+ à Sousse, B+ à Tunis, AB+ à Sfax).

## 4. Quoi tester sur le site
- Donneur (ex. D-1001) : « Près de moi » montre les demandes que son groupe peut donner ; « Je réserve » : choisir une banque, un jour, un créneau ; réserver deux fois le même créneau doit être refusé ; « Mon profil » : changer le nom ou la ville, changer le mot de passe.
- Hôpital (ex. H-T01) : ne voit que les donneurs de Sousse ; n'a pas la liste des hôpitaux.
- Banque (ex. B-T02) : voit les donneurs de Tunis seulement, et toutes les banques et tous les hôpitaux.
- Connexion avec un mauvais mot de passe : message d'erreur simple.
- Inscription d'un nouveau donneur : le code reçu doit être différent de D-1001 à D-1006.

## 5. Tout effacer (données de test seulement)
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/wipe.sql
Pour repartir de zéro sur tout (toutes les bases) : `docker compose down -v`.

## À savoir
- Le stock n'est pas dans cette base (service stock, déjà rempli par son propre code) : pas de SQL ici.
- Les mots de passe sont des empreintes (hash) créées avec la classe PasswordHasher du module ; ne pas mettre de mot de passe en clair dans le SQL.
- Ces données servent aux essais. Ne pas les charger sur une base réelle.
