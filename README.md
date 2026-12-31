# Video Letras LG 🎬🎵

Aplicación Android **100% gratis, sin anuncios, sin internet y sin marca de agua** para crear **video lyrics** a partir de tus canciones en **MP3**, de forma fácil y rápida directamente desde tu teléfono.

---

## ✨ Características (v1.1)

- **🔍 Búsqueda automática de letras YA sincronizadas (LRCLIB):** al subir tu MP3, toca **`Buscar Letra YA Sincronizada`** y descarga gratis (sin cuenta, sin API key) la letra oficial con tiempos exactos al milisegundo. *(Los tiempos `[00:12.34]` nunca aparecen en el video; el permiso `INTERNET` solo se usa cuando tocas buscar).*
- **🎚️ Desfase global (`-1s / -0.5s / -0.1s / +0.1s / +0.5s / +1s`):** mueve *toda* la letra a la vez en un toque si tu MP3 tiene una intro distinta.
- **✨ Modo Solo Letra Limpia (1 toque):** oculta reloj, `#` de línea, cuenta regresiva, título y barras para dejar únicamente tu color de fondo y las letras perfectamente sincronizadas.
- **🎵 Sube cualquier canción en MP3** desde tu teléfono (lee automáticamente título, artista y duración; permite recortar inicio/fin para estados, TikTok, Reels o Shorts).
- **🎨 Pantalla / Fondo de cualquier color:** selector libre **HSV + `#RRGGBB` + 24 colores rápidos**, sólido, degradado de 2 colores o foto de fondo.
- **🌈 Letras y números en cualquier color, estilo, forma y tamaño:** 12 tipografías + cargar `.TTF`/`.OTF`, 6 formas, 7 efectos, 7 animaciones, 10 estilos rápidos y **salto de línea equilibrado** sin palabras huérfanas.
- **⏱ Sincronización manual de respaldo:** modo *Al Ritmo (1 Toque)* con velocidad `0.75×/1.0×`, *Ajuste Fino (Lista)* e importar/exportar **`.LRC` / `.TXT`**.
- **🎬 Exportador real de video MP4** (H.264 + AAC) en **9:16**, **16:9** o **1:1** (`720p` o `1080p`), guardado directo en **`Movies/VideoLetrasLG/`**, sin marca de agua.
- **💾 Proyectos guardados localmente:** abre, duplica o elimina tus proyectos cuando quieras.

---

## 📲 Descargar APK

- **⬇️ Descarga directa (v1.1, última versión):** [VideoLetrasLG-v1.1.apk](https://github.com/luisgamez7/video-letras-lg/raw/main/descargas/VideoLetrasLG-v1.1.apk)
- Versión anterior: [VideoLetrasLG-v1.0.apk](https://github.com/luisgamez7/video-letras-lg/raw/main/descargas/VideoLetrasLG-v1.0.apk)
- Compatible con **Android 8.0 hasta Android 15** (ultraligera y rápida).

> **Nota de instalación v1.1:** como esta versión usa una firma distinta a la `v1.0`, desinstala la `v1.0` una sola vez antes de instalar la `v1.1`. Si tu teléfono pregunta por instalar apps externas, acepta *"Permitir desde esta fuente"*.

---

## 🛠️ Compilar desde código fuente (Android SDK puro)

Este proyecto no usa Gradle, Kotlin ni AndroidX — se compila en segundos directamente con `aapt2`, `javac`, `d8`, `zipalign` y `apksigner`:

```bash
KEYSTORE_PASS="tu_clave_segura" bash build.sh
```

Para ejecutar las pruebas unitarias del parser `.LRC`:

```bash
mkdir -p build/tests
javac --release 8 -cp "$ANDROID_HOME/platforms/android-35/android.jar" -d build/tests \
  src/com/lg/videoletras/LyricLine.java \
  src/com/lg/videoletras/LrcHelper.java \
  tests/LrcHelperTest.java
java -cp "build/tests:$ANDROID_HOME/platforms/android-35/android.jar" com.lg.videoletras.LrcHelperTest
```

---

## 📁 Estructura del proyecto

- `src/com/lg/videoletras/MainActivity.java` — Pantalla de inicio y proyectos guardados.
- `src/com/lg/videoletras/EditorActivity.java` — Editor completo (MP3, Letras, Color, Estilo, Sincro y Exportar).
- `src/com/lg/videoletras/LyricCanvasRenderer.java` — Motor gráfico compartido entre la vista previa y el exportador MP4 (WYSIWYG 1:1).
- `src/com/lg/videoletras/LyricPreviewView.java` — Vista previa interactiva (tocar para reproducir, arrastrar para mover altura).
- `src/com/lg/videoletras/ColorPickerDialog.java` — Selector libre de color HSV + Hex + 24 colores rápidos.
- `src/com/lg/videoletras/VideoExporter.java` — Exportador real MP4 (MP3→AAC + energía real de ritmo + EGL14/GLES20→H.264 + MediaMuxer).
- `src/com/lg/videoletras/LrcHelper.java` — Parser/exportador `.LRC` y utilidades de sincronización.
- `src/com/lg/videoletras/LyricProject.java` — Modelo de proyecto, presets y serialización JSON.
- `src/com/lg/videoletras/ProjectStore.java` — Almacenamiento local seguro de proyectos, MP3, imágenes y fuentes.
- `src/com/lg/videoletras/UiKit.java` — Componentes visuales reutilizables.
