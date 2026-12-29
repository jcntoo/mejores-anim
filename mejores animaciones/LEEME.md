# CraftBoy Devace (Fabric, Minecraft 26.4)

## 1. Compilar el .jar
**Sin instalar nada:** crea un repositorio en GitHub, sube el contenido de esta carpeta
(incluida la carpeta oculta `.github`), abre la pestaña **Actions**, ejecuta "Compilar mod"
y descarga el artefacto `craftboy-devace`.

**En tu PC:** instala el JDK 25, abre una terminal en esta carpeta y ejecuta
`gradlew.bat build` (Windows) o `./gradlew build` (Mac/Linux). El .jar queda en `build/libs`
(usa el que NO termina en `-sources`).

## 2. Instalar
1. Instala Fabric Loader (0.20.1 o superior) para Minecraft 26.4.
2. Copia en `mods` el .jar del mod y Fabric API para 26.4.
3. Arranca el juego una vez: se crean `mods/roms`, `mods/roms/core` y `mods/roms/saves`.

## 3. Añadir el emulador (núcleo mGBA)
Descarga el núcleo libretro de mGBA para tu sistema desde https://buildbot.libretro.com/nightly/
(carpeta de tu sistema y arquitectura, subcarpeta `latest`), descomprímelo y déjalo en `mods/roms/core`:
`mgba_libretro.dll` (Windows), `mgba_libretro.so` (Linux) o `mgba_libretro.dylib` (Mac).
Si ya usas RetroArch, puedes copiarlo de su carpeta `cores`.
Es código nativo: descárgalo solo de la web oficial.

## 4. Jugar
- Pega tus ROMs (`.gba`, `.gbc`, `.gb`, sin comprimir) en `mods/roms`.
- Fabricación (mesa de trabajo), o búscala en la pestaña creativa de Herramientas:

      tinte morado | panel de cristal | tinte morado
      lingote de hierro | redstone    | lingote de hierro
      tinte morado | tinte morado     | tinte morado

**Cartuchos** (fabricación: fila de 3 pepitas de hierro; debajo pepita, redstone, pepita)
- Grabar: cartucho en la mano principal y clic derecho (cada clic pasa a la siguiente ROM).
- Insertar: cartucho en la mano secundaria, consola en la principal y clic derecho.
- Sacar: agachado + clic derecho. El cartucho va al hueco libre más cercano.
- La consola solo puede llevarse en la mano principal.

**Jugar:** pulsa U para encender y haz clic derecho para enfocar.

| Consola | Tecla |
|---|---|
| Encender / apagar | U |
| Cruceta | Flechas |
| A / B | X / Z |
| L / R | A / S |
| Start / Select | Intro / Retroceso |
| Guardar / cargar estado | F5 / F8 |
| Salir del enfoque | I |

Al guardar la consola se apaga y se guarda la partida.
Las partidas se guardan en `mods/roms/saves`.
