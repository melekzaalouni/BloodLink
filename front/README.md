# BloodLink : site React/Vite

Le code source est dans `front/`. Le dossier `docs/` à la racine du dépôt contient la seule copie versionnée du site construit, utilisée par GitHub Pages. Le build local va dans `front/dist/`.

## Développer et vérifier

Depuis `front/` :

```sh
npm ci
npm run dev
npm exec -- tsc --noEmit
npm run build
```

Pour relier le site à une instance de test, régler `window.BLOODLINK_API` dans `front/public/config.js` sur l'URL du gateway. Pour GitHub Pages, utiliser une URL HTTPS joignable par les visiteurs et configurer l'origine de Pages (sans chemin) côté gateway avec `BLOODLINK_ACCESS_ALLOWED_ORIGINS`. Pour tester les liens de mot de passe, voir les réglages SMTP et `BLOODLINK_ACCESS_RESET_FRONTEND_URL` dans le README principal.

## Préparer le build Pages

Après les vérifications et depuis la racine du dépôt, remplacer les fichiers générés `docs/assets/`, `docs/index.html` et `docs/config.js` par le contenu correspondant de `front/dist/`. Garder `docs/.nojekyll` et les autres documents. Vérifier le diff avant de publier ; ne pas écraser la configuration du site par erreur. La publication reste une étape distincte.
