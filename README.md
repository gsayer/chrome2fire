# Chrome2Fire

Sur ce Mac, lance Chrome2Fire.command. Le lanceur ouvre Chrome et démarre l’application Android sur la Fire Stick via ADB. Garde le serveur actif et les deux appareils sur le même Wi-Fi.

- **Caster l’onglet** partage l’image et le son via WebRTC. Sélectionne l’onglet vidéo et active le partage audio. Le profil par défaut vise 720p à 30 images/s. Coche 1080p avant de démarrer pour privilégier la netteté. La résolution et la cadence réellement envoyées s’affichent pendant la lecture. Si la cadence chute, remets l’onglet vidéo au premier plan. Les contenus protégés peuvent apparaître en noir.
- **Caster la vidéo** lit un lien HTTPS vers un MP4 accessible depuis la clé. La Fire Stick charge le fichier directement, depuis le début. Pour les lecteurs nécessitant une session ou une URL blob, utilise le mode onglet.

## Extension Chrome facultative

Dans chrome://extensions, active le mode développeur puis choisis Charger l’extension non empaquetée et sélectionne le dossier extension. L’icône Chrome2Fire et le menu contextuel du lecteur proposent les deux modes. Les boutons Google Cast des sites utilisent un autre protocole.

Pour continuer à utiliser le Mac, ouvre l’extension depuis l’onglet vidéo et clique sur **Caster l’onglet**. Tu peux ensuite changer d’onglet ou d’application. La capture reste liée à l’onglet choisi tant qu’il reste ouvert. Pour contrôler la cadence ou arrêter la diffusion, rouvre l’extension depuis n’importe quel onglet. Si le lecteur se met en pause en arrière-plan, garde la vidéo dans une fenêtre Chrome séparée.

## Installation et dépannage

Sur macOS, installe Node.js 22 ou plus récent et les outils Android SDK Platform-Tools. Lance `npm ci`, puis copie `.env.example` dans `.env` et indique l’adresse IP de ta Fire Stick avec le port 5555 dans `FIRE_TV_ADDRESS`.

Le serveur utilise 127.0.0.1:8787 pour Chrome et le port TCP 8788 sur en0 pour la signalisation avec la clé. WebRTC transmet les médias directement sur le réseau local. Utilise un réseau privé de confiance. La signalisation et les URL de lecture directe transitent en clair.

Si l’adresse de la Fire Stick change, modifie `.env` puis relance Chrome2Fire. Active le débogage ADB sur la clé. Le script android/build.sh utilise Android Studio, Android SDK 28, Build Tools 35.0.0 et le certificat de débogage local. Pour compiler et installer l’application, remplace l’adresse d’exemple par celle de ta clé et accepte la connexion ADB sur la télé.

```sh
bash android/build.sh
~/Library/Android/sdk/platform-tools/adb connect 192.168.1.100:5555
~/Library/Android/sdk/platform-tools/adb -s 192.168.1.100:5555 install -r android/build/Chrome2Fire.apk
```
