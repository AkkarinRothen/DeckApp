# AGENTS.md

Guía para agentes de código (Codex, Claude Code u otros) que trabajan en DeckApp desde un PC local. Las reglas de arquitectura, DI, Room, navegación y testing están en [`CLAUDE.md`](CLAUDE.md) y **no se duplican aquí**: léelo primero. Este archivo cubre el entorno local, el flujo de trabajo y el estado del proyecto.

## Antes de tocar código

1. Lee las últimas entradas de `DEVLOG.md` (están arriba, las más nuevas primero).
2. Revisa `docs/planning/` (`ROADMAP.md`, `IDEAS_MEJORAS.md`, `PLAN_MEJORAS_PRIORIZADO.md`, `PLAYMAT_ARCHITECTURE_SPEC.md`).
3. Al terminar una mejora sustancial, agrega una entrada a `DEVLOG.md` con categoría (`FEATURE / ARCHITECTURE / FIX / INTEGRATION`).

## Estructura de módulos (resumen)

`:app` (NavGraph, MainActivity) · `:core:{model,domain,data,ui}` · `:feature:{library,deck,draw,import,session,settings,tables,encounters,npcs,wiki,reference,hexploration,mythic,dice}`.
Flujo de dependencias: `feature → domain ← data`. Ningún feature importa `:core:data`. La mesa de juego (playmat) vive en `:feature:draw`.

## Compilar en local (Windows)

Requisitos:
- **JDK 21.** `gradle/gradle-daemon-jvm.properties` pide JetBrains JDK 21 y Gradle lo descarga solo (vía foojay). Si falla la descarga, instala un JDK 21 (Temurin sirve) y apunta `JAVA_HOME` a él. El código compila a bytecode 17.
- **Android SDK** con platform 35 y build-tools 35.0.0 (lo más simple: Android Studio). Crea `local.properties` en la raíz (está en `.gitignore`, nunca se commitea):
  ```
  sdk.dir=C\:\\Users\\TU_USUARIO\\AppData\\Local\\Android\\Sdk
  ```
  o define `ANDROID_HOME`.
- Gradle lo trae el wrapper (8.13). No instales Gradle aparte.

Comandos (desde la raíz; en PowerShell usa `.\gradlew.bat`, en Git Bash/WSL `bash ./gradlew` porque el archivo puede no tener bit ejecutable):

```bash
./gradlew :app:assembleDebug                 # DeckApp (Dev), com.deckapp.ttrpg.debug
./gradlew :app:assembleRelease               # DeckApp estable, com.deckapp.ttrpg
./gradlew :feature:draw:compileDebugKotlin   # compilar solo un módulo (más rápido)
./gradlew :core:domain:test                  # tests unitarios
./gradlew :feature:draw:testDebugUnitTest    # tests de la mesa
```

Notas:
- La primera compilación tarda varios minutos (kapt + KSP). Hace falta red; `--offline` falla si faltan dependencias.
- El APK debug queda en `app/build/outputs/apk/debug/`.
- `:feature:tables` y `:core:data` usan kapt, el resto KSP (detalle en `CLAUDE.md`).

## Instalar en el teléfono con adb

La variante **Dev** convive con la app estable (otro applicationId y otra base de datos), así que instalar Dev no toca las partidas reales. Detalle en `VERSIONING.md`.

1. Activa *Opciones de desarrollador → Depuración USB* (o *Depuración inalámbrica*).
2. Conexión: por USB `adb devices`; por wifi `adb pair IP:PUERTO_EMPAREJAMIENTO` y luego `adb connect IP:PUERTO`.
3. **Respaldo previo** (si vas a actualizar la estable, que tiene datos reales): exporta un backup desde la app (Ajustes) o `adb backup`/copia de `/sdcard` antes de instalar. Ver `docs/planning/planificaciones completadas/BACKUP.md`.
4. Instalar **sin desinstalar**, siempre con `-r` para conservar los datos:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
   Nunca uses `adb uninstall` ni `pm clear` sobre `com.deckapp.ttrpg`: borra la base de datos.
5. La base está en versión Room 49; si cambias el esquema, escribe la migración (ver `CLAUDE.md`) para que actualizar no destruya datos.

## Flujo de trabajo y convenciones

- Una rama por mejora, **siempre desde `origin/master`** (`git fetch` primero; el `master` local puede estar desactualizado).
- Un PR por mejora, en borrador mientras no esté probado. Evita PRs apilados.
- Mergear de a uno, verificando antes de cada merge que la base del siguiente PR siga siendo `master`.
- Agrega o actualiza tests de la mesa (`:feature:draw`) y de dominio (`:core:domain`) cuando la lógica es pura y testeable.
- Mantén `DEVLOG.md` al día (ver arriba). Mensajes de commit y documentación en español, como el resto del repo.
- No commitees: `local.properties`, keystores (`*.jks`, `*.keystore`), logs de build, capturas del teléfono ni APKs (todo cubierto por `.gitignore`).
- No commitees cambios a `gradle/gradle-daemon-jvm.properties` solo para esquivar un problema de tu entorno.
- Checkpoints de sprint: `scripts/checkpoint.ps1` (ver `CLAUDE.md` y `VERSIONING.md`).

## GitHub CLI (`gh`)

Instalación en Windows: `winget install GitHub.cli` (reabre la terminal) y luego `gh auth login` (GitHub.com, HTTPS, login por navegador). Verifica con `gh auth status`.

```bash
git fetch origin && git checkout -b mejora/nombre origin/master
git push -u origin mejora/nombre
gh pr create --draft --base master --title "Título" --body "Qué cambia y cómo se probó"
gh pr list                    # PRs abiertos
gh pr view 17 --web           # abrir en el navegador
gh pr ready 17                # sacar de borrador
gh pr merge 17 --squash       # mergear (de a uno, tras probar)
gh pr checks 17               # estado de CI
```

## Estado y pendientes

- Las mejoras recientes de la mesa (modo una mano, mano en abanico, plantillas de mesa, nota por voz, fichas de estado y medidor de tensión, encuadrar todo, capas, accesibilidad) **no se han probado en tablet**; varias tampoco se han medido en teléfono (rendimiento).
- Ideas pendientes: **modo espectador** y **sincronización** entre dispositivos. Otras en `docs/planning/IDEAS_MEJORAS.md` y `ROADMAP.md`.
