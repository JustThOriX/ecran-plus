# Écran+ — compteur de temps d'écran qui récompense la modération

**APK signé (téléchargement direct) :** [EcranPlus.apk](https://github.com/JustThOriX/ecran-plus/releases/latest/download/EcranPlus.apk)

Écran+ lit le **vrai temps d'écran du téléphone** avec `UsageStatsManager` et transforme la modération en points : tant que la journée reste sous l'objectif quotidien, chaque minute rapporte 1 point ; la journée terminée sous l'objectif rapporte un bonus. Tout reste sur le téléphone : aucun compte, aucun serveur, aucune publicité.

## Ce que fait l'application

- **Temps d'écran réel en direct** : sessions d'applications au premier plan, écran allumé, cumulées depuis minuit. L'écran principal affiche le temps du jour au format `HH:MM:SS`, recalculé chaque seconde. Écran+ ne compte ni son propre affichage, ni le lanceur, ni SystemUI.
- **Permission d'accès à l'usage** : demandée au premier lancement (ouverture de l'écran Android « Accès à l'utilisation »). Une carte explicative avec le bouton **AUTORISER L'ACCÈS** reste affichée tant que l'autorisation manque.
- **Objectif quotidien** : 3 h par défaut, réglable de 30 min à 12 h par pas de 15 min, avec raccourcis 2 h / 3 h / 4 h / 6 h (bouton **AJUSTER** ou **RÉGLAGES**).
- **Points** : 1 point par minute passée sous l'objectif ; plus aucun point dès que l'objectif est dépassé ; **+60 points de bonus** quand la journée se termine sous l'objectif.
- **Alerte visuelle** : au-dessus de l'objectif, la jauge et la barre passent au rouge et pulsent, la pastille affiche « OBJECTIF DÉPASSÉ » et un bandeau « ⚠ PLUS DE POINTS » apparaît.
- **Écran principal** : temps d'écran du jour en gros dans une jauge circulaire HUD, objectif et barre de progression, points du jour, total de points, niveau et titre, série de jours réussis, historique des 7 derniers jours.
- **Niveaux** : paliers de points avec titres simples, barre de progression vers le niveau suivant et bandeau « NIVEAU SUPÉRIEUR » au passage.
- **Animation** : à chaque point gagné, un « +1 » lumineux s'envole depuis le compteur avec un anneau et des éclats cyan, et le compteur pulse.
- **Service en arrière-plan** : un service de premier plan (`MonitorService`, notification discrète) crédite les points toutes les 5 secondes même quand l'appli est fermée, finalise la journée à minuit (bonus + série) et redémarre au démarrage du téléphone (`BootReceiver`).
- **100 % local** : `SharedPreferences` sur le téléphone (objectif, total, 60 derniers jours). Aucune connexion réseau, aucune permission Internet.

## Règles des points

| Situation | Effet |
|---|---|
| Temps d'écran ≤ objectif | +1 point par minute écoulée depuis minuit (crédité en direct) |
| Temps d'écran > objectif | Plus aucun point jusqu'à la fin de la journée |
| Journée terminée avec temps d'écran ≤ objectif | +60 points de bonus, journée comptée comme réussie |
| Journée terminée au-dessus de l'objectif | Pas de bonus, la série s'arrête |
| Série | Jours consécutifs réussis ; aujourd'hui compte tant qu'il est encore sous l'objectif |

## Niveaux

| Niveau | Titre | Points requis |
|---|---|---|
| 1 | Recrue | 0 |
| 2 | Veilleur | 500 |
| 3 | Sentinelle | 1 500 |
| 4 | Gardien | 3 000 |
| 5 | Maître | 6 000 |
| 6 | Légende | 12 000 |

## Installation sur le téléphone du Boss

1. Télécharger [EcranPlus.apk](https://github.com/JustThOriX/ecran-plus/releases/latest/download/EcranPlus.apk) et l'ouvrir sur le téléphone (autoriser l'installation depuis cette source si Android le demande).
2. Au premier lancement, Écran+ ouvre l'écran **Accès à l'utilisation** : sélectionner **Écran+** puis activer **Autoriser l'accès à l'utilisation** (chemin habituel : Réglages > Applications > Accès spéciaux > Accès à l'utilisation > Écran+).
3. Revenir dans Écran+ : le temps d'écran réel s'affiche et les points commencent à être crédités. Accepter les notifications pour voir la notification de suivi (facultatif).
4. Laisser le suivi en arrière-plan activé (option dans **RÉGLAGES**). Sur certains téléphones, désactiver l'optimisation de batterie pour Écran+ aide Android à ne pas arrêter le service.

## Clé de signature

Même méthode que les autres applis Android du Boss : une clé simple est fournie dans le dépôt pour que chaque reconstruction produise un APK accepté en mise à jour par le téléphone.

- `keystore/ecran-plus.jks` (alias `ecran-plus`) ;
- `keystore.properties` (chemin et mots de passe).

Ce n'est **pas** une clé de publication Play Store. Certificat : `CN=Ecran Plus, OU=Bureau du Boss, O=Ecran Plus, L=Paris, C=FR`. Ne pas régénérer la clé sans raison : une nouvelle clé empêcherait l'installation par-dessus l'ancienne application.

## Reconstruire l'APK

Prérequis : JDK 17+, SDK Android (plateforme 35, build-tools 35.0.0), Gradle 8.9.

```bash
export ANDROID_HOME=/chemin/vers/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties
gradle :app:assembleRelease --no-daemon
# APK signé : app/build/outputs/apk/release/EcranPlus.apk
```

Vérification de la signature et de l'identité :

```bash
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --verbose --print-certs \
  app/build/outputs/apk/release/EcranPlus.apk
"$ANDROID_HOME/build-tools/35.0.0/aapt2" dump badging \
  app/build/outputs/apk/release/EcranPlus.apk | head -20
```

## Construction et vérification automatiques (GitHub Actions)

Le workflow `.github/workflows/android.yml` se déclenche sur poussée sur `main` et manuellement (`workflow_dispatch`).

1. **`build`** : Java 21, Gradle 8.9, SDK Android 35, `gradle :app:assembleRelease`, vérification `apksigner` + `aapt2`, publication de `EcranPlus.apk` comme artefact.
2. **`verify`** : émulateur Android 14 (Pixel 6), installation de l'APK de release signé, puis `scripts/verify-emulator.sh` vérifie :
   - l'ouverture de la demande d'accès à l'usage au premier lancement ;
   - l'écran principal complet (objectif 3 h 00 par défaut, textes et composants) ;
   - le service `MonitorService` en premier plan et sa notification ;
   - l'augmentation réelle du temps d'écran et des points après 75 s passées dans une autre appli, Écran+ en arrière-plan ;
   - le changement d'objectif (+15 min puis retour à 3 h) ;
   - la présence du niveau, de la série et de l'historique 7 jours ;
   - l'alerte « OBJECTIF DÉPASSÉ », le gel des points, le bonus +60 et la notification « Journée réussie » (simulation via les préférences locales quand l'accès root de l'émulateur est disponible) ;
   - l'absence de plantage dans logcat.
   Les captures sont publiées dans l'artefact `EcranPlus-verification`.
3. **`release`** : attache `EcranPlus.apk` à la release GitHub `v1.0.0` (créée si besoin) avec `gh release upload`.

Le lien direct reste le même : `https://github.com/JustThOriX/ecran-plus/releases/latest/download/EcranPlus.apk`.

## Architecture du code

```text
.
├─ settings.gradle, build.gradle, gradle.properties   Gradle 8.9 / AGP 8.7.3
├─ keystore/ecran-plus.jks                            clé de signature simple (hors Play Store)
├─ keystore.properties
├─ artwork/icon.svg                                   source de l'icône
├─ scripts/verify-emulator.sh                         vérification automatique sur émulateur
├─ .github/workflows/android.yml                      build, vérification, publication release
└─ app/
   ├─ build.gradle
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/fr/ecranplus/app/
      │  ├─ MainActivity.java          écran principal, réglages, animations, demande de permission
      │  ├─ Ledger.java                registre local : points, bonus, série, historique 7 jours
      │  ├─ UsageReader.java           lecture du temps d'écran réel (UsageStatsManager)
      │  ├─ MonitorService.java        service de premier plan (suivi + crédit des points)
      │  ├─ BootReceiver.java          relance du service au démarrage / mise à jour
      │  ├─ Levels.java                paliers et titres
      │  ├─ Fmt.java                   formats français (durées, milliers, dates)
      │  ├─ HudBackgroundView.java     fond cyber (dégradé, grille, coins HUD)
      │  ├─ RingGaugeView.java         jauge circulaire lumineuse (pulse rouge en alerte)
      │  ├─ HudProgressBar.java        barre de progression HUD
      │  ├─ HistoryChartView.java      histogramme des 7 derniers jours
      │  └─ PointsFxView.java          animation « +1 » et éclats
      └─ res/
         ├─ layout/activity_main.xml, dialog_settings.xml
         ├─ values/ + values-v31/      thème sombre, couleurs, textes, écran de démarrage
         ├─ font/                      Rajdhani SemiBold et Share Tech Mono embarquées
         ├─ drawable/                  panneaux, boutons, pastilles, icônes
         └─ mipmap-anydpi-v26/         icône adaptative
```

## Détails techniques et limites connues

- **Cible** : `compileSdk 35`, `targetSdk 35`, `minSdk 26`, Java 17, une seule dépendance (`androidx.core:core:1.15.0`).
- **Lecture du temps d'écran** : `UsageStatsManager.queryEvents` avec les événements `ACTIVITY_RESUMED` / `ACTIVITY_PAUSED` (et extinction d'écran, verrouillage, arrêt), cumulés de façon incrémentale. Les événements sont relus sur 24 h avant minuit pour compter une session commencée avant minuit.
- **Permission** : `PACKAGE_USAGE_STATS` est une autorisation spéciale ; elle se vérifie avec `AppOpsManager` et s'accorde uniquement dans les réglages Android. Sans elle, l'appli affiche la carte d'autorisation et ne compte rien.
- **Service** : `foregroundServiceType="specialUse"` (Android 14+), notification à importance basse, `START_STICKY`, relance sur `BOOT_COMPLETED` et `MY_PACKAGE_REPLACED`. Android 13+ demande la permission `POST_NOTIFICATIONS` ; si elle est refusée, le service continue de tourner sans notification visible.
- **Journées sans service** : si le service n'a pas tourné, Écran+ relit le temps d'écran réel des 3 derniers jours dans les événements d'usage pour finaliser la journée. Au-delà, le dernier temps d'écran enregistré fait foi. Une journée sans aucune donnée n'est ni réussie ni comptée dans la série.
- **Changement d'objectif en cours de journée** : le nouvel objectif s'applique à la journée en cours ; les points déjà crédités restent acquis et les journées passées gardent leur objectif.
- **Limites Android** : certains constructeurs limitent les services en arrière-plan (gestion de batterie agressive) ; le temps d'écran ne compte pas les écrans verrouillés ni le lanceur. Les événements d'usage peuvent être purgés par le système après quelques jours.
- **Note sur le poste cloud** : l'APK est compilé et signé localement avec un SDK Android 35, puis vérifié sur un émulateur Android 14 local et dans GitHub Actions.
