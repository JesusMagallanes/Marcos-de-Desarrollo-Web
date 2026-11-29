# Informe de análisis: aplicación móvil SmartZone

> Análisis estático realizado el 2026-11-29.
> Alcance: carpeta `movil/` y su integración con el resto del repositorio.
> Método: lectura del código fuente, configuración, pruebas y documentación. No se ejecutó la app.

---

## 1. Resumen ejecutivo

`movil/` es una aplicación **Flutter** multiplataforma (Android, iOS y web) que consume la misma API que la web. **No tiene backend propio**: todas las peticiones van al gateway en el puerto `8080`, que las enruta a `catalogo` (8081), `usuarios` (8082) y `compras` (8083) (`movil/lib/nucleo/config/entorno.dart:20-32`, `README.md:5-11`).

La app cubre los recorridos principales de una tienda: bienvenida, login/registro/recuperación, catálogo, búsqueda, categorías, detalle de producto, carrito en servidor, checkout contra entrega, pedidos, dirección, favoritos locales y chat con recomendaciones. Queda pendiente la integración completa de la pasarela de pago (`movil/README.md:123-132`).

Arquitectónicamente es un cliente **Provider + ChangeNotifier + servicios + `ClienteApi` centralizado**. No usa BLoC, Riverpod, GetX ni enrutado declarativo. La separación por carpetas es clara y el cliente HTTP resuelve de forma centralizada autenticación, refresco de token, timeouts y errores RFC 7807.

**Valoración:** arquitectura simple y coherente con el tamaño del proyecto, con una capa de servicios bien delimitada. Las principales deudas son el pago con pasarela, credenciales de prueba versionadas, firma release de Android en modo debug, estado de navegación global mutable y documentación desactualizada en algún punto.

---

## 2. Lenguaje, versiones y dependencias

| Concepto | Valor | Referencia |
|---|---|---|
| Lenguaje principal | **Dart** | `movil/pubspec.yaml:10-11` |
| SDK Dart | `^3.12.0` | `movil/pubspec.yaml:11` |
| Framework | **Flutter** (`uses-material-design: true`) | `movil/pubspec.yaml:13-15,39-40` |
| Versión de la app | `1.0.0+1` | `movil/pubspec.yaml:8` |
| Código nativo de arranque | Kotlin (`MainActivity.kt`) y Swift (`AppDelegate.swift`, `SceneDelegate.swift`) | `movil/android/.../MainActivity.kt`, `movil/ios/Runner/...` |
| Paquete | `smartzone_movil`, privado (`publish_to: none`) | `movil/pubspec.yaml:1,5` |

Dependencias relevantes (`movil/pubspec.yaml:13-37`):

| Paquete | Uso en la app |
|---|---|
| `http ^1.6.0` | Cliente HTTP y chatbot |
| `provider ^6.1.5+1` | Inyección de dependencias y estado global |
| `flutter_secure_storage 9.2.4` | Tokens JWT, rol, correo y flag de bienvenida |
| `shared_preferences ^2.2.2` | Favoritos por usuario |
| `intl ^0.20.3` | Formato de precios y fechas (`es_PE`) |
| `cached_network_image ^3.4.1` | Imágenes remotas con caché |
| `flutter_svg ^2.3.0` | Logotipos SVG de carga y login |
| `share_plus ^12.0.2` | Compartir lista de favoritos |
| `cupertino_icons ^1.0.8` | Iconos |
| Desarrollo | `flutter_test`, `integration_test`, `flutter_driver`, `flutter_lints ^6.0.0` |

No hay base de datos local (Hive, SQLite, Drift o Isar). La persistencia se reduce a secure storage, SharedPreferences y caché en memoria.

---

## 3. Arquitectura

### 3.1 Estructura de carpetas

```text
movil/
├── lib/
│   ├── main.dart                    bootstrap, providers y MaterialApp
│   ├── nucleo/
│   │   ├── api/                     ClienteApi, almacén de sesión, ErrorApi, cliente HTTP IO/web
│   │   ├── config/                  entorno.dart (URL del backend) y tema.dart (paleta)
│   │   ├── estado/                  ValueNotifier de navegación
│   │   ├── modelos/                 Usuario, Producto, Categoria, Carrito, Pedido, Direccion,
│   │   │                            MetodoPago, MensajeChat
│   │   └── servicios/               Sesion, Catalogo, Carrito, Compras, Chat, Favoritos
│   ├── paginas/                     pantallas agrupadas por funcionalidad
│   └── widgets/                     componentes compartidos
├── test/                            unitarias, widget e integración con backend
├── integration_test/                recorridos E2E sobre emulador/dispositivo
├── test_driver/                     soporte para flutter drive
├── android/, ios/, web/             proyectos nativos y PWA
└── assets/carga/                    SVG de branding
```

### 3.2 Patrón y capas

No hay un patrón MVVM/BLoC formal. La composición es:

- **Presentación**: `paginas/` y `widgets/`, con `StatefulWidget` para estado local de formularios, carga y selección.
- **Estado compartido**: `ChangeNotifier` para `Sesion`, `CarritoServicio` y `FavoritosServicio`; `ValueNotifier` global para navegación; caché en memoria en `CatalogoServicio`.
- **Servicios / casos de uso**: `nucleo/servicios/`, con la lógica de sesión, catálogo, carrito, compras, chat y favoritos.
- **Datos / API**: `ClienteApi` como único punto de acceso HTTP, modelos con `desdeJson`, `AlmacenSesion` y `ErrorApi`.

Registro de dependencias en `movil/lib/main.dart:31-45`: una única instancia de `ClienteApi` compartida por `Sesion`, `CatalogoServicio`, `ComprasServicio`, `CarritoServicio` y `FavoritosServicio`; `SharedPreferences` se inicializa antes de `runApp` (`main.dart:15-21`).

### 3.3 Gestión de estado

| Mecanismo | Dónde | Para qué |
|---|---|---|
| `ChangeNotifier` + `Provider` | `sesion.dart:14`, `carrito_servicio.dart:11`, `favoritos_servicio.dart:6` | Usuario autenticado, carrito y favoritos |
| `ValueNotifier` global | `nucleo/estado/navegacion.dart:3-5` | Pestaña activa y overlay de favoritos |
| `ValueNotifier` local al shell | `paginas/inicio/armazon.dart:16-18` | Categoría o marca seleccionada desde el tab de categorías |
| Estado local de pantalla | formularios de login, checkout, búsqueda, etc. | Validación, carga, debounce y selección temporal |
| Caché en memoria | `catalogo_servicio.dart:13-14,38-39,55-56` | Productos y categorías |

### 3.4 Navegación

No hay `GoRouter` ni rutas nombradas. Se usa `Navigator.push`, `pushReplacement` y `pop` con `MaterialPageRoute`. El shell principal es `Armazon`, con un `IndexedStack` de cuatro pestañas y `NavigationBar` (`movil/lib/paginas/inicio/armazon.dart:81-149`):

1. Inicio → `PaginaTienda`
2. Categorías → `PaginaCategorias` o `PaginaCategoriaProductos`
3. Carrito → `PaginaCarrito` (con badge de unidades)
4. Perfil / Entrar → `PaginaPerfil`

La vista de favoritos se monta como overlay (`Offstage`) controlado por `favoritosDesdeNotifier` (`armazon.dart:68-105`).

### 3.5 Cliente HTTP y sesión

`ClienteApi` (`movil/lib/nucleo/api/cliente_api.dart:23-205`) centraliza:

- URL base `${Entorno.apiUrl}/api` y `Authorization: Bearer <token>` (`cliente_api.dart:63-75`).
- Timeout de 20 s (`movil/lib/nucleo/config/entorno.dart:38`).
- Refresh automático en 401, **una sola vez por petición** y con candado `_refrescoEnCurso` para que varias respuestas 401 simultáneas no se pisen (`cliente_api.dart:35-38,92-123`).
- Excepción de refresh en rutas de autenticación, para no confundir credenciales incorrectas con sesión caducada (`cliente_api.dart:111-117`).
- Traducción de errores RFC 7807 a `ErrorApi` y mensajes de red útiles en entorno local (`cliente_api.dart:155-202`).
- Import condicional de cliente HTTP para IO y web (`cliente_api.dart:10-12`, `http_cliente_io.dart`, `http_cliente_web.dart`).

Los tokens se guardan en `FlutterSecureStorage` con `encryptedSharedPreferences` en Android y `first_unlock` en iOS (`movil/lib/nucleo/api/almacen_sesion.dart:18-21`).

La resolución de la URL del backend es: `--dart-define=API_URL` > `http://10.0.2.2:8080` en Android > `http://localhost:8080` en el resto (`entorno.dart:26-32`).

---

## 4. Vistas del sistema

Las rutas son lógicas: no hay rutas nombradas declaradas.

| Vista | Archivo | Acceso | Función |
|---|---|---|---|
| `AppSmartZone` | `lib/main.dart:24-52` | Raíz | Providers, tema, idioma `es_PE`, `home: PorteroInicial` |
| `PorteroInicial` | `lib/paginas/portero_inicial.dart:7` | Primer arranque | Decide entre bienvenida y carga según flag `vio_bienvenida` |
| `BienvenidaScreen` | `lib/paginas/bienvenida/bienvenida_screen.dart:4` | Onboarding | 3 slides, omitir/siguiente/comenzar y enlace a login |
| `Arranque` | `lib/paginas/arranque.dart:25` | Splash técnico | Restaura sesión, precarga catálogo/categorías/carrito y transiciona al shell |
| `PantallaCarga` | `lib/paginas/pantalla_carga.dart:21` | Splash visual | Animación de marca con SVG |
| `Armazon` | `lib/paginas/inicio/armazon.dart:20` | Shell | Cuatro pestañas, badge del carrito y overlay de favoritos |
| `PaginaTienda` | `lib/paginas/inicio/pagina_tienda.dart:21` | Pestaña Inicio | Catálogo, buscador, ofertas, destacados, refresh y estados de error |
| `BuscadorWidget` | `lib/paginas/inicio/buscador_widget.dart:11` | Desde inicio/categorías | Búsqueda con debounce, sugerencias en caché e historial en memoria |
| `PaginaCategorias` | `lib/paginas/categorias/pagina_categorias.dart:11` | Pestaña Categorías | Grid de categorías y chips de marcas |
| `PaginaCategoriaProductos` | `lib/paginas/categorias/pagina_categoria_productos.dart:12` | Desde categorías/marcas | Listado filtrable por precio, atributos y orden |
| `PaginaProducto` | `lib/paginas/producto/pagina_producto.dart:20` | Ficha | Galería, precio, stock, cantidad y agregar al carrito |
| `PaginaCarrito` | `lib/paginas/carrito/pagina_carrito.dart:27` | Pestaña Carrito | Items, cantidades, totales, checkout y estado vacío |
| `PaginaCheckout` | `lib/paginas/checkout/pagina_checkout.dart:16` | Desde carrito | Orquestador de 3 pasos con `CheckoutDraft` |
| `PasoDatos` | `lib/paginas/checkout/paso_datos.dart:9` | Paso 1 | Nombre, correo y celular del comprador |
| `PasoEntrega` | `lib/paginas/checkout/paso_entrega.dart:14` | Paso 2 | Dirección y costo de envío; recojo no disponible |
| `PasoMetodoPago` | `lib/paginas/checkout/paso_metodo_pago.dart:18` | Paso 3 | Métodos reales; compra directa o formulario de tarjeta |
| `DatosTarjeta` | `lib/paginas/checkout/datos_tarjeta.dart:17` | Subpaso | Formulario visual; **no realiza cobro** (`datos_tarjeta.dart:68-75`) |
| `ResultadoPago` | `lib/paginas/checkout/resultado_pago.dart:15` | Resultado | Aviso de pasarela no configurada y opción de soporte |
| `PaginaCompraRealizada` | `lib/paginas/pedidos/pagina_compra_realizada.dart:15` | Post-compra | Confirmación del pedido y accesos |
| `PaginaPedidos` | `lib/paginas/pedidos/pagina_pedidos.dart:18` | Perfil > Mis pedidos | Lista real filtrable por estado y texto |
| `PaginaDetallePedido` | `lib/paginas/pedidos/pagina_detalle_pedido.dart:19` | Desde pedidos | Detalle, trazabilidad por estado y envío asociado |
| `PaginaDirecciones` | `lib/paginas/direcciones/pagina_direcciones.dart:18` | Perfil o checkout | Edición de la dirección del perfil vía API |
| `PaginaFavoritos` | `lib/paginas/favoritos/pagina_favoritos.dart:21` | Overlay | Favoritos por usuario, compartir y agregar al carrito |
| `PaginaPerfil` | `lib/paginas/perfil/pagina_perfil.dart:21` | Pestaña Perfil | Datos, accesos, módulos pendientes y logout |
| `PaginaLogin` | `lib/paginas/login/pagina_login.dart:14` | Desde perfil/carrito/producto | Login y registro en un mismo formulario |
| `RecuperarClavePagina` | `lib/paginas/login/recuperar_clave_pagina.dart:13` | Desde login | Recuperación en dos pasos con código de 6 dígitos |
| `ChatPagina` | `lib/paginas/chat/chat_pagina.dart:11` | Desde tienda, perfil, carrito | Chat asesor, respuesta en texto y recomendaciones de producto |

Componentes compartidos en `lib/widgets/`: `tarjeta_producto.dart`, `agregar_al_carrito.dart`, `confirmacion_agregar.dart`, `boton_favorito.dart`, `control_cantidad.dart`, `campo_etiquetado.dart`, `boton_accion.dart`, `cabecera_seccion.dart`, `chip_estado.dart`, `indicador_pasos.dart`, `aviso_pendiente.dart` y `formatos.dart`.

---

## 5. Modelos, servicios y endpoints

### 5.1 Modelos (`lib/nucleo/modelos/`)

| Modelo | Contrato principal | Detalle |
|---|---|---|
| `Usuario` | `id, name, lastname, emailAddress, phoneNumber, address, rol, direccion` | `nombreCompleto`, `iniciales`, `esAdmin`, `esStaff` |
| `Producto` | `id, name, description, specifications, precio, precioActual, enOferta, imageUrl, imagenes, stock, categoriaId, categoriaName, marcaId, marcaName` | Acepta importes numéricos o string; `precioActual` cae a `precio` |
| `Categoria` | `id, name, slug, description, icono` | `slug` para las consultas por categoría |
| `Carrito` / `ItemCarrito` | `items, subtotal, costoEnvio, total, cuponCodigo, descuento` | `unidades`, `excedeStock`, `envioGratis` |
| `Direccion` | calle, número, referencia, código postal, distrito, provincia, departamento, país, latitud, longitud | `toJson()` para guardar |
| `Pedido` / `DetallePedido` / `Envio` | id, número, fecha, estado, subtotal, costoEnvio, total, método de pago, detalles | Etiquetas de estado en cliente |
| `MetodoPago` | `id, name, description, tipo` | `requierePasarela` para `MERCADOPAGO` |
| `MensajeChat` / `ProductoRecomendado` | Texto + producto con precio, stock, rating e imagen | No persistido |

Los nombres de campo se mantienen en inglés para seguir el contrato del backend, decisión documentada en `movil/README.md:115-117`.

### 5.2 Mapa de endpoints y microservicios

Todas las rutas se construyen sobre `${apiUrl}/api` y pasan por el gateway.

| Servicio de la app | Endpoints | Microservicio real |
|---|---|---|
| `Sesion` (`nucleo/servicios/sesion.dart`) | `POST /auth/login`, `POST /auth/registrar`, `GET /auth/yo`, `POST /auth/logout`, `POST /auth/recuperar`, `POST /auth/restablecer` | `usuarios` |
| `CatalogoServicio` | `GET /productos`, `GET /productos/{id}`, `GET /productos/categoria/{slug}`, `GET /categorias` | `catalogo` |
| `CarritoServicio` | `GET /carrito`, `POST /carrito/items`, `PUT /carrito/items/{itemId}`, `DELETE /carrito/items/{itemId}`, `DELETE /carrito` | `compras` |
| `ComprasServicio` | `GET /pedidos/mios`, `GET /pedidos/{id}`, `GET /envios/mios`, `GET /metodos-pago`, `POST /pagos/preferencia`, `PUT /usuarios/{id}/direccion` | `compras` / `usuarios` (dirección) |
| `ChatServicio` | `POST /api/chatbot/mensaje` | gateway → `catalogo` (`web-gateway/.../RutasConfig.java:42-49`) |
| `FavoritosServicio` | Sin backend: `SharedPreferences`, clave `favoritos_usuario_{id}` | — |

`ChatServicio` usa `http.post` directo en lugar del `ClienteApi` compartido, con timeout propio de 30 s y saneamiento de HTML en la respuesta (`nucleo/servicios/chat_servicio.dart:5,16-21,77-85`).

---

## 6. Flujo del sistema

### 6.1 Arranque y sesión

```text
main()
  → SharedPreferences + initializeDateFormatting('es_PE')
  → MultiProvider (ClienteApi, Sesion, Catálogo, Compras, Carrito, Favoritos)
  → PorteroInicial
       ├─ sin flag de bienvenida → BienvenidaScreen → Comenzar → Login
       │                                          └─ Omitir → Arranque
       └─ con flag → Arranque
                       → Sesion.restaurar(): GET /auth/yo si hay refresh token
                       → precarga productos + categorías (+ carrito si autenticado)
                       → PantallaCarga (mínimo 400 ms, aviso a 3,5 s, techo 15 s)
                       → Armazon
```

Referencias: `main.dart:15-52`, `portero_inicial.dart:26-88`, `arranque.dart:60-135`, `sesion.dart:39-62`.

### 6.2 Autenticación

1. **Login**: validación local → `POST /auth/login` → guardar access/refresh/rol/email en secure storage → construir `Usuario` con los datos devueltos por el login (`sesion.dart:82`) → cargar carrito → `Arranque` (`pagina_login.dart:81-117`, `sesion.dart:66-88`).
2. **Registro**: `POST /auth/registrar` → después `entrar()` con las mismas credenciales (`sesion.dart:138-169`).
3. **Recuperación**: `POST /auth/recuperar` → código por correo → `POST /auth/restablecer` → volver a login con el correo (`recuperar_clave_pagina.dart:64-115`).
4. **Refresh**: cualquier 401 (excepto rutas auth) canjea el refresh token una vez, reintenta la petición y, si falla, limpia la sesión (`cliente_api.dart:92-108,119-153`).
5. **Logout**: `POST /auth/logout` mejor esfuerzo → limpieza local y carrito (`sesion.dart:171-185`).

### 6.3 Catálogo, búsqueda y carrito

```text
PaginaTienda → CatalogoServicio (caché o GET /productos + /categorias)
  ├─ BuscadorWidget (debounce 400 ms) → GET /productos?search=... → PaginaProducto
  ├─ Categorías → PaginaCategoriaProductos (filtros locales) → PaginaProducto
  └─ PaginaProducto → GET /productos/{id} → "Agregar" → POST /carrito/items
                                          └─ sin sesión → PaginaLogin

PaginaCarrito → GET /carrito → cambiar cantidad / quitar (PUT/DELETE)
             → "Continuar" → PaginaCheckout
```

El carrito vive en el servidor y está ligado al `uid` del token, igual que en la web (`movil/README.md:119-121`). Cada mutación sustituye el carrito completo en el servicio (`carrito_servicio.dart:27-69`).

### 6.4 Checkout y compra

```text
PaginaCheckout (CheckoutDraft = usuario + carrito)
  1) PasoDatos: nombre / correo / celular
  2) PasoEntrega: solo envío; dirección (GET/PUT /usuarios/{id}/direccion) + costo del carrito
  3) PasoMetodoPago: GET /metodos-pago
       ├─ sin pasarela (contra entrega):
       │    POST /pagos/preferencia {metodoPagoId, entrega}
       │      → GET /pedidos/{id} → recargar carrito → PaginaCompraRealizada
       └─ requiere pasarela (MercadoPago):
            DatosTarjeta → ResultadoPago(sinProveedor: true)   [NO cobra]
```

La saga de pago completa (reserva de stock, preferencia, confirmación, envío y vaciado de carrito) está descrita en `README.md:239-353`; la app solo ejecuta el camino sin pasarela (`paso_metodo_pago.dart:51-104`).

### 6.5 Pedidos, favoritos y chat

- **Pedidos**: `GET /pedidos/mios` → filtros locales → `GET /pedidos/{id}` + `GET /envios/mios` → detalle con trazabilidad y recompra (`pagina_pedidos.dart:44,63-81`, `pagina_detalle_pedido.dart:39-41,123-139`).
- **Favoritos**: toggle optimista con rollback sobre SharedPreferences por usuario; render carga cada producto desde catálogo; se comparten con `share_plus` (`favoritos_servicio.dart:36-77`, `pagina_favoritos.dart:137-213`).
- **Chat**: el usuario escribe → `POST /api/chatbot/mensaje` con historial → respuesta HTML sanitizada a texto → tarjeta de recomendación con precio y stock reales → ver ficha o agregar al carrito (`chat_servicio.dart:13-63`, `chat_pagina.dart:295-337`).

---

## 7. Pruebas

| Archivo | Tipo | Cobertura |
|---|---|---|
| `test/modelos_test.dart` | Unitaria | Parseo de `Producto`, `Carrito`, `ErrorApi` RFC 7807 y formato `soles()` |
| `test/widget_test.dart` | Widget | Bottom sheet de confirmación al agregar al carrito |
| `test/favoritos_test.dart` | Unitaria + widget | Aislamiento de favoritos por usuario, logout y estado vacío |
| `test/chat_texto_test.dart` | Unitaria | Sanitización de HTML del chat |
| `test/integracion_backend_test.dart` | Integración (tag `integracion`) | Catálogo, categorías, login, sesión, carrito y guías contra backend real; se salta si no hay backend |
| `integration_test/recorrido_app_test.dart` | E2E UI | Onboarding, login, recuperación, chat, agregar desde inicio/ficha, carrito; deja el carrito como lo encontró |
| `integration_test/compra_contra_entrega_test.dart` | E2E UI | Checkout completo; **crea un pedido real** |
| `integration_test/recuperar_clave_test.dart` | E2E UI en dos fases | Solicitud y cambio de clave; **cambia la contraseña real** |
| `integration_test/capturas_manual_test.dart`, `test_driver/integration_test.dart` | Soporte | Capturas manuales y `flutter drive` |

Comandos documentados (`movil/README.md:59-64,76-85`):

```bash
flutter test
flutter test --exclude-tags integracion
flutter drive -d emulator-5554 \
  --driver=test_driver/integration_test.dart \
  --target=integration_test/recorrido_app_test.dart
```

No hay golden tests, pruebas del candado de refresco de `ClienteApi` ni cobertura de la pasarela de pago.

---

## 8. Configuración por plataforma

| Plataforma | Configuración relevante |
|---|---|
| Android | `applicationId` y namespace `com.backend.smartzone_movil` (`android/app/build.gradle.kts:8,28`); `compileSdk 36` fijado manualmente por un problema de naming con Android 37 (`:16-25`); Java/Kotlin 17 (`:43-53`); permiso `INTERNET`; label `SmartZone`; cleartext solo en el manifest de debug |
| iOS | Display name `Smartzone Movil` (`ios/Runner/Info.plist:9-10`); bundle `smartzone_movil`; versiones desde `FLUTTER_BUILD_NAME/NUMBER`; sin excepciones ATS declaradas para HTTP local |
| Web | PWA `display: standalone`, nombre `smartzone_movil` y colores `#0175C2` (`web/manifest.json`), valores aún de la plantilla Flutter |
| Arranque nativo | `MainActivity.kt`, `AppDelegate.swift`, `SceneDelegate.swift` estándar de Flutter |

---

## 9. Hallazgos y recomendaciones

Prioridad alta:

1. **Pago con pasarela incompleto.** `PasoMetodoPago` abre `DatosTarjeta` y este siempre navega a `ResultadoPago(sinProveedor: true)` (`lib/paginas/checkout/paso_metodo_pago.dart:55-61`, `lib/paginas/checkout/datos_tarjeta.dart:68-75`), documentado en `movil/README.md:123-128`. Recomendación: implementar la fase 1/2 de la saga con retorno a la app y deep links en Android/iOS.
2. **Credenciales reales en pruebas.** `admin@smartzone.com / SmartZone2026!` aparece en `test/integracion_backend_test.dart:45-46`, `integration_test/recorrido_app_test.dart:20-21` y como valor por defecto en `compra_contra_entrega_test.dart:69`. Además, dos E2E mutan datos reales (crean pedido y cambian contraseña). Recomendación: mover a `--dart-define` sin defaults y ejecutar solo contra base de pruebas.
3. **Firma release de Android con debug.** `android/app/build.gradle.kts:38-41` usa `signingConfig debug` para release. Recomendación: configurar keystore y secretos de firma antes de publicar.

Prioridad media:

4. **Estado de navegación global mutable.** `ValueNotifier` global en `nucleo/estado/navegacion.dart:3-5` y `armazon.dart:16-18` acopla pantallas y dificulta pruebas aisladas. Recomendación: migrar a providers con alcance local o a enrutado declarativo.
5. **`ChatServicio` rodea `ClienteApi`.** Usa `http.post` directo (`chat_servicio.dart:5,16-21`), por lo que no hereda refresh con candado, errores RFC 7807 ni timeout centralizado. Recomendación: inyectar el mismo `ClienteApi`.
6. **Favoritos solo locales.** No se sincronizan entre dispositivos (`favoritos_servicio.dart:10,50-56`). Es una decisión de alcance, pero conviene documentarla en la interfaz.
7. **Branding y nombres inconsistentes.** Web con colores plantilla (`web/manifest.json`), iOS `Smartzone Movil`, Android `SmartZone` y app `SmartZone` (`main.dart:46`). Recomendación: unificar.
8. **Documentación parcialmente desactualizada.** `movil/README.md:130-132` dice que pedidos, valoraciones y guías no tienen interfaz, pero ya existen `paginas/pedidos/` y el recorrido de pedidos funciona. Recomendación: actualizar la sección «Qué falta» para distinguir lo implementado de lo pendiente.
9. **Artefactos locales en el árbol.** Hay `movil/android/.gradle/**` (cachés y locks de Gradle) en el repositorio de trabajo. Recomendación: confirmar que están ignorados y no versionados.

Prioridad baja:

10. **Módulos pendientes visibles en perfil.** Notificaciones, métodos guardados, soporte y ajustes muestran un aviso (`pagina_perfil.dart:187-226`). Botones de login social sin acción (`pagina_login.dart:513,548`).
11. **Duplicación de tarjetas de producto.** Existen cuatro variantes (`TarjetaProducto`, `_TarjetaProductoFigma`, `_TarjetaBusquedaHorizontal`, `_TarjetaProductoCategoria`). Recomendación: unificar componentes.
12. **Historial de búsqueda en memoria** y comentarios de depuración sueltos (`main.dart:49` `// <-- CAMBIADO`, `armazon.dart:9` `// <-- IMPORTANTE`).

---

## 10. Conclusión

La aplicación móvil es un cliente Flutter bien estructurado para el tamaño del equipo: separa claramente API, modelos, servicios, páginas y widgets, comparte un único `ClienteApi` con refresco protegido y aprovecha la misma cuenta y los mismos datos que la web. Sus flujos principales están implementados y cubiertos con pruebas unitarias, de integración y E2E.

El siguiente paso de mayor valor es cerrar el pago con pasarela; después, endurecer la configuración de release, sacar credenciales de las pruebas y reducir el acoplamiento del estado de navegación global.
