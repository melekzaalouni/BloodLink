# BloodLink : site (GitHub Pages)

Site React/Vite en français, anglais et arabe, 3 thèmes. Aucune donnée d'exemple : aucun faux compte, rendez-vous ou demande.
Le dossier `docs/` contient le site déjà construit (prêt pour GitHub Pages).

## Relier le site au serveur
1. Déployer le backend (voir README du dossier bloodlink-backend-additions) à une adresse PUBLIQUE (https).
   Sur le serveur, définir BLOODLINK_ALLOWED_ORIGINS=https://melekzaalouni.github.io
2. Modifier `public/config.js` ET `docs/config.js` : window.BLOODLINK_API = "https://adresse-du-serveur";
Sans adresse, le site s'ouvre mais ne peut ni connecter ni inscrire personne.
Un site GitHub Pages ne peut pas joindre un serveur sur ton ordinateur (localhost) pour les autres visiteurs.

## Publier (depuis la racine d'un clone du dépôt)
    git fetch origin
    git checkout -b bloodlink-front-pages origin/feature/donor-integration
    mkdir -p front && cp -r <ce dossier décompressé>/. front/
    git add front && git commit -m "Ajout du site BloodLink (front)"
    git push -u origin bloodlink-front-pages
Puis GitHub > Settings > Pages > branche bloodlink-front-pages, dossier /front/docs (GitHub ne propose que / ou /docs : si besoin copier le contenu de front/docs dans /docs).
Un site Pages gratuit exige un dépôt public.

## Développer
    npm install
    npm run dev      (ou npm run build puis copier dist/ dans docs/)

## Limites
- Stock des banques : le backend n'a pas de route REST pour le stock ; en mode serveur le stock est vide.
- Carte : tuiles OpenStreetMap (internet requis) ; sinon contour simple.
