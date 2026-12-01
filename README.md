<p align="center">
  <img src="docs/logo.png" width="160" alt="Logo World IptvBest" />
</p>

<h1 align="center">WORLD IPTVBEST</h1>

<p align="center">
  Reproductor IPTV para Android y Android TV · listas M3U/M3U8 · EPG XMLTV · TMDB · Real-Debrid · TorBox
</p>

---

## Índice

1. [Funciones](#funciones)
2. [Capturas de pantalla](#capturas-de-pantalla)
3. [Instalación](#instalación)
4. [Configuración de APIs](#configuración-de-apis)
5. [Compilar el proyecto](#compilar-el-proyecto)
6. [Publicar versiones firmadas (GitHub Actions)](#publicar-versiones-firmadas-github-actions)
7. [Sistema de actualizaciones](#sistema-de-actualizaciones)
8. [Arquitectura](#arquitectura)
9. [Seguridad](#seguridad)
10. [Aviso legal](#aviso-legal)

## Funciones

| Área | Qué incluye |
|---|---|
| **Listas IPTV** | M3U y M3U8 por URL o archivo local, varias listas, editar / desactivar / actualizar / eliminar, User-Agent por lista, cabeceras `#EXTVLCOPT` y estilo Kodi (`url\|User-Agent=…`). |
| **Contenido** | Clasificación automática en **TV en vivo**, **Películas** y **Series** (detecta `S01E02` y `1x02`), categorías por `group-title`, búsqueda. |
| **Reproductor** | Android Media3 / ExoPlayer: HLS, DASH, MPEG-TS y progresivo; selección de audio y subtítulos; pantalla completa; Picture-in-Picture; reanudar; abrir en reproductor externo. |
| **EPG** | Guía XMLTV (`.xml` y `.xml.gz`) global o por lista (`url-tvg`), «Ahora / Después» en canales y reproductor. |
| **TMDB** | Carteles, sinopsis, géneros, año, puntuación, reparto, tráilers, temporadas y episodios, tendencias, populares, búsqueda avanzada (tipo, género, año, puntuación, orden). |
| **Real-Debrid** | OAuth oficial (flujo de dispositivo) o token privado, estado de la cuenta, torrents, enlaces, renovación automática del token y manejo de sesión caducada. |
| **TorBox** | API key validada, estado de la cuenta y plan, torrents con estado y progreso, archivos y enlaces de reproducción. |
| **Torrents** | Dos motores **legales**: Internet Archive (dominio público / Creative Commons) y Academic Torrents (datasets, cursos y artículos): nombre, tamaño, disponibilidad, envío a Real-Debrid o TorBox y pestaña de tareas. |
| **Biblioteca** | Favoritos, historial y «Seguir viendo». |
| **Ajustes** | Listas, TMDB, Real-Debrid, TorBox, EPG, idioma (español / inglés), tema (oscuro / claro / sistema), reproductor, subtítulos, caché, historial, copia de seguridad, restaurar, información y actualizaciones. |
| **Actualizaciones** | Consulta GitHub Releases, notas de versión, historial, descarga con verificación de firma y SHA-256. Nunca instala en silencio. |

Las 10 secciones principales: Inicio, TV en vivo, Películas, Series, Favoritos, Mis listas, Torrents, Servicios Premium, Historial y Ajustes (menú lateral + barra inferior).

## Capturas de pantalla

Las capturas se guardan en [`docs/screenshots/`](docs/screenshots/). Tras instalar la primera versión compilada, haz capturas de Inicio, TV en vivo, ficha TMDB, Servicios Premium y Ajustes y súbelas a esa carpeta para que aparezcan aquí:

| Inicio | TV en vivo | Ficha | Premium |
|---|---|---|---|
| `docs/screenshots/home.png` | `docs/screenshots/live.png` | `docs/screenshots/detail.png` | `docs/screenshots/premium.png` |

## Instalación

1. Ve a **Releases** del repositorio y descarga `WorldIptvBest-x.y.z.apk`.
2. (Opcional) Comprueba la suma: `sha256sum -c WorldIptvBest-x.y.z.apk.sha256`.
3. En Android, permite instalar apps desde tu navegador o gestor de archivos y abre el APK.
4. En Android TV / Google TV puedes usar *Downloader* o enviar el APK con *Send Files to TV*.

Requisitos: Android 8.0 (API 26) o superior.

Primeros pasos en la app:

1. **Mis listas → Añadir por URL** (o **Importar archivo**). La app no incluye listas.
2. **Ajustes → TMDB** para activar carteles y fichas.
3. **Servicios Premium** para conectar Real-Debrid o TorBox (opcional).
4. **Ajustes → Guía EPG** si tu lista no trae `url-tvg`.

## Configuración de APIs

Ninguna clave viene incluida en el código. Todas se introducen desde la app y se guardan cifradas.

### TMDB
1. Crea una cuenta gratis en <https://www.themoviedb.org/>.
2. Ve a *Ajustes → API* y solicita una clave.
3. En la app: **Ajustes → TMDB**, pega la **API Key (v3)** o el **API Read Access Token (v4)** y pulsa *Guardar*. La app verifica la clave con `GET /3/authentication` antes de guardarla.

> Este producto usa la API de TMDB pero no está avalado ni certificado por TMDB.

### Real-Debrid
Dos opciones en **Servicios Premium → Real-Debrid**:

- **OAuth (recomendado):** pulsa *Obtener código*, abre `real-debrid.com/device` e introduce el código. Se usa el `client_id` público que Real-Debrid documenta para apps de código abierto (`X245A4XAIBGVM`); la app recibe credenciales propias de tu cuenta y renueva el token automáticamente.
- **Token privado:** cópialo de <https://real-debrid.com/apitoken>.

### TorBox
En **Servicios Premium → TorBox** pega tu API key (torbox.app → *Settings → API*). Se valida con `GET /v1/api/user/me` y, si no es válida, no se guarda.

### EPG
Pega una URL XMLTV en **Ajustes → Guía EPG** o en la ficha de cada lista. Los programas se asocian por `tvg-id`.

## Compilar el proyecto

Requisitos: Android Studio (Ladybug o superior) con JDK 17 y Android SDK 35.

```bash
git clone https://github.com/baskettv23/WorldIptvBest.git
cd WorldIptvBest
./gradlew assembleDebug        # APK de pruebas: app/build/outputs/apk/debug/
./gradlew assembleRelease      # APK de publicación (ver firma abajo)
```

Versión personalizada: `./gradlew assembleRelease -PversionName=1.2.0 -PversionCode=12`.

Si publicas desde otro repositorio, cambia `GITHUB_REPO` en `app/build.gradle.kts` para que el sistema de actualizaciones consulte el tuyo.

## Publicar versiones firmadas (GitHub Actions)

El flujo `.github/workflows/android.yml` compila en cada `push` a `main` (APK como artefacto) y, al subir una etiqueta `v*`, crea un **GitHub Release** con el APK y su `.sha256`.

### 1. Crear tu keystore (una sola vez, en tu ordenador)

```bash
keytool -genkeypair -v -keystore worldiptvbest-release.jks -alias worldiptvbest \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 worldiptvbest-release.jks > keystore.b64
```

Guarda el `.jks` y las contraseñas en un lugar seguro: **si los pierdes no podrás publicar actualizaciones compatibles.** Nunca subas el `.jks` al repositorio.

### 2. Añadir los secretos en GitHub

*Settings → Secrets and variables → Actions → New repository secret*:

| Secreto | Valor |
|---|---|
| `SIGNING_KEYSTORE_BASE64` | contenido de `keystore.b64` |
| `SIGNING_STORE_PASSWORD` | contraseña del keystore |
| `SIGNING_KEY_ALIAS` | `worldiptvbest` |
| `SIGNING_KEY_PASSWORD` | contraseña de la clave |

Sin estos secretos, el APK *release* se firma con la clave de depuración pública de `keystore/debug.keystore` (válido para pruebas, **no** para distribución).

### 3. Publicar una versión

```bash
# Actualiza CHANGELOG.md (se usa como notas de la versión)
git tag v1.0.0
git push origin v1.0.0
```

## Sistema de actualizaciones

**Ajustes → Comprobar actualizaciones**:

1. Consulta `api.github.com/repos/<repo>/releases` y compara versiones.
2. Muestra el número de versión, las novedades y el historial completo.
3. Solo al pulsar *Descargar y verificar* descarga el APK oficial y comprueba:
   - la suma **SHA-256** publicada junto al APK;
   - que el **paquete** sea `com.worldiptvbest.app`;
   - que el **certificado de firma** coincida con el de la app instalada.
4. *Instalar* abre el instalador del sistema; Android pide confirmación. Los ajustes, listas y favoritos se conservan.

Al abrir la app también se comprueba (si está activado) y solo se **avisa**; nunca se descarga ni instala nada en segundo plano.

## Arquitectura

Kotlin · Jetpack Compose · Material Design 3 · MVVM · Coroutines/Flow · Room · Retrofit/OkHttp · DataStore · Media3 · Coil.

```
app/src/main/java/com/worldiptvbest/app/
├── core/            seguridad (SecureStore), red, validación de URLs, utilidades
├── data/
│   ├── db/          Room: listas, canales, favoritos, historial, EPG
│   ├── iptv/        parser M3U, clasificador, repositorios de listas y biblioteca
│   ├── epg/         parser XMLTV y repositorio de guía
│   ├── tmdb/        API oficial TMDB
│   ├── realdebrid/  OAuth + REST de Real-Debrid
│   ├── torbox/      API de TorBox
│   ├── torrents/    fuentes legales (Internet Archive)
│   ├── update/      GitHub Releases + verificación de APK
│   ├── settings/    DataStore
│   └── backup/      copias de seguridad JSON
├── di/              contenedor de dependencias
├── player/          PlayerActivity (Media3)
└── ui/              tema, navegación, componentes y pantallas (un ViewModel por pantalla)
```

Cada integración vive en su propio paquete con su API, modelos y repositorio, de modo que se puede extraer a un módulo Gradle independiente o añadir nuevas fuentes sin tocar la UI.

## Seguridad

- Claves y tokens en `EncryptedSharedPreferences` (AES-256-GCM, clave maestra en Android Keystore). Nunca en texto plano ni en DataStore.
- Las copias de seguridad **no** incluyen claves ni tokens.
- Sin credenciales predeterminadas en el código.
- URLs de listas y EPG validadas (solo `http`/`https`, servidor válido, tamaño máximo 300 MB).
- APIs siempre por HTTPS; HTTP solo para flujos de listas que lo requieran.
- Registro de red solo en depuración y sin cabeceras (no se registran tokens).
- `allowBackup=false` para que los datos cifrados no se copien a otros dispositivos.

## Aviso legal

World IptvBest es un **reproductor**: no incluye, vende ni enlaza listas, canales ni contenido protegido. Usa solo listas, enlaces y torrents que tengas derecho a ver. El módulo Torrents consulta exclusivamente obras de dominio público o con licencia Creative Commons de Internet Archive y contenido académico compartido legítimamente en Academic Torrents; no incluye trackers privados. Real-Debrid, TorBox, TMDB e Internet Archive son marcas de sus respectivos propietarios.

Historial de cambios: [CHANGELOG.md](CHANGELOG.md).
