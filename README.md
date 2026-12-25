# AstroGuide

Application Android d'astronomie amateur construite avec Kotlin et Jetpack Compose.

## Fonctionnalités actuelles
- Accueil avec prévisions météo horaires Open-Meteo (sans clé API).
- Estimation indicative du potentiel d'observation à partir des nuages, du vent et de la probabilité de pluie.
- Position régionale de référence ou position GPS après autorisation.
- Ciel : calcul de l'altitude des objets Messier et des planètes pour la date, l'heure et le lieu choisis.
- Lune : phase, âge lunaire, pourcentage d'illumination et dates estimées des prochaines nouvelles et pleines lunes.
- Préparation de soirée : sélection des objets Messier à plus de 25° de hauteur, classés selon leur altitude.
- Conseiller d'observation : recommandations selon le diamètre et la focale du télescope, les oculaires disponibles, la hauteur des objets, la magnitude, la météo Open-Meteo et l'éclairement lunaire.
- Grossissement calculé à partir de la focale de l'instrument et des oculaires saisis.
- Sélecteurs de date et d'heure pour préparer une observation future.
- Catalogue Messier complet (110 entrées), recherche et filtres par catégorie.
- Carnet d'observation hors-ligne : objet, date, lieu, instrument, oculaire, grossissement, note et commentaires.
- Calendrier des observations avec filtre par date.
- Inventaire local du matériel astronomique.

## Compilation de l'APK
GitHub Actions compile un APK debug à chaque push sur `main` et sur lancement manuel. L'artefact s'appelle `AstroGuide-debug-apk` et contient `app-debug.apk`.

## Précision et limites
Les phases lunaires et dates de syzygie sont estimées par un modèle synodique moyen ; elles sont indicatives et ne remplacent pas des éphémérides de précision. Les positions planétaires sont calculées avec des éléments orbitaux séculaires simplifiés. Elles conviennent à la préparation visuelle, mais pas au pointage de précision. Les coordonnées du catalogue sont des positions J2000 ; une précession/nutation plus complète et les corrections topocentriques restent à intégrer. L'indice météo est indicatif et ne remplace pas des données spécialisées de transparence, seeing ou extinction. Les prévisions météo ne garantissent pas la qualité réelle du ciel local.

## Sources et licences
- Météo : [Open-Meteo](https://open-meteo.com/).
- Catalogue Messier : données GeoJSON issues de [celestial_data](https://github.com/dieghernan/celestial_data), sous licence BSD 3-Clause. Le texte de licence et l'attribution sont inclus dans `app/src/main/assets/MESSIER_DATA_LICENSE.txt`.
