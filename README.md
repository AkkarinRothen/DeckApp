# DeckApp

App Android (Kotlin, Jetpack Compose, Room, Hilt) para jugar TTRPG con mazos de cartas, mesa de juego, tablas aleatorias, encuentros, NPCs y más.

## Primeros pasos

```bash
git clone https://github.com/AkkarinRothen/DeckApp.git
cd DeckApp
```

1. Instala **JDK 21** y el **Android SDK** (platform 35, build-tools 35.0.0; basta con Android Studio).
2. Crea `local.properties` en la raíz con `sdk.dir=...` (no se commitea).
3. Compila la variante de desarrollo (la primera vez tarda varios minutos):
   ```bash
   ./gradlew :app:assembleDebug        # en PowerShell: .\gradlew.bat :app:assembleDebug
   ```
4. Instala sin borrar datos: `adb install -r app/build/outputs/apk/debug/app-debug.apk`

La variante Dev (`com.deckapp.ttrpg.debug`) convive con la app estable. Más detalle: [`AGENTS.md`](AGENTS.md) (entorno, adb, flujo de trabajo), [`CLAUDE.md`](CLAUDE.md) (arquitectura), [`VERSIONING.md`](VERSIONING.md) y [`DEVLOG.md`](DEVLOG.md).
