# BloodLink : ajouts du backend (module `access`)

Contenu : **fichiers nouveaux seulement**, dans `donor-service/`. Aucun fichier existant n'est modifié par ce zip.
Les 2 modifications de fichiers existants sont dans un patch séparé (`bloodlink-existing-files.patch`).

Base : branche `feature/donor-integration`. Compilé avec Java 17 et Maven (Spring Boot 3.3.5) ; **22 tests passent** (les 21 existants + `AccessFlowIT`, ajouté ici).

## Appliquer (nouvelle branche, jamais main)
```
git checkout feature/donor-integration
git checkout -b bloodlink-backend-additions
# copier le CONTENU du dossier bloodlink-backend-additions/ (donor-service/ et places-template.csv) à la racine du dépôt
git apply bloodlink-existing-files.patch      # les 2 fichiers existants + SmtpMailPort.java
git add -A && git commit -m "Ajout du module access (connexion, profils, annuaire, créneaux, CORS)"
git push -u origin bloodlink-backend-additions
```

## Routes ajoutées (toutes sous `/api/v1`, déjà routées par le gateway `Path=/api/v1/**`)
- `POST /access/login` (rôle, code, e-mail, mot de passe) -> jeton. `POST /donors` crée le donneur et son profil ensemble (ville et mot de passe, renvoie l’identifiant et le code).
- `GET/PUT /access/me` (nom, e-mail, téléphone, ville ; rend aussi `donorId`). `POST /access/password/forgot` envoie un lien, `/reset` change le mot de passe avec un lien valide, `/change` le change après contrôle du mot de passe courant.
- `GET /directory/donors` : un hôpital ou une banque ne voit que les donneurs de sa ville (région = ville). `GET /directory/banks` : toutes les banques de Tunisie (donneur, hôpital, banque). `GET /directory/hospitals` : banque seulement (403 pour un hôpital).
- `GET /open-requests` (donneur : demandes ouvertes que son groupe peut donner, avec la ville de l'hôpital). `GET /slots?bank=...` (créneaux pris, sans identité).

## Réglages (variables d'environnement)
- `BLOODLINK_ACCESS_SECRET` : secret des jetons (long, aléatoire). Sans lui, un secret aléatoire est créé à chaque démarrage.
- `BLOODLINK_ACCESS_ALLOWED_ORIGINS` : adresse du site, par exemple `https://TON-NOM.github.io` (sans `/` final). Configurer cette variable sur le gateway ; les origines locales sont permises par défaut.
- `BLOODLINK_ACCESS_PLACES_FILE` : chemin d'un CSV (modèle : `places-template.csv`) avec **tes vrais** hôpitaux et banques. Chargé au démarrage, sans rien modifier d'existant. Ne pas versionner ce fichier rempli (mots de passe initiaux).
- E-mail réel : `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`. Configurer aussi `BLOODLINK_ACCESS_RESET_FRONTEND_URL` pour recevoir un lien de 30 minutes. Sans SMTP, aucun e-mail n’est envoyé. Demander un lien ne modifie jamais le mot de passe.

## Ce qui n'existe pas encore (à savoir)
- Le stock des banques a maintenant des routes REST dans donor-service (`/bank-stock`, voir la section v6) : la banque gère son stock réel et l'hôpital le consulte. Le gRPC de stock-service n'est pas utilisé par le site.
- Aucune donnée d'exemple n'est chargée. Les hôpitaux et banques viennent de **ton** CSV ; les donneurs, rendez-vous et demandes viennent de l'usage réel.
- Les dépendances du module : toutes déjà dans `donor-service/pom.xml` (web, data-jpa, validation) ; seule `spring-boot-starter-mail` est ajoutée par le patch.

## Inscription individuelle, plusieurs comptes par établissement, compte administrateur

**Établissement** : le formulaire public demande maintenant un mot de passe choisi par le responsable (8 à 72 caractères, stocké haché). À la validation par l'administrateur, aucun mot de passe n'est généré : le responsable se connecte avec son e-mail et son mot de passe. (Une demande faite avant ce changement, sans mot de passe, reçoit encore un mot de passe provisoire.) Si le serveur refuse le formulaire sans désigner de champ, le site affiche « La demande n'a pas pu être enregistrée » (aucun champ rouge) et demande de recharger la page (Ctrl+Maj+R) : cela arrive quand l'ancien site est utilisé avec le nouveau serveur.

**Médecins et gestionnaires** : chaque personne crée son compte (`POST /api/v1/access/staff-signup`) avec son nom, son e-mail et son mot de passe, rattaché à un établissement déjà validé (liste publique `GET /api/v1/access/institutions?kind=HOSPITAL|BANK` : code, nom, ville seulement). Plusieurs comptes par établissement (50 au plus). L'e-mail doit être unique parmi les établissements, les personnes et les demandes en attente.
Le compte est **en attente** tant que l'établissement (onglet « Mon équipe ») ou l'administrateur ne l'a pas validé : la connexion répond « en attente ». Pour activer tout de suite sans validation : `BLOODLINK_ACCESS_STAFF_AUTO_APPROVE=true` (déconseillé : n'importe qui pourrait alors voir les donneurs de la ville d'un établissement).

**Connexion** : hôpital et banque peuvent se connecter avec l'e-mail et le mot de passe, sans code (le code reste accepté).

**Compte administrateur** : e-mail et mot de passe définis sur ton PC, jamais sur GitHub : `BLOODLINK_ACCESS_ADMIN_EMAIL` et `BLOODLINK_ACCESS_ADMIN_PASSWORD` (8 caractères au moins). Sans mot de passe, l'espace administrateur est désactivé. Si l'e-mail n'est pas défini, seul le mot de passe est vérifié. 5 essais ratés = blocage 1 minute. L'administrateur valide ou refuse les demandes d'établissement et valide ou retire les médecins/gestionnaires (`/api/v1/admin/**`). Un exemple de configuration sans secret : `docker-compose.override.example.yml`.

**Ce qui est ajouté dans la base** (colonnes ajoutées automatiquement au démarrage, comptes existants conservés) : `account_requests.password_hash` et `staff_members.status`, tous deux facultatifs ; un compte sans statut est considéré actif. CORS : la méthode DELETE est maintenant autorisée (nécessaire pour « Retirer l'accès » depuis le navigateur).

## Statistiques d'administration (v3)

`GET /api/v1/admin/stats` : réservé au compte administrateur (401 sans jeton, 403 pour donneur, médecin ou gestionnaire).
Il ne renvoie que des totaux, jamais un nom ni un e-mail : totaux, régions, hôpitaux, banques, personnes (groupes sanguins, villes, nouveaux donneurs sur 6 mois, personnel par établissement), demandes de sang par statut et par groupe.
Les demandes de sang sont rattachées à un hôpital par son nom, les rendez-vous à une banque par son nom ; ce qui ne correspond à aucun établissement validé est compté à part (`unmatched`).
Non calculable ici : le stock de sang (autre service) et les dons réalisés (un rendez-vous est seulement réservé ou annulé). Ces deux points sont listés dans `notAvailable`.
Calcul en mémoire : adapté à un petit volume. Test : `StatsIT`.

## Liens de connexion par rôle, région, code de travail (v4)

**Page de connexion** : onglet Hôpital = seulement « créer mon compte médecin » et « mot de passe oublié ». Onglet Banque = seulement « créer mon compte gestionnaire » et « mot de passe oublié ». La demande de compte d'établissement est sur la page d'accueil (et reste accessible à `#/demande`).

**Région** (= la ville de l'établissement) : un hôpital, une banque, et leurs médecins/gestionnaires, voient les donneurs, **tous les hôpitaux et toutes les banques de leur région** (`GET /directory/hospitals` et `/directory/banks`, filtrés par le serveur). Un donneur voit toujours toutes les banques.

**Code de travail** : chaque établissement a un code (ex. `7KQ2M9XD`), créé à la validation (ou au chargement du CSV, ou au démarrage pour les établissements existants). Le responsable le voit dans « Mon équipe » (`GET /access/me`, champ `workCode`, jamais pour un médecin) et le transmet à son personnel. À l’inscription (`POST /access/staff-signup`), le code doit être celui de l’établissement sélectionné. Après cinq codes erronés dans la minute, les nouvelles tentatives pour cet établissement attendent la fin de la fenêtre. La règle est dans `SharedWorkCodePolicy`.
La colonne `places.work_code` est ajoutée automatiquement au démarrage.

## Demandes hôpital -> banque de sang (v6)

**Principe** : l'hôpital adresse sa demande à une banque précise (choisie dans la liste des banques de sa région, avec le stock actuel de chaque groupe affiché avant l'envoi). La banque accepte, refuse, puis marque la demande livrée. Statuts : `SENT` (envoyée) -> `ACCEPTED` (acceptée) ou `REFUSED` (refusée) -> `DELIVERED` (livrée).

**Routes** :
- `POST /bank-requests` `{bankCode, bloodType, units}` (hôpital ; 1 à 50 unités). La demande crée aussi un appel aux donneurs (`blood_requests`, statut `PENDING`, lié par `externalRef`) pour que le fil donneur continue de fonctionner.
- `GET /bank-requests` : un hôpital voit ses demandes envoyées, une banque ses demandes reçues.
- `POST /bank-requests/{id}/accept|refuse|deliver` (banque destinataire ou son personnel). Accepter vérifie le stock : 409 `{message, available}` si insuffisant, sinon les unités sont réservées (déduites du stock). Livrer clôt l'appel aux donneurs (statut `SATISFIED`, qui disparaît du fil donneur).
- `GET /bank-stock` (banque : ses 8 groupes, seuil 10) et `POST /bank-stock/{bloodType}` `{delta}` (ajustement ; 409 si le stock passerait sous 0).
- `GET /directory/banks/{code}/stock` : un hôpital lit le stock d'une banque avant de lui demander du sang.

**Donneur (v6)** : le « code personnel » n'est plus demandé nulle part. Connexion et « mot de passe oublié » avec e-mail + mot de passe seulement ; le formulaire d'inscription et la page de profil n'affichent plus de code. Les codes `D-....` existent toujours en interne.

Test : `BankRequestIT` (parcours complet, refus, stock insuffisant, rôles, personnel d'une banque).
