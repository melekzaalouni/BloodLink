# BloodLink

BloodLink est une plateforme de gestion du don de sang construite en microservices (Spring Boot 3, Java 17).

Elle met en relation trois acteurs : les **donneurs**, qui s'inscrivent et réservent un rendez-vous de don ; les **hôpitaux**, qui envoient des demandes de sang à une banque précise ; et les **banques de sang**, qui gèrent leur stock et répondent aux demandes. Un **administrateur** valide les comptes d'établissement.

Chaque service utilise le protocole adapté à son rôle : REST pour les donneurs, gRPC pour le stock et SOAP pour les échanges avec les hôpitaux. L'API Gateway constitue le point d'entrée REST.

## Sommaire

- [Architecture](#architecture)
- [Lancer le projet](#lancer-le-projet)
- [URLs utiles](#urls-utiles)
- [Donor Service (REST)](#donor-service-rest)
- [Module `access` : comptes, rôles et flux métier](#module-access--comptes-rôles-et-flux-métier)
- [Configuration (variables d'environnement)](#configuration-variables-denvironnement)
- [Tests](#tests)
- [Contrats](#contrats)
- [Site web (front)](#site-web-front)
- [Documentation](#documentation)
- [Limites connues](#limites-connues)

## Architecture

![BloodLink Architecture](docs/architecture.svg)

Consulter la [fiche d'architecture](docs/architecture.md) et le [budget de timeouts](docs/timeout-budget.md).

| Service | Technologie | Port |
|---|---|---:|
| API Gateway | Spring Cloud Gateway | 8080 |
| Donor Service | REST / Spring Boot | 8081 |
| Stock Service | gRPC / Spring Boot | 9090 |
| Hospital Service | SOAP / Spring WS | 8083 |

Le gateway route `/api/v1/**` et la documentation Swagger vers le Donor Service. Le parcours web actuel utilise encore `/bank-stock` et `/bank-requests` dans Donor Service. Les services gRPC et SOAP gardent leurs interfaces de démonstration. [La projection interne](docs/remote-integration-staging.md), désactivée par défaut, permet de tester leur raccordement sans changer la source des écritures REST. Voir [plan de bascule](docs/service-integration-plan.md).

### Bases de données

Chaque service possède sa propre base PostgreSQL 16 :

- `donor_db` : Donor Service
- `stock_db` : Stock Service
- `hospital_db` : Hospital Service

## Lancer le projet

### Prérequis

Docker et Docker Compose uniquement (rien d'autre n'est nécessaire pour exécuter le projet).

### Démarrage

```bash
cp .env.example .env        # première fois seulement ; mettre ses propres mots de passe
docker compose up --build -d
docker compose ps           # attendre que tous les services soient "healthy"
```

Le premier build télécharge les dépendances et peut durer quelques minutes.

### Exposer le Donor Service et configurer l'accès

Par défaut, `docker compose` publie le gateway (8080) ; le gRPC du stock (9090) et le SOAP de l'hôpital (8083) ne sont publiés que sur la boucle locale. Ne publiez pas le Donor Service directement en production. Pour accéder au Donor Service (8081) sur la boucle locale en développement et fixer le secret des jetons et le compte administrateur, copier l'exemple :

```bash
cp docker-compose.override.example.yml docker-compose.override.yml
```

Puis remplacer les valeurs entre `< >`. Ce fichier reste sur votre machine : ne jamais le versionner. Voir [Configuration](#configuration-variables-denvironnement).

Compose relie le gateway et le Donor Service par un réseau dédié. Le Donor Service n'accepte l'identité de client transmise que depuis l'adresse IP configurée du gateway. Si le sous-réseau entre en conflit avec votre réseau, changez `BLOODLINK_GATEWAY_SUBNET` et `BLOODLINK_GATEWAY_IP` ensemble dans `.env`. Hors Compose, laissez `BLOODLINK_ACCESS_TRUSTED_GATEWAY_IP` vide en mode autonome ; sinon, définissez exactement l'IP privée depuis laquelle le gateway se connecte, sur un lien isolé. Ne définissez pas une adresse utilisée par d'autres clients ou proxys. Sans preuve de provenance, la limite utilise l'adresse de connexion directe.

Le gateway utilise son pair TCP et ignore les en-têtes de transfert reçus. S'il y a un autre proxy ou un NAT qui remplace l'adresse en amont, les clients derrière celui-ci partagent encore une limite. Dans ce cas, appliquer aussi la limitation par client au niveau de l'entrée de confiance ; ne pas activer le transfert d'adresse sans définir cette frontière de confiance.

### Arrêt

```bash
docker compose down         # arrête en gardant les données (volumes nommés)
docker compose down -v      # arrête et efface aussi les données
```

### Tester le Stock Service (gRPC)

Avec `grpcurl` :

```bash
grpcurl -plaintext localhost:9090 list
grpcurl -plaintext -d '{"blood_type":"O-"}' localhost:9090 bloodlink.stock.v1.StockService/GetStock
```

Des scripts de démonstration sont dans `scripts/` (`grpc-demo.sh`, `grpc-demo.ps1`), ainsi que des tests « machine propre » (`clean-machine-test.sh`, `clean-machine-test.ps1`).

## URLs utiles

| Service | URL |
|---|---|
| API Gateway | http://localhost:8080 |
| Swagger UI (via le gateway) | http://localhost:8080/swagger-ui.html |
| Donor Service (avec l'override) | http://localhost:8081 |
| Stock Service gRPC | localhost:9090 |
| Hospital Service SOAP | http://localhost:8083/ws |
| WSDL Hospital | http://localhost:8083/ws/hospital.wsdl |

## Donor Service (REST)

Toutes les routes sont sous `/api/v1`. Opérations de base :

| Méthode | URI | Accès |
|---|---|---|
| POST | `/api/v1/donors` | Public : inscription avec ville et mot de passe, réponse `id`, `code`, `city`. |
| GET | `/api/v1/donors` | Administrateur. |
| GET | `/api/v1/donors/{id}` | Propriétaire ou administrateur. |
| PUT | `/api/v1/donors/{id}` | Propriétaire ; l'adresse de connexion se change via `/api/v1/access/me`. |
| DELETE | `/api/v1/donors/{id}` | Administrateur ; refus s'il existe des rendez-vous. |
| POST, GET | `/api/v1/donors/{id}/appointments` | Propriétaire ; créer ou consulter. |
| PUT | `/api/v1/donors/{id}/appointments/{appointmentId}` | Propriétaire ; déplacer. |
| POST | `/api/v1/donors/{id}/appointments/{appointmentId}/cancel` | Propriétaire ; annuler. |

Les routes protégées exigent `Authorization: Bearer <token>`. L'inscription créée avec le nouveau `POST /api/v1/donors` remplace le flux en deux appels. Les anciennes fiches sans profil ne peuvent pas être associées par le public : elles doivent être traitées séparément après vérification de leur propriétaire.

### Règles métier

- R1 : groupe sanguin valide.
- R2 : adresse e-mail unique par donneur.
- R3 : au moins 56 jours entre deux dons.
- Un créneau déjà pris ne peut pas être réservé deux fois (erreur 409).

## Module `access` : comptes, rôles et flux métier

Le module `access` (`donor-service/src/main/java/tn/bloodlink/donor/access/`) ajoute l'authentification, les rôles et les flux entre donneurs, hôpitaux et banques. Une authentification par jeton est appliquée par `AccessFilter`, qui contrôle aussi le rôle exigé par chaque route.

### Rôles

| Rôle | Description |
|---|---|
| Donneur | Crée son profil (ville + mot de passe), réserve des rendez-vous, voit les demandes ouvertes et les banques. |
| Hôpital | Établissement validé par l'administrateur. Envoie des demandes de sang à une banque. |
| Banque | Établissement validé par l'administrateur. Gère son stock, accepte, refuse et livre les demandes. |
| Médecin / gestionnaire | Personnel rattaché à un hôpital ou une banque ; mêmes droits de lecture et de traitement que son établissement, sans pouvoir modifier ses informations. |
| Administrateur | Un seul compte, défini par variables d'environnement. Valide les établissements et le personnel, consulte les statistiques. |

### Connexion et profil

- `POST /access/login` : e-mail et mot de passe (le rôle est précisé ; le code d'un établissement reste accepté) ; rend un jeton.
- `POST /api/v1/donors` : crée en une transaction le donneur, son profil et son mot de passe (8 à 72 caractères).
- `GET/PUT /access/me` : profil (nom, e-mail, téléphone, ville). Une nouvelle adresse e-mail exige `currentPassword`.
- `POST /access/password/forgot` répond toujours `202` pour les demandes valides, sans changer le mot de passe. Si le compte existe et que l'envoi est configuré, un lien valable 30 minutes est envoyé. `POST /access/password/reset` (`token`, `next`) utilise le lien une seule fois. Après réinitialisation ou changement par `/access/password/change`, reconnectez-vous : les anciennes sessions ne sont plus valides.
- La connexion, la récupération et l'inscription du personnel gardent des limites par adresse client ; l'envoi des liens de récupération est aussi limité par compte. Pour la connexion, les échecs par compte entraînent un délai croissant plafonné à 2 secondes, sans bloquer un mot de passe valide en raison de l'historique du compte. Le délai ralentit les essais séquentiels, pas les essais parallèles ; la limite par adresse reste active. Les compteurs sont en mémoire, propres à chaque instance et remis à zéro au redémarrage. Pour plusieurs instances ou des attaques distribuées, ajouter une limite partagée à l'entrée.
- `POST /access/admin/login` : connexion de l'administrateur.

### Comptes d'établissement et vérification

1. **Demande de compte** (publique, `POST /access/requests`) : un hôpital ou une banque remplit un formulaire (nom, ville, responsable, e-mail professionnel, numéro d'agrément, mot de passe de 8 à 72 caractères). La demande est « en attente » et ne donne accès à aucune donnée.
2. **Validation** par l'administrateur (`/admin/requests/{id}/approve` ou `/reject`). Le compte est créé avec un code (`H-2001`, `B-2001`, ...) ; le responsable se connecte avec son e-mail et le mot de passe qu'il a choisi. (Une ancienne demande sans mot de passe reçoit encore un mot de passe provisoire.)
3. **Code de travail** : chaque établissement reçoit un code de 8 caractères, sans préfixe, visible par son responsable dans « Mon équipe ».

### Équipe de l'établissement

- Un médecin ou gestionnaire crée lui-même son compte (`POST /access/staff-signup`) en choisissant un établissement validé (`GET /access/institutions?kind=HOSPITAL|BANK`, qui ne renvoie que code, nom et ville) et en fournissant le code de travail de cet établissement.
- Le compte reste **en attente** tant que l'établissement (onglet « Mon équipe », `/staff`) ou l'administrateur ne l'a pas validé (`/admin/staff/{code}/approve`). Le responsable peut aussi retirer un accès.
- Jusqu'à 50 comptes par établissement. L'e-mail doit être unique parmi les établissements, le personnel et les demandes en attente.
- Pour activer les comptes sans validation : `BLOODLINK_ACCESS_STAFF_AUTO_APPROVE=true` (déconseillé : garder une validation humaine même si le code est correct).

### Annuaire par région

La région correspond à la ville.

- `GET /directory/donors` : un hôpital ou une banque (et leur personnel) ne voit que les donneurs de sa ville.
- `GET /directory/banks` : un donneur voit toutes les banques ; un hôpital ou une banque voit celles de sa région.
- `GET /directory/hospitals` : réservé aux banques et aux hôpitaux de la région (403 pour un donneur).
- `GET /open-requests` : demandes ouvertes que le groupe sanguin du donneur peut couvrir, avec la ville de l'hôpital.
- `GET /slots?bank=...` : créneaux déjà pris, sans identité.

### Stock des banques

Le stock affiché sur le site est géré dans le Donor Service (une ligne par groupe sanguin, seuil d'alerte par défaut : 10 unités).

- `GET /bank-stock` : la banque lit son propre stock.
- `POST /bank-stock/{bloodType}` `{delta}` : ajustement (positif = entrée, négatif = sortie ; 409 si le stock passerait sous 0).
- `GET /directory/banks/{code}/stock` : un hôpital lit le stock d'une banque avant de lui écrire.
- `GET /donor-banks` : un donneur voit les banques avec le niveau de chaque groupe ; un groupe est « urgent » sous le seuil de la banque.

### Demandes hôpital -> banque

Un hôpital envoie une demande à **une** banque choisie, avec le stock actuel affiché avant l'envoi. Statuts : `SENT` -> `ACCEPTED` ou `REFUSED` -> `DELIVERED`.

- `POST /bank-requests` `{bankCode, bloodType, units}` (1 à 50 unités). La demande publie aussi un appel aux donneurs (`blood_requests`, statut `PENDING`).
- `GET /bank-requests` : un hôpital voit ses demandes envoyées, une banque les demandes reçues.
- `POST /bank-requests/{id}/accept` : vérifie le stock (409 `{message, available}` si insuffisant), sinon réserve les unités.
- `POST /bank-requests/{id}/refuse` et `/deliver` : la livraison clôt l'appel aux donneurs (`SATISFIED`).

### Administration et statistiques

- `GET /admin/requests`, `GET /admin/staff` : demandes d'établissement et personnel à valider.
- `GET /admin/stats` : totaux uniquement (jamais de nom ni d'e-mail) : régions, hôpitaux, banques, personnes par groupe sanguin et par ville, nouveaux donneurs sur 6 mois, demandes de sang par statut et par groupe. Les dons réalisés ne sont pas calculables (un rendez-vous est seulement réservé ou annulé).
- Cinq mots de passe administrateur faux bloquent la connexion une minute. Sans `BLOODLINK_ACCESS_ADMIN_PASSWORD`, l'espace administrateur est désactivé. Sur le site : lien « Administration » en bas de page (`#/admin`).

### Import CSV des lieux

`BLOODLINK_ACCESS_PLACES_FILE` pointe vers un CSV (modèle : `places-template.csv`) contenant les vrais hôpitaux et banques, chargé au démarrage. Ne pas versionner le fichier rempli (il contient des mots de passe initiaux).

Voir aussi [README-access-module.md](README-access-module.md) pour l'historique détaillé des ajouts (v3 à v7).

## Configuration (variables d'environnement)

### Bases de données (`.env`)

Voir `.env.example` : `DONOR_DB_*`, `STOCK_DB_*`, `HOSPITAL_DB_*` (nom, utilisateur, mot de passe). Le fichier `.env` ne doit jamais être versionné.

### API Gateway et réinitialisation (`.env`)

- `BLOODLINK_ACCESS_ALLOWED_ORIGINS` : liste des origines CORS exactes, séparées par des virgules, sans chemin ni `/` final. Par défaut, les deux origines locales du serveur Vite sont permises.
- `BLOODLINK_ACCESS_RESET_FRONTEND_URL` : URL du front qui reçoit le lien (avec le chemin du site s'il en a un, sans `#` ni `?`). HTTPS hors développement local. Vide : pas d'envoi de lien. Configurer aussi SMTP dans Donor Service.

### Donor Service (module `access`, à placer dans `docker-compose.override.yml`)

| Variable | Rôle |
|---|---|
| `BLOODLINK_ACCESS_SECRET` | Secret des jetons (long et aléatoire, 32 caractères au moins). Sans lui, un secret aléatoire est créé à chaque démarrage et les connexions sont perdues au redémarrage. |
| `BLOODLINK_ACCESS_ADMIN_EMAIL` | E-mail de l'administrateur. S'il est absent, seul le mot de passe est vérifié. |
| `BLOODLINK_ACCESS_ADMIN_PASSWORD` | Mot de passe de l'administrateur (8 caractères au moins). Sans lui, l'espace administrateur est désactivé. |
| `BLOODLINK_ACCESS_PLACES_FILE` | Chemin du CSV des hôpitaux et banques à charger au démarrage. |
| `BLOODLINK_ACCESS_STAFF_AUTO_APPROVE` | `true` pour activer les comptes du personnel sans validation (défaut : `false`). |
| `BLOODLINK_ACCESS_TTL_SECONDS` | Durée de vie des jetons en secondes (défaut : 28800, soit 8 h). |
| `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | E-mail réel (optionnel). Sans `SPRING_MAIL_HOST`, rien n'est envoyé (journal seulement). |

### Avant d'activer ces changements sur une instance existante

- Mettre à jour le front et le backend ensemble : l'inscription et la récupération utilisent le nouveau contrat REST. Demander aux utilisateurs de se reconnecter après le changement de format des jetons.
- En environnement de test, sauvegarder la base et vérifier l'ajout des colonnes de récupération par Hibernate, puis faire un essai avec une adresse de test et SMTP. Sans les deux réglages (SMTP et URL du front), aucun lien n'est envoyé.
- Avant le premier démarrage avec la contrainte sur les rendez-vous, vérifier sur une copie sauvegardée qu'il n'existe pas plusieurs lignes `BOOKED` pour le même nom de banque normalisé et la même heure. La création de l'index échoue sur ces doublons et empêche le démarrage ; elle ne supprime ni ne modifie aucune ligne. Prévoir une fenêtre de maintenance sur une base existante, car la création initiale de l'index bloque les écritures sur la table pendant sa construction. Les rendez-vous annulés restent dans l'historique et leur créneau redevient disponible.

  ```sql
  SELECT lower(trim(bank_name)) AS bank, scheduled_at, count(*)
  FROM appointments
  WHERE status = 'BOOKED'
  GROUP BY lower(trim(bank_name)), scheduled_at
  HAVING count(*) > 1;
  ```

- Vérifier séparément les anciens dossiers sans compte. Ne pas les rattacher avec un identifiant seul. L'accès aux rendez-vous et le traitement des données historiques conservent leurs règles de rôle.

## Tests

Les tests unitaires et d'intégration se lancent dans chaque service :

```bash
cd donor-service
mvn test
```

Répéter pour `stock-service`, `hospital-service` et `api-gateway`. Les tests du Stock Service utilisent une base H2 en mémoire : ni PostgreSQL ni Docker ne sont nécessaires.

Tests d'intégration du module `access` (dans `donor-service`) :

| Test | Couvre |
|---|---|
| `AccessFlowIT` | Inscription, connexion, `/me`, import CSV, règles de région, créneaux, double rendez-vous (409), mots de passe, CORS |
| `AccountVerificationIT` | Demande de compte, refus, validation, connexion de l'établissement, droits du personnel |
| `StaffSignupIT` | Création de compte du personnel et validation |
| `WorkCodeRegionIT` | Codes de travail et règles de région |
| `BankRequestIT` | Demandes hôpital -> banque : parcours complet, refus, stock insuffisant, rôles |
| `DonorBanksIT` | Vue des banques et du stock côté donneur |
| `StatsIT` | Statistiques d'administration |

Les scénarios de test manuels REST, gRPC et SOAP sont dans `postman/scenarios.sh` :

```bash
bash postman/scenarios.sh
```

### Données de test (SQL)

Des scripts SQL de données de test (`seed.sql`) et de nettoyage (`wipe.sql`) sont dans `scripts/test-data/`. Mode d'emploi : [scripts/test-data/README-test.md](scripts/test-data/README-test.md).

## Contrats

- `contracts/openapi.yaml` : contrat REST.
- `contracts/stock.proto` : contrat gRPC.
- `contracts/hospital.wsdl` et `contracts/hospital.xsd` : contrat SOAP.

## Site web (front)

Le site est dans `front/` (code source React/Vite) et son build prêt à publier est dans `docs/` (seule copie versionnée). Il existe en français, anglais et arabe, avec 3 thèmes. Il ne contient aucune donnée d'exemple : aucun faux compte, rendez-vous ou demande. Carte : tuiles OpenStreetMap (internet requis), sinon contour simple.

Voir aussi `front/README.md`.

### Développer le site

```bash
cd front
npm install
npm run dev
```

Pour préparer une mise à jour à tester avant publication : `npm run build`, puis copier `dist/` dans `docs/` sans supprimer la documentation.

### Relier le site au backend

Le site a besoin de l'adresse **publique** (https) du backend. Modifier `front/public/config.js`, puis reconstruire le site :

```js
window.BLOODLINK_API = "https://adresse-du-serveur";
```

Sans adresse, le site s'ouvre mais ne peut ni connecter ni inscrire personne. Un site GitHub Pages ne peut pas joindre un serveur sur `localhost` pour les autres visiteurs. Configurer `BLOODLINK_ACCESS_ALLOWED_ORIGINS=https://melekzaalouni.github.io` pour le gateway. Pour les liens de récupération, configurer `BLOODLINK_ACCESS_RESET_FRONTEND_URL=https://melekzaalouni.github.io/BloodLink/` et SMTP.

### Publier avec GitHub Pages

1. Le dépôt doit être public (un site Pages gratuit l'exige).
2. GitHub > Settings > Pages > Deploy from a branch > branche `main`, dossier `/docs`.
3. Le site est servi à `https://melekzaalouni.github.io/BloodLink/`.

Le dossier `docs/` contient aussi les documents du projet à côté du site construit. `docs/.nojekyll` évite le traitement Jekyll.

## Documentation

| Document | Contenu |
|---|---|
| [docs/architecture.md](docs/architecture.md) | Fiche d'architecture (schéma : `architecture.svg` / `architecture.mmd`) |
| [docs/timeout-budget.md](docs/timeout-budget.md) | Timeouts gRPC, SOAP et gateway |
| [docs/rapport-membre2.md](docs/rapport-membre2.md) | Rapport de contribution |
| [docs/dockerfile-template/](docs/dockerfile-template/) | Modèle de Dockerfile multi-étapes |
| [README-access-module.md](README-access-module.md) | Détail du module `access` |
| [scripts/test-data/README-test.md](scripts/test-data/README-test.md) | Comptes et données de test |

## Limites connues

- Le site utilise le stock et les demandes REST du Donor Service. Le gRPC et le SOAP reçoivent une copie de ces écritures si la [projection de test](docs/remote-integration-staging.md) est activée. Le [plan de bascule](docs/service-integration-plan.md) décrit les décisions à prendre avant de transférer la source de vérité.
- Aucune donnée d'exemple n'est chargée : les hôpitaux et banques viennent du CSV, les donneurs, rendez-vous et demandes de l'usage réel.
- Le numéro d'agrément d'un établissement est vérifié par l'administrateur, pas par le programme. Pas de captcha sur le formulaire public (200 demandes en attente au maximum).
- Les statistiques sont calculées en mémoire : adaptées à un petit volume.

## Équipe

Les contributions de chaque membre sont présentées dans le projet et sa documentation.
