
# BloodLink

BloodLink est une plateforme de gestion du don de sang construite en microservices (Spring Boot 3, Java 17).

Elle met en relation trois acteurs : les **donneurs**, qui s'inscrivent et réservent un rendez-vous de don ; les **hôpitaux**, qui expriment des besoins en sang ; et les **banques de sang**, qui gèrent leur stock.

Chaque service utilise le protocole adapté à son rôle : REST pour les donneurs, gRPC pour le stock et SOAP pour les échanges avec les hôpitaux. L'API Gateway constitue le point d'entrée des services.

## Architecture

![BloodLink Architecture](docs/architecture.svg)

Consulter la [fiche d'architecture](docs/architecture.md).

| Service | Technologie | Port |
|---|---|---:|
| API Gateway | Spring Cloud Gateway | 8080 |
| Donor Service | REST / Spring Boot | 8081 |
| Stock Service | gRPC / Spring Boot | 9090 |
| Hospital Service | SOAP / Spring WS | 8083 |

### Bases de données

Chaque service possède sa propre base de données :

- `donor_db` : Donor Service
- `stock_db` : Stock Service
- `hospital_db` : Hospital Service

## Lancer le projet

### Prérequis

Docker et Docker Compose.

### Démarrage

```bash
cp .env.example .env
docker compose up --build -d
docker compose ps
```

Attendre que les services soient prêts.

### Arrêt

```bash
docker compose down
```

Pour arrêter et supprimer également les données :

```bash
docker compose down -v
```

## URLs utiles

| Service | URL |
|---|---|
| API Gateway | http://localhost:8080 |
| Donor Service | http://localhost:8081 |
| Stock Service gRPC | localhost:9090 |
| Hospital Service SOAP | http://localhost:8083/ws |
| WSDL Hospital | http://localhost:8083/ws/hospital.wsdl |

## Donor Service (REST)

Les principales opérations REST :

| Méthode | URI |
|---|---|
| POST | `/api/v1/donors` |
| GET | `/api/v1/donors` |
| GET | `/api/v1/donors/{id}` |
| PUT | `/api/v1/donors/{id}` |
| DELETE | `/api/v1/donors/{id}` |
| POST | `/api/v1/donors/{id}/appointments` |
| GET | `/api/v1/donors/{id}/appointments` |

### Règles métier

- R1 : groupe sanguin valide.
- R2 : adresse e-mail unique par donneur.
- R3 : au moins 56 jours entre deux dons.

## Tests

Les tests unitaires et d'intégration peuvent être lancés dans chaque service avec :

```bash
cd donor-service
mvn test
```

Répéter pour `stock-service`, `hospital-service` et `api-gateway`.

Les scénarios de test manuels REST, gRPC et SOAP sont disponibles dans :

`postman/scenarios.sh`

Pour les exécuter :

```bash
bash postman/scenarios.sh
```

## Contrats

- `contracts/openapi.yaml` : contrat REST.
- `contracts/stock.proto` : contrat gRPC.
- `contracts/hospital.wsdl` et `contracts/hospital.xsd` : contrat SOAP.

## Site web (front)

Le site est dans `front/` (code source React/Vite) et son build prêt à publier est dans `docs/` (copie de `front/docs/`). Il existe en français, anglais et arabe, avec 3 thèmes. Il ne contient aucune donnée d'exemple : aucun faux compte, rendez-vous ou demande. Carte : tuiles OpenStreetMap (internet requis), sinon contour simple.

Voir aussi `front/README.md`.

### Publier avec GitHub Pages

1. Le dépôt doit être public (un site Pages gratuit l'exige).
2. GitHub > Settings > Pages > Deploy from a branch > branche `main`, dossier `/docs`.
3. Le site est servi à `https://melekzaalouni.github.io/BloodLink/`.

Le dossier `docs/` contient aussi les documents du projet (architecture, rapport) à côté du site construit. `docs/.nojekyll` évite le traitement Jekyll.

### Relier le site au backend

Le site a besoin de l'adresse PUBLIQUE (https) du backend. Modifier `front/public/config.js` ET `docs/config.js` (et `front/docs/config.js`) :

```js
window.BLOODLINK_API = "https://adresse-du-serveur";
```

Sans adresse, le site s'ouvre mais ne peut ni connecter ni inscrire personne. Un site Pages ne peut pas joindre un serveur sur un ordinateur local (localhost) pour les autres visiteurs. Sur le serveur, définir `BLOODLINK_ACCESS_ALLOWED_ORIGINS=https://melekzaalouni.github.io`.

### Développer le site

```bash
cd front
npm install
npm run dev
```

`npm run build` puis copier `dist/` dans `docs/` pour mettre à jour le site publié.

## Ajouts du backend (module `access`)

Ces ajouts sont maintenant sur `main` (dossier `donor-service/src/main/java/tn/bloodlink/donor/access/`, test `AccessFlowIT`, `places-template.csv`, `README-access-module.md`). Ils ont été compilés avec Java 17 et Maven directement sur le contenu de `main` : 22 tests passent (les 21 existants plus `AccessFlowIT`). Le détail est dans `README-access-module.md`.

- **Connexion et mots de passe** : `POST /api/v1/access/login` (rôle, code, e-mail, mot de passe) rend un jeton. Un donneur crée son profil avec une ville et un mot de passe de 8 caractères au moins (`POST /access/donor-profiles`). Changement de mot de passe (`/access/password/change`) et mot de passe oublié (`/access/password/forgot`).
- **Profil** : `GET/PUT /access/me` (nom, e-mail, téléphone, ville).
- **Annuaire par région** (région = ville) : un hôpital ou une banque ne voit que les donneurs de sa ville (`/directory/donors`). Les banques de Tunisie sont visibles par tous les rôles (`/directory/banks`). La liste des hôpitaux est réservée aux banques (`/directory/hospitals`, 403 pour un hôpital).
- **Demandes ouvertes** : `GET /open-requests` donne au donneur les demandes que son groupe sanguin peut couvrir, avec la ville de l'hôpital.
- **Créneaux** : `GET /slots?bank=...` donne les créneaux déjà pris, sans identité.
- **Refus du double rendez-vous** : réserver un créneau déjà pris renvoie une erreur 409 (modification de `AppointmentService.java`).
- **E-mail optionnel** : `SmtpMailPort`, actif seulement si `SPRING_MAIL_HOST` est défini (dépendance `spring-boot-starter-mail` dans `donor-service/pom.xml`). Sans lui, rien n'est envoyé (journal seulement).
- **Import CSV des lieux** : `BLOODLINK_ACCESS_PLACES_FILE` pointe vers un CSV (modèle `places-template.csv`) avec les vrais hôpitaux et banques, chargé au démarrage. Ne pas versionner le fichier rempli (mots de passe initiaux).
- **CORS** : `BLOODLINK_ACCESS_ALLOWED_ORIGINS` (adresse du site, sans `/` final). Vide = aucun site externe autorisé.
- **Jetons** : `BLOODLINK_ACCESS_SECRET` (secret long et aléatoire). Sans lui, un secret aléatoire est créé à chaque démarrage.
- **Tests** : `AccessFlowIT` (lancer avec `mvn test` dans `donor-service`) couvre inscription, connexion, `/me`, import CSV, règles de région, créneaux, double rendez-vous (409), changement et oubli de mot de passe, CORS.

### Vérification des comptes d'établissement

- **Demande de compte** (publique) : un hôpital ou une banque de sang remplit un formulaire (nom de l'établissement, ville, nom du responsable, e-mail professionnel, numéro d'agrément ou d'inscription). La demande est « en attente » : elle ne donne accès à aucune donnée (`POST /api/v1/access/requests`).
- **Administrateur** : un seul administrateur, protégé par la variable `BLOODLINK_ACCESS_ADMIN_PASSWORD` (8 caractères au moins). Sans elle, l'espace administrateur est désactivé. Cinq mots de passe faux bloquent la connexion une minute. Sur le site : lien « Administration » en bas de page (`#/admin`). L'administrateur valide ou refuse chaque demande. À la validation, le compte de l'établissement est créé (code `H-2001`, `B-2001`, ...) avec un mot de passe provisoire, affiché une seule fois à l'administrateur (et envoyé par e-mail si un serveur d'e-mail est configuré).
- **Équipe de l'établissement** : le compte de l'établissement invite ses docteurs et collaborateurs (onglet « Mon équipe », `/api/v1/staff`). Une personne n'existe que si un établissement validé l'a invitée. Elle se connecte avec le même rôle, son propre code (ex. `H-2001-S1`), son e-mail et son mot de passe provisoire. Elle voit les mêmes données que son établissement (donneurs de sa ville), ne peut inviter personne et ne peut pas modifier les informations de l'établissement. L'établissement peut retirer un accès.
- **Comptes fixes et CSV** : les comptes créés par import CSV continuent de fonctionner comme avant.
- **Test** : `AccountVerificationIT` couvre la demande, les refus, la validation, la connexion de l'établissement, l'invitation, les droits du collaborateur et le retrait d'accès.
- **Limites** : le numéro d'agrément est vérifié par l'administrateur, pas par le programme. Pas de captcha sur le formulaire public (200 demandes en attente au maximum). Le mot de passe provisoire n'est pas imposé au changement.

### Limites connues

- Le stock passe par gRPC et n'a pas de route REST : en mode serveur, le site n'affiche pas le stock des banques.
- Aucune donnée d'exemple n'est chargée : les hôpitaux et banques viennent du CSV, les donneurs, rendez-vous et demandes de l'usage réel.
- Le site branché sur le backend réel en marche, les écrans hôpital et banque en mode serveur, le profil et les mots de passe en mode serveur n'ont pas encore été testés de bout en bout.

## Données de test (SQL)

Des scripts SQL de données de test (`seed.sql`) et de nettoyage (`wipe.sql`) sont dans `scripts/test-data/`. Mode d'emploi : [scripts/test-data/README-test.md](scripts/test-data/README-test.md).

## Équipe

Les contributions de chaque membre sont présentées dans le projet et sa documentation.
