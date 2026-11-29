# INFORME TÉCNICO, ARQUITECTÓNICO, FUNCIONAL Y VISUAL INTEGRAL DE LA APLICACIÓN MÓVIL ZMARZONE

**Proyecto:** ZMARZONE — aplicación móvil de comercio electrónico  
**Denominación verificada en el código:** SmartZone / `smartzone_movil`  
**Tipo de documento:** Informe técnico de análisis estático  
**Versión del documento:** 1.0  
**Fecha:** 29 de noviembre de 2026  
**Alcance:** exclusivamente la aplicación móvil Flutter contenida en `movil/` y sus integraciones reales con el gateway  
**Autor:** No identificado en el código fuente analizado  
**Institución:** No identificado en el código fuente analizado  
**Curso:** No identificado en el código fuente analizado  
**Docente:** No identificado en el código fuente analizado  

> Nota de denominación. El usuario solicita el informe con el nombre **ZMARZONE**. En el repositorio analizado no se encontró esa cadena como nombre de producto; el código, el `pubspec.yaml`, el `README.md` y el manual usan **SmartZone**. En todo el documento se respeta el título solicitado y se aclara la discrepancia cuando se describe la evidencia.

---

## Índice

- Capítulo I. Introducción
- Capítulo II. Tecnologías empleadas
- Capítulo III. Arquitectura del sistema
- Capítulo IV. Diseño e identidad visual
- Capítulo V. Vistas del sistema
- Capítulo VI. Flujos del sistema
- Capítulo VII. Funcionalidades y reglas de negocio
- Capítulo VIII. Modelo de datos e integraciones
- Capítulo IX. Seguridad y calidad
- Capítulo X. Conclusiones y recomendaciones
- Anexo A. Estructura de directorios de la móvil
- Anexo B. Inventario resumido de vistas
- Anexo C. Paleta y estilos
- Anexo D. Catálogo de componentes compartidos
- Anexo E. Diagrama de arquitectura
- Anexo F. Diagramas de navegación
- Anexo G. Diagramas de secuencia
- Anexo H. Dependencias
- Anexo I. Evidencias visuales y capturas

---

## Nota de alcance, método y convenciones

- Se analizó únicamente `movil/`, su documentación asociada y el enrutado real del gateway que consume. No se documenta `Web-de-Ventas-de-Computadoras/`, el escritorio, el frontend Angular ni los microservicios internos salvo como destino de las peticiones de la móvil.
- Método: lectura estática de código Dart, configuración Dart/Flutter, manifiestos nativos, PWA, pruebas, manual de usuario y capturas referenciadas. No se ejecutó la aplicación ni se levantó el backend.
- Toda afirmación se apoya en una ruta relativa y, cuando es relevante, en `archivo:línea`.
- Cuando un dato solicitado no aparece en el material analizado se escribe literalmente: **No identificado en el código fuente analizado**.
- Las imágenes de `docs/manual/capturas/` se citan por su pie documental. No se describe contenido visual que no pueda verificarse desde el código o desde el manual.
- Los diagramas Mermaid representan únicamente relaciones y flujos verificables.

**Tabla 1. Identificación general del análisis**

| Aspecto | Valor verificado | Evidencia |
|---|---|---|
| Repositorio | `C:\Users\USER\Documents\GitHub\Marcos-de-Desarrollo-Web` | Ruta de trabajo |
| Directorio analizado | `movil/` | `movil/README.md:1-5` |
| Paquete Dart | `smartzone_movil` | `movil/pubspec.yaml:1` |
| Descripción declarada | `SmartZone — aplicación móvil de la tienda` | `movil/pubspec.yaml:2` |
| Versión de la app | `1.0.0+1` | `movil/pubspec.yaml:8` |
| Cliente | Flutter + Material 3 | `movil/pubspec.yaml:13-15,39-40`, `movil/lib/nucleo/config/tema.dart:64-74` |
| Backend propio en la móvil | No; consume el gateway común | `movil/lib/nucleo/config/entorno.dart:3-6,20-34`, `movil/README.md:3-5` |
| Manual de usuario | `docs/manual/manual-usuario.md`, versión 1.0, noviembre 2026 | `docs/manual/manual-usuario.md:1-5` |
| Capturas referenciadas | 32 PNG únicos en `docs/manual/capturas/` | `docs/manual/manual-usuario.md:64-390` |

---

# CAPÍTULO I. INTRODUCCIÓN

## 1.1. Contexto del proyecto

El repositorio contiene una plataforma de comercio electrónico organizada como un conjunto de aplicaciones y servicios. La aplicación móvil es un cliente Flutter que consume la misma API que la versión web; por ello comparte cuenta, catálogo, carrito y pedidos con ella (`movil/README.md:3-5`, `docs/manual/manual-usuario.md:30-33`).

La móvil cubre el recorrido de compra principal: presentación inicial, autenticación, catálogo, búsqueda, categorías, ficha de producto, carrito en servidor, checkout contra entrega, pedidos, dirección, favoritos locales y asesor de recomendaciones. La pasarela de pago con MercadoPago no está integrada en la app; el formulario de tarjeta existente es una vista previa sin cobro (`movil/lib/paginas/checkout/datos_tarjeta.dart:12-16,68-75`, `movil/README.md:123-128`).

## 1.2. Problema que atiende

La aplicación resuelve la necesidad de acceder a la tienda desde Android, iOS y web usando una sola base de datos y un solo contrato de API. Evita duplicar catálogo o cuentas en el dispositivo: solamente conserva sesión, favoritos y cachés ligeras, mientras que el carrito y los pedidos se gestionan en el servidor (`movil/lib/nucleo/servicios/carrito_servicio.dart:7-11`, `movil/lib/nucleo/servicios/compras_servicio.dart:6-9`).

## 1.3. Objetivo del informe

El documento describe, con evidencia verificable:

1. las tecnologías y dependencias realmente declaradas;
2. la arquitectura, la navegación y la gestión de estado;
3. la identidad visual y los componentes compartidos;
4. el inventario de vistas y formularios;
5. los flujos principales y su secuencia de peticiones;
6. las reglas de negocio y la trazabilidad funcional;
7. el modelo de datos, las integraciones y la persistencia;
8. la seguridad, la calidad y las pruebas;
9. las brechas entre documentación, código y comportamiento esperado.

## 1.4. Alcance y límites

**Incluido.** Código bajo `movil/lib/`, recursos bajo `movil/assets/`, configuración de Android, iOS y web, pruebas bajo `movil/test/`, `movil/integration_test/` y `movil/test_driver/`, `movil/README.md`, manual y capturas, y las reglas de enrutado del gateway que confirman hacia qué microservicio van las rutas `/api` usadas por la app.

**Excluido.** Diseño e implementación de `Web-de-Ventas-de-Computadoras/`, del panel de administración Angular, de los microservicios `catalogo`, `usuarios` y `compras` como sistemas independientes, y de las funcionalidades de escritorio. Estos solo se mencionan como destino de integraciones o como contexto documental mínimo.

## 1.5. Estado general del sistema

La aplicación se encuentra en un estado funcional para la compra contra entrega y para la consulta del catálogo. Presenta tres limitaciones relevantes:

- pago con pasarela no implementado (`movil/lib/paginas/checkout/datos_tarjeta.dart:68-75`);
- credenciales de prueba versionadas en pruebas (`movil/test/integracion_backend_test.dart:47-48`, `movil/integration_test/recorrido_app_test.dart:20-21`, `movil/integration_test/compra_contra_entrega_test.dart:63-64`);
- firma release de Android configurada con las claves de depuración (`movil/android/app/build.gradle.kts:40-45`).

## 1.6. Estructura del documento

El capítulo II describe tecnologías; el III, arquitectura; el IV, diseño visual; el V, vistas y formularios; el VI, flujos; el VII, funcionalidades y reglas; el VIII, datos e integraciones; el IX, seguridad y calidad; el X, conclusiones. Los anexos A-I concentran inventarios, paleta, componentes, diagramas, dependencias y evidencias visuales.

---

# CAPÍTULO II. TECNOLOGÍAS EMPLEADAS

## 2.1. Lenguaje, framework y versión

**Tabla 2. Base técnica declarada**

| Concepto | Valor | Evidencia |
|---|---|---|
| Lenguaje | Dart | `movil/pubspec.yaml:10-11` |
| SDK | `^3.12.0` | `movil/pubspec.yaml:11` |
| Framework | Flutter, `uses-material-design: true` | `movil/pubspec.yaml:13-15,39-40` |
| Estilo visual | Material 3 | `movil/lib/nucleo/config/tema.dart:64-74` |
| Versión de la aplicación | `1.0.0+1` | `movil/pubspec.yaml:8` |
| Paquete privado | `publish_to: 'none'` | `movil/pubspec.yaml:5` |
| Plataformas configuradas | Android, iOS y web/PWA | `movil/android/`, `movil/ios/`, `movil/web/` |
| Arranque nativo | Kotlin y Swift | `movil/android/app/src/main/kotlin/.../MainActivity.kt`, `movil/ios/Runner/AppDelegate.swift`, `movil/ios/Runner/SceneDelegate.swift` |

## 2.2. Dependencias declaradas

**Tabla 3. Dependencias y uso verificado**

| Paquete | Versión o fuente | Uso verificado en el código | Evidencia |
|---|---|---|---|
| `flutter` | SDK | Widgets, Material, navegación | `movil/pubspec.yaml:13-15` |
| `cupertino_icons` | `^1.0.8` | Iconografía del proyecto Flutter | `movil/pubspec.yaml:17` |
| `http` | `^1.6.0` | Peticiones HTTP y cliente del chat | `movil/pubspec.yaml:18`, `movil/lib/nucleo/api/cliente_api.dart:5`, `movil/lib/nucleo/servicios/chat_servicio.dart:4-5` |
| `flutter_secure_storage` | `9.2.4` | Tokens, rol y correo | `movil/pubspec.yaml:19`, `movil/lib/nucleo/api/almacen_sesion.dart:19-22` |
| `provider` | `^6.1.5+1` | Inyección y estado compartido | `movil/pubspec.yaml:20`, `movil/lib/main.dart:33-44` |
| `intl` | `^0.20.3` | Formato de fechas en `es_PE` | `movil/pubspec.yaml:21`, `movil/lib/main.dart:2,18` |
| `cached_network_image` | `^3.4.1` | Imágenes remotas con caché | `movil/pubspec.yaml:22`, `movil/lib/paginas/inicio/pagina_tienda.dart:3` |
| `flutter_svg` | `^2.3.0` | SVG de carga y branding | `movil/pubspec.yaml:23`, `movil/assets/carga/` |
| `shared_preferences` | `^2.2.2` | Favoritos por usuario y flag de bienvenida | `movil/pubspec.yaml:26`, `movil/lib/nucleo/servicios/favoritos_servicio.dart:12`, `movil/lib/paginas/portero_inicial.dart:26-37` |
| `share_plus` | `^12.0.2` | Compartir favoritos | `movil/pubspec.yaml:27`, `movil/lib/paginas/favoritos/pagina_favoritos.dart:3,159` |
| `flutter_test` | SDK | Pruebas unitarias y de widget | `movil/pubspec.yaml:30-32` |
| `integration_test` | SDK | Pruebas E2E | `movil/pubspec.yaml:33-34` |
| `flutter_driver` | SDK | Soporte de `flutter drive` | `movil/pubspec.yaml:35-36` |
| `flutter_lints` | `^6.0.0` | Reglas de análisis estático | `movil/pubspec.yaml:37`, `movil/analysis_options.yaml` |

## 2.3. Tecnologías no empleadas

No se identificó en el código fuente analizado el uso de BLoC/Cubit, Riverpod, GetX, GoRouter, rutas nombradas, Hive, SQLite, Drift ni Isar. Tampoco se declararon fuentes tipográficas personalizadas en `movil/pubspec.yaml:39-42`.

## 2.4. Backend y entorno de ejecución

**Tabla 4. Resolución del backend**

| Situación | URL | Evidencia |
|---|---|---|
| Valor inyectado | `String.fromEnvironment('API_URL')`, prioridad máxima | `movil/lib/nucleo/config/entorno.dart:26,29` |
| Emulador de Android | `http://10.0.2.2:8080` | `movil/lib/nucleo/config/entorno.dart:30` |
| iOS y otros | `http://localhost:8080` | `movil/lib/nucleo/config/entorno.dart:31` |
| Dispositivo físico | `--dart-define=API_URL=http://192.168.1.40:8080` | `movil/lib/nucleo/config/entorno.dart:16-18`, `movil/README.md:44-49` |
| Base de la API | `${apiUrl}/api` | `movil/lib/nucleo/config/entorno.dart:34` |
| Timeout centralizado | 20 segundos | `movil/lib/nucleo/config/entorno.dart:38` |
| Timeout del chat | 30 segundos, propio de `ChatServicio` | `movil/lib/nucleo/servicios/chat_servicio.dart:21` |

El gateway enruta `/api/auth/**` y `/api/usuarios/**` a `usuarios`, `/api/carrito/**`, `/api/pedidos/**`, `/api/metodos-pago/**`, `/api/envios/**` y `/api/pagos/**` a `compras`, y `/api/productos/**`, `/api/categorias/**`, `/api/chatbot/**` y otros a `catalogo` (`web-gateway/src/main/java/com/backend/web_gateway/config/RutasConfig.java:42-49,72-109`).

## 2.5. Herramientas de compilación y pruebas

Los comandos documentados son:

```bash
docker compose --profile neon up -d
cd movil
flutter run
flutter test
flutter test --exclude-tags integracion
flutter drive -d emulator-5554 \
  --driver=test_driver/integration_test.dart \
  --target=integration_test/recorrido_app_test.dart
```

Evidencia: `movil/README.md:22-31,59-85` y `movil/dart_test.yaml:1-10`.

## 2.6. Justificación de la selección tecnológica

La elección es coherente con una aplicación de alcance medio que debe compartir contrato con la web:

- Flutter permite un solo código para Android, iOS y web sin duplicar lógica de presentación.
- `Provider` resuelve la necesidad de un estado global simple introducir un patrón más complejo que el equipo no usa.
- `http` centralizado permite concentrar token, refresco, errores y timeout en `ClienteApi`.
- `flutter_secure_storage` protege los tokens frente al XML en claro de `SharedPreferences`.
- `shared_preferences` es suficiente para una preferencia local no sensible como los favoritos.
- `cached_network_image` reduce recargas del catálogo en una app que muestra imágenes remotas de forma intensiva.

La principal desventaja es la ausencia de enrutado declarativo y de una capa de estado más formal, lo que acopla varias pantallas a `ValueNotifier` globales; se detalla en los capítulos III y IX.

---

# CAPÍTULO III. ARQUITECTURA DEL SISTEMA

## 3.1. Estructura de carpetas

```text
movil/
├── lib/
│   ├── main.dart                         arranque, providers y MaterialApp
│   ├── nucleo/
│   │   ├── api/                          ClienteApi, almacén de sesión, ErrorApi, fábricas HTTP
│   │   ├── config/                       entorno.dart y tema.dart
│   │   ├── estado/                       ValueNotifier de navegación
│   │   ├── modelos/                      DTOs de dominio
│   │   └── servicios/                    sesión, catálogo, carrito, compras, favoritos y chat
│   ├── paginas/                          pantallas agrupadas por funcionalidad
│   └── widgets/                          componentes compartidos
├── assets/carga/                         SVG de branding
├── test/                                 pruebas unitarias, widget e integración
├── integration_test/                     recorridos E2E con UI real
├── test_driver/                          soporte de flutter drive
├── android/, ios/, web/                  proyectos nativos y PWA
└── README.md                             guía operativa y decisiones de diseño
```

Evidencia: `movil/README.md:7-16`, árbol verificado en el repositorio.

## 3.2. Capas y patrón arquitectónico

La aplicación no implementa un patrón MVVM, BLoC o Clean Architecture formal. La separación real es por responsabilidad de carpeta:

**Tabla 5. Capas verificadas**

| Capa | Ubicación | Responsabilidad | Evidencia |
|---|---|---|---|
| Presentación | `lib/paginas/`, `lib/widgets/` | Pantallas, formularios, estados locales de UI, componentes reutilizables | `movil/lib/paginas/`, `movil/lib/widgets/` |
| Estado compartido | `lib/nucleo/estado/`, servicios `ChangeNotifier` | Pestaña activa, favoritos, carrito, sesión | `movil/lib/nucleo/estado/navegacion.dart:3-5`, `movil/lib/nucleo/servicios/sesion.dart:14`, `movil/lib/nucleo/servicios/carrito_servicio.dart:12`, `movil/lib/nucleo/servicios/favoritos_servicio.dart:6` |
| Servicios / casos de uso | `lib/nucleo/servicios/` | Reglas de sesión, catálogo, carrito, compras, chat y favoritos | `movil/lib/nucleo/servicios/` |
| Datos / API | `lib/nucleo/api/`, `lib/nucleo/modelos/` | Cliente HTTP, errores, almacenamiento seguro y DTOs | `movil/lib/nucleo/api/`, `movil/lib/nucleo/modelos/` |
| Configuración | `lib/nucleo/config/` | URL del backend, paleta y tema global | `movil/lib/nucleo/config/entorno.dart`, `movil/lib/nucleo/config/tema.dart` |

**Figura 1. Arquitectura por capas de la aplicación móvil**

```mermaid
flowchart TB
    U[Usuario] --> P[Presentación\nlib/paginas + lib/widgets]
    P --> E[Estado compartido\nProvider / ChangeNotifier / ValueNotifier]
    E --> S[Servicios\nsesión, catálogo, carrito, compras, favoritos, chat]
    S --> A[ClienteApi\nHTTP, token, refresh, RFC 7807]
    S --> M[Modelos\nUsuario, Producto, Carrito, Pedido, Direccion, MetodoPago, MensajeChat]
    A --> AL[AlmacenSesion\nFlutterSecureStorage]
    S --> SP[SharedPreferences\nfavoritos por usuario]
    A --> GW[Gateway :8080]
    GW --> CAT[catalogo]
    GW --> USU[usuarios]
    GW --> COM[compras]
```

La instancia de `ClienteApi` se crea una sola vez en `main.dart:31` y se inyecta en los servicios mediante `Provider.value` (`main.dart:35-43`). Esa decisión es crítica: el candado de refresco de token vive dentro de `ClienteApi`, por lo que varias instancias no compartirían la protección (`movil/README.md:108-113`).

## 3.3. Gestión de estado

**Tabla 6. Mecanismos de estado**

| Mecanismo | Alcance | Uso | Evidencia |
|---|---|---|---|
| `ChangeNotifierProvider<Sesion>` | Global | Usuario autenticado, cargando, eventos de cierre de sesión | `movil/lib/main.dart:36`, `movil/lib/nucleo/servicios/sesion.dart:14-23` |
| `Provider<CatalogoServicio>` | Global | Caché en memoria de productos y categorías | `movil/lib/main.dart:37`, `movil/lib/nucleo/servicios/catalogo_servicio.dart:13-14` |
| `Provider<ComprasServicio>` | Global | Pedidos, envíos, métodos de pago, dirección | `movil/lib/main.dart:38` |
| `ChangeNotifierProvider<CarritoServicio>` | Global | Carrito, unidades, errores y carga | `movil/lib/main.dart:39`, `movil/lib/nucleo/servicios/carrito_servicio.dart:12-23` |
| `ChangeNotifierProvider<FavoritosServicio>` | Global | Favoritos por usuario | `movil/lib/main.dart:40-43` |
| `ValueNotifier<int>` | Global | Pestaña activa | `movil/lib/nucleo/estado/navegacion.dart:3` |
| `ValueNotifier<int?>` | Global | Apertura del overlay de favoritos | `movil/lib/nucleo/estado/navegacion.dart:5` |
| `ValueNotifier<dynamic>` | Global en `armazon.dart` | Categoría o marca seleccionada | `movil/lib/paginas/inicio/armazon.dart:15-18` |
| `StatefulWidget` | Local | Validación, carga, selección, debounce y pasos de checkout | `movil/lib/paginas/` |

## 3.4. Navegación

No hay rutas nombradas ni `GoRouter`. La navegación usa `Navigator.push`, `pushReplacement`, `pop` y `pushReplacement` desde cada pantalla; el shell principal es `Armazon`, con `IndexedStack` y `NavigationBar` de cuatro destinos (`movil/lib/paginas/inicio/armazon.dart:81-149`).

**Figura 2. Mapa de navegación principal**

```mermaid
flowchart LR
    A[AppSmartZone] --> B[PorteroInicial]
    B -->|primera vez| C[BienvenidaScreen]
    B -->|flag vio_bienvenida| D[Arranque]
    C -->|Comenzar| E[PaginaLogin]
    C -->|Omitir| D
    E -->|login o registro| D
    D --> F[Armazon]
    F --> G[PaginaTienda]
    F --> H[PaginaCategorias / PaginaCategoriaProductos]
    F --> I[PaginaCarrito]
    F --> J[PaginaPerfil]
    G --> K[BuscadorWidget]
    G --> L[PaginaProducto]
    H --> L
    K --> L
    L --> I
    I --> M[PaginaCheckout]
    M --> N[PaginaCompraRealizada]
    J --> O[PaginaPedidos]
    O --> P[PaginaDetallePedido]
    J --> Q[PaginaFavoritos]
    J --> R[PaginaDirecciones]
    J --> S[ChatPagina]
    G --> S
```

El overlay de favoritos se monta con `Offstage` dentro del `Stack` del shell, controlado por `favoritosDesdeNotifier` (`movil/lib/paginas/inicio/armazon.dart:68-105`). La pestaña de categorías puede sustituir el grid por `PaginaCategoriaProductos` cuando `categoriaSeleccionadaNotifier` contiene una categoría o una marca (`armazon.dart:85-96`).

## 3.5. Cliente HTTP centralizado

`ClienteApi` concentra las operaciones `get`, `post`, `put`, `patch` y `delete` sobre `${Entorno.apiBase}$ruta` (`movil/lib/nucleo/api/cliente_api.dart:42-65`). Funciones verificadas:

1. añade `Accept: application/json`, `Content-Type` cuando hay cuerpo y `Authorization: Bearer <token>` si existe (`cliente_api.dart:67-75`);
2. aplica el timeout de 20 segundos y traduce `SocketException`, `TimeoutException` y `HttpException` a `ErrorApi.sinConexion` (`cliente_api.dart:77-90`);
3. en 401, refresca una sola vez, con candado `_refrescoEnCurso`, y reintenta (`cliente_api.dart:35-38,92-108,119-153`);
4. excluye de refresco `/auth/login`, `/auth/registrar` y `/auth/refresh` para no confundir credenciales inválidas con sesión caducada (`cliente_api.dart:111-117`);
5. convierte errores RFC 7807 a `ErrorApi` (`cliente_api.dart:155-193`);
6. usa implementación HTTP distinta para IO y web mediante import condicional (`cliente_api.dart:10-12`).

## 3.6. Sesión y almacenamiento seguro

`AlmacenSesion` usa `FlutterSecureStorage` con `encryptedSharedPreferences` en Android y `first_unlock` en iOS (`movil/lib/nucleo/api/almacen_sesion.dart:13-22`). Guarda cuatro claves: `token_acceso`, `token_refresco`, `rol` y `email` (`almacen_sesion.dart:24-32`). Tras un refresco solo actualiza el token de acceso (`almacen_sesion.dart:48-50`).

`Sesion` restaura la sesión con `GET /auth/yo` si hay token de refresco (`movil/lib/nucleo/servicios/sesion.dart:39-62`), inicia sesión con `POST /auth/login` (`sesion.dart:66-88`), registra con `POST /auth/registrar` y entra automáticamente después (`sesion.dart:138-169`), recupera clave en dos pasos (`sesion.dart:90-124`) y cierra sesión con mejor esfuerzo contra `POST /auth/logout` (`sesion.dart:171-185`).

## 3.7. Arranque

`Arranque` espera la sesión, productos y categorías, y carrito si hay usuario, con un suelo de 400 ms, aviso de lentitud a los 3,5 s y techo de 15 s (`movil/lib/paginas/arranque.dart:32-45,74-116`). Precarga el catálogo para que `PaginaTienda` se pinte desde caché sin un segundo spinner (`arranque.dart:12-24`, `pagina_tienda.dart:30-43`).

## 3.8. Decisiones arquitectónicas y deudas

**Decisiones positivas.** Un solo cliente HTTP, servicios desacoplados de las pantallas, caché de catálogo, errores traducidos a un tipo único, almacenamiento seguro para secretos y carrito en servidor.

**Deudas.** Estado de navegación global mutable (`movil/lib/nucleo/estado/navegacion.dart:3-5`), `ChatServicio` fuera de `ClienteApi` (`movil/lib/nucleo/servicios/chat_servicio.dart:4-5,15-21`), favoritos solo locales (`movil/lib/nucleo/servicios/favoritos_servicio.dart:12,57-63`), pago con pasarela pendiente y branding inconsistente entre Android, iOS y PWA.

---

# CAPÍTULO IV. DISEÑO E IDENTIDAD VISUAL

## 4.1. Sistema visual aplicado

El tema se construye en `construirTema()` sobre `ThemeData.light(useMaterial3: true)` y usa `ColorScheme.fromSeed` con el verde de marca (`movil/lib/nucleo/config/tema.dart:64-74`). El archivo comenta que la paleta procede de la web, pero este informe no documenta el frontend Angular; únicamente verifica los valores declarados en la móvil.

**Tabla 7. Paleta declarada en `tema.dart`**

| Constante | HEX | Uso verificado | Evidencia |
|---|---|---|---|
| `verde` | `#06B56C` | Botones, enlaces, acentos, semilla del tema | `movil/lib/nucleo/config/tema.dart:11-12,68-73` |
| `verdeVivo` | `#00DE80` | Logotipo y éxito; alias `acentoVerde` | `tema.dart:14-15,42-43` |
| `verdeSuave` | `#EAFAF2` | Fondos de iconos, chips e indicador de NavigationBar | `tema.dart:17-18,144,159` |
| `grisOscuro` | `#2D2D2D` | Pie y avisos pendientes | `tema.dart:20-21`, `movil/lib/widgets/aviso_pendiente.dart:14` |
| `texto` | `#202020` | Texto principal | `tema.dart:23` |
| `textoSuave` | `#6B7671` | Etiquetas y texto secundario | `tema.dart:24` |
| `textoTenue` | `#8A9B90` | Texto tenue y campos | `tema.dart:25` |
| `borde` | `#E6E9E7` | Bordes de tarjetas y campos | `tema.dart:27,129-138` |
| `fondo` | `#F3F4F6` | Fondo de scaffold | `tema.dart:28,74` |
| `fondoClaro` | `#F8F8F8` | Fondo claro de capturas y checkout | `tema.dart:38-40`, `movil/lib/paginas/checkout/pagina_checkout.dart:75` |
| `rojo` | `#DC3545` | Errores y favorito activo | `tema.dart:29`, `movil/lib/widgets/boton_favorito.dart:40` |
| `negroTarjeta` | `#0B120E` | Tarjetas protagonistas y método seleccionado | `tema.dart:57-58`, `movil/lib/paginas/checkout/paso_metodo_pago.dart:260,270` |
| `advertencia` | `#F2A65A` | Advertencias | `tema.dart:60-61` |

## 4.2. Tipografía

No se declararon fuentes personalizadas. La app usa la tipografía por defecto de Material 3 (`movil/pubspec.yaml:39-42`, `movil/lib/nucleo/config/tema.dart:64-74`). Los estilos explícitos más repetidos son:

- título de `AppBar`: 18 px, peso 700 (`tema.dart:82-86`);
- botones elevados: 15 px, peso 600 (`tema.dart:99-107`);
- etiquetas de `NavigationBar`: 10 px, peso 700 si está seleccionada (`tema.dart:146-155`);
- texto de chips: peso 600 en verde (`tema.dart:158-162`).

## 4.3. Componentes del tema global

**Tabla 8. Componentes configurados globalmente**

| Componente | Configuración | Evidencia |
|---|---|---|
| `AppBar` | Blanca, texto oscuro, elevación 0, título izquierdo | `tema.dart:76-87` |
| `Card` | Blanca, sin elevación, radio 14, borde `#E6E9E7` | `tema.dart:89-97` |
| `ElevatedButton` | Verde, texto blanco, radio 10, padding 14×20 | `tema.dart:99-108` |
| `OutlinedButton` | Texto y borde verde, radio 10 | `tema.dart:110-117` |
| `TextButton` | Color verde | `tema.dart:119-121` |
| Campos de texto | Rellenos blancos, radio 10, foco verde | `tema.dart:123-140` |
| `NavigationBar` | Blanca, indicador verde suave | `tema.dart:142-156` |
| `Chip` | Fondo verde suave, texto verde, sin borde | `tema.dart:158-162` |
| Divisores y progress | Borde gris y indicador verde | `tema.dart:164-165` |

## 4.4. Componentes compartidos propios

**Tabla 9. Catálogo de widgets propios**

| Widget | Función | Evidencia |
|---|---|---|
| `BotonAccion` | Botón principal reutilizable | `movil/lib/widgets/boton_accion.dart` |
| `CampoEtiquetado` | Campo con etiqueta, icono, validación y ofuscación | `movil/lib/widgets/campo_etiquetado.dart` |
| `TarjetaProducto` y variantes | Tarjetas de catálogo, búsqueda y categoría | `movil/lib/widgets/tarjeta_producto.dart`, `movil/lib/paginas/inicio/pagina_tienda.dart:220` |
| `AgregarAlCarrito` | Añade una unidad desde tarjetas y chat | `movil/lib/widgets/agregar_al_carrito.dart:17-58` |
| `ConfirmacionAgregar` | Bottom sheet de confirmación y aviso flotante | `movil/lib/widgets/confirmacion_agregar.dart:15-51` |
| `BotonFavorito` | Alterna favorito y pide login si hace falta | `movil/lib/widgets/boton_favorito.dart:21-74` |
| `ControlCantidad` | Selector de cantidad | `movil/lib/widgets/control_cantidad.dart` |
| `CabeceraSeccion` | Cabecera con título, subtítulo y volver | `movil/lib/widgets/cabecera_seccion.dart` |
| `ChipEstado` | Etiqueta de estado de pedido o envío | `movil/lib/widgets/chip_estado.dart` |
| `IndicadorPasos` | Indicador visual de los tres pasos del checkout | `movil/lib/widgets/indicador_pasos.dart` |
| `AvisoPendiente` | Snackbar honesto para módulos no implementados | `movil/lib/widgets/aviso_pendiente.dart:8-17` |
| `formatos.dart` | Formato `soles()` y fechas | `movil/lib/widgets/formatos.dart`, `movil/test/modelos_test.dart:127-137` |

## 4.5. Iconografía y recursos gráficos

Se usan iconos de Material Icons (`Icons.home_outlined`, `Icons.shopping_cart_outlined`, `Icons.favorite`, `Icons.chat`, entre otros) y `cupertino_icons` declarado en `pubspec.yaml:17`. Los recursos locales están en `movil/assets/carga/` y se registran en `movil/pubspec.yaml:41-42`. Las imágenes de producto son remotas y se cargan con `cached_network_image` (`movil/lib/paginas/inicio/pagina_tienda.dart:3`). En las recomendaciones del chat, las URLs relativas que empiezan por `/` se prefijan con la URL del gateway (`movil/lib/nucleo/servicios/chat_servicio.dart:33-36`).

## 4.6. Adaptación y responsive

No se identificó en el código fuente analizado un sistema de breakpoints, `LayoutBuilder` por ancho o diseño adaptable a tablet. La interfaz se construye con `ListView`, `GridView.builder` de dos columnas en la portada (`movil/lib/paginas/inicio/pagina_tienda.dart:205-216`), `SafeArea`, `MediaQuery.viewInsets.bottom` en bottom sheets (`movil/lib/paginas/categorias/pagina_categoria_productos.dart:190-196`) y padding inferior según `MediaQuery.paddingOf(context).bottom` en los pies de checkout (`movil/lib/paginas/checkout/paso_datos.dart:144-149`).

Las orientaciones declaradas en iOS incluyen retrato y Horizontal izquierda/derecha (`movil/ios/Runner/Info.plist:56-68`). La PWA declara `orientation: portrait-primary` (`movil/web/manifest.json:9`).

## 4.7. Accesibilidad y usabilidad

**Verificado.** Campos con etiqueta, `TextInputType` adecuado para correo, teléfono y fecha (`movil/lib/paginas/checkout/paso_datos.dart:57-76`, `movil/lib/paginas/checkout/datos_tarjeta.dart:114-137`), ofuscación de contraseña y CVV, `Tooltip` implícito en `IconButton` de Material, estados de carga y error, y avisos `SnackBar` con información accionable.

**No identificado en el código fuente analizado.** Etiquetas semánticas explícitas (`Semantics`), soporte de lectores de pantalla más allá del comportamiento estándar de Material, navegación por teclado, tamaños mínimos de objetivo táctil auditados, contraste medido con herramientas ni modo de alto contraste.

---

# CAPÍTULO V. VISTAS DEL SISTEMA

## 5.1. Inventario técnico de pantallas

**Tabla 10. Inventario de vistas, formularios y componentes de interacción**

| N.º | Pantalla | Archivo y línea | Objetivo | Usuario | Entradas y validaciones | Acciones | Estados | Servicios o datos | Entrada típica | Salida típica | Componentes | Datos mostrados | Mensajes y errores | Observaciones |
|---:|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 1 | `AppSmartZone` | `movil/lib/main.dart:24-52` | Raíz de la app | Todos | Ninguna | Inyectar providers, tema e idioma | Construcción única | `ClienteApi`, servicios | `main()` | `PorteroInicial` | `MultiProvider`, `MaterialApp` | Título SmartZone | No aplica | `home: PorteroInicial()` en `main.dart:49` |
| 2 | `PorteroInicial` | `movil/lib/paginas/portero_inicial.dart:7-77` | Decidir si muestra bienvenida | Todos | Flag `vio_bienvenida` | Marcar flag, navegar | Cargando, primera vez, ya vista | `FlutterSecureStorage` | Arranque de app | `BienvenidaScreen` o `Arranque` | `Scaffold` | Sin datos de negocio | Error de almacenamiento se ignora | UsaStorage directo, no `AlmacenSesion` |
| 3 | `BienvenidaScreen` | `movil/lib/paginas/bienvenida/bienvenida_screen.dart:4` | Onboarding de 3 páginas | Nuevo usuario | Gestos de paginación | Siguiente, Comenzar, Omitir, ir a login | Página activa | Flag local | Primera apertura | `PaginaLogin` o `Arranque` | PageView | Mensajes de marca | No identificado en el código fuente analizado | Manual: `docs/manual/manual-usuario.md:60-71` |
| 4 | `Arranque` | `movil/lib/paginas/arranque.dart:25-132` | Precargar sesión y catálogo | Todos | Ninguna | Cargar, esperar, transicionar | Cargando, lento, listo | `Sesion`, `CatalogoServicio`, `CarritoServicio` | Bienvenida o login | `Armazon` | `AnimatedSwitcher`, `PantallaCarga` | Progreso y aviso de lentitud | Fallos de carga se absorben y se reintentan en destino | Suelo 400 ms, aviso 3,5 s, techo 15 s |
| 5 | `PantallaCarga` | `movil/lib/paginas/pantalla_carga.dart:21` | Splash visual | Todos | Ninguna | Animar marca | Animando | SVG local | `Arranque` | `Armazon` | `flutter_svg` | Logo y aviso opcional | Aviso de lentitud | Manual no la describe por separado |
| 6 | `Armazon` | `movil/lib/paginas/inicio/armazon.dart:20-152` | Shell con cuatro pestañas | Todos | Índice de pestaña, categoría, badge | Cambiar pestaña, abrir favoritos, cerrar overlay | Pestaña activa, favoritos abiertos | `CarritoServicio`, `Sesion` | `Arranque` | Cualquier módulo | `IndexedStack`, `NavigationBar`, `Offstage` | Unidades del carrito, etiqueta Entrar/Perfil | PopScope cierra overlay | Tres `ValueNotifier` globales |
| 7 | `PaginaTienda` | `movil/lib/paginas/inicio/pagina_tienda.dart:18-238` | Portada y catálogo | Todos, invitado incluido | Refresco de datos | Buscar, ver categorías, ver producto, agregar, favorito | Cargando, error, contenido | `CatalogoServicio` | Pestaña Inicio | `BuscadorWidget`, `PaginaProducto`, `PaginaCategorias` | `RefreshIndicator`, tarjetas | Ofertas, Top 8, catálogo completo | `_MensajeError` con reintento | Usa caché de arranque para evitar spinner |
| 8 | `BuscadorWidget` | `movil/lib/paginas/inicio/buscador_widget.dart:11-411` | Búsqueda con sugerencias | Todos | Texto; debounce 400 ms | Buscar, borrar historial, seleccionar sugerencia, ver ficha | Sin texto, sugerencias, resultados, carga | `CatalogoServicio.productos(buscar:)` | Icono de búsqueda | `PaginaProducto` | `TextField`, `ListTile` | Recientes, sugerencias, resultados | Error de búsqueda se silencia y deja lista vacía | Historial en memoria, no persistido (`buscador_widget.dart:26-30`) |
| 9 | `PaginaCategorias` | `movil/lib/paginas/categorias/pagina_categorias.dart:11` | Grid de categorías y marcas | Todos | Ninguna | Elegir categoría o marca, abrir chat | Cargando, contenido | `CatalogoServicio` | Pestaña Categorías | `PaginaCategoriaProductos` | Grid y chips | Categorías y marcas | Error de carga local | Referencia en `armazon.dart:85-96` |
| 10 | `PaginaCategoriaProductos` | `movil/lib/paginas/categorias/pagina_categoria_productos.dart:13-779` | Listado filtrable por categoría o marca | Todos | Rango de precio, atributo, orden | Abrir filtros, limpiar, ordenar, ver ficha | Cargando, filtrado, vacío | `CatalogoServicio` + caché | Categoría o marca | `PaginaProducto` | `showModalBottomSheet` en `pagina_categoria_productos.dart:161` | Productos, filtros dinámicos, conteo | Errores de carga se absorben | Filtros son locales, no piden API con filtros |
| 11 | `PaginaProducto` | `movil/lib/paginas/producto/pagina_producto.dart:19-476` | Ficha de producto | Todos | Cantidad ≤ stock | Ver galería, favorito, agregar al carrito | Cargando, error, listo, agregando, confirmación | `CatalogoServicio`, `CarritoServicio`, `Sesion`, `FavoritosServicio` | Tarjeta de producto | `PaginaLogin` o `ConfirmacionAgregar` | Galería, `ControlCantidad`, `BotonFavorito` | Precio, oferta, calificación, stock, specs | Snackbar de error o confirmación | Login con `push<bool>` en `pagina_producto.dart:69` |
| 12 | `PaginaCarrito` | `movil/lib/paginas/carrito/pagina_carrito.dart:27` | Ver y editar carrito | Autenticado | Cantidades | Cambiar cantidad, quitar, vaciar, refrescar, checkout | Vacío, cargando, error, con items | `CarritoServicio` | Pestaña Carrito o confirmación | `PaginaCheckout` | `ControlCantidad` | Items, subtotal, envío, total | Aviso de stock excedido | Carrito ligado al `uid` del token |
| 13 | `PaginaCheckout` | `movil/lib/paginas/checkout/pagina_checkout.dart:16-121` | Orquestar tres pasos | Autenticado | `FormState` de cada paso | Avanzar, volver, PopScope | Paso 1, 2, 3 | `Sesion`, carrito | Carrito | `PaginaCompraRealizada` | `CabeceraSeccion`, `IndicadorPasos` | `CheckoutDraft` | Validaciones de formulario | Un solo borrador, no se persiste |
| 14 | `PasoDatos` | `movil/lib/paginas/checkout/paso_datos.dart:9-156` | Datos del comprador | Autenticado | Nombre ≥ 2, correo regex, celular 9 dígitos | Continuar a entrega | Formulario válido/inválido | `CheckoutDraft` | Paso 1 | Paso 2 | `CampoEtiquetado` | Datos del usuario | Mensajes por campo | Aviso explícito: documento y comprobante no definidos (`paso_datos.dart:95-96`) |
| 15 | `PasoEntrega` | `movil/lib/paginas/checkout/paso_entrega.dart:13-178` | Dirección y modalidad | Autenticado | Calle, número, dep/prov/dist obligatorios; CP 5 dígitos | Elegir guardada, editar, continuar | `envio` o `recojo` | `ComprasServicio.guardarDireccion` | Paso 2 | Paso 3 | `PaginaDirecciones`, `_CostoEnvio` | Dirección, costo de envío | Regojo no disponible (`paso_entrega.dart:146-154`) | El pie se deshabilita si no es `envio` |
| 16 | `PasoMetodoPago` | `movil/lib/paginas/checkout/paso_metodo_pago.dart:17-390` | Elegir método y confirmar | Autenticado | Método seleccionado | Confirmar, reintentar carga, ver formulario de tarjeta | Carga, error, seleccionado, comprando | `ComprasServicio`, `CarritoServicio` | Paso 3 | `PaginaCompraRealizada` o `DatosTarjeta` | FutureBuilder, tarjetas de método | Métodos reales y total | Snackbar de ErrorApi | Compra sin pasarela implementada en `paso_metodo_pago.dart:70-104` |
| 17 | `DatosTarjeta` | `movil/lib/paginas/checkout/datos_tarjeta.dart:17-290` | Vista previa del formulario de tarjeta | Autenticado | Nº ≥ 13 dígitos, MM/AA, CVV ≥ 3, titular ≥ 2 | Continuar | Formulario válido/inválido | Solo controladores locales | Método con pasarela o enlace de vista previa | `ResultadoPago(sinProveedor: true)` | `CampoEtiquetado`, vista previa | Últimos 4 dígitos y titular | Aviso: no realiza cargo (`datos_tarjeta.dart:12-16`) | Los datos se limpian al salir (`datos_tarjeta.dart:44-60`) |
| 18 | `ResultadoPago` | `movil/lib/paginas/checkout/resultado_pago.dart:14-232` | Explicar resultado sin cobro | Autenticado | Ninguna | Revisar método, elegir otro, soporte | Sin proveedor, error real | `ErrorApi` opcional | `DatosTarjeta` | Checkout o soporte | `AvisoPendiente` | Explicación del estado | «No se realizó ningún cargo» (`resultado_pago.dart:29-33`) | No confirma ni niega un cobro real salvo evidencia del backend |
| 19 | `PaginaCompraRealizada` | `movil/lib/paginas/pedidos/pagina_compra_realizada.dart:15` | Confirmación posterior a la compra | Comprador | Ninguna | Ver pedidos, seguir comprando | Confirmado | `Pedido` recibido por argumento | `PasoMetodoPago` | Pedidos o tienda | Resumen | Número, fecha, correo, método, total | No identificado en el código fuente analizado | Carrito vacío por el servidor |
| 20 | `PaginaPedidos` | `movil/lib/paginas/pedidos/pagina_pedidos.dart:18` | Lista de pedidos reales | Autenticado | Texto de búsqueda, filtro de estado | Buscar, filtrar, abrir detalle | Cargando, vacío, filtrado | `ComprasServicio.misPedidos()` | Perfil > Mis pedidos | `PaginaDetallePedido` | Lista y chips | Número, fecha, total, estado | Error de carga | Filtros locales |
| 21 | `PaginaDetallePedido` | `movil/lib/paginas/pedidos/pagina_detalle_pedido.dart:19` | Detalle y trazabilidad | Autenticado | Ninguna | Reintentar pago, recomprar, ver envío | Pedido con/sin envío | `ComprasServicio.pedido`, `misEnvios` | Lista de pedidos | Carrito u otros | `ChipEstado` | Detalles, estado, envío | Aviso si no tiene productos (`pagina_detalle_pedido.dart:49-50`) | Recompra verificable en el archivo |
| 22 | `PaginaDirecciones` | `movil/lib/paginas/direcciones/pagina_direcciones.dart:18-283` | Editar dirección del perfil | Autenticado | Campos de `Direccion`, CP 5 dígitos | Guardar, devolver dirección al checkout | Formulario válido/inválido | `ComprasServicio.guardarDireccion` | Perfil o checkout | `PasoEntrega` con `Direccion` | `CampoEtiquetado` | Dirección guardada | Snackbar de confirmación/error | Una dirección por usuario (`movil/lib/nucleo/modelos/direccion.dart:1-4`) |
| 23 | `PaginaFavoritos` | `movil/lib/paginas/favoritos/pagina_favoritos.dart:21-328` | Lista y compartir favoritos | Autenticado | IDs de favoritos | Abrir, quitar, compartir, agregar al carrito | Vacío, cargando, con items | `FavoritosServicio`, `CatalogoServicio`, `CarritoServicio`, `SharePlus` | Overlay desde AppBar o perfil | Ficha, login o carrito | Botones de compartir y corazón | Productos guardados | Snackbar de error/login | Login con `push<bool>` en `pagina_favoritos.dart:182` |
| 24 | `PaginaPerfil` | `movil/lib/paginas/perfil/pagina_perfil.dart:21-261` | Datos y accesos de cuenta | Todos | Ninguna | Pedidos, dirección, favoritos, chat, logout, módulos pendientes | Sin sesión, con sesión | `Sesion`, `Usuario` | Pestaña Perfil/Entrar | Login, pedidos, direcciones, favoritos, chat | Lista de accesos | Nombre, correo, rol, teléfono, dirección | Snackbar de módulo pendiente | Notificaciones, métodos guardados, soporte y ajustes pendientes (`pagina_perfil.dart:218-249`) |
| 25 | `PaginaLogin` | `movil/lib/paginas/login/pagina_login.dart:14-699` | Login y registro | Invitado | Correo, clave, registro con nombre/apellido, celular, dirección y términos | Entrar, registrar, recuperar, invitado, login social visual | Login/registro, enviando, error | `Sesion`, `CarritoServicio` | Perfil, carrito, producto o bienvenida | `Arranque` | Formulario y pestañas | Motivo opcional | Error general en pantalla | Tras entrar hace `pushReplacement` a `Arranque` (`pagina_login.dart:99-102`) |
| 26 | `RecuperarClavePagina` | `movil/lib/paginas/login/recuperar_clave_pagina.dart:13-445` | Recuperación en dos pasos | Invitado | Correo, código de 6 dígitos, clave nueva y repetición | Pedir código, reenviar, cambiar correo, usar código existente, cambiar clave | Paso 1, paso 2, error de código | `Sesion.solicitarRecuperacion`, `restablecerClave` | Enlace desde login | Login con correo precargado | `CampoEtiquetado` | Estado del código | Código inválido, caducado o sin intentos | Reglas de negocio documentadas en `docs/manual/manual-usuario.md:168-176` |
| 27 | `ChatPagina` | `movil/lib/paginas/chat/chat_pagina.dart:11-337` | Asesor con recomendaciones | Todos | Texto libre y sugerencias | Enviar mensaje, ver producto, agregar al carrito | Enviando, respuesta, recomendación | `ChatServicio`, `CarritoServicio` | Inicio, categorías, perfil o carrito vacío | Ficha o carrito | Burbujas y tarjeta de producto | Respuesta, producto, precio, stock | Error de conexión en el propio servicio | Respuesta HTML sanitizada en `chat_servicio.dart:84-92` |

**Componentes de interacción no considerados pantallas.** `ConfirmacionAgregar.mostrar` (`movil/lib/widgets/confirmacion_agregar.dart:15-51`) y el bottom sheet de filtros (`movil/lib/paginas/categorias/pagina_categoria_productos.dart:153-161`) son modales. No se identificó `showDialog` en el código fuente analizado; los avisos se muestran con `SnackBar` y los módulos pendientes con `mostrarModuloPendiente` (`movil/lib/widgets/aviso_pendiente.dart:8-17`).

## 5.2. Vistas principales

### 5.2.1. Portada

`PaginaTienda` consulta productos y categorías al iniciar, usa la caché de `Arranque` cuando está disponible y ofrece `RefreshIndicator` para forzar recarga (`movil/lib/paginas/inicio/pagina_tienda.dart:30-69,91-94`). Muestra banner promocional, etiquetas de garantía y envío, estantes horizontales de ofertas y productos Top, y un grid de dos columnas con el catálogo completo (`pagina_tienda.dart:151-230`).

### 5.2.2. Catálogo y búsqueda

`BuscadorWidget` genera sugerencias desde la caché de productos y categorías y lanza la búsqueda remota tras 400 ms de inactividad (`movil/lib/paginas/inicio/buscador_widget.dart:50-105`). `CatalogoServicio` envía `search`, `page=0` y `size=100` a `GET /productos` (`movil/lib/nucleo/servicios/catalogo_servicio.dart:25-39`).

`PaginaCategoriaProductos` filtra localmente por rango de precio, atributo deducido de la categoría y orden (`movil/lib/paginas/categorias/pagina_categoria_productos.dart:49-116,118-151`). El bottom sheet calcula resultados en tiempo real antes de aplicarlos (`pagina_categoria_productos.dart:153-190`).

### 5.2.3. Ficha de producto

`PaginaProducto` obtiene el producto por id, muestra galería, precio actual, porcentaje de descuento, calificación, stock y especificaciones, y controla cantidad local (`movil/lib/paginas/producto/pagina_producto.dart:42-59,180-200`). Al agregar, exige sesión, llama a `CarritoServicio.agregar`, localiza la línea agregada en la respuesta del servidor y abre `ConfirmacionAgregar` con hasta dos recomendados de la misma categoría (`pagina_producto.dart:61-145`).

### 5.2.4. Carrito

`CarritoServicio` exige sesión porque el backend asocia el carrito al `uid` del token y nunca recibe un id de usuario por parámetro (`movil/lib/nucleo/servicios/carrito_servicio.dart:7-11`). Cada mutación devuelve el carrito completo (`carrito_servicio.dart:25-38,49-63`). El modelo calcula unidades, estado vacío y envío gratis (`movil/lib/nucleo/modelos/carrito.dart:66-68`).

## 5.3. Vistas secundarias

### 5.3.1. Pedidos

`ComprasServicio` lee `GET /pedidos/mios`, `GET /pedidos/{id}` y `GET /envios/mios` sin guardar copias locales (`movil/lib/nucleo/servicios/compras_servicio.dart:6-27`). `Pedido` expone etiquetas de estado y getters `enCurso`, `entregado` y `cancelado` (`movil/lib/nucleo/modelos/pedido.dart:54-73`). `Envio` separa la logística del pago y calcula su propia etiqueta (`pedido.dart:90-143`).

### 5.3.2. Dirección

`Direccion` representa una sola dirección por usuario, con `toJson()` para guardarla (`movil/lib/nucleo/modelos/direccion.dart:1-4,39-52`). `PaginaDirecciones` valida los campos y usa `PUT /usuarios/{id}/direccion`; el id sale del usuario autenticado, no del formulario (`movil/lib/nucleo/servicios/compras_servicio.dart:51-55`).

### 5.3.3. Favoritos

`FavoritosServicio` guarda IDs bajo la clave `favoritos_usuario_{id}`, aísla la lista por cuenta y hace rollback optimista si falla la escritura (`movil/lib/nucleo/servicios/favoritos_servicio.dart:12,34-63,65-99`). `PaginaFavoritos` resuelve cada ID contra el catálogo y permite compartir la lista con `share_plus` (`movil/lib/paginas/favoritos/pagina_favoritos.dart:141-169`).

### 5.3.4. Asesor SmartZone

`ChatServicio` envía el mensaje y un historial vacío a `POST /api/chatbot/mensaje` con timeout de 30 s (`movil/lib/nucleo/servicios/chat_servicio.dart:13-21`). La respuesta se sanea para mostrarla como texto (`chat_servicio.dart:80-92`) y el primer producto recomendado se convierte en `ProductoRecomendado` con precio, rating e stock reales (`chat_servicio.dart:27-55`).

## 5.4. Formularios y validaciones

**Tabla 11. Validaciones verificadas**

| Formulario | Campo | Regla | Evidencia |
|---|---|---|---|
| Login/registro | Correo | `^[\w-\.]+@([\w-]+\.)+[\w-]{2,4}$` | `movil/lib/paginas/login/pagina_login.dart:271-279` |
| Registro | Nombre completo | Obligatorio y al menos dos palabras | `pagina_login.dart:255-263` |
| Registro | Celular | Solo dígitos, máximo 9 y longitud exacta 9 | `pagina_login.dart:287-295` |
| Registro | Contraseña | ≥ 8, minúscula, mayúscula, número y símbolo `@ $ ! % * ? &` | `pagina_login.dart:312-324` |
| Registro | Dirección y términos | Dirección no vacía y aceptación de términos | `pagina_login.dart:327-349` |
| Recuperación | Código | Exactamente 6 dígitos | `movil/lib/paginas/login/recuperar_clave_pagina.dart:293` |
| Recuperación | Contraseña nueva | Igual complejidad que registro y coincide con repetición | `recuperar_clave_pagina.dart:313-332` |
| Checkout 1 | Nombre | Longitud ≥ 2 | `movil/lib/paginas/checkout/paso_datos.dart:114-118` |
| Checkout 1 | Correo | `^[^@\s]+@[^@\s]+\.[^@\s]+$` | `paso_datos.dart:120-125` |
| Checkout 1 | Celular | 9 dígitos tras quitar no dígitos | `paso_datos.dart:127-131` |
| Checkout 2 | Dirección, número, departamento, provincia, distrito | No vacíos | `movil/lib/paginas/checkout/paso_entrega.dart:166-169` |
| Checkout 2 | Código postal | `^[0-9]{5}$` | `paso_entrega.dart:171-177` |
| Checkout 2 | Modalidad | Solo `envio` habilita continuar | `movil/lib/paginas/checkout/pagina_checkout.dart:108-111`, `paso_entrega.dart:159-162` |
| Tarjeta | Número | ≥ 13 dígitos | `movil/lib/paginas/checkout/datos_tarjeta.dart:102-108` |
| Tarjeta | Vencimiento | `^\d{2}/\d{2}$` | `datos_tarjeta.dart:119-123` |
| Tarjeta | CVV | ≥ 3 dígitos | `datos_tarjeta.dart:133-136` |
| Tarjeta | Titular | Longitud ≥ 2 | `datos_tarjeta.dart:146-148` |
| Dirección | Código postal y campos obligatorios | CP 5 dígitos; resto no vacío | `movil/lib/paginas/direcciones/pagina_direcciones.dart:145-218` |
| Búsqueda | Texto | Debounce 400 ms antes de consultar | `movil/lib/paginas/inicio/buscador_widget.dart:64-67` |
| Filtros | Precio y atributo | Rango 0-7000 y coincidencia en nombre/especificaciones | `movil/lib/paginas/categorias/pagina_categoria_productos.dart:34,76-116` |

**Documento y comprobante.** La app muestra explícitamente que el backend todavía no define esas reglas y no inventa datos (`movil/lib/paginas/checkout/paso_datos.dart:81-106`).

## 5.5. Componentes de interacción y estados

- **Bottom sheets.** Confirmación de agregado (`confirmacion_agregar.dart:23-47`) y filtros de categoría (`pagina_categoria_productos.dart:161-190`). Ambos usan `isScrollControlled` y bordes superiores redondeados.
- **Snackbars.** Errores de `Carrito`, favoritos, checkout, direcciones y recuperación; avisos de módulos pendientes con `mostrarModuloPendiente` (`aviso_pendiente.dart:8-17`).
- **Overlay.** Aviso flotante de producto agregado insertado en `Overlay` con temporizador de 3 segundos (`confirmacion_agregar.dart:53-66`).
- **Badge.** Contador de unidades del carrito en la `NavigationBar` (`armazon.dart:125-139`).
- **Estados de carga y error.** `CircularProgressIndicator`, `RefreshIndicator`, mensajes con reintento y absorción controlada de fallos en arranque (`arranque.dart:83-105`).
- **Navegación condicional.** `push<bool>` para login desde carrito, ficha, favoritos y botón de favorito; `pushReplacement` para login e invitado.

## 5.6. Descripción individual abreviada

- **AppSmartZone:** configura providers, tema, idioma y pantalla inicial.
- **PorteroInicial:** lee el flag de bienvenida y decide el primer destino.
- **BienvenidaScreen:** presenta tres slides y permite omitir o comenzar.
- **Arranque:** espera datos críticos con límites de tiempo y muestra aviso de lentitud.
- **PantallaCarga:** animación de marca mientras termina el arranque.
- **Armazon:** shell de cuatro pestañas y overlay de favoritos.
- **PaginaTienda:** catálogo, ofertas, destacados, búsqueda y recarga.
- **BuscadorWidget:** historial, sugerencias en caché y resultados remotos.
- **PaginaCategorias:** entrada a categorías y marcas.
- **PaginaCategoriaProductos:** productos filtrables por precio, atributo y orden.
- **PaginaProducto:** ficha con galería, stock, cantidad y agregado al carrito.
- **PaginaCarrito:** edición de líneas y acceso al checkout.
- **PaginaCheckout:** contenedor de los tres pasos con `PopScope`.
- **PasoDatos:** identidad del comprador.
- **PasoEntrega:** modalidad, dirección y costo de envío.
- **PasoMetodoPago:** métodos reales y bifurcación pasarela/no pasarela.
- **DatosTarjeta:** formulario visual sin cobro.
- **ResultadoPago:** explicación honesta de pago no iniciado.
- **PaginaCompraRealizada:** confirmación de pedido contra entrega.
- **PaginaPedidos:** lista y filtros locales.
- **PaginaDetallePedido:** detalle, trazabilidad, recompra y envío.
- **PaginaDirecciones:** edición de la dirección única del perfil.
- **PaginaFavoritos:** favoritos por cuenta y compartir.
- **PaginaPerfil:** datos, accesos y logout.
- **PaginaLogin:** login, registro y acceso invitado.
- **RecuperarClavePagina:** solicitud y cambio de clave con código.
- **ChatPagina:** asesor con recomendaciones comprables.

## 5.7. Estado de la cobertura de vistas

**Tabla 12. Estado por módulo**

| Módulo | Estado | Base |

|---|---|---|
| Onboarding, arranque y shell | Implementado | `portero_inicial.dart`, `arranque.dart`, `armazon.dart` |
| Catálogo, búsqueda, categorías y ficha | Implementado | `pagina_tienda.dart`, `buscador_widget.dart`, `pagina_categoria_productos.dart`, `pagina_producto.dart` |
| Carrito y checkout contra entrega | Implementado | `carrito_servicio.dart`, `paso_metodo_pago.dart:70-104` |
| Pasarela de pago | Parcial / no integrada | `datos_tarjeta.dart:68-75`, `resultado_pago.dart:26-33` |
| Pedidos y dirección | Implementado | `pagina_pedidos.dart`, `pagina_detalle_pedido.dart`, `pagina_direcciones.dart` |
| Favoritos | Implementado en dispositivo | `favoritos_servicio.dart:12,57-63` |
| Chat | Implementado | `chat_servicio.dart`, `chat_pagina.dart` |
| Login social y invitado | Visual / sin integración verificada | `pagina_login.dart:543,577,594-610` |
| Notificaciones, métodos guardados, soporte y ajustes | Pendiente, aviso explícito | `pagina_perfil.dart:218-249`, `aviso_pendiente.dart:8-17` |
| Recojo en tienda | No disponible | `paso_entrega.dart:139-155` |
| Valoraciones y guías en pantalla | No identificado en el código fuente analizado; `movil/README.md:130-132` las declara fuera de la app | `movil/README.md:130-132` |

---

# CAPÍTULO VI. FLUJOS DEL SISTEMA

## 6.1. Arranque y primera apertura

**Figura 3. Flujo de arranque y preparación de datos**

```mermaid
flowchart TD
    A[main] --> B[SharedPreferences e initializeDateFormatting es_PE]
    B --> C[MultiProvider]
    C --> D[PorteroInicial]
    D -->|vio_bienvenida falso| E[BienvenidaScreen]
    D -->|vio_bienvenida verdadero| F[Arranque]
    E -->|Comenzar| G[PaginaLogin]
    E -->|Omitir| F
    G -->|login o registro| F
    F --> H[Sesion.restaurar si hay refresh]
    H --> I[Productos y categorias]
    H -->|autenticado| J[Carrito]
    I --> K{Sucede o pasa el techo de 15s}
    J --> K
    K -->|listo| L[Armazon]
    K -->|lento| M[Aviso de lentitud]
    M --> L
```

El flag `vio_bienvenida` se guarda en secure storage (`movil/lib/paginas/portero_inicial.dart:24-41`). La bienvenida solo se muestra una vez según el manual (`docs/manual/manual-usuario.md:71`). `Arranque` absorbe fallos de carga para que cada pantalla destino pueda mostrar su propio error (`movil/lib/paginas/arranque.dart:83-105`).

## 6.2. Autenticación

**Figura 4. Secuencia de login, restauración y refresco**

```mermaid
sequenceDiagram
    participant U as Usuario
    participant L as PaginaLogin
    participant S as Sesion
    participant A as ClienteApi
    participant AS as AlmacenSesion
    participant G as Gateway /auth
    U->>L: correo y contraseña
    L->>S: entrar(email, password)
    S->>A: POST /auth/login
    A->>G: petición con Accept JSON
    G-->>A: accessToken, refreshToken, rol, usuario
    A-->>S: Mapa de datos
    S->>AS: guardar tokens, rol y email
    S-->>L: null sin error
    L->>S: CarritoServicio.cargar
    L->>L: pushReplacement a Arranque
    Note over A,G: En 401 de una ruta no auth
    A->>A: _refrescar con _refrescoEnCurso
    A->>G: POST /auth/refresh
    G-->>A: nuevo accessToken
    A->>A: reintenta petición original una vez
```

**Reglas del flujo.**

1. El login guarda tokens, rol y correo, y construye `Usuario` desde la respuesta del propio login (`movil/lib/nucleo/servicios/sesion.dart:66-88`).
2. El registro usa `POST /auth/registrar` y después reutiliza `entrar()` con las mismas credenciales (`sesion.dart:138-169`).
3. La restauración usa `GET /auth/yo`; si falla, limpia almacenamiento y usuario (`sesion.dart:39-62`).
4. El refresco se omite en `/auth/login`, `/auth/registrar` y `/auth/refresh` (`movil/lib/nucleo/api/cliente_api.dart:111-117`).
5. Si el refresco falla, se limpia la sesión y se notifica a `Sesion` mediante `alCerrarSesion` (`cliente_api.dart:92-108`, `sesion.dart:17-23`).
6. El logout intenta revocar el refresh token y limpia siempre en local (`sesion.dart:171-185`).
7. La recuperación usa `POST /auth/recuperar` y `POST /auth/restablecer` (`sesion.dart:90-124`).

## 6.3. Catálogo y carrito

**Figura 5. Flujo de exploración, búsqueda y agregado al carrito**

```mermaid
flowchart TD
    A[PaginaTienda] -->|cache disponible| B[Pintar desde CatalogoServicio]
    A -->|sin cache| C[GET /productos y GET /categorias]
    C --> B
    B --> D[BuscadorWidget]
    D -->|debounce 400ms| E[GET /productos?search]
    E --> F[PaginaProducto]
    B --> G[PaginaCategoriaProductos]
    G --> F
    F --> H{ Hay sesion }
    H -->|no| I[PaginaLogin con push bool]
    I -->|entro| J[POST /carrito/items]
    H -->|si| J
    J --> K[Carrito completo en respuesta]
    K --> L[ConfirmacionAgregar bottom sheet]
    L -->|Ir al carrito| M[PaginaCarrito]
    M -->|PUT o DELETE en item| K
    M -->|Continuar| N[PaginaCheckout]
```

El carrito se guarda en el servidor y queda atado al usuario del token (`movil/lib/nucleo/servicios/carrito_servicio.dart:7-11`). Las cuatro mutaciones —cargar, agregar, cambiar cantidad y quitar— pasan por `_ejecutar`, que actualiza el carrito completo y notifica a los observadores (`carrito_servicio.dart:27-63`).

**Continuidad tras login.** Cuatro puntos esperan `Navigator.pop(true)` para continuar la acción:

- `movil/lib/widgets/agregar_al_carrito.dart:27-33`;
- `movil/lib/widgets/boton_favorito.dart:49-56`;
- `movil/lib/paginas/favoritos/pagina_favoritos.dart:182`;
- `movil/lib/paginas/producto/pagina_producto.dart:69-75`.

Sin embargo, `PaginaLogin` navega con `pushReplacement` a `Arranque` (`movil/lib/paginas/login/pagina_login.dart:99-102`). En consecuencia, **el resultado booleano esperado no se produce en la implementación actual** y la continuación automática de la acción queda sin verificar en el código analizado. El manual afirma que la app continúa la acción (`docs/manual/manual-usuario.md:237`); existe una discrepancia funcional entre documentación y código.

## 6.4. Checkout y compra

**Figura 6. Secuencia de compra contra entrega**

```mermaid
sequenceDiagram
    participant U as Usuario
    participant C as PaginaCarrito
    participant K as PaginaCheckout
    participant D as PasoDatos
    participant E as PasoEntrega
    participant P as PasoMetodoPago
    participant CS as ComprasServicio
    participant CA as CarritoServicio
    participant G as Gateway /api
    U->>C: Continuar con la compra
    C->>K: abrir con Carrito
    K->>D: validar nombre, correo y celular
    D->>E: dirección y modalidad envio
    E->>P: Get /metodos-pago
    P->>G: GET /metodos-pago
    G-->>P: metodos reales
    U->>P: seleccionar Contra entrega
    P->>CS: comprarSinPasarela(metodoPagoId, entrega)
    CS->>G: POST /pagos/preferencia
    G-->>CS: pedidoId
    CS-->>P: pedidoId
    P->>G: GET /pedidos/{id}
    P->>CA: GET /carrito para recargar
    P->>U: PaginaCompraRealizada
```

**Pasos del checkout según la implementación.**

1. `PaginaCheckout` crea un `CheckoutDraft` con el carrito y el usuario de `Sesion` (`movil/lib/paginas/checkout/pagina_checkout.dart:30-46`).
2. El borrador precarga nombre, correo, teléfono y dirección guardada (`movil/lib/paginas/checkout/checkout_estado.dart:13-31`).
3. Los controles de los tres pasos se comparten en `CheckoutDraft` y se liberan en `dispose()` (`checkout_estado.dart:37-107`).
4. `PopScope` impide salir del checkout desde los pasos 2 y 3 y retrocede al paso anterior (`pagina_checkout.dart:69-73`).
5. `PasoMetodoPago` obtiene los métodos de pago de `GET /metodos-pago` y permite reintento (`paso_metodo_pago.dart:36-49,124-164`).
6. Los métodos con `tipo == 'MERCADOPAGO'` derivan a `DatosTarjeta` (`movil/lib/nucleo/modelos/metodo_pago.dart:20-21`, `paso_metodo_pago.dart:55-61`).
7. Los métodos restantes llaman a `POST /pagos/preferencia`, consultan `GET /pedidos/{id}`, recargan el carrito y navegan a `PaginaCompraRealizada` (`paso_metodo_pago.dart:70-92`).
8. La saga completa de pago con pasarela está descrita en el README general, pero la móvil solo ejecuta el camino sin pasarela (`movil/README.md:123-128`, `movil/lib/nucleo/servicios/compras_servicio.dart:34-49`).

## 6.5. Favoritos, pedidos y chat

**Figura 7. Flujos complementarios**

```mermaid
flowchart TD
    A[BotonFavorito] -->|sin sesion| B[PaginaLogin]
    A -->|autenticado| C[FavoritosServicio.alternar]
    C --> D[SharedPreferences favoritos_usuario_id]
    D --> E[PaginaFavoritos]
    E --> F[SharePlus]
    E --> G[agregarAlCarrito]
    H[PaginaPedidos] --> I[GET /pedidos/mios]
    I --> J[PaginaDetallePedido]
    J --> K[GET /pedidos/id y GET /envios/mios]
    L[ChatPagina] --> M[POST /api/chatbot/mensaje]
    M --> N[respuesta saneada a texto]
    N --> O[ProductoRecomendado con precio y stock reales]
    O --> P[PaginaProducto o agregarAlCarrito]
```

**Reglas verificadas.**

- Favoritos: toggle optimista, rollback y aislamiento por usuario (`movil/lib/nucleo/servicios/favoritos_servicio.dart:34-63,89-99`).
- Pedidos: cada pantalla pide datos al servidor para no congelar estados en el móvil (`movil/lib/nucleo/servicios/compras_servicio.dart:6-9`).
- Chat: el historial enviado es una lista vacía en la implementación actual (`movil/lib/nucleo/servicios/chat_servicio.dart:19`); el manual describe recomendaciones con precio y stock reales (`docs/manual/manual-usuario.md:252-262`).

## 6.6. Manejo de errores

- Errores HTTP se convierten a `ErrorApi` con título, detalle y mapa de errores por campo (`movil/lib/nucleo/api/error_api.dart:12-53`).
- Sin conexión se muestra una pista útil cuando el backend es local (`movil/lib/nucleo/api/cliente_api.dart:195-202`).
- `Arranque` no bloquea la entrada por un error de API; la pantalla destino reintenta (`movil/lib/paginas/arranque.dart:83-105`).
- Los formularios muestran mensajes por campo o `SnackBar` flotantes.
- Los módulos pendientes usan un aviso explícito en lugar de botones muertos (`movil/lib/widgets/aviso_pendiente.dart:5-17`).

---

# CAPÍTULO VII. FUNCIONALIDADES Y REGLAS DE NEGOCIO

## 7.1. Módulos funcionales

**Tabla 13. Módulos y estado de implementación**

| Módulo | Funcionalidades verificadas | Estado | Evidencia principal |
|---|---|---|---|
| Onboarding | Bienvenida de tres páginas, omitir y flag de una sola vez | Implementado | `portero_inicial.dart`, `bienvenida_screen.dart` |
| Acceso | Login, registro, restauración, logout, recuperación, invitado | Implementado parcialmente; invitado y redes sin integración verificada | `sesion.dart`, `pagina_login.dart` |
| Catálogo | Listado paginado, detalle, categorías, marcas y caché | Implementado | `catalogo_servicio.dart` |
| Búsqueda y filtros | Debounce, sugerencias, filtros locales y orden | Implementado | `buscador_widget.dart`, `pagina_categoria_productos.dart` |
| Carrito | Alta, edición, borrado, vaciado y badge | Implementado en servidor | `carrito_servicio.dart` |
| Checkout | Datos, entrega, método y compra contra entrega | Implementado | `pagina_checkout.dart`, `paso_metodo_pago.dart` |
| Pago con pasarela | Formulario visual y resultado sin proveedor | Pendiente | `datos_tarjeta.dart:68-75` |
| Pedidos | Lista, detalle, envío, recompra y reintento | Implementado | `pagina_pedidos.dart`, `pagina_detalle_pedido.dart` |
| Dirección | Una dirección por cuenta | Implementado | `pagina_direcciones.dart`, `direccion.dart` |
| Favoritos | Lista por usuario y compartir | Implementado localmente | `favoritos_servicio.dart`, `pagina_favoritos.dart` |
| Asesor IA | Mensaje, respuesta saneada y recomendación | Implementado | `chat_servicio.dart`, `chat_pagina.dart` |
| Perfil | Datos, accesos, logout y avisos pendientes | Implementado parcialmente | `pagina_perfil.dart` |

## 7.2. Reglas de negocio

**Tabla 14. Reglas de negocio verificadas**

| ID | Regla | Condición | Comportamiento | Evidencia | Estado |
|---|---|---|---|---|---|
| RN-01 | El catálogo es público | Sin sesión | Se pueden ver productos y categorías | `docs/manual/manual-usuario.md:54`, `catalogo_servicio.dart:5-6` | Implementado |
| RN-02 | La bienvenida se muestra una vez | Flag `vio_bienvenida` ausente | Muestra onboarding y marca flag | `portero_inicial.dart:24-41` | Implementado |
| RN-03 | La sesión se restaura automáticamente | Existe refresh token | `GET /auth/yo` y entrada sin credenciales | `sesion.dart:39-62` | Implementado |
| RN-04 | El refresh se intenta una sola vez | Respuesta 401 en ruta no auth | Renueva, reintenta y limpia si falla | `cliente_api.dart:92-108` | Implementado |
| RN-05 | Varios 401 concurrentes comparten un refresco | `_refrescoEnCurso != null` | Esperan al mismo Future | `cliente_api.dart:35-38,119-123` | Implementado |
| RN-06 | Las rutas de auth no refrescan | `/auth/login`, `/auth/registrar`, `/auth/refresh` | El 401 se traduce directamente | `cliente_api.dart:111-117` | Implementado |
| RN-07 | Login fallido no abre sesión | `ErrorApi` de `entrar()` | Permanece en login con mensaje | `pagina_login.dart:88-94` | Implementado |
| RN-08 | Registro entra automáticamente | `POST /auth/registrar` correcto | Llama a `entrar()` | `sesion.dart:158-165` | Implementado |
| RN-09 | Correo de recuperación no revela existencia | Respuesta del servidor | La app interpreta null como «pedido» | `sesion.dart:90-102` | Implementado |
| RN-10 | Código de recuperación de 6 dígitos | Longitud exacta | Validación local | `recuperar_clave_pagina.dart:293` | Implementado |
| RN-11 | Caducidad y reintento del código | 15 minutos y 5 intentos | Regla del backend/manual; la app muestra errores | `docs/manual/manual-usuario.md:170-174` | No verificado en código móvil |
| RN-12 | Solo vale el último código | Varios códigos pedidos | El backend invalida anteriores según manual | `docs/manual/manual-usuario.md:172` | No verificado en código móvil |
| RN-13 | Cambiar clave cierra otras sesiones | `POST /auth/restablecer` correcto | El manual lo indica; el cliente vuelve a login | `sesion.dart:104-124`, manual:175 | Parcial |
| RN-14 | Carrito exige sesión | `Sesion.autenticado == false` | Pide login antes de agregar | `pagina_producto.dart:65-76`, `agregar_al_carrito.dart:26-33` | Implementado |
| RN-15 | El carrito se asocia al token | Cualquier mutación | No se envía id de usuario | `carrito_servicio.dart:7-11,29-38` | Implementado |
| RN-16 | Cada mutación devuelve carrito completo | Respuesta `Map` | Sustituye el carrito local | `carrito_servicio.dart:49-63` | Implementado |
| RN-17 | Aviso de stock insuficiente | `cantidad > stockDisponible` | `ItemCarrito.excedeStock` y aviso en UI | `carrito.dart:22-23`, manual:286 | Implementado |
| RN-18 | Envío gratis según total | `costoEnvio <= 0` | `Carrito.envioGratis`; manual fija umbral S/ 200 | `carrito.dart:68`, manual:281-284 | Parcial; umbral no en código móvil |
| RN-19 | Checkout requiere tres pasos | Carrito con items | Datos, entrega y pago | `pagina_checkout.dart:13-15,92-120` | Implementado |
| RN-20 | Documento y comprobante no se inventan | Backend sin reglas | Aviso explícito en PasoDatos | `paso_datos.dart:81-106` | Implementado |
| RN-21 | Recojo en tienda no disponible | `modalidad == 'recojo'` | Deshabilita continuar y explica por qué | `paso_entrega.dart:138-162` | Implementado |
| RN-22 | Dirección única por usuario | Perfil y checkout | `PUT /usuarios/{id}/direccion` | `direccion.dart:1-4`, `compras_servicio.dart:51-55` | Implementado |
| RN-23 | Compra contra entrega cierra en el servidor | Método sin pasarela | `POST /pagos/preferencia` crea pedido y vacía carrito | `compras_servicio.dart:34-49` | Implementado |
| RN-24 | Método con pasarela abre formulario | `tipo == 'MERCADOPAGO'` | Navega a `DatosTarjeta` | `metodo_pago.dart:20`, `paso_metodo_pago.dart:55-61` | Parcial |
| RN-25 | El formulario de tarjeta no cobra | Siempre | Navega a `ResultadoPago(sinProveedor: true)` | `datos_tarjeta.dart:68-75` | Pendiente de integración |
| RN-26 | Ningún dato de tarjeta se persiste | Salir de `DatosTarjeta` | Controladores se limpian y liberan | `datos_tarjeta.dart:12-16,44-60` | Implementado |
| RN-27 | Errores de pago no afirman cargo fallido | Sin respuesta de pasarela | Estado «pago no iniciado» | `resultado_pago.dart:9-13,26-33` | Implementado |
| RN-28 | Pedidos se leen siempre del backend | Cada pantalla | Sin copia local en `ComprasServicio` | `compras_servicio.dart:6-9` | Implementado |
| RN-29 | Estado de pedido se etiqueta en cliente | `estado` del pedido | `CONFIRMADO`, `PAGADO`, `EN_TRANSITO`, `ENTREGADO`, `CANCELADO` | `pedido.dart:54-73` | Implementado |
| RN-30 | Envío es distinto de pago | `Envio.estadoEnvio` | Etiqueta propia | `pedido.dart:90-143` | Implementado |
| RN-31 | Favoritos por usuario y cuenta | Clave `favoritos_usuario_{id}` | Cambio de sesión recarga otra lista | `favoritos_servicio.dart:12,65-99` | Implementado |
| RN-32 | Favoritos requieren sesión | `autenticado == false` | Pide login | `boton_favorito.dart:47-59` | Implementado |
| RN-33 | Favoritos son locales | Sin backend de favoritos | No se sincronizan entre dispositivos | `favoritos_servicio.dart:12`, manual:384 | Implementado / limitación |
| RN-34 | Respuesta del chat se sanea | HTML del backend | Convierte `<br>` y quita etiquetas | `chat_servicio.dart:84-92` | Implementado |
| RN-35 | Recomendación usa precio y stock reales | Datos del producto devueltos | Construye `ProductoRecomendado` | `chat_servicio.dart:27-55` | Implementado |
| RN-36 | Botones de módulos pendientes avisan | Notificaciones, métodos, soporte, ajustes | `SnackBar` explícito | `pagina_perfil.dart:218-249`, `aviso_pendiente.dart:8-17` | Implementado |
| RN-37 | Login social y continuar invitado son visuales | Botones sin integración verificada | Navegan a `Arranque` en el caso de invitado | `pagina_login.dart:543,577,594-610` | Parcial |

## 7.3. Roles y permisos

El modelo `Usuario` expone `esAdmin` y `esStaff`, y el rol viaja en el token (`movil/lib/nucleo/modelos/usuario.dart:34-35`, `movil/README.md:142-146`). En la aplicación móvil **no se identificó en el código fuente analizado** una pantalla o ruta restringida por rol, ni un panel administrativo, ni flujos de colaborador. El manual describe los roles generales de la plataforma (`docs/manual/manual-usuario.md:408-415`), pero quedan fuera del alcance de este informe por pertenecer a la versión web y al backend.

## 7.4. Trazabilidad funcional

**Tabla 15. Matriz de trazabilidad**

| Requisito funcional | Vistas | Servicios o API | Reglas | Prueba relacionada |
|---|---|---|---|---|
| Ver catálogo y categorías | `PaginaTienda`, `PaginaCategorias` | `CatalogoServicio` → `/productos`, `/categorias` | RN-01 | `test/modelos_test.dart:13-72`, `test/integracion_backend_test.dart:58-81` |
| Buscar productos | `BuscadorWidget` | `CatalogoServicio.productos(buscar:)` | Debounce 400 ms | `integration_test/recorrido_app_test.dart` |
| Filtrar por categoría, precio y orden | `PaginaCategoriaProductos` | Caché de catálogo | RN-01 | No identificada como prueba específica |
| Ver ficha de producto | `PaginaProducto` | `GET /productos/{id}` | RN-14 | `integration_test/recorrido_app_test.dart` |
| Agregar al carrito | `PaginaProducto`, tarjetas, chat | `POST /carrito/items` | RN-14, RN-15, RN-16 | `test/widget_test.dart:62-107`, recorrido E2E |
| Editar carrito | `PaginaCarrito` | `PUT/DELETE /carrito/items/{itemId}` | RN-17 | `test/modelos_test.dart:74-103` |
| Comprar contra entrega | Pasos 1-3 | `GET /metodos-pago`, `POST /pagos/preferencia`, `GET /pedidos/{id}` | RN-19, RN-23 | `integration_test/compra_contra_entrega_test.dart:9-13,50-94` |
| Ver pedidos | `PaginaPedidos`, `PaginaDetallePedido` | `/pedidos/mios`, `/pedidos/{id}`, `/envios/mios` | RN-28, RN-29, RN-30 | No identificada como prueba específica |
| Guardar dirección | `PaginaDirecciones` | `PUT /usuarios/{id}/direccion` | RN-22 | No identificada como prueba específica |
| Favoritos | `BotonFavorito`, `PaginaFavoritos` | `SharedPreferences` | RN-31, RN-32, RN-33 | `test/favoritos_test.dart:93-155` |
| Recuperar contraseña | `RecuperarClavePagina` | `/auth/recuperar`, `/auth/restablecer` | RN-09, RN-10 | `integration_test/recuperar_clave_test.dart:9-19` |
| Asesor con recomendaciones | `ChatPagina` | `POST /api/chatbot/mensaje` | RN-34, RN-35 | `test/chat_texto_test.dart:4-17` |
| Módulos pendientes | `PaginaPerfil`, `ResultadoPago` | Ninguno | RN-36 | No identificada como prueba específica |

---

# CAPÍTULO VIII. MODELO DE DATOS E INTEGRACIONES

## 8.1. Modelos de dominio en el cliente

Los modelos son clases Dart inmutables con factories `desdeJson`. Conservan los nombres del backend (`name`, `lastname`, `emailAddress`, `phoneNumber`, `imageUrl`) para no mantener un diccionario de equivalencias (`movil/README.md:115-117`).

**Tabla 16. Modelos y campos principales**

| Modelo | Campos principales | Cálculos o getters | Evidencia |
|---|---|---|---|
| `Usuario` | `id, nombre, apellidos, email, telefono, direccion, direccionDetallada, rol` | `nombreCompleto`, `iniciales`, `esAdmin`, `esStaff` | `movil/lib/nucleo/modelos/usuario.dart:4-48` |
| `Producto` | `id, nombre, descripcion, especificaciones, precio, precioActual, enOferta, calificacionPromedio, cantidadValoraciones, imagenUrl, imagenes, stock, categoriaId, categoriaNombre, marcaId, marcaNombre` | `sinStock`, `porcentajeDescuento`, tolera importes numéricos o cadena | `movil/lib/nucleo/modelos/producto.dart:6-90` |
| `Categoria` | `id, nombre, slug, descripcion, icono` | `slug` para consultas | `movil/lib/nucleo/modelos/categoria.dart:2-23` |
| `ItemCarrito` | `itemId, productoId, nombre, precio, cantidad, imagen, stockDisponible` | `total`, `excedeStock` | `movil/lib/nucleo/modelos/carrito.dart:3-34` |
| `Carrito` | `items, subtotal, costoEnvio, total, cuponCodigo, descuento` | `estaVacio`, `unidades`, `envioGratis` | `movil/lib/nucleo/modelos/carrito.dart:38-80` |
| `Direccion` | `calle, numero, referencia, codigoPostal, distrito, provincia, departamento, pais, latitud, longitud` | `estaVacia`, `enUnaLinea`, `toJson()` | `movil/lib/nucleo/modelos/direccion.dart:5-66` |
| `DetallePedido` | `productoId, nombre, imagen, cantidad, precioUnitario, total` | Instantánea del producto comprado | `movil/lib/nucleo/modelos/pedido.dart:1-28` |
| `Pedido` | `id, numero, fecha, estado, subtotal, costoEnvio, total, metodoPago, detalles` | `enCurso`, `entregado`, `cancelado`, `etiquetaEstado` | `movil/lib/nucleo/modelos/pedido.dart:30-88` |
| `Envio` | `id, pedidoId, direccion, referencia, telefonoContacto, receptorNombre, campos de ubicación, estadoEnvio, fechas, distanciaKm, minutosEstimados` | `etiquetaEstado` | `movil/lib/nucleo/modelos/pedido.dart:90-168` |
| `MetodoPago` | `id, nombre, descripcion, tipo` | `requierePasarela`, `esContraEntrega`, `icono` | `movil/lib/nucleo/modelos/metodo_pago.dart:7-39` |
| `MensajeChat` | `texto, esUsuario, producto` | Representa burbuja de conversación | `movil/lib/nucleo/modelos/mensaje_chat.dart:3-9` |
| `ProductoRecomendado` | `id, categoria, nombre, descripcion, precio, precioAnterior, rating, reviews, imagenUrl, stock` | `sinStock` | `movil/lib/nucleo/modelos/mensaje_chat.dart:11-37` |
| `CheckoutDraft` | Controladores de nombre, correo, teléfono y dirección; carrito, usuario, modalidad, método y paso | `entregaJson()`, `direccionActual()`, `aplicarDireccion()`, `dispose()` | `movil/lib/paginas/checkout/checkout_estado.dart:13-107` |

No se identificó en el código fuente analizado una base de datos local, un modelo de caja de pagos ni un esquema de migraciones en la aplicación móvil.

## 8.2. Mapa de endpoints consumidos

**Tabla 17. Endpoints, servicios de la app y microservicio destino**

| Servicio de la app | Método y ruta relativa a `/api` | Destino en gateway | Uso |
|---|---|---|---|
| `Sesion` | `POST /auth/login` | `usuarios` | Inicio de sesión |
| `Sesion` | `POST /auth/registrar` | `usuarios` | Registro |
| `Sesion` | `GET /auth/yo` | `usuarios` | Restaurar y recargar perfil |
| `Sesion` | `POST /auth/logout` | `usuarios` | Revocar refresh token |
| `Sesion` | `POST /auth/recuperar` | `usuarios` | Pedir código |
| `Sesion` | `POST /auth/restablecer` | `usuarios` | Cambiar clave |
| `ClienteApi` | `POST /auth/refresh` | `usuarios` | Renovar access token |
| `CatalogoServicio` | `GET /productos` | `catalogo` | Listado y búsqueda, con `search`, `page` y `size` |
| `CatalogoServicio` | `GET /productos/{id}` | `catalogo` | Ficha de producto |
| `CatalogoServicio` | `GET /productos/categoria/{slug}` | `catalogo` | Productos por categoría |
| `CatalogoServicio` | `GET /categorias` | `catalogo` | Categorías |
| `CarritoServicio` | `GET /carrito` | `compras` | Cargar carrito |
| `CarritoServicio` | `POST /carrito/items` | `compras` | Agregar producto |
| `CarritoServicio` | `PUT /carrito/items/{itemId}` | `compras` | Cambiar cantidad |
| `CarritoServicio` | `DELETE /carrito/items/{itemId}` | `compras` | Quitar línea |
| `CarritoServicio` | `DELETE /carrito` | `compras` | Vaciar carrito |
| `ComprasServicio` | `GET /pedidos/mios` | `compras` | Lista de pedidos |
| `ComprasServicio` | `GET /pedidos/{id}` | `compras` | Detalle de pedido |
| `ComprasServicio` | `GET /envios/mios` | `compras` | Envíos del usuario |
| `ComprasServicio` | `GET /metodos-pago` | `compras` | Métodos disponibles |
| `ComprasServicio` | `POST /pagos/preferencia` | `compras` | Compra sin pasarela |
| `ComprasServicio` | `PUT /usuarios/{id}/direccion` | `usuarios` | Guardar dirección |
| `ChatServicio` | `POST /api/chatbot/mensaje` | `catalogo` | Asesor de recomendaciones |

Evidencia de clientes: `movil/lib/nucleo/servicios/sesion.dart:66-185`, `movil/lib/nucleo/servicios/catalogo_servicio.dart:25-60`, `movil/lib/nucleo/servicios/carrito_servicio.dart:27-38`, `movil/lib/nucleo/servicios/compras_servicio.dart:14-55`, `movil/lib/nucleo/servicios/chat_servicio.dart:15-21`. Evidencia de enrutado: `web-gateway/src/main/java/com/backend/web_gateway/config/RutasConfig.java:42-49,72-109`.

## 8.3. Flujo de datos de extremo a extremo

1. La pantalla invoca un servicio con datos del formulario o del estado local.
2. El servicio construye la ruta relativa y el cuerpo.
3. `ClienteApi` compone `${Entorno.apiBase}$ruta`, añade cabeceras y token, y aplica timeout.
4. El gateway enruta a `catalogo`, `usuarios` o `compras`.
5. `ClienteApi` traduce la respuesta o lanza `ErrorApi`.
6. El servicio convierte el JSON en modelos usando `desdeJson`.
7. El `ChangeNotifier` notifica a la UI, o el `FutureBuilder`/`setState` local actualiza la pantalla.

No se identificó en el código fuente analizado un caché persistente de respuestas HTTP, ni una cola de sincronización offline en la móvil.

## 8.4. Persistencia local

**Tabla 18. Persistencia verificada**

| Dato | Mecanismo | Clave o forma | Sensibilidad | Evidencia |
|---|---|---|---|---|
| Token de acceso | `FlutterSecureStorage` | `token_acceso` | Alta | `movil/lib/nucleo/api/almacen_sesion.dart:24,29,34-45` |
| Token de refresco | `FlutterSecureStorage` | `token_refresco` | Alta | `almacen_sesion.dart:25,30,34-45` |
| Rol | `FlutterSecureStorage` | `rol` | Media | `almacen_sesion.dart:26,31,34-45` |
| Correo | `FlutterSecureStorage` | `email` | Media | `almacen_sesion.dart:27,32,34-45` |
| Flag de bienvenida | `FlutterSecureStorage` directo | `vio_bienvenida` | Baja | `movil/lib/paginas/portero_inicial.dart:15,26-41` |
| Favoritos | `SharedPreferences` | `favoritos_usuario_{id}` | Baja | `movil/lib/nucleo/servicios/favoritos_servicio.dart:12,57-63` |
| Caché de catálogo | Memoria | `_cacheProductos`, `_cacheCategorias` | No persistente | `movil/lib/nucleo/servicios/catalogo_servicio.dart:13-14` |
| Historial de búsqueda | Memoria | `_busquedasRecientes` | No persistente | `movil/lib/paginas/inicio/buscador_widget.dart:26-30` |
| Datos de tarjeta | Controladores de pantalla | Sin clave | No se persisten | `movil/lib/paginas/checkout/datos_tarjeta.dart:12-16,44-60` |
| Carrito | Servidor | Ligado al `uid` del token | No local | `movil/lib/nucleo/servicios/carrito_servicio.dart:7-11` |

## 8.5. Contrato de errores

El backend usa RFC 7807 y la app lo traduce con `ErrorApi.desdeJson` (`movil/lib/nucleo/api/error_api.dart:1-11,32-42`). Se conservan:

- `estado`, `titulo` y `mensaje`;
- `errores` como `Map<String, String>` para marcar campos concretos;
- getters `noAutenticado`, `sinPermiso`, `noEncontrado` y `demasiadasPeticiones` (`error_api.dart:44-47`);
- `mensajeCompleto`, que concatena el detalle general con los errores por campo (`error_api.dart:49-53`).

## 8.6. Observaciones sobre el contrato

- `CatalogoServicio` acepta respuestas paginadas con `content` y también listas sueltas para no romper con versiones anteriores del backend (`movil/lib/nucleo/servicios/catalogo_servicio.dart:80-86`).
- `Producto._aDouble` admite `BigDecimal` serializado como número o cadena (`movil/lib/nucleo/modelos/producto.dart:84-90`).
- `precioActual` cae al precio de lista si el backend no lo envía (`producto.dart:66-68`).
- `cuponCodigo` y `descuento` se leen si llegan, pero nunca se inventan en el cliente (`movil/lib/nucleo/modelos/carrito.dart:44-47`).
- La dirección de entrega enviada a `POST /pagos/preferencia` se construye en `CheckoutDraft.entregaJson()` (`movil/lib/paginas/checkout/checkout_estado.dart:52-64`).

---

# CAPÍTULO IX. SEGURIDAD Y CALIDAD

## 9.1. Seguridad verificada

**Tabla 19. Controles de seguridad**

| Control | Implementación | Evidencia | Estado |
|---|---|---|---|
| Tokens en almacenamiento seguro | Keystore/Keychain vía `flutter_secure_storage` | `movil/lib/nucleo/api/almacen_sesion.dart:3-22` | Implementado |
| Cifrado de claves en Android | `encryptedSharedPreferences: true` | `almacen_sesion.dart:14-21` | Implementado |
| Accesibilidad restringida en iOS | `KeychainAccessibility.first_unlock` | `almacen_sesion.dart:17-22` | Implementado |
| Authorization Bearer | Cabecera añadida si hay token | `movil/lib/nucleo/api/cliente_api.dart:72-75` | Implementado |
| Refresco concurrente seguro | `_refrescoEnCurso` | `cliente_api.dart:35-38,119-123` | Implementado |
| No refresco en auth | Exclusión de rutas de login/registro/refresh | `cliente_api.dart:111-117` | Implementado |
| Logout remoto y local | `POST /auth/logout` en mejor esfuerzo y limpieza local | `movil/lib/nucleo/servicios/sesion.dart:171-185` | Implementado |
| Errores sin detalles internos | `ErrorApi` con mensajes controlados | `movil/lib/nucleo/api/error_api.dart`, `cliente_api.dart:155-193` | Implementado |
| Datos de tarjeta no persistidos | Controladores locales y limpieza al salir | `movil/lib/paginas/checkout/datos_tarjeta.dart:12-16,44-60` | Implementado |
| Sanitización HTML del chat | `<br>`, etiquetas y entidades | `movil/lib/nucleo/servicios/chat_servicio.dart:80-92` | Implementado |
| Permiso de internet Android | Declarado en manifiesto principal | `movil/android/app/src/main/AndroidManifest.xml:2-5` | Implementado |
| Cleartext solo en debug | `networkSecurityConfig` en manifiesto debug | `movil/android/app/src/debug/AndroidManifest.xml:6-11` | Implementado |
| Firma release | Usa `signingConfig debug` | `movil/android/app/build.gradle.kts:40-45` | Riesgo |
| Credenciales en pruebas | Cuenta y clave reales como valores por defecto | `movil/test/integracion_backend_test.dart:47-48`, `integration_test/recorrido_app_test.dart:20-21`, `integration_test/compra_contra_entrega_test.dart:63-64` | Riesgo |
| Chat fuera del cliente central | `http.post` directo, sin refresh ni timeout central | `movil/lib/nucleo/servicios/chat_servicio.dart:4-5,15-21` | Deuda |
| Certificados, ATT/ATS y ofuscación | No identificado en el código fuente analizado | Sin evidencia | No verificado |

## 9.2. Calidad del código

**Aspectos positivos.**

- Comentarios explican decisiones no obvias: refresco con candado, caché de catálogo, paginación, suelo anti-parpadeo del arranque y limpieza de controladores de tarjeta.
- Los servicios concentran la lógica; las pantallas delegan operaciones y solo gestionan estado local.
- Los modelos toleran variaciones del contrato sin fallar por campos opcionales.
- Los avisos de módulos pendientes evitan fingir integraciones inexistentes.
- Existen pruebas unitarias, de widget, de integración y E2E.

**Aspectos a mejorar.**

- Duplicación de tarjetas de producto: `TarjetaProducto` y variantes internas en `pagina_tienda.dart`, `buscador_widget.dart` y `pagina_categoria_productos.dart`.
- `ValueNotifier` globales acoplan shell, tarjetas, ficha y favoritos (`movil/lib/nucleo/estado/navegacion.dart:3-5`, `armazon.dart:15-18`).
- Comentarios de depuración sueltos: `main.dart:49` y `armazon.dart:9`.
- `movil/README.md:130-132` afirma que pedidos, valoraciones y guías no tienen interfaz, pero `movil/lib/paginas/pedidos/` sí existe y funciona; la documentación debe distinguir implementado de pendiente.
- Se versionan artefactos locales de Gradle bajo `movil/android/.gradle/`; conviene confirmar que están ignorados por Git.

## 9.3. Pruebas

**Tabla 20. Inventario de pruebas**

| Archivo | Tipo | Cobertura verificada | Evidencia |
|---|---|---|---|
| `test/modelos_test.dart` | Unitaria | Parseo de `Producto`, carrito, RFC 7807 y formato de precios | `movil/test/modelos_test.dart:12-138` |
| `test/widget_test.dart` | Widget | Bottom sheet de confirmación y navegación al carrito | `movil/test/widget_test.dart:62-107` |
| `test/favoritos_test.dart` | Unitaria y widget | Aislamiento por usuario, logout y estado vacío | `movil/test/favoritos_test.dart:93-155` |
| `test/chat_texto_test.dart` | Unitaria | Sanitización de HTML | `movil/test/chat_texto_test.dart:4-17` |
| `test/integracion_backend_test.dart` | Integración, etiqueta `integracion` | Catálogo, categorías, sesión, login y carrito contra backend real; se salta sin backend | `movil/test/integracion_backend_test.dart:1-2,13-26,40-120` |
| `integration_test/recorrido_app_test.dart` | E2E UI | Onboarding, login, recuperación, chat, agregado desde inicio y ficha, carrito | `movil/integration_test/recorrido_app_test.dart:12-21` |
| `integration_test/compra_contra_entrega_test.dart` | E2E UI | Carrito → datos → entrega → pago → confirmación; **crea pedido real** | `movil/integration_test/compra_contra_entrega_test.dart:9-13,50-94` |
| `integration_test/recuperar_clave_test.dart` | E2E UI en dos fases | Solicitud y cambio de clave; **cambia contraseña real** | `movil/integration_test/recuperar_clave_test.dart:9-26` |
| `integration_test/capturas_manual_test.dart`, `test_driver/integration_test.dart` | Soporte | Generación de capturas y `flutter drive` | Árbol de archivos |
| `dart_test.yaml` | Configuración | Declara la etiqueta `integracion` | `movil/dart_test.yaml:1-10` |

**Brechas de pruebas.** No se identificaron golden tests, pruebas unitarias del candado de refresco, pruebas específicas de filtros, pedidos, dirección, pasarela de pago ni de la continuidad posterior al login mediante `pop(true)`.

## 9.4. Rendimiento y observabilidad

- La caché de catálogo evita peticiones repetidas y el doble spinner en el arranque (`movil/lib/nucleo/servicios/catalogo_servicio.dart:11-14`, `movil/lib/paginas/arranque.dart:21-24`).
- `CachedNetworkImage` reduce la carga de imágenes remotas.
- El timeout de 20 s evita esperas indefinidas; el techo de 15 s en arranque garantiza entrada a la tienda aunque falle la API.
- Se usan `debugPrint` en errores del chat y capturas E2E (`movil/lib/nucleo/servicios/chat_servicio.dart:64,71`, `integration_test/recorrido_app_test.dart:37`).
- No se identificó en el código fuente analizado un sistema de telemetría, logging estructurado ni monitoreo de crashes.

## 9.5. Configuración por plataforma

**Tabla 21. Configuración nativa y PWA**

| Plataforma | Configuración verificada | Evidencia |
|---|---|---|
| Android | Namespace y `applicationId` `com.backend.smartzone_movil` | `movil/android/app/build.gradle.kts:8,31` |
| Android | `compileSdk = 36` fijado por incompatibilidad de Gradle con `android-37` | `build.gradle.kts:9-21` |
| Android | Java y Kotlin 17 | `build.gradle.kts:24-27,49-52` |
| Android | Permiso `INTERNET` y label `SmartZone` | `movil/android/app/src/main/AndroidManifest.xml:2-10` |
| Android | Cleartext restringido a debug | `movil/android/app/src/debug/AndroidManifest.xml:6-11` |
| iOS | Display name `Smartzone Movil`, nombre `smartzone_movil` | `movil/ios/Runner/Info.plist:9-18` |
| iOS | Versiones desde `FLUTTER_BUILD_NAME/NUMBER` | `Info.plist:21-26` |
| iOS | Orientaciones retrato y horizontales | `Info.plist:56-68` |
| Web/PWA | `display: standalone`, nombres `smartzone_movil`, colores `#0175C2` | `movil/web/manifest.json:1-9` |
| Web/PWA | Descripción aún de plantilla: `A new Flutter project.` | `movil/web/manifest.json:8` |

## 9.6. Hallazgos priorizados

**Tabla 22. Hallazgos y recomendaciones**

| Prioridad | Hallazgo | Impacto | Recomendación | Evidencia |
|---|---|---|---|---|
| Alta | Pasarela de pago no integrada | El usuario no puede completar compra con tarjeta/Yape/Plin desde la app | Implementar retorno de MercadoPago, deep links y saga de confirmación; mantener el aviso honesto mientras tanto | `datos_tarjeta.dart:68-75`, `resultado_pago.dart:26-33` |
| Alta | Credenciales reales en pruebas | Riesgo de seguridad y mutación de datos de producción | Mover credenciales a `--dart-define` sin defaults y ejecutar E2E solo contra base de pruebas | `integracion_backend_test.dart:47-48`, `recorrido_app_test.dart:20-21`, `compra_contra_entrega_test.dart:63-64` |
| Alta | Firma release con claves debug | No apto para publicación | Configurar keystore y secretos de firma | `android/app/build.gradle.kts:40-45` |
| Media | Continuidad tras login no verificable | La acción que originó el login puede no reanudarse | Cambiar `pushReplacement` por flujo que devuelva `true`, o pasar un callback/argumento explícito | `pagina_login.dart:99-102` frente a `pagina_producto.dart:69`, `agregar_al_carrito.dart:27`, `boton_favorito.dart:49`, `pagina_favoritos.dart:182` |
| Media | `ChatServicio` rodea `ClienteApi` | No hereda refresh, RFC 7807 ni timeout central | Inyectar `ClienteApi` en `ChatServicio` | `chat_servicio.dart:4-5,15-21` |
| Media | Estado de navegación global mutable | Acoplamiento y dificultad de pruebas aisladas | Migrar a providers con alcance local o enrutado declarativo | `navegacion.dart:3-5`, `armazon.dart:15-18` |
| Media | Favoritos solo en el teléfono | No se sincronizan entre dispositivos | Documentar en la interfaz o crear endpoint de favoritos | `favoritos_servicio.dart:12`, manual:384 |
| Media | Nombres e identidad inconsistentes | Confusión de marca entre ZMARZONE solicitado, SmartZone en código, `Smartzone Movil` en iOS y plantilla en PWA | Unificar nombre, colores PWA y descripción | `main.dart:46`, `Info.plist:9-18`, `web/manifest.json:1-9` |
| Media | Documentación parcialmente desactualizada | `movil/README.md` niega interfaz de pedidos cuando ya existe | Actualizar sección «Qué falta» | `movil/README.md:123-132`, `movil/lib/paginas/pedidos/` |
| Baja | Botones de login social sin integración | Prometen una acción no disponible | Ocultarlos hasta integrar OAuth o mostrar aviso pendiente | `pagina_login.dart:543,577` |
| Baja | Módulos pendientes visibles en perfil | Puede percibirse como producto incompleto | Agrupar bajo «Próximamente» con aviso consistente | `pagina_perfil.dart:218-249` |
| Baja | Duplicación de tarjetas de producto | Costo de mantenimiento | Unificar en un componente parametrizado | `tarjeta_producto.dart`, `pagina_tienda.dart:220`, `buscador_widget.dart`, `pagina_categoria_productos.dart` |
| Baja | Historial de búsqueda en memoria | Se pierde al reiniciar | Persistirlo si es requisito de producto | `buscador_widget.dart:26-30` |

---

# CAPÍTULO X. CONCLUSIONES Y RECOMENDACIONES

## 10.1. Conclusión técnica

La aplicación móvil es un cliente Flutter coherente con el tamaño y la etapa del proyecto. Su arquitectura informal por capas —presentación, estado, servicios, API y modelos— permite que las pantallas sean delgadas y que las decisiones importantísimas del protocolo HTTP estén centralizadas en `ClienteApi`. El uso de un único cliente, con refresco protegido por candado y errores RFC 7807 traducidos, constituye el acierto técnico más relevante.

La app cubre los recorridos esenciales de un cliente de comercio electrónico: ver catálogo, buscar, filtrar, consultar fichas, guardar favoritos, gestionar carrito en servidor, comprar contra entrega, consultar pedidos y usar un asesor de recomendaciones. La persistencia local se limita a secretos, favoritos y banderas, de modo que los datos de negocio permanecen en el backend.

## 10.2. Conclusión funcional

El flujo de compra contra entrega está implementado de punta a punta y respaldado por una prueba E2E. El flujo con pasarela no: la aplicación muestra un formulario y un resultado explícito de «pago no iniciado», sin efectuar cobro. Esta limitación está correctamente declarada en el código y en el manual, pero debe cerrarse antes de ofrecer todos los métodos de pago desde la móvil.

Existe una discrepancia funcional entre la documentación y el código en la continuación de acciones después del login: las pantallas esperan un resultado booleano de `Navigator.pop`, mientras `PaginaLogin` reemplaza la ruta. Este punto requiere corrección o una aclaración documental.

## 10.3. Conclusión visual

La identidad visual es consistente dentro del código Flutter: verde de marca, grises oscuros, tarjetas de bordes suaves, botones redondeados y navegación inferior con cuatro destinos. El tema global evita repetir estilos en cada pantalla y los componentes compartidos cubren las necesidades principales. Las deudas visuales están fuera del código Flutter: PWA conserva colores y descripción de plantilla, e iOS usa un nombre distinto.

## 10.4. Conclusión de seguridad y calidad

La seguridad básica está bien resuelta para una app móvil: secretos en almacenamiento seguro, cifrado de claves en Android, accesibilidad restringida en iOS, logout remoto, timeout y errores controlados. Las brechas críticas no están en el código de autenticación sino en la operación: credenciales de prueba versionadas y firma release con claves de depuración.

La calidad es aceptable y las pruebas cubren los núcleos más frágiles: parseo del backend, carrito, favoritos, chat, sesión y compra contra entrega. Faltan pruebas para el candado de refresco, pasarela, filtros, pedidos y continuidad tras login.

## 10.5. Hoja de ruta recomendada

1. **Cerrar la pasarela de pago.** Integrar preferencia, retorno a la app, deep links, verificación de estado y vaciado de carrito solo tras confirmación.
2. **Endurecer la configuración de entrega.** Keystore de release, secretos de firma y eliminación de credenciales por defecto en pruebas.
3. **Corregir la continuidad post-login.** Unificar el mecanismo de retorno entre `push<bool>` y `pushReplacement`.
4. **Unificar `ChatServicio` con `ClienteApi`.** Conservar el timeout propio solo si hay una razón funcional documentada.
5. **Reemplazar `ValueNotifier` globales.** Usar providers con alcance local o enrutado declarativo.
6. **Actualizar documentación y branding.** Corregir README, PWA, nombre iOS y decidir la denominación oficial entre ZMARZONE y SmartZone.
7. **Ampliar pruebas.** Añadir casos para refresco concurrente, filtros, pedidos, dirección, pasarela y retorno de login.
8. **Unificar componentes de producto.** Reducir las cuatro variantes de tarjeta a un componente parametrizado.

---

# ANEXOS

## Anexo A. Estructura de directorios de la móvil

```text
movil/
├── lib/
│   ├── main.dart
│   ├── nucleo/
│   │   ├── api/
│   │   │   ├── almacen_sesion.dart
│   │   │   ├── cliente_api.dart
│   │   │   ├── error_api.dart
│   │   │   ├── http_cliente_io.dart
│   │   │   └── http_cliente_web.dart
│   │   ├── config/
│   │   │   ├── entorno.dart
│   │   │   └── tema.dart
│   │   ├── estado/
│   │   │   └── navegacion.dart
│   │   ├── modelos/
│   │   │   ├── categoria.dart
│   │   │   ├── carrito.dart
│   │   │   ├── direccion.dart
│   │   │   ├── mensaje_chat.dart
│   │   │   ├── metodo_pago.dart
│   │   │   ├── pedido.dart
│   │   │   ├── producto.dart
│   │   │   └── usuario.dart
│   │   └── servicios/
│   │       ├── carrito_servicio.dart
│   │       ├── catalogo_servicio.dart
│   │       ├── chat_servicio.dart
│   │       ├── compras_servicio.dart
│   │       ├── favoritos_servicio.dart
│   │       └── sesion.dart
│   ├── paginas/
│   │   ├── bienvenida/
│   │   ├── carrito/
│   │   ├── categorias/
│   │   ├── chat/
│   │   ├── checkout/
│   │   ├── direcciones/
│   │   ├── favoritos/
│   │   ├── inicio/
│   │   ├── login/
│   │   ├── pedidos/
│   │   ├── perfil/
│   │   ├── producto/
│   │   ├── arranque.dart
│   │   ├── pantalla_carga.dart
│   │   └── portero_inicial.dart
│   └── widgets/
│       ├── agregar_al_carrito.dart
│       ├── aviso_pendiente.dart
│       ├── boton_accion.dart
│       ├── boton_favorito.dart
│       ├── cabecera_seccion.dart
│       ├── campo_etiquetado.dart
│       ├── chip_estado.dart
│       ├── confirmacion_agregar.dart
│       ├── control_cantidad.dart
│       ├── formatos.dart
│       ├── indicador_pasos.dart
│       └── tarjeta_producto.dart
├── assets/carga/
├── test/
├── integration_test/
├── test_driver/
├── android/
├── ios/
├── web/
├── analysis_options.yaml
├── dart_test.yaml
├── pubspec.yaml
└── README.md
```

## Anexo B. Inventario resumido de vistas

La Tabla 10 contiene el inventario completo con 27 vistas y sus 15 atributos. Resumen por carpeta:

| Carpeta | Vistas o archivos principales |
|---|---|
| `paginas/` raíz | `AppSmartZone`, `PorteroInicial`, `Arranque`, `PantallaCarga` |
| `paginas/bienvenida/` | `BienvenidaScreen` |
| `paginas/inicio/` | `Armazon`, `PaginaTienda`, `BuscadorWidget` |
| `paginas/categorias/` | `PaginaCategorias`, `PaginaCategoriaProductos` |
| `paginas/producto/` | `PaginaProducto` |
| `paginas/carrito/` | `PaginaCarrito` |
| `paginas/checkout/` | `PaginaCheckout`, `CheckoutDraft`, `PasoDatos`, `PasoEntrega`, `PasoMetodoPago`, `DatosTarjeta`, `ResultadoPago` |
| `paginas/pedidos/` | `PaginaCompraRealizada`, `PaginaPedidos`, `PaginaDetallePedido` |
| `paginas/direcciones/` | `PaginaDirecciones` |
| `paginas/favoritos/` | `PaginaFavoritos` |
| `paginas/perfil/` | `PaginaPerfil` |
| `paginas/login/` | `PaginaLogin`, `RecuperarClavePagina` |
| `paginas/chat/` | `ChatPagina` |

## Anexo C. Paleta y estilos

La Tabla 7 contiene la paleta completa. Referencia rápida:

```text
Verde principal      #06B56C
Verde vivo           #00DE80
Verde suave          #EAFAF2
Fondo claro          #F8F8F8
Fondo general        #F3F4F6
Texto principal      #202020
Texto secundario     #6B7671
Borde                #E6E9E7
Error                #DC3545
Tarjeta protagonista #0B120E
Advertencia          #F2A65A
```

Tipografía: Material 3 por defecto; sin fuentes personalizadas declaradas (`movil/pubspec.yaml:39-42`).

## Anexo D. Catálogo de componentes compartidos

La Tabla 9 describe los doce componentes verificados. Los modales y avisos no son pantallas independientes:

- `ConfirmacionAgregar.mostrar`: `showModalBottomSheet` y overlay flotante de 3 s (`movil/lib/widgets/confirmacion_agregar.dart:15-66`);
- bottom sheet de filtros: `movil/lib/paginas/categorias/pagina_categoria_productos.dart:153-190`;
- `mostrarModuloPendiente`: `SnackBar` para módulos sin implementar (`movil/lib/widgets/aviso_pendiente.dart:8-17`);
- `showDialog`: no identificado en el código fuente analizado.

## Anexo E. Diagrama de arquitectura

La Figura 1 representa la arquitectura por capas. Relaciones críticas adicionales:

```mermaid
flowchart LR
    M[main.dart] -->|Provider.value| API[ClienteApi]
    M --> SES[Sesion]
    M --> CAT[CatalogoServicio]
    M --> COM[ComprasServicio]
    M --> CAR[CarritoServicio]
    M --> FAV[FavoritosServicio]
    SES --> API
    CAT --> API
    COM --> API
    CAR --> API
    FAV --> SES
    FAV --> SP[SharedPreferences]
    API --> AS[AlmacenSesion]
    API --> HTTP[http.Client IO/web]
    CH[ChatServicio] -->|http.post directo| GW[Gateway]
```

## Anexo F. Diagramas de navegación

- Figura 2: mapa general de navegación.
- Figura 3: flujo de arranque y preparación.
- Rutas lógicas: no existen rutas nombradas; la navegación es imperativa con `Navigator`.
- Shell: `Armazon` con `IndexedStack` de cuatro pestañas (`movil/lib/paginas/inicio/armazon.dart:81-100`).
- Overlay: favoritos montados con `Offstage` (`armazon.dart:101-105`).

## Anexo G. Diagramas de secuencia

- Figura 4: login, restauración y refresco.
- Figura 6: compra contra entrega.
- Secuencia simplificada de favoritos:

```mermaid
sequenceDiagram
    participant U as Usuario
    participant B as BotonFavorito
    participant F as FavoritosServicio
    participant SP as SharedPreferences
    participant S as Sesion
    U->>B: pulsa corazon
    B->>S: autenticado?
    alt sin sesion
        B->>U: PaginaLogin
    else con sesion
        B->>F: alternar(productoId)
        F->>SP: write favoritos_usuario_id
        SP-->>F: ok o error
        F-->>B: bool
    end
```

## Anexo H. Dependencias

La Tabla 3 contiene el detalle. Referencia rápida:

```yaml
dependencies:
  flutter: sdk
  cupertino_icons: ^1.0.8
  http: ^1.6.0
  flutter_secure_storage: 9.2.4
  provider: ^6.1.5+1
  intl: ^0.20.3
  cached_network_image: ^3.4.1
  flutter_svg: ^2.3.0
  shared_preferences: ^2.2.2
  share_plus: ^12.0.2

dev_dependencies:
  flutter_test: sdk
  integration_test: sdk
  flutter_driver: sdk
  flutter_lints: ^6.0.0
```

Evidencia: `movil/pubspec.yaml:13-37`.

## Anexo I. Evidencias visuales y capturas

Las imágenes están en `docs/manual/capturas/` y son referenciadas por `docs/manual/manual-usuario.md`. Se enumeran por su pie documental; no se describen detalles que no puedan verificarse desde el manual o el código.

**Figura 8. Pantalla de bienvenida**

![Pantalla de bienvenida](docs/manual/capturas/01-bienvenida.png)

*Fuente: `docs/manual/manual-usuario.md:64`.*

**Figura 9. Pantalla de inicio**

![Pantalla de inicio](docs/manual/capturas/02-inicio.png)

*Fuente: `docs/manual/manual-usuario.md:77`.*

**Figura 10. Carrito de compras**

![Carrito](docs/manual/capturas/12-carrito.png)

*Fuente: `docs/manual/manual-usuario.md:270`.*

**Figura 11. Formulario de tarjeta sin cobro**

![Formulario de tarjeta](docs/manual/capturas/23-compra-tarjeta.png)

*Fuente: `docs/manual/manual-usuario.md:327`.*

**Tabla 23. Inventario completo de capturas**

| Archivo | Pie según manual | Línea del manual |
|---|---|---|
| `01-bienvenida.png` | Pantalla de bienvenida | 64 |
| `02-inicio.png` | Pantalla de inicio | 77 |
| `02b-inicio-con-sesion.png` | Inicio con sesión | 118 |
| `03a-mi-cuenta.png` | Mi cuenta sin sesión | 104 |
| `03-login.png` | Iniciar sesión | 108 |
| `04-registro.png` | Crear cuenta | 124 |
| `05-recuperar-pedir.png` | Pedir el código | 148 |
| `06-recuperar-codigo.png` | Escribir el código | 154 |
| `07-recuperar-error.png` | Código incorrecto | 158 |
| `08-recuperar-listo.png` | Contraseña cambiada | 164 |
| `08b-recuperar-dentro.png` | Dentro con la contraseña nueva | 166 |
| `09a-buscador.png` | Buscador | 202 |
| `09b-buscador-resultados.png` | Resultados de búsqueda | 206 |
| `10-producto.png` | Ficha de producto | 216 |
| `11-confirmacion.png` | Confirmación al agregar | 232 |
| `12-carrito.png` | Carrito | 270 |
| `12a-agregar-desde-inicio.png` | Agregar desde el inicio | 290 |
| `13-categorias.png` | Categorías | 186 |
| `13b-categoria-productos.png` | Productos de una categoría | 194 |
| `13c-filtros.png` | Filtrar y ordenar | 196 |
| `14-chat.png` | Asesor SmartZone | 250 |
| `15-chat-agregar.png` | Agregar desde el chat | 259 |
| `16-perfil.png` | Perfil | 346 |
| `17-pedidos.png` | Mis pedidos | 374 |
| `17b-pedido-detalle.png` | Detalle del pedido | 376 |
| `18-favoritos.png` | Mis favoritos | 382 |
| `19-direccion.png` | Dirección de entrega | 390 |
| `20-compra-datos.png` | Paso 1: datos | 304 |
| `21-compra-entrega.png` | Paso 2: entrega | 310 |
| `22-compra-pago.png` | Paso 3: método de pago | 318 |
| `23-compra-tarjeta.png` | Formulario de tarjeta | 327 |
| `24-compra-realizada.png` | Compra realizada | 333 |

> Nota. El inventario contiene los 32 nombres de archivo únicos localizados en `docs/manual/capturas/`. No se identificó en el código fuente analizado una captura adicional no referenciada.

---

**Fin del informe.**

