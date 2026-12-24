# Météo Montréal

Un widget météo animé en pixel art pour Android. La rue change avec le vrai temps qu'il fait à Montréal : pluie, neige, verglas, poudrerie, orage, brouillard, grand froid, canicule. Le soleil se lève et se couche à la bonne heure, la lune suit sa vraie phase, et la rue vit : passants, chiens, vélos, autobus, déneigeuse.

*An animated pixel-art weather widget for Android, set on a Montréal street.*

![Le widget en mouvement](captures/animation.gif)

| Le widget | Quelques climats |
|---|---|
| ![Widget sous la pluie, la nuit](captures/widget.png) | ![Neuf climats](captures/climats.png) |

Les chiffres des captures sont des exemples.

## Installer

1. Télécharge `meteo-montreal.apk` dans les **Releases** et ouvre-le sur ton téléphone (Android 8 ou plus récent).
2. Ouvre l'app, puis touche « Ajouter à l'écran d'accueil ».
3. **Xiaomi, Redmi, Poco :** dans l'app, active le démarrage automatique et mets la batterie sur « Aucune restriction ». Sinon le widget peut se figer.

## Toucher le widget

| Où | Effet |
|---|---|
| Soleil ou lune | Revoir la journée en accéléré |
| Température | °C ou °F |
| Flèche | Actualiser |
| Ailleurs | Ouvrir l'app |

## Vie privée

Pas de compte, pas de publicité, pas de suivi, pas d'accès à la position. L'app contacte seulement les services météo, toujours pour Montréal.

## Construire

Outils sous Ubuntu : `sudo apt install openjdk-17-jdk-headless aapt zipalign apksigner dalvik-exchange zip`, plus un `android.jar` de l'API 34.

```bash
ANDROID_JAR=/chemin/android-34/android.jar bash construire.sh
```

Sans dossier `cle/`, le script crée une nouvelle clé de signature. Une app signée avec une autre clé ne peut pas remplacer celle des Releases : il faut d'abord désinstaller l'ancienne.

## Dans le code

- `Scene.java` : dessine la ville, le ciel, la pluie et la neige, puis applique le tramage
- `Vie.java` : les passants, les bêtes et les véhicules, selon la saison, l'heure et le temps
- `Meteo.java` : téléchargement, soleil, lune et climats du Québec
- `WidgetMeteo.java` : le widget, animé par l'écran d'accueil lui-même
- `Reveil.java`, `Tache.java` : les mises à jour
- `Accueil.java` : l'app

## Crédits

- Météo : [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0), et [MET Norway](https://api.met.no/) en secours
- Police : Figtree, licence OFL (`LICENCE-POLICE-Figtree.txt`)
- Inspiration : [Orilla](https://github.com/Nonit0/orilla), de Nonit0. Le code et les dessins d'ici ont été écrits de zéro.
