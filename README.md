# Chrome2Fire

## Installation sur un Mac

L’extension Chrome se connecte directement à l’application Android de la Fire Stick à partir de la version 1.1.0. Les deux appareils doivent être sur le même Wi-Fi privé.

1. Ouvre Chrome2Fire sur la télé, puis saisis l’adresse affichée en bas de l’écran dans Chrome. Le guide d’installation s’ouvre. Clique sur **Télécharger l’extension**, puis décompresse le ZIP. Tu peux aussi télécharger la [dernière version sur GitHub](https://github.com/gsayer/chrome2fire/releases/latest).
2. Dans `chrome://extensions`, active le mode développeur, clique sur **Charger l’extension non empaquetée** et choisis le dossier `extension`. Garde ce dossier au même endroit.
3. Ouvre Chrome2Fire sur la télé. Sur le Mac, ouvre l’extension 🫦 depuis l’onglet vidéo et saisis l’adresse et le code affichés sur la télé. Clique sur **Caster l’onglet**. L’association et la préférence 1080p sont mémorisées dans le profil Chrome.

## Diffusion au clavier et à la télécommande

Après la première connexion, appuie sur **⌘⇧Y** dans Chrome pour diffuser l’onglet actif. Appuie à nouveau sur **⌘⇧Y** depuis n’importe quel onglet pour arrêter. Sur la télécommande, **Retour** arrête le partage sur le Mac et affiche l’accueil de Chrome2Fire. **Accueil** arrête aussi le partage et revient au menu Fire TV.

L’icône 🫦 affiche **…** pendant la connexion, **✓** pendant la lecture et **!** en cas d’erreur. Ouvre l’extension pour voir le détail. Si le réseau se coupe, Chrome2Fire garde la capture et tente de rétablir le flux pendant 12 secondes.

Après la première diffusion avec la version 1.3.0, un service Android reste actif sur la clé et redémarre avec elle. Il écoute sur le port TCP 8791 et vérifie la clé d’association avant d’ouvrir Chrome2Fire. Si Fire OS arrête le service, ouvre l’app une fois sur la télé pour le relancer. Si l’adresse de la clé change, ouvre **Fire TV** dans le menu de l’extension et saisis la nouvelle adresse et le code.

## Réglages de diffusion

Avec l’extension et l’app 1.4.0, ouvre **🫦 → Réglages**. Chrome mémorise chaque choix pour les prochaines diffusions. Le plein écran automatique est désactivé par défaut. Les trois autres options sont activées.

- **Plein écran automatique** cadre la vidéo sur la télé et conserve la page complète sur le Mac. La capture reste celle de l’onglet entier. Si le lecteur sort du cadre ou devient inaccessible, la télé revient à l’onglet complet.
- **Télécommande Fire TV** permet de mettre en pause ou reprendre, de reculer ou avancer de 10 secondes avec les flèches et de changer le cadrage avec **OK**. Ces commandes ciblent le lecteur de l’onglet partagé, même en arrière-plan. Le cadrage et les commandes nécessitent une vidéo HTML accessible à Chrome dans la page ou une iframe de même origine. Certains lecteurs intégrés et directs limitent les commandes.
- **Qualité adaptative** abaisse par paliers le plafond de résolution jusqu’à 540p en cas de congestion persistante ou de surcharge de l’encodeur. Elle remonte après stabilisation, jusqu’au 720p ou 1080p choisi dans **Diffusion**.
- **Réveil automatique** demande à la Fire Stick associée de sortir de veille au lancement. Le service doit rester joignable sur le réseau local.

- **Caster l’onglet** partage l’image et le son via WebRTC. Sélectionne l’onglet vidéo et active le partage audio. Le profil par défaut vise 720p à 30 images/s. Choisis 1080p avant de démarrer pour privilégier la netteté. La résolution et la cadence réellement envoyées s’affichent pendant la lecture. Si la cadence chute, remets l’onglet vidéo au premier plan. Les contenus protégés peuvent apparaître en noir.

Pour continuer à utiliser le Mac, ouvre l’extension depuis l’onglet vidéo et clique sur **Caster l’onglet**. Tu peux ensuite changer d’onglet ou d’application. La capture reste liée à l’onglet choisi tant qu’il reste ouvert. Pour contrôler la cadence ou arrêter la diffusion, rouvre l’extension depuis n’importe quel onglet. Si le lecteur se met en pause en arrière-plan, garde la vidéo dans une fenêtre Chrome séparée.

## Favoris

Ouvre l’extension depuis un site et clique sur ☆ à côté du titre. Dans **Favoris**, cherche par titre ou adresse, puis clique sur une page pour l’ouvrir dans un nouvel onglet. Le bouton × retire la page de la liste. Tu peux annuler cette suppression tant que le menu reste ouvert. Les favoris sont enregistrés localement dans le profil Chrome et restent disponibles quand la télé est éteinte.

## Mises à jour de l’extension

La Fire Stick vérifie automatiquement la [dernière version stable publiée sur GitHub](https://github.com/gsayer/chrome2fire/releases/latest) au démarrage, toutes les 15 minutes tant que l’application est ouverte et lors des demandes de téléchargement sur le port 8790. Elle réutilise le résultat de la dernière vérification pendant une minute. Elle vérifie la taille et l’empreinte SHA-256 du ZIP avant de le conserver. En cas de panne réseau, elle sert la dernière copie vérifiée ou, à défaut, la version intégrée à l’APK.

Le port 8790 sert le guide à la racine et le ZIP directement sur `/download`. La réponse du ZIP contient l’en-tête `X-Chrome2Fire-Source` avec la valeur `github` après une vérification réussie ou `offline` quand la clé utilise sa copie locale. Le dépôt public permet ce fonctionnement sans identifiant GitHub sur la télé.

Télécharge la nouvelle archive, remplace le contenu du dossier `extension` au même emplacement et clique sur **Actualiser** sur la carte Chrome2Fire dans `chrome://extensions`. Le profil Chrome conserve tes réglages. Sur un Mac personnel, la distribution automatique passe par le Chrome Web Store.

Pour publier une version, augmente `version` dans `extension/manifest.json`, puis valide et pousse le commit. Exécute `bash scripts/package-extension.sh` pour archiver l’extension du commit courant. Publie le ZIP `Chrome2Fire-X.Y.Z.zip` dans une version GitHub stable portant le tag `vX.Y.Z`. Un simple commit sur `main` ne déclenche pas la distribution.

## Mises à jour de la Fire Stick

Chrome2Fire vérifie la même publication GitHub pour l’application Android. Si la version est plus récente, l’APK est téléchargé et vérifié. Sur l’écran d’accueil de Chrome2Fire, sélectionne **Installer Chrome2Fire** et confirme dans Fire OS. La première installation peut demander d’autoriser cette source. L’application conserve son association avec Chrome.

Pour publier une mise à jour Android, compile avec `bash android/build.sh` après le commit de version. Ajoute `android/build/Chrome2Fire.apk` à la publication GitHub sous le nom `Chrome2Fire-X.Y.Z.apk`, avec le même numéro que le ZIP et le tag. Utilise toujours le même certificat de signature que l’application installée. Les clés restent locales.

## Serveur Mac facultatif et compilation Android

Le lanceur `Chrome2Fire.command` reste disponible pour la page Web de diffusion via ADB. L’extension utilise directement la clé sur le port TCP 8789. La signalisation et l’association sont transmises en clair sur le réseau local.


Sur macOS, installe Node.js 22 ou plus récent et les outils Android SDK Platform-Tools. Lance `npm ci`, puis copie `.env.example` dans `.env` et indique l’adresse IP de ta Fire Stick avec le port 5555 dans `FIRE_TV_ADDRESS`.

Le serveur utilise 127.0.0.1:8787 pour Chrome et le port TCP 8788 sur en0 pour la signalisation avec la clé. WebRTC transmet les médias directement sur le réseau local. Utilise un réseau privé de confiance. La signalisation transite en clair.

Si l’adresse de la Fire Stick change, modifie `.env` puis relance Chrome2Fire. Active le débogage ADB sur la clé. Le script android/build.sh utilise Android Studio, Android SDK 28, Build Tools 35.0.0 et le certificat de débogage local. Pour compiler et installer l’application, remplace l’adresse d’exemple par celle de ta clé et accepte la connexion ADB sur la télé.

```sh
bash android/build.sh
~/Library/Android/sdk/platform-tools/adb connect 192.168.1.100:5555
~/Library/Android/sdk/platform-tools/adb -s 192.168.1.100:5555 install -r android/build/Chrome2Fire.apk
```
