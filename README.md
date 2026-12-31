# Video Letras LG 🎬🎵

Aplicación Android **100% gratis, sin anuncios, sin internet y sin marca de agua** para crear **video lyrics** a partir de tus canciones en **MP3**, de forma fácil y rápida directamente desde tu teléfono.

---

## ✨ Características (v1.0)

- **🎵 Sube cualquier canción en MP3** desde tu teléfono (lee automáticamente título, artista y duración; permite recortar inicio/fin para estados, TikTok, Reels o Shorts).
- **🎨 Pantalla / Fondo de cualquier color**:
  - Selector de color libre **HSV + código `#RRGGBB` + 24 colores rápidos**.
  - **Color sólido**, **degradado de 2 colores** (Vertical, Horizontal, Diagonal, Radial) o **foto de fondo** con ajuste de oscuridad.
  - **Pulso de luz** y **Onda musical / Ecualizador** (Barras, Onda o Círculo) sincronizados con el ritmo real de la canción.
- **🌈 Letras y efectos de cualquier color**:
  - Color de letra, color de resaltado/karaoke, borde/trazo, sombra/neón, caja/pastilla y color de números.
  - **10 estilos rápidos (presets)** listos con 1 toque: *Neón Cyber*, *Minimal Negro*, *Oro Gala*, *Fuego Urbano*, *Pastel Pop*, *Retro VHS*, *Océano*, *Esmeralda*, *Atardecer* y *Papel Blanco*.
- **🔤 Letras y números en cualquier estilo, forma y tamaño**:
  - **12 tipografías** integradas + opción de **cargar cualquier fuente `.TTF` / `.OTF`** desde tu teléfono.
  - Tamaño ajustable (`18` a `130`), **Negrita**, *Cursiva*, `MAYÚSCULAS / minúsculas / Título`, alineación, espaciado entre letras y altura vertical (arrastrable directamente en la vista previa).
  - **6 formas**: Recto, Arco ↑, Arco ↓, Onda, Inclinado y Círculo.
  - **7 efectos**: Limpio, Borde, Sombra 3D, Neón Glow, Retro Eco, Pastilla y Marco doble.
  - **7 animaciones**: Corte, Fundido, Subir, Zoom, Rebote, Escribir y Karaoke.
  - **Números personalizables**: Reloj/tiempo (`00:12 / 03:45`), número de línea (`#01`), cuenta regresiva (`3 - 2 - 1`) y barra de progreso.
- **⏱ Sincronización fácil y precisa**:
  - **Modo Al Ritmo (1 Toque)**: reproduce tu MP3 (a `1.0×` o `0.75×`) y toca **MARCAR ESTA LÍNEA** cuando empiece cada frase.
  - **Modo Ajuste Fino (Lista)**: mueve cada línea `-0.1s` / `+0.1s`, prueba desde esa frase o captura el instante actual.
  - Compatible con importación y exportación de archivos **`.LRC`** y **`.TXT`**.
- **🎬 Exportador real de video MP4** (H.264 + AAC) hecho 100% en tu teléfono:
  - Formatos: **9:16 Vertical** (TikTok/Reels/Shorts/Estados), **16:9 Horizontal** (YouTube) y **1:1 Cuadrado** (Instagram).
  - Calidad **720p Rápido** o **1080p Full HD**.
  - Incluye **Prueba Rápida (10 seg)** antes de exportar la canción completa.
  - Guarda directamente en **`Movies/VideoLetrasLG/`** para que aparezca al instante en tu Galería.
- **💾 Proyectos guardados localmente**: todos tus video lyrics quedan guardados en la app para seguir mejorándolos con el tiempo (abrir, duplicar o eliminar).

---

## 📲 Descargar APK

- **⬇️ Descarga directa (v1.0, ~85 KB):** [VideoLetrasLG-v1.0.apk](https://github.com/luisgamez7/video-letras-lg/raw/main/descargas/VideoLetrasLG-v1.0.apk)
- Compatible con **Android 8.0 hasta Android 15** (muy ligera y rápida).

> Si tu teléfono pregunta por instalar apps externas, acepta *"Permitir desde esta fuente"*.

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
