# Googlemapfinder

Appli Android qui retrouve une vignette de 14×14 ou 16×16 pixels sur une capture de carte (hors ligne) ou par balayage automatique des photos aériennes IGN.

**Télécharger :** `Googlemapfinder.apk` (Android 7 ou plus).

## Utilisation
1. Choisir la vignette (exemple : `test/vignette16.png`).
2. Choisir une capture d'écran de la zone où chercher (nord en haut, sans boutons par-dessus si possible).
3. Facultatif : saisir le GPS des coins haut gauche et bas droit de la capture.
4. « Trouver » : jusqu'à 10 correspondances sont numérotées.

## Recherche automatique (France)
Vignette, centre (lat, lon), rayon, niveau de détail, puis « Chercher automatiquement ».
Pour une nuit entière : brancher l'appareil, rester en Wi-Fi, laisser l'appli à l'écran (luminosité réduite
automatiquement). Les 50 meilleures correspondances sont sauvegardées au fur et à mesure.
Images : IGN, Géoplateforme (Licence Ouverte). Google Maps sert seulement à ouvrir un résultat.

## Limites
- L'appli ne cherche **pas dans le monde entier** : uniquement dans la capture ou la zone choisie.
- La vignette doit venir du même style de carte (plan ou satellite), sans rotation.
- Elle doit couvrir entre 14 et 112 pixels de côté sur la capture.
- Les zones répétitives ou unies donnent des résultats incertains.

## Construire et tester
`./build.sh` (paquets : aapt zipalign apksigner dalvik-exchange android-sdk-platform-23).
La clé de signature est créée localement : un APK reconstruit ailleurs demande de désinstaller l'ancien.

    javac -d /tmp/t src/com/marceau/mapfinder/{Matcher,Sweep}.java test/MatcherTest.java && java -cp /tmp/t MatcherTest
