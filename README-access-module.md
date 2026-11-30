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
- `POST /access/login` (rôle, code, e-mail, mot de passe) -> jeton. `POST /access/donor-profiles` (donneur : ville + mot de passe de 8 caractères au moins, rend le code personnel).
- `GET/PUT /access/me` (nom, e-mail, téléphone, ville ; rend aussi `donorId`). `POST /access/password/forgot` et `/change`.
- `GET /directory/donors` : un hôpital ou une banque ne voit que les donneurs de sa ville (région = ville). `GET /directory/banks` : toutes les banques de Tunisie (donneur, hôpital, banque). `GET /directory/hospitals` : banque seulement (403 pour un hôpital).
- `GET /open-requests` (donneur : demandes ouvertes que son groupe peut donner, avec la ville de l'hôpital). `GET /slots?bank=...` (créneaux pris, sans identité).

## Réglages (variables d'environnement)
- `BLOODLINK_ACCESS_SECRET` : secret des jetons (long, aléatoire). Sans lui, un secret aléatoire est créé à chaque démarrage.
- `BLOODLINK_ACCESS_ALLOWED_ORIGINS` : adresse du site, par exemple `https://TON-NOM.github.io` (sans `/` final). Vide = aucun site externe autorisé.
- `BLOODLINK_ACCESS_PLACES_FILE` : chemin d'un CSV (modèle : `places-template.csv`) avec **tes vrais** hôpitaux et banques. Chargé au démarrage, sans rien modifier d'existant. Ne pas versionner ce fichier rempli (mots de passe initiaux).
- E-mail réel (après le patch) : `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`. Sans `SPRING_MAIL_HOST`, « mot de passe oublié » ne change rien et n'envoie rien (journal seulement).

## Ce qui n'existe pas encore (à savoir)
- Le stock n'a pas de route REST (il passe par gRPC) : le site en mode réel n'affiche donc pas le stock des banques ni les banques « qui ont besoin de votre groupe ».
- Aucune donnée d'exemple n'est chargée. Les hôpitaux et banques viennent de **ton** CSV ; les donneurs, rendez-vous et demandes viennent de l'usage réel.
- Les dépendances du module : toutes déjà dans `donor-service/pom.xml` (web, data-jpa, validation) ; seule `spring-boot-starter-mail` est ajoutée par le patch.
