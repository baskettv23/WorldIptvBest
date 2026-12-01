# Historial de versiones

## 1.6.1
- Se elimina el navegador web integrado.

## 1.6.0
- **Add-ons** compatibles con el formato de Stremio: instálalos por URL (manifest.json o stremio://), actívalos, actualízalos o elimínalos.
- Catálogos de los add-ons con fichas, temporadas y episodios.
- «Fuentes de add-ons» en las fichas de TMDB (películas y episodios): enlaces directos se reproducen al instante; los torrents se resuelven con Real-Debrid o TorBox.
- La app no incluye ningún add-on.

## 1.5.0
- Avatares de perfil **animados** estilo Telegram (Noto Animated Emoji de Google, CC BY 4.0).
- Paquetes de emojis por categorías: Épicos, Deportes, Galaxia, Animales, Gaming, Comida y Banderas (más de 170).

## 1.4.0
- **Perfiles** con avatares de emojis épicos y colores: cada perfil tiene sus propios favoritos, historial y «Seguir viendo».
- Pantalla «¿Quién está viendo?» al abrir la app cuando hay varios perfiles; cambio rápido desde la barra superior o el menú lateral.
- Los perfiles se incluyen en las copias de seguridad y en la transferencia por QR.
- Lo que ya tenías pasa al perfil «Principal».

## 1.3.0
- **Transferencia por QR** para instalar en Google TV / Android TV: en la TV abre *Ajustes → Recibir configuración (QR)* y escanéalo desde el móvil (*Ajustes → Enviar configuración a la TV*). Pasa listas, favoritos, ajustes y, si quieres, las claves de TMDB, Real-Debrid y TorBox.
- Sin la app en el móvil: al escanear el QR con la cámara se abre un formulario web para enviar una lista y claves.
- Al restaurar una copia de seguridad, los ajustes se mezclan con los actuales en lugar de reiniciarlos.

## 1.2.1
- Navegador: el menú lateral ya no se abre al deslizar sobre la página web (se abre con el botón ☰).

## 1.2.0
- Nuevo **Navegador** (menú lateral): busca en DuckDuckGo, Google o Bing, o escribe una dirección. Atrás, adelante, recargar e inicio.
- Si abres un enlace .m3u/.m3u8, puedes añadirlo directamente como lista IPTV.

## 1.1.0
- Nuevo motor de búsqueda de torrents legales: **Academic Torrents** (datasets, cursos, clases y artículos), con filtro por tipo.
- Selector de motor en la sección Torrents (Internet Archive / Academic Torrents).

## 1.0.0 — Primera versión
- Reproductor IPTV con Media3/ExoPlayer: HLS (M3U8), DASH, MPEG-TS y archivos progresivos.
- Listas M3U/M3U8 por URL o archivo local; varias listas; editar, desactivar, actualizar y eliminar.
- Clasificación automática en TV en vivo, películas y series (temporadas y episodios).
- Guía EPG XMLTV (.xml y .xml.gz) con «Ahora / Después».
- Favoritos, historial y «Seguir viendo» con reanudación.
- Integración TMDB: tendencias, populares, fichas, reparto, tráilers, temporadas y búsqueda avanzada.
- Real-Debrid (OAuth de dispositivo o token privado) y TorBox (API key): cuenta, torrents, enlaces y reproducción.
- Módulo Torrents con fuentes legales de Internet Archive (dominio público / Creative Commons).
- Ajustes: tema, idioma, reproductor, subtítulos, caché, historial, copias de seguridad y restauración.
- Actualizaciones desde GitHub Releases con verificación de firma y SHA-256.
- Claves y tokens cifrados con Android Keystore.
