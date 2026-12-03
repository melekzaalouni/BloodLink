# Données de TEST BloodLink (base donor-db)

Fichiers : `seed.sql` (ajoute les données de test), `seed-cin.sql` (leur ajoute un CIN de test), `seed-appointments.sql` (rendez-vous pour essayer la validation), `wipe.sql` (efface seulement ces données), ce guide.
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

## 2 bis. CIN et rendez-vous de test
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/seed-cin.sql
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/seed-appointments.sql
- `seed-cin.sql` : ajoute un CIN (10000001 à 10000006) et une date de naissance aux 6 donneurs de test, et le CIN 10000011 au docteur H-T01-S1. Après ce seed, la connexion du donneur se fait avec CIN + e-mail + mot de passe. Sans ce seed, ces comptes n'ont pas de CIN et se connectent sans (comme les anciens comptes).
- `seed-appointments.sql` : 3 rendez-vous AUJOURD'HUI (boutons Valider / Rejeter cliquables le jour même), 1 passé (état « Manqué », plus cliquable), 1 à venir (pas encore cliquable). Les dates sont recalculées à chaque lancement.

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

## 4 bis. E-mails (connexion + confirmation de rendez-vous)
Le serveur envoie 2 e-mails : une notice à chaque connexion, et une confirmation de rendez-vous (au donneur ET à la banque). Sans réglage, les e-mails sont seulement écrits dans les logs (`docker compose logs donor-service`) et rien ne casse. Pour un vrai envoi (exemple Gmail avec mot de passe d'application), mets dans `docker-compose.override.yml`, sous `donor-service:` `environment:` :

    SPRING_MAIL_HOST: smtp.gmail.com
    SPRING_MAIL_PORT: "587"
    SPRING_MAIL_USERNAME: ton.adresse@gmail.com
    SPRING_MAIL_PASSWORD: mot-de-passe-application
    SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH: "true"
    SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE: "true"

puis `docker compose up -d`. Ne mets jamais ces valeurs dans un fichier versionné.

## 5. Tout effacer (données de test seulement)
    docker compose exec -T donor-db psql -U donor -d donor_db < scripts/test-data/wipe.sql
Les comptes créés par validation ou invitation pendant tes essais restent : pour repartir de zéro sur tout : `docker compose down -v`.

## À savoir
- Le stock n'est pas dans cette base (service stock, rempli par son propre code).
- Les mots de passe sont des empreintes (hash) créées avec la classe PasswordHasher du module.
- Ne pas charger ces données sur une base réelle.
