# AstroGuide

Application Android d'astronomie amateur construite avec Kotlin et Jetpack Compose.

## Fonctionnalités de la première version
- Accueil avec prévisions météo horaires Open-Meteo (sans clé API).
- Estimation indicative du potentiel d'observation selon la couverture nuageuse, le vent et la pluie.
- Utilisation d'une position régionale de référence ou de la position GPS après autorisation.
- Ciel en direct : calcul de l'altitude des objets du catalogue, actualisé chaque minute.
- Catalogue de 18 objets célestes avec recherche.
- Carnet d'observation hors-ligne avec date, lieu, instrument, oculaire, grossissement, note et commentaires.

## Compilation de l'APK
GitHub Actions compile un APK debug à chaque push sur `main` et sur lancement manuel. L'artefact s'appelle `AstroGuide-debug-apk` et contient `app-debug.apk`.

## Limites connues
Cette version constitue un socle de développement. Le catalogue est volontairement réduit et ne contient pas encore d'éphémérides planétaires. L'indice météo ne remplace pas une prévision spécialisée de transparence ou de seeing. Les objets affichés sont ceux du catalogue local uniquement. La gestion du matériel, les filtres par catégorie et les réglages de lieu restent à approfondir.

## Données météo
Prévisions fournies par Open-Meteo. L'application utilise les coordonnées uniquement pour demander les prévisions météo et calculer la visibilité astronomique.
