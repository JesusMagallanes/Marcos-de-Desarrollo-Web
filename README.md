# SmartZone — Tienda de tecnología

Un backend Spring Boot (**monolito modular**), un frontend Angular y una app móvil Flutter.

| Puerto | Carpeta | Responsabilidad |
|---|---|---|
| 4200 | [frontend/](frontend/) | Angular 21 |
| 8080 | [backend/](backend/) | Toda la API `/api/**`; puede servir también el bundle Angular |
| — | [movil/](movil/) | App Flutter; habla con el backend en `:8080` |

El backend es **un solo proceso** con tres módulos, cada uno dueño de su esquema en la misma base:

| Módulo | Responsabilidad | Esquema |
|---|---|---|
| [usuarios](backend/src/main/java/com/backend/usuarios/) | Autenticación, JWT, usuarios, roles y alta de colaboradores | `usuarios` |
| [catalogo](backend/src/main/java/com/backend/catalogo/) | Productos, categorías, marcas, **inventario**, valoraciones, descubrimiento, chatbot e IA | `catalogo` |
| [compras](backend/src/main/java/com/backend/compras/) | Carrito, pedidos, pagos, envíos | `compras` |

Antes eran cuatro servicios (`usuarios`, `catalogo`, `compras` y `web-gateway`). La API no cambió ni una
ruta y **la base de datos tampoco**: una creada por los microservicios funciona tal cual. Ver
[de microservicios a monolito](#de-microservicios-a-monolito).

El monolito original (Thymeleaf) queda en [Web-de-Ventas-de-Computadoras/](Web-de-Ventas-de-Computadoras/)
como referencia. No se arranca.

## Contenido

- [1. Configuración](#1-configuración) · [Google y Facebook](#1b-login-con-google-y-facebook-opcional)
- [2. Arranque](#2-arranque) · [3. Despliegue](#3-despliegue-web-y-api-juntas)
- [Decisiones de arquitectura](#decisiones-de-arquitectura) · [Estructura de un módulo](#estructura-de-un-módulo)
- [La saga de compra](#la-saga-de-compra) · [Cómo se hablan los módulos](#cómo-se-hablan-los-módulos)
- [Roles y alta de colaboradores](#roles-y-alta-de-colaboradores) · [Row Level Security](#row-level-security)
- [IA aplicada](#ia-aplicada) · [Frontend](#frontend)
- [OWASP Top 10](#owasp-top-10-2021) · [DDoS](#defensa-frente-a-abuso-ddos) · [Métricas](#métricas-de-seguridad)
- [Pruebas](#pruebas) · [Pendiente](#pendiente)

---

## 1. Configuración

Toda la configuración sensible vive en **un único `.env` en la raíz**, que está en
`.gitignore` y nunca se sube. La plantilla versionada es `.env.example`.

```bash
cp .env.example .env        # Git Bash
Copy-Item .env.example .env # PowerShell
```

El backend lo lee solo al arrancar:

```properties
spring.config.import=optional:file:../.env[.properties],optional:file:./.env[.properties]
```

**Las variables de entorno del sistema tienen prioridad sobre el archivo.** Eso es lo que
permite usar `.env` en local y secretos inyectados de verdad en producción, sin cambiar nada
del código.

### Qué hay que rellenar

| Variable | Obligatoria | Nota |
|---|---|---|
| `DB_URL` · `DB_USER` · `DB_PASSWORD` | **Sí** | Postgres local; la plantilla ya trae los valores de Docker. Cada módulo crea su propio esquema |
| `DB_MIGRACION_USER` · `DB_MIGRACION_PASSWORD` | **Sí** | El rol dueño, solo para Flyway. La aplicación entra con `DB_USER`, que no es superusuario, para que RLS se aplique |
| `JWT_SECRET` | **Sí** | Genera uno con `openssl rand -base64 48`; mínimo 32 bytes |
| `ADMIN_PASSWORD` | No | Vacío = no se crea administrador inicial |
| `GOOGLE_CLIENT_ID` · `GOOGLE_CLIENT_SECRET` | No | Vacío = sin botón de Google |
| `FACEBOOK_CLIENT_ID` · `FACEBOOK_CLIENT_SECRET` | No | Vacío = sin botón de Facebook |
| `MP_ACCESS_TOKEN` | No | Vacío = el checkout responde 503 |
| `MP_WEBHOOK_SECRET` | No | Ya generado. Pégalo también en el panel de MercadoPago |
| `GROQ_API_KEY` · `GROQ_MODEL` | No | Vacío = las funciones de IA usan su versión algorítmica. Ver [IA aplicada](#ia-aplicada) |
| `PAGOEFECTIVO_*` | No | Reservadas; la integración aún no está implementada |

### Comprobación previa

Compose lleva un servicio `verificador` que revisa el `.env` **antes de levantar nada**. El
resto depende de él con `service_completed_successfully`, así que si algo falta la pila no
arranca a medias:

```bash
docker compose run --rm verificador     # comprobar sin levantar nada
```

```
  Obligatorias
    [OK] DB_URL               configurada
    [X]  JWT_SECRET           solo 5 bytes, hacen falta 32

  Opcionales
    [ ]  ADMIN_PASSWORD       Administrador inicial (desactivado)
    [ ]  MP_ACCESS_TOKEN      Cobros con MercadoPago (desactivado)

  Faltan 1 valores obligatorios. Edita el .env de la raiz.
```

Existe porque Compose por sí solo únicamente falla con `JWT_SECRET`: las opcionales vacías
pasan en silencio y levantarías la pila sin administrador, sin login social y con el checkout
devolviendo 503, sin saber por qué.

Además, cada servicio valida su propia configuración al arrancar y se detiene con un mensaje
que dice qué variable falta, en vez de fallar cincuenta líneas más abajo con un error de
Hibernate.

### Generar secretos propios

```bash
node -e "console.log(require('crypto').randomBytes(48).toString('base64'))"   # JWT_SECRET
openssl rand -base64 48                                                        # alternativa
```

## 1b. Login con Google y Facebook (opcional)

Las credenciales van en el mismo `.env` (`GOOGLE_CLIENT_ID`, `FACEBOOK_CLIENT_ID`…).

No se declaran como propiedades `spring.security.oauth2.client.registration.*` porque Spring
valida esas propiedades al arrancar y **un `client-id` vacío tumba el servicio**. En su lugar,
`ProveedoresOAuthConfig` registra en tiempo de arranque solo los proveedores que tengan
credenciales; el resto simplemente no existe, y el frontend consulta
`GET /api/auth/proveedores` para saber qué botones pintar.

**URLs de callback a registrar:**

| Proveedor | Dónde | URI exacta |
|---|---|---|
| Google | [console.cloud.google.com](https://console.cloud.google.com/apis/credentials) → Authorized redirect URIs | `http://localhost:8080/login/oauth2/code/google` |
| Facebook | [developers.facebook.com](https://developers.facebook.com/apps) → Valid OAuth Redirect URIs | `http://localhost:8080/login/oauth2/code/facebook` |

### Cómo funciona el flujo

```
Angular  ──"Continuar con Google"──►  :8080/oauth2/authorization/google
                                              │
                                              ▼
                                        Google / Facebook
                                              │
                                              ▼
                                :8080/login/oauth2/code/google
                                              │
                                              ▼
                              OAuth2SuccessHandler: crea o busca la cuenta,
                                    firma el JWT y redirige a
                          :4200/oauth/callback#token=…&refresh=…
```

El token viaja en el **fragmento** (`#`), no en la query, para que no acabe en los logs del
servidor ni en la cabecera `Referer`. Angular lo consume, lo guarda y limpia la URL.

**El flujo social tiene su propia cadena de seguridad** por este motivo: el flujo de código
de autorización necesita sesión para conservar el `state` entre la ida y la vuelta, mientras
que el resto de la API es stateless. La sesión dura solo el handshake; a partir del JWT todo
vuelve a ser stateless.

## 2. Arranque

### Con Docker (recomendado)

```bash
docker compose up --build
```

Levanta Postgres, el backend y el frontend en nginx, respetando el orden de arranque
mediante *healthchecks*.

**La base es siempre la de tu máquina.** Dentro de Compose se ignora el `DB_URL` del `.env`, así
que levantar la pila no puede migrar ni tocar una base remota por descuido; para apuntar a otra hay
que pedirlo con `DB_URL_DOCKER`. Los datos viven en el volumen `smartzone_datos-postgres` y
sobreviven a `docker compose down` (no a `down -v`).

Las contraseñas del `.env` solo se aplican al crear el volumen. Si las cambias después, hay que
cambiarlas también en Postgres.

### Sin Docker (para desarrollar)

La base en Docker y dos terminales; no hace falta exportar nada, el backend lee el `.env`:

```bash
docker compose up -d postgres   # localhost:5433
cd backend   && ./mvnw spring-boot:run     # 8080
cd frontend  && pnpm start                  # 4200
```

Abre `http://localhost:4200`. El proxy de Angular manda `/api/**` al backend. Flyway crea los tres
esquemas en el primer arranque.

### El catálogo de demostración

Las migraciones siembran productos sin foto. Para tener la tienda con fotos reales en todas las
categorías, con el backend en marcha (Node 22 o superior):

```bash
node datos/catalogo/cargar.mjs --limpiar
```

Entra por la API con `ADMIN_EMAIL` y `ADMIN_PASSWORD` del `.env`, borra los productos sin foto y crea
los 56 de `datos/catalogo/productos.json`. Se puede repetir: los que ya existen no se tocan. Tarda
unos veinte minutos porque respeta el cupo de subida de fotos (30 cada 10 minutos).

Las fotos son de Wikimedia Commons con licencia libre. Autores y licencias están en
`datos/catalogo/CREDITOS.md`; si la tienda se publica, hay que mostrar esos créditos.

## 3. Despliegue: web y API juntas

```bash
cd frontend && pnpm run build
mkdir -p ../backend/src/main/resources/static
cp -r dist/frontend/browser/* ../backend/src/main/resources/static/
cd ../backend && ./mvnw package
java -jar target/smartzone-0.0.1-SNAPSHOT.jar
```

El backend sirve el bundle en `/` con *fallback* a `index.html` para las rutas del router. Para la app
móvil basta con desplegar el backend.

---

## Decisiones de arquitectura

**Paquete por funcionalidad, no por capa.** El monolito agrupaba `Model/`, `Repository/`,
`Service/`, `Controller/` — justo lo que hizo invisible dónde estaban las fronteras del
dominio. Ahora cada módulo agrupa por concepto (`producto/`, `carrito/`, `pedido/`) con sus
capas dentro, y un único `shared/` para seguridad, errores y configuración.

### De microservicios a monolito

**Por qué.** Los cuatro servicios compartían base, despliegue y equipo: pagaban el coste de estar
separados (llamadas HTTP, reintentos, tokens entre servicios, diecisiete clases copiadas cuatro veces,
cuatro JVM) sin aprovechar lo que eso compra, que es desplegar y escalar por separado.

**Qué se conserva.** Las fronteras. Cada módulo sigue siendo dueño de su esquema, sus entidades y sus
migraciones, y nadie hace un `JOIN` al esquema de otro.

**Un esquema por módulo, tres historiales de Flyway.** Cada módulo numera sus migraciones por su cuenta
en `db/migration/<modulo>/`, y `MigracionesConfig` lanza los tres. Juntarlas en una sola numeración
habría obligado a reescribir historiales en bases que ya existen. Cada entidad declara su esquema en
`@Table(schema = …)`; no hay `default_schema`, para que olvidarlo dé error y no una tabla en el sitio
equivocado.

**Las reservas de stock no tienen endpoint.** `/api/inventario/**` solo existía para que `compras`
llamara a `catalogo` por HTTP. Ahora es una llamada a un método, así que la ruta desapareció: un cliente
no puede mover el stock sin comprar. El personal y los colaboradores lo ajustan por su propia ruta, con
motivo e historial; ver [Inventario](#inventario).

**Comentarios cortos en el código, el porqué aquí.** En el código quedan una o dos líneas que
dicen *qué* hace algo; el razonamiento largo —por qué se eligió una opción, qué fallo del
monolito cierra, qué pasaría sin ello— vive en este documento. Así el código se lee rápido y
la explicación no queda desperdigada en cincuenta archivos.

### Estructura de un módulo

Los tres comparten el mismo esqueleto, para que moverse entre ellos no requiera aprender nada nuevo:

```
com.backend/
├── <modulo>/<concepto>/     catalogo/producto/, compras/carrito/, usuarios/usuario/…
│   ├── XController.java     entrada HTTP, @PreAuthorize, validación
│   ├── XService.java        reglas de negocio y transacciones
│   ├── XRepository.java     acceso a datos (solo lo usa el Service)
│   ├── X.java               entidad JPA
│   └── dto/XDtos.java       records de entrada y salida
├── web/                     el bundle de Angular y su política de caché
└── shared/                  lo transversal, una sola vez
    ├── security/            SecurityConfig, RespuestasSeguridad, JWT
    ├── seguridad/           LimitadorPeticiones, RateLimitFilter, cabeceras, RLS
    ├── metricas/            Metricas (catálogo de nombres), MetricasSeguridad
    ├── validacion/          Limites (topes de entrada)
    ├── error/               GlobalExceptionHandler y excepciones propias
    └── config/              beans transversales
```

Tres reglas que el monolito rompía:

1. **La entidad nunca sale del `Service`.** Al controlador solo van DTOs (`record`).
2. **El `Repository` solo se inyecta en el `Service`.** El `CarritoController` del monolito
   inyectaba `MetodoPagoRepository` directo y creaba métodos de pago desde el controlador.
3. **Nada de `System.out.println`.** SLF4J y un `@RestControllerAdvice` común.

### La saga de compra

El checkout toca dos módulos y una pasarela externa, repartido en **dos peticiones HTTP**
separadas por el tiempo que el usuario tarde en pagar. Ninguna transacción de base de datos
cubre eso, así que el estado se persiste paso a paso en `saga_checkout` y cada paso tiene su
compensación.

```
Fase 1 — POST /api/pagos/preferencia
  1. RESERVAR_STOCK      catálogo aparta el stock con caducidad  → compensa: liberar
  2. CREAR_PEDIDO        pedido en PENDIENTE (local)             → compensa: cancelar
  3. CREAR_PREFERENCIA   MercadoPago, importe calculado aquí     → sin efecto que deshacer

        ··· el usuario paga en MercadoPago ···

Fase 2 — POST /api/pagos/confirmar
  4. VERIFICAR_PAGO      estado + importe contra la pasarela
  5. CONFIRMAR_STOCK     la reserva pasa a definitiva
  6. PEDIDO → PAGADO
  7. CREAR_ENVIO
  8. VACIAR_CARRITO
```

**No todos los medios de pago tienen fase 2.** «Contra entrega» no va a ninguna pasarela: el
dinero llega con el repartidor, así que no hay nada que verificar después y los pasos 5 a 8 se
dan en la misma petición. El pedido queda en `CONFIRMADO` —en firme y sin cobrar— y la
respuesta trae `requierePasarela: false` en lugar de una URL de checkout.

El importe que se cobra es **subtotal + envío**, y sale del mismo cálculo que alimenta la
pantalla del carrito (`TarifaEnvio`). Estuvieron separados, y entonces el carrito enseñaba un
total con envío que la pasarela no cobraba.

El carrito se lee **una sola vez** por checkout y de esa lectura salen las líneas del pedido,
el importe que se cobra y el desglose que verá el comprador. Se construía dos veces —una para
el total y otra dentro de `crearDesdeCarrito`— lo que además de una segunda consulta al catálogo
eran dos fotos distintas de los precios.

`pedido` guarda `subtotal`, `costo_envio` y `total`, con un CHECK que exige que el primero más
el segundo den el tercero. Mientras el envío no se cobraba, subtotal y total coincidían y nadie
notó que faltaba el desglose; en cuanto se cobró, el detalle de una compra enseñaba líneas por
S/ 200 y un total de S/ 215 sin explicar la diferencia. Se guarda en vez de deducirse restando
porque restar convierte cualquier descuadre futuro en un costo de envío inventado y silencioso.

**El número de pedido** que ve el comprador es `SZ-000042`, no el id de la tabla. Lo compone
`PedidoResponse` para que el número de la pantalla, el del panel y el que se diga por teléfono
sean el mismo; `id` sigue siendo la clave de la API.

**Un pago `pending` o `in_process` no es un pago fallido.** Un efectivo nace `pending` y una
tarjeta en revisión pasa por `in_process`: los dos pueden acabar aprobados, así que la compra
se queda esperando en vez de compensarse. Cancelarla dejaría el cobro sin pedido al que
asociarlo, y con la saga en un estado final ya no habría nada que cerrar cuando llegase el
aviso de aprobación.

**Por qué reserva en vez de descontar al final**: descontar al confirmar permite vender dos
veces la última unidad mientras el usuario paga; descontar al empezar la bloquea para siempre
si abandona. La reserva con caducidad resuelve ambos.

**Tres redes de seguridad, por orden:**

1. `SagaBarrendero` compensa las sagas que llevan >25 min esperando pago (cada 2 min).
2. Si la compensación falla, se reintenta (cada 5 min, hasta 5 veces).
3. Si aun así falla, el catálogo libera la reserva por caducidad a los 20 min (`ExpiracionReservas`),
   y la saga queda en `FALLIDA` para revisión manual.

Esa tercera red **no funcionaba**: el barrido corría sin contexto de sistema, Row Level Security le
escondía el producto, y la reserva quedaba `EXPIRADA` con las unidades perdidas para siempre. Y si la
pasarela fallaba al crear el pago, la compensación chocaba consigo misma: el comprador leía un 409 y el
stock se quedaba reservado. `CompraConRlsIT` cubre las dos cosas con un rol de base sin privilegios,
que es donde se veían.

**Un pago que llega tarde no pierde la venta si quedan unidades.** Un efectivo puede aprobarse horas
después, con la reserva ya caducada. Al confirmar se vuelven a apartar las unidades; solo si ya no
quedan se rechaza.

La compensación **y la conciliación** corren en `REQUIRES_NEW`, y se invocan a través del
proxy de Spring: si la saga principal hace rollback, lo que ellas escribieron debe persistir
igualmente. Una llamada directa se salta el proxy y con él la anotación — y entonces
conciliar una compra ya pagada se deshacía con la excepción que se lanza justo después,
dejando al comprador sin la compra y sin poder reintentarla.

**Estados de la saga** (`saga_checkout.estado`):

| Estado | Significado |
|---|---|
| `INICIADA` | Se creó el registro; aún no reservó stock |
| `ESPERANDO_PAGO` | Todo listo, el usuario está en MercadoPago |
| `COMPLETADA` | Pago verificado, pedido pagado, envío creado |
| `COMPENSANDO` | Algo falló; se están deshaciendo los pasos |
| `COMPENSADA` | Todo deshecho correctamente |
| `FALLIDA` | La compensación no pudo completarse → **revisión manual** |

**Idempotencia**: `confirmar` con un `payment_id` ya procesado devuelve el pedido existente en
vez de crear otro; las reservas son idempotentes por `referencia` (índice único sobre
`referencia + producto_id`). Recargar la página de retorno no duplica nada.

**Máquina de estados del pedido.** Las transiciones se validan en el backend y se replican en
`pedido.model.ts` del frontend, para no ofrecer botones que acabarían en un 409:

```
              ┌──► PAGADO ─────┐                              (checkout con pasarela)
PENDIENTE ────┤                ├──► EN_TRANSITO ──► ENTREGADO
              └──► CONFIRMADO ─┘                              (contra entrega, sin cobrar)
    │              │                   │
    └──────────────┴───────────────────┴──────────────────► CANCELADO
```

`CONFIRMADO` es el pedido contra entrega: existe, el stock ya salió y hay que llevarlo, pero
el dinero no ha entrado. Por eso sale en «Mis compras» —es un pedido de verdad— y en cambio no
da derecho a valorar el producto hasta que se cobre. Son dos conjuntos distintos en
`EstadoPedido`: `EN_MIS_COMPRAS` y `COMPRADOS`.

**Lo que hay que enviar son `PAGADO` y `CONFIRMADO`**, y eso vive en `LISTOS_PARA_ENVIAR`. El
panel de envíos filtraba su pestaña «Por enviar» por `PENDIENTE`, que es justo lo contrario: un
checkout que nadie pagó. Los pedidos pagados no salían en ninguna pestaña y la lista de reparto
se llenaba de compras sin pagar, con un botón que ofrecía marcarlas como pagadas desde el panel
de reparto.

`ENTREGADO` y `CANCELADO` son finales. Una prueba contrasta `siguienteEstado()` con
`puedePasarA()` para que ambas definiciones no se desincronicen — así se detectó que el panel
de envíos ofrecía `PENDIENTE → EN_TRANSITO`, transición que el backend rechaza.

**Idempotencia**: `confirmar` con un `payment_id` ya procesado devuelve el pedido existente en
vez de crear otro; las reservas son idempotentes por `referencia`. Recargar la página de
retorno no duplica nada.

### Cómo se hablan los módulos

La dependencia va en un solo sentido: **`compras` conoce `catalogo`; `catalogo` no conoce `compras`.**

| Quién pregunta | Por dónde | Para qué |
|---|---|---|
| `compras` → `catalogo` | `CatalogoInterno` | precios, y reservar, confirmar, liberar o anular stock |
| `catalogo` → `compras` | la interfaz `ComprasDelCliente`, que define `catalogo` e implementa `compras` | ¿compró este producto? y sus pedidos, para el chat |

**Apartar y devolver stock va como sistema y en su propia transacción.** Como sistema, porque quien lo
provoca es un cliente comprando y la política de `producto` solo deja editar al dueño o al personal. En
la suya, porque la identidad de RLS se fija al coger la conexión —dentro de la transacción del checkout
no tendría efecto— y porque la reserva tiene que sobrevivir mientras el comprador paga fuera. Por eso se
sigue necesitando la saga: ninguna transacción cubre una pasarela externa y a alguien que puede no volver.

**Confirmar y cancelar, en cambio, van en la transacción de quien llama.** El stock, el pedido y el envío
se confirman juntos, y un pedido se cancela devolviendo sus unidades o no se cancela.

Las únicas salidas por HTTP que quedan son MercadoPago y el proveedor de IA (ver
[IA aplicada](#ia-aplicada)), cada una con sus timeouts. `X-Correlation-Id` identifica cada petición en
los logs.

### Inventario

`producto.stock` es lo que se puede vender ahora mismo; lo que se está pagando ya está descontado. Lo
cambia un solo sitio, `RegistroStock`, que además lo anota en `movimiento_stock`: qué cambió, cuánto, por
qué, quién y cuánto quedó. **La suma del historial de un producto es su stock**, y con eso se comprueba
que cuadra:

```sql
SELECT p.id, p.stock, SUM(m.cantidad) FROM catalogo.producto p
LEFT JOIN catalogo.movimiento_stock m ON m.producto_id = p.id
GROUP BY p.id HAVING p.stock <> COALESCE(SUM(m.cantidad), 0);   -- cero filas
```

El historial se añade y no se reescribe: no hay política RLS de `UPDATE` ni de `DELETE`, así que ni un
administrador lo cambia desde la aplicación.

| Ruta | Quién | Para qué |
|---|---|---|
| `GET /api/productos/inventario`, `…/inventario/resumen` | `PRODUCTOS_GESTIONAR` | Stock, apartado y qué falta reponer |
| `POST /api/productos/{id}/ajustes` | `PRODUCTOS_GESTIONAR` | Entran o salen unidades, con motivo obligatorio |
| `PUT /api/productos/{id}/stock-minimo` | `PRODUCTOS_GESTIONAR` | Con cuántas unidades avisar |
| `GET /api/productos/{id}/movimientos` | `PRODUCTOS_GESTIONAR` | El historial |
| `POST` y `GET /api/productos/mios/{id}/…` | `PRODUCTOS_PROPIOS` | Lo mismo para el colaborador, solo lo suyo y sin volver a revisión |

- **Editar un producto no toca su stock.** El formulario llevaba el número de cuando se abrió, y guardar
  borraba las ventas hechas mientras tanto. Por eso el ajuste manda cuánto entra o sale, no cuánto queda.
- **Cancelar un pedido devuelve sus unidades**, también si ya iba en camino. Si vuelven dañadas, se
  retiran con un ajuste.
- **Un producto con ventas no se borra**: se deja su stock en 0.
- **Orden de bloqueo:** primero la reserva y luego los productos, de menor a mayor id. Con el orden del
  carrito, dos compradores con los mismos productos al revés se bloqueaban el uno al otro.

`InventarioIT` y `GestionInventarioIT` prueban todo esto con RLS activo, incluidas las carreras: veinte
compradores por diez unidades, o confirmar y caducar a la vez.

### Las 5 FK que cruzaban módulos

| Antes (`@ManyToOne`) | Ahora |
|---|---|
| `carrito.usuario_id` → Usuario | `Long usuarioId` |
| `carrito_item.producto_id` → Producto | `Long productoId` |
| `pedido.usuario_id` → Usuario | `Long usuarioId` |
| `detalle_pedido.producto_id` → Producto | `Long productoId` + copia de nombre/imagen/precio |
| `envios.pedido_id` → Pedido | **se mantiene** (misma BD) |

`detalle_pedido` guarda una copia de los datos del producto, así un pedido antiguo no cambia
si luego se edita o borra el producto en catálogo. Y como carrito, pedido y detalle viven en
el mismo esquema, **crear un pedido sigue siendo una transacción local ACID**.

La consulta de envíos por usuario, que en el monolito era un join de tres niveles
(`e.pedido.usuario.id`), ahora se resuelve dentro de `compras`.

---

## Roles y alta de colaboradores

Cuatro roles. Los tres primeros venían del monolito; **COLABORADOR** es nuevo y existe para que
gente de fuera pueda vender en la tienda sin ser personal de la casa.

| Rol | Quién | Qué puede |
|---|---|---|
| `CLIENTE` | cualquiera que se registra | comprar, valorar, solicitar ser colaborador |
| `COLABORADOR` | vendedor externo aprobado | publicar productos, que pasan por moderación |
| `EMPLEADO` | personal | atender pedidos, envíos y valoraciones |
| `ADMINISTRADOR` | dirección | todo, incluido resolver solicitudes |

**Los roles son datos, no un enum de la base.** La tabla `rol` (con `rol_permiso`) permite
crearlos y asignarles permisos desde el panel. El claim `rol` del JWT sigue siendo un string, así
que los demás módulos no cambian de contrato.

> COLABORADOR lleva **`PRODUCTOS_PROPIOS`**, no `PRODUCTOS_GESTIONAR`: aquel da el catálogo
> **entero, incluidos los productos ajenos**.
>
> Y un detalle de la siembra: `crearSiFalta` respeta los roles existentes, así que **un permiso
> nuevo nunca llega a un rol ya creado**. En una base con datos hay que asignarlo desde el panel.

### Hacerse colaborador: hay que demostrar quién eres

No basta con pedirlo. El solicitante manda sus datos **y fotos de su documento**, y un
administrador los compara antes de aprobar.

```
1. POST /adjuntos?tipo=…      sube anverso, reverso (y ficha RUC si es empresa)
2. POST /solicitudes          datos de identidad, domicilio y negocio
3. el admin revisa la bandeja, con las fotos al lado de los datos
4. POST /{id}/aprobar         cambia el rol en la misma transacción
5. el usuario refresca su token y ya lleva rol=COLABORADOR
```

Dos tipos de solicitante, y de eso cuelga todo lo demás:

| | **NATURAL** (persona) | **JURIDICA** (empresa) |
|---|---|---|
| Documento | DNI (8) o carné de extranjería | RUC (11, empieza por 10 o 20) |
| Exige | fecha de nacimiento, 18+ | representante legal |
| Archivos | anverso + reverso | anverso + reverso + ficha RUC |

Contrato completo en [docs/contrato-colaboradores.md](docs/contrato-colaboradores.md). Las
pantallas están en `/vender` (solicitar), `/vender/mi-tienda` (su página), `/vender/mis-productos` (publicar),
`/admin/solicitudes` (revisar identidad) y `/admin/moderacion-productos` (revisar productos).

### Y una vez aprobado: publicar con moderación

El colaborador no publica directo en la tienda. Sus productos **nacen `PENDIENTE`** y no se ven
hasta que alguien del personal los aprueba:

```
POST   /api/productos/mios              publica → queda PENDIENTE
GET    /api/productos/mios              lo suyo, aprobado o no (ve sus rechazados)
PUT    /api/productos/mios/{id}         editar → vuelve a PENDIENTE
GET    /api/productos/moderacion        la cola, para el personal
POST   /api/productos/moderacion/{id}/aprobar
POST   /api/productos/moderacion/{id}/rechazar   con motivo obligatorio
```

**Editar devuelve el producto a la cola, y eso es lo que hace útil la moderación.** Si al editar
conservara el visto bueno, bastaría con publicar algo inocuo, esperar la aprobación y cambiarlo
después por otra cosa.

`producto.propietario_id` nulo significa «de la tienda», que es lo que son todos los que ya
existían. Lo de la tienda no pasa por revisión: no tendría sentido que el administrador se
aprobara a sí mismo, y un CHECK lo impide.

Van en controladores propios (`ProductoColaboradorController`, `ProductoModeracionController`) y no
dentro del CRUD del catálogo, por el mismo motivo que la moderación de valoraciones: son tareas
distintas con permisos distintos, y mezclarlas obligaría a preguntar «¿quién eres?» en cada
método.

### Cada vendedor, su tienda; la madre las supervisa

SmartZone es la tienda madre. Cada vendedor aprobado tiene la suya, con página propia en
`/tienda/<slug>`, y todas salen en `/tiendas`. El código está en `catalogo/afiliada`; no confundir
con `catalogo/tienda`, que son los datos de la madre.

| Ruta | Quién | Qué hace |
|---|---|---|
| `GET /api/tiendas` | público | Directorio: las activas con algo a la venta |
| `GET /api/tiendas/{slug}` y `/productos` | público | La página de una tienda, por páginas y con orden |
| `GET /api/productos/{id}/tienda` | público | «Vendido por». 204 si es de la madre |
| `GET`, `PUT /api/tiendas/mia` | `PRODUCTOS_PROPIOS` | Su dueño la crea y la edita. El dueño sale del token |
| `GET /api/tiendas/admin` | `USUARIOS_GESTIONAR` o `PRODUCTOS_GESTIONAR` | Todas, con lo que venden y lo que falta revisar |
| `POST /api/tiendas/admin/{id}/suspender` y `/reactivar` | `USUARIOS_GESTIONAR` | Retirar una tienda, con motivo, o devolverla |

- **Se abre sola** al aprobar la solicitud, con el nombre comercial que puso el vendedor. Si ese
  nombre ya está cogido, no se frena la aprobación: lo elige al entrar.
- **Sin tienda activa no se publica** ni se edita. El stock sí se puede ajustar.
- **Suspender** pasa sus productos de `APROBADO` a `SUSPENDIDO`: salen del catálogo, de la búsqueda y
  de los carritos a la vez, porque todo, RLS incluido, enseña solo lo aprobado. Reactivar devuelve
  justo esos; lo pendiente y lo rechazado no se toca.
- El nombre es único y no puede ser el de la madre. El enlace no cambia aunque cambie el nombre.

### Un pedido, varias tiendas

El cliente paga una vez. Por dentro, el pedido se divide en **partes** (`compras.pedido_tienda`), una
por tienda, y de cada parte cuelgan sus productos y su envío. La parte guarda el nombre y el costo del
envío de ese momento: si la tienda los cambia después, el pedido no.

| Ruta | Quién | Qué hace |
|---|---|---|
| `GET /api/envios/ventas` | `PRODUCTOS_PROPIOS` | Lo que el vendedor del token tiene que enviar |
| `PATCH /api/envios/ventas/{id}/estado` | `PRODUCTOS_PROPIOS` | En camino o entregado, solo lo suyo |
| `PATCH /api/envios/{id}/estado` | `ENVIOS_GESTIONAR` o `PEDIDOS_GESTIONAR` | Lo mismo para cualquier tienda, y cancelar |

- **Cada tienda cobra su envío**, según lo que se le compra a ella. El vendedor pone el costo y desde
  cuánto es gratis en `/vender/mi-tienda`; si no lo pone, vale la tarifa de SmartZone.
- **El pedido sigue a sus envíos**: en camino cuando sale el primero, entregado cuando llega el último.
  Lo cancelado no cuenta, salvo que se cancele todo. Cambiar el pedido entero mueve todos sus envíos.
- **Solo la madre cancela**, porque es quien devuelve el dinero. Cancelar un envío devuelve su stock y
  no toca el resto. Con una parte entregada ya no se cancela el pedido entero. El reembolso se hace a
  mano en MercadoPago.
- **Un vendedor no ve el pedido**, ni lo que se compró en otras tiendas: RLS le enseña solo su parte,
  sus productos y su envío, y solo para leer. Los cambios pasan por `SeguimientoEnvios`, que comprueba
  que el envío es suyo y bloquea el pedido para que dos entregas a la vez no se pisen.

**Lo que falta**: la comisión por venta y el pago a cada tienda.

### Los archivos de identidad

Es el dato más sensible del sistema, así que se trata aparte del resto:

- **El tipo se decide leyendo los primeros bytes**, no por la extensión ni por el
  `Content-Type`: los dos los elige quien sube. Solo JPG, PNG y PDF. Un SVG se rechaza aunque sea
  una imagen, porque puede llevar scripts dentro.
- **El nombre original nunca construye la ruta.** Se guarda aparte, solo para enseñarlo; la ruta
  se genera (`2026/08/<uuid>.jpg`). Así un archivo llamado `../../application.properties` deja de
  ser un problema.
- **No se sirven como estáticos.** Salen por un endpoint que comprueba quién pregunta; a un
  tercero le responde 404 y no 403, porque un 403 confirmaría que ese id existe.
- **Se borran solos**: a los 7 días los subidos y nunca enviados, a los 90 los de solicitudes ya
  resueltas. Se van los bytes, no la ficha: hay que poder demostrar que la verificación se hizo.
- **Subir el mismo tipo otra vez sustituye, no acumula.** Un índice único parcial lo garantiza:
  un archivo por tipo y usuario mientras no esté enviado. Sin eso, con el cupo general (300
  peticiones por minuto × 5 MB) una cuenta podía dejar 1,5 GB por minuto y llenar el disco, porque
  los huérfanos tardan una semana en purgarse. Encima lleva su propio cupo: 30 subidas cada 10
  minutos.
- Viven en un volumen (`documentos-identidad`), no en la base: meter fotos en columnas `bytea`
  hincha cada copia de seguridad y las arrastra a cualquier volcado que alguien haga para depurar.

### Cuánto se tarda en llegar

Quien prepara un envío ve a qué distancia queda el destino desde la tienda y una estimación de
tiempo. Sirve para agrupar repartos por zona y decidir qué sale antes.

La ubicación la comparte el comprador **si quiere**, con un botón en el carrito. Se pide con un
botón y no al cargar la página a propósito: un permiso de ubicación que salta solo se deniega casi
siempre, y una vez denegado el navegador no vuelve a preguntar. Sin ubicación se compra igual; lo
único que se pierde es el cálculo.

Además del botón se puede **pegar el enlace de Google Maps**, que es la vía que de verdad usa la
gente: se busca el sitio en Maps, se comparte y se pega. Salva a quien deniega el permiso y a quien
compra desde un ordenador, donde la posición del navegador suele estar muy equivocada. Se aceptan
los cuatro formatos en los que Maps reparte las coordenadas, con prioridad al del sitio (`!3d!4d`)
sobre el del centro del mapa (`@lat,lng`), que puede estar desplazado si el usuario movió el mapa
antes de copiar.

El punto **se ve** en un mapa, tanto al pagar como en la solicitud para vender —ahí lo mira quien
revisa, en solo lectura— porque una dirección escrita no se puede comprobar sin salir de la
pantalla.

> **El mapa se monta con las teselas de OpenStreetMap**, no con un iframe ni con la API de
> JavaScript de Google: la CSP declara `frame-src 'none'` y `script-src 'self'`, y está bien que
> sea así. Tampoco se usa un servicio de mapas estáticos: el de OpenStreetMap
> (`staticmap.openstreetmap.de`) dejó de existir y lo único que quedaba era el icono de imagen
> rota. Las teselas son la base de todo mapa web, no necesitan clave de API y `img-src` ya las
> permite.

> **Es una estimación, no una ruta.** Se calcula la distancia en línea recta (semiverseno), se
> multiplica por 1,3 para aproximar el recorrido por calle y se divide entre 18 km/h de media
> urbana. **No conoce calles, ni sentidos únicos, ni tráfico.**
>
> Por eso la respuesta trae `distanciaEsEstimada` y la interfaz escribe «aprox.». Enseñar
> «37 min» a secas se leería como un dato exacto, y quien organiza el reparto tomaría decisiones
> con una precisión que el número no tiene.

Se hace en local y no llamando a un servicio de rutas porque no depende de nadie, no cuesta
dinero, no añade una clave que rotar y no deja de funcionar cuando el proveedor se cae. El punto
de salida se configura con `TIENDA_LATITUD` y `TIENDA_LONGITUD`.

### Avisos por correo

Cuando se resuelve una solicitud para vender, al solicitante le llega un correo: si se aprobó, con
el enlace para publicar; si se rechazó, **con el motivo**, que es lo único que le dice qué
corregir.

Dos cosas que lo hacen seguro de tener:

- **Un fallo al enviar no deshace nada.** Si el servidor de correo no responde, la aprobación ya
  está hecha y sigue en pie. Sería absurdo negarle el rol a alguien porque no salió un correo.
- **Se envía después de confirmar la transacción**, no dentro. Si se enviara sin esperar, un fallo
  posterior desharía la aprobación en la base pero el correo ya estaría en el buzón: se le habría
  dicho que puede vender cuando no es verdad, y un correo no se puede deshacer.

Es **opcional**: sin `MAIL_USERNAME` configurado el servicio arranca igual y los avisos se
escriben en el log, que además permite revisar el texto sin mandar nada a nadie.

### Recuperar la contraseña

Dos pasos: `POST /api/auth/recuperar {email}` manda un **código de 6 dígitos** por correo y
`POST /api/auth/restablecer {email, codigo, nuevaClave}` lo canjea. Código y no enlace porque la
app móvil no tiene a dónde llevar un enlace web.

- **No dice qué correos tienen cuenta.** `recuperar` responde 202 siempre, y el camino sin cuenta
  calcula un BCrypt de relleno: sin él respondía en 10 ms frente a 300 y el cronómetro decía lo que
  el 202 callaba. El correo sale en otro hilo, después de confirmar, por lo mismo.
- **Fuerza bruta.** El código se guarda con BCrypt, caduca en 15 minutos, admite 5 intentos y solo
  vale el último pedido. Pedir códigos tiene cupo por IP (5/hora) y por correo (3/hora, contra quien
  quiera llenar un buzón desde muchas IP); probarlos, 10 cada 15 minutos por IP y otros 10 por
  correo. El intento fallido **se guarda aunque la respuesta sea un 400**: el servicio devuelve
  `false` en vez de lanzar, porque una excepción desharía el contador.
- **Los intentos en paralelo no se pisan.** El código se lee con `SELECT … FOR UPDATE`: sin el
  bloqueo, ocho intentos soltados a la vez se contaban como uno (`RecuperacionClaveIT` lo comprueba).
- **El código no va al log.** Solo viaja en el cuerpo del correo; ni en el asunto, que se registra
  en cada envío.
- **Corta todas las sesiones** (`tokens_validos_desde`): quien recupera la clave suele creer que otro
  la tiene.
- Una cuenta de Google o Facebook recibe un aviso de con qué entrar, no un código.

Sin SMTP, el correo del código **no** se escribe en el log; para verlo en desarrollo,
`CORREO_SECRETOS_EN_LOG=true`. Nunca en producción: quien leyera los logs podría cambiar la
contraseña de cualquiera.

> Para Gmail hace falta una **contraseña de aplicación** (16 caracteres), no la de la cuenta:
> verificación en dos pasos activada → [myaccount.google.com/apppasswords](https://myaccount.google.com/apppasswords)
> → generar una para «Correo». La contraseña normal la rechaza Google desde 2022.

## IA aplicada

La rama `mobile` trajo un chatbot con **Groq**, hecho sobre el monolito. Aquí esa idea se lleva
a **todo el negocio**, no solo al chat: la IA interviene donde hay texto que
leer o escribir y una persona que se ahorra trabajo con ello. Se mantiene Groq como proveedor
—el que eligió el equipo— detrás de la API de chat de OpenAI, así que cambiar a OpenAI, Together o
un Ollama local es cambiar `GROQ_API_URL` y `GROQ_MODEL`, no código.

| Dónde | Para quién | Qué hace la IA | Sin IA |
|---|---|---|---|
| Chat de la tienda (`catalogo`) | cliente | Entiende la pregunta **con la conversación previa** («¿y en 16 GB?»), **busca en el catálogo real** y responde recomendando productos de esa búsqueda | Reglas por palabras clave, como antes |
| Chat: «¿dónde está mi pedido?» | cliente con sesión | Consulta sus pedidos en `compras` **con su propio token** y los explica | Reglas |
| Ficha: «Pregúntale a este producto» | cliente | Responde con la ficha, las características y las reseñas; si no consta, lo dice | No aparece |
| `/comparar` | cliente | Explica las diferencias de 2–3 productos para el uso que diga y cuál encaja mejor | La tabla sale igual, sin explicación |
| Carrito: «Completa tu compra» | cliente | Elige accesorios entre los productos relacionados, con su porqué | No aparece |
| Reseñas: «Ideas para tu reseña» | cliente con sesión | Propone **preguntas** para escribir mejor; nunca redacta la opinión | No aparece |
| Carruseles: «¿Por qué lo veo?» | cliente | Redacta la razón a partir de coincidencias reales con **su** perfil | Frase de plantilla con las mismas señales |
| Búsqueda por foto (icono de cámara) | cliente | El modelo de visión describe el producto y eso se convierte en filtros; la foto no se guarda | No aparece |
| Subir foto de producto | tienda, vendedor | Revisa si la foto es del producto, marcas de agua, teléfonos, y propone texto alternativo | No aparece |
| Producto rechazado | vendedor | Convierte el motivo del moderador en pasos para corregir | Se ve el motivo |
| Búsqueda (`/buscar`) | cliente | Convierte «laptop para jugar que no pase de 4000» en categoría, marca, precio, atributos y orden reales, y lo **ofrece** con un botón | La búsqueda por texto de siempre |
| Ficha de producto | cliente | Resume las reseñas aprobadas: a favor, en contra | No aparece el bloque |
| Formulario de producto (panel y colaborador) | tienda, vendedor | Redacta un borrador de descripción y especificaciones con el vocabulario de atributos de la categoría | No aparece el botón |
| Moderación de productos | personal | Riesgo y motivos: réplica, descripción que no encaja, precio anómalo… | Solo las reglas: contacto externo, precio fuera de rango, intento de manipulación |
| Moderación de reseñas | personal | Insultos, spam, calificación que contradice el texto | Solo reglas |
| Solicitudes para vender (`usuarios`) | administrador | Si el negocio descrito encaja en una tienda de tecnología | Solo reglas |

`compras` no lleva IA, y es una decisión: ahí se decide dinero y stock, que tienen que ser
deterministas y auditables. Un modelo que «casi siempre» calcula bien un total no sirve. El chat
**lee** pedidos de `compras` pero no cambia nada, y por la misma razón la IA no añade al carrito, no
toca precios ni descuentos y no crea pedidos: una inyección de prompt que consiguiera colarse se
quedaría en un texto raro, nunca en una acción.

**Memoria del chat.** La guarda el navegador y viaja con cada mensaje (8 turnos como mucho); el
servidor no almacena conversaciones. Como la escribe el cliente, cada turno pasa por la guardia y
uno sospechoso se descarta; un «asistente» del historial no se cree más que un «usuario».

**Pedidos en el chat.** Al modelo solo le llegan número, fecha, estado, productos, total, estado del
envío y distrito. El resumen se arma campo a campo sobre la respuesta de `compras`: si mañana esa
respuesta gana un dato personal, no llega al modelo sin que alguien lo añada a mano.

**Imágenes.** La búsqueda por foto y la revisión de fotos usan un modelo con visión
(`GROQ_VISION_MODEL`). La imagen va incrustada en la petición, nunca como enlace; la revisión solo
acepta fotos ya alojadas en la tienda —descargar una URL cualquiera desde el servidor sería SSRF— y
la búsqueda por foto valida los bytes y no guarda nada.

### Cuatro principios, en código y no en promesas

1. **El modelo propone; el sistema valida contra datos reales.** El chat solo puede recomendar
   productos de la lista que le dio el servidor, y las tarjetas que ve el cliente salen de la base
   —con su precio y stock—, no del texto del modelo: un id que no estaba se descarta. La búsqueda
   solo aplica categorías, marcas y atributos que existen, y si la propuesta no encuentra nada se
   relaja (primero el texto libre, luego los atributos) antes de dejar la pantalla vacía. El
   resumen que ve el cliente lo compone el servidor con lo que se aplicó de verdad.
2. **Asiste, no decide.** Ningún análisis aprueba, rechaza ni oculta nada: orienta a una persona,
   que es la que queda en la auditoría. La búsqueda interpretada se ofrece con un botón, no se
   aplica sola. Los borradores de ficha rellenan el formulario y se revisan antes de guardar.
3. **Sin clave, todo funciona.** `ClienteIa` devuelve vacío si no hay `GROQ_API_KEY`, si el
   proveedor falla o si la respuesta no es un JSON válido, y cada función cae a su versión
   algorítmica. Tras tres fallos seguidos deja de llamar un minuto (cortacircuitos), para que un
   proveedor caído no haga lenta la tienda. `GET /api/ia/estado` le dice al frontend si enseñar los
   botones.
4. **Inyección de prompts: estructura primero, lista después.** La `PromptSecurityFilter` de
   `mobile` era una lista negra tan ancha que bloqueaba «¿la impresora imprime…?» (`print`), «--» o
   «escape». `GuardiaPrompt` solo marca frases que intentan cambiar las reglas del modelo (tras
   normalizar NFKC, que desarma el truco de las letras de ancho completo), y la defensa de verdad es
   otra: todo texto de terceros va **delimitado** en etiquetas que no puede cerrar, el sistema
   declara que lo delimitado son datos, el modelo no tiene herramientas ni permisos, y lo que
   devuelve se valida y **se escapa** antes de llegar al HTML. Un texto que intenta manipular al
   revisor de moderación no se le envía al modelo: es por sí mismo un riesgo ALTO.

### Privacidad

- **Al modelo no le llegan datos personales.** Las reseñas se resumen sin nombres. De una solicitud
  para vender solo viajan nombre comercial, rubro y descripción; el tipo `NegocioParaRevision` no
  tiene campo para el documento, el titular, el teléfono ni el domicilio, así que añadirlos al
  prompt exige cambiar el tipo, no «una línea más».
- **Ni prompts ni respuestas en el log.** Solo la función, el resultado, el tiempo y los tokens.

### Qué se mide

| Métrica | Etiquetas | Para qué |
|---------|-----------|----------|
| `smartzone_ia_total` | `funcion`, `resultado` | Cuántas llamadas y en qué acabaron: `ok`, `invalida` (contestó algo ilegible), `error`, `circuito_abierto`, `sin_presupuesto`, `no_configurada` |
| `smartzone_ia_segundos` | `funcion` | Tiempo, con cubos en 0,5 / 1 / 2 / 4 / 8 s: sin cubos solo hay media y máximo, y la media esconde justo la visita lenta |
| `smartzone_ia_tokens_total` | `funcion`, `tipo` (`entrada`/`salida`) | Lo único que se convierte en dinero. Permite ver qué función gasta y si un prompt engordó |
| `smartzone_ia_circuito_abierto` | — | 1 mientras el cortacircuitos está abierto. El contador dice cuántas se rechazaron; esto dice si está pasando **ahora** |

Cada resultado se cuenta **una vez**: una respuesta que llega pero no se puede leer es `invalida` y
no también `ok`, que es lo que hacía antes e inflaba el porcentaje de aciertos.

Además, `smartzone_ia_cache_total{funcion,resultado}` (aciertos de la caché de respuestas) y
`smartzone_ia_lineas_descartadas_total`, que sube cuando el modelo deja de escribir las
especificaciones en el formato del formulario.

**Quién las recoge.** `/actuator/prometheus` pide rol de administrador, y un recolector no puede
tener uno: los JWT de la tienda caducan en minutos. Por eso el backend acepta también el
secreto `METRICAS_TOKEN` en la cabecera `X-Metricas-Token` (`AccesoMetricas`, idéntica en los
cuatro, comparación en tiempo constante). Sin ese secreto definido, todo sigue como antes: solo JWT
de administrador. Con él, `docker compose --profile observabilidad up -d` levanta
un Prometheus en el 9090 que ya trae estas alertas cargadas (`docker/alertas.yml`):

| Alerta | Cuándo salta | Qué hacer |
|--------|--------------|-----------|
| `IaProveedorCaido` | El cortacircuitos lleva 5 min abierto | Revisar clave, cuota del proveedor y nombre del modelo |
| `IaRespuestasInservibles` | Más del 20 % de respuestas inválidas o con error en 15 min | Suele ser un modelo que cambió: revisar el prompt |
| `IaGastoDisparado` | Más de 20 000 tokens de entrada por minuto | Buscar la fuga con `smartzone_ia_tokens_total` por función |
| `IaSinPresupuesto` | El tope global está frenando llamadas | Subir `IA_MAX_POR_MINUTO` si el tráfico es legítimo |

### Coste y abuso

Dos topes, porque protegen de cosas distintas. Cupo `ia` de 20 peticiones por minuto **por IP** en
`catalogo`, contra el visitante que abusa; y `IA_MAX_POR_MINUTO` (120 por defecto), el tope de
gasto, porque el cupo por IP no acota la factura: basta con que lleguen de muchas IP. Pasado el
tope, las funciones responden con su versión algorítmica —igual que si el proveedor se cayera— y se
cuenta como `sin_presupuesto`.

**El tope de gasto se cuenta en la base**, en una fila (`ia_presupuesto`) con un `INSERT … ON
CONFLICT … RETURNING` que Postgres serializa, así que vale para todas las réplicas a la vez: un
contador en memoria le daba el cupo entero a cada proceso y con tres réplicas se gastaba el triple.
No es Redis porque Redis sería un servicio más que desplegar y vigilar para un contador que cambia
como mucho dos veces por segundo, mientras que la base ya está y el viaje —milisegundos— es ruido
al lado de una llamada al modelo que tarda segundos. Si la base no contesta, el tope no
desaparece: se cae al contador en memoria de cada instancia, que es lo que había antes.
`PresupuestoIaIT` lo comprueba con veinte hilos pidiendo a la vez contra Postgres real: con un tope
de diez, pasan exactamente diez.

Y lo que no se pide dos veces no se paga dos veces: `CacheIa` guarda 15 minutos lo que contestó el
modelo para comparar, completar el carrito y preguntar a la ficha, además del resumen de reseñas
que ya lo hacía. La clave es una huella de **lo que se le envió**, así que un cambio de precio, de
stock o de reseñas la invalida sola; y de la comparación y del carrito se guarda solo la parte del
modelo —la explicación, los motivos—, mientras que precios y disponibilidad se releen en cada
visita. El resumen de reseñas se guarda con una huella de las reseñas que lo produjeron: la ficha,
que es la página más visitada, solo llama al modelo cuando cambian. Los análisis de moderación se
piden con un botón, no al abrir la bandeja. Ninguna llamada al modelo ocurre dentro de una
transacción: el chat dejó de ser `@Transactional` para no retener una conexión del pool mientras
espera al proveedor.

### Estructura

`ClienteIa` y `GuardiaPrompt` viven en `shared/ia` de `catalogo` y `usuarios`, idénticas, y el
guardián de copias del CI (`verificar-duplicados.sh`) falla si divergen. Las funciones de negocio
están junto a lo que asisten: `catalogo/ia/` (intérprete, redactor, revisor, resumen, `IaController`
en `/api/ia/**`), `catalogo/chatbot/AsistenteChat` y `usuarios/colaborador/RevisorSolicitudes`
(`GET /api/colaboradores/solicitudes/{id}/analisis-ia`).

> **Funciones de interacción, verificadas extremo a extremo.** Con `catalogo`, `usuarios` y `compras`
> arrancados contra la base real y un proveedor falso con el protocolo de Groq (texto y visión):
> 21/21 comprobaciones — memoria del chat delimitada, autor de historial inventado rechazado,
> pedidos sin sesión, preguntar a la ficha, comparar con recomendación válida, complementos sin ids
> inventados, ayuda de reseña solo con sesión, «por qué» genérico en módulos colectivos, revisión
> de foto con la imagen incrustada al modelo de visión, URL externa rechazada, búsqueda por foto con
> bytes validados y «cómo corregir» solo para colaboradores. 
>
> **Pedidos en el chat, con pedidos de verdad.** El backend contra una base Postgres
> desechable (contenedor) con dos pedidos de clientes distintos, y el envío con receptor, teléfono,
> calle y referencia: 8/8 comprobaciones. El chat contesta con el número real; al modelo le llegan
> número, fecha, estado, producto, total, envío y distrito, y **nada** de receptor, teléfono, calle,
> referencia ni el pedido del otro cliente; sin sesión o con un token inválido no se consulta nada.
>
> **Qué está verificado y qué no.** Las pruebas cubren el cliente contra un servidor HTTP que imita
> a Groq, la validación de cada respuesta, la guardia y la caída a reglas. `catalogo` y `usuarios` se
> arrancaron contra la base real sin `GROQ_API_KEY` (todo cae a reglas, permisos correctos) y
> `catalogo` además contra un proveedor falso con el protocolo de Groq: la búsqueda descartó la
> marca y el atributo inventados y relajó el texto que dejaba cero resultados, y el chat descartó un
> id inexistente y escapó el HTML del modelo. Ese recorrido destapó un fallo que las unitarias no
> veían: el cuerpo salía con `Transfer-Encoding: chunked` y sin `Content-Length`, y la IA fallaba
> siempre en silencio; ahora se envía con longitud fija y la prueba lo exige. **No se ha probado
> con una clave real**: antes de publicarlo conviene revisar la calidad de las respuestas del modelo
> por defecto (`llama-3.3-70b-versatile`, que admite modo JSON).

## Tiempo de carga: la base está lejos

> Medido cuando la base era la compartida de Neon. Con Postgres en local la latencia desaparece,
> pero lo que se hizo para reducir viajes sigue sirviendo en cualquier despliegue.

La base (Neon) estaba en São Paulo y desde Lima **cada ida y vuelta cuesta ~130 ms**. Medido con
`psql`: `SELECT 1` 100–150 ms, y una transacción de una sola consulta —BEGIN, el contexto RLS, la
consulta, COMMIT— unos 700 ms. Ninguna consulta es lenta; lo lento es cuántas veces se va y se
vuelve. Todo lo de esta sección va de eso.

**Lo que se midió (2026-09-19), antes → después**, con la tienda entera contra la base real:

| Petición | Antes | Ahora (1.ª vez) | Ahora (siguientes) |
|----------|-------|-----------------|--------------------|
| `GET /api/productos/portada` | 8,9 s, **64 consultas** | 1,7 s, 10 consultas | 13 ms |
| `GET /api/categorias` | 570 ms | 330 ms | 3 ms |
| `GET /api/productos/{id}` | 870 ms | 550 ms | 8 ms |
| `GET /api/productos?search=…` + facetas | 2,4 s | 2,0 s | 20 ms |
| Portada lista en el navegador | 4,4 s | 3,2 s | 1,2 s |
| Ficha lista en el navegador | 2,3 s | 1,2 s | 1,2 s |

Cuatro cambios, del más al menos importante:

1. **La portada en 10 consultas y no en 64.** Los bloques por categoría se pedían con una
   consulta por categoría (17) y cada una arrastraba sus colecciones. Ahora una sola consulta con
   ventana (`ROW_NUMBER() OVER (PARTITION BY categoria_id)`) devuelve los ids de todos los
   bloques, las entidades se cargan en bloque y las valoraciones se resumen de una vez.
2. **Caché en memoria de lo público** (`CacheConfig`, Caffeine, 60 s): categorías, marcas, guías,
   portada, listados y facetas de búsqueda/categoría, ficha de producto, reseñas aprobadas y el
   parecido por contenido de «relacionados». Solo lo que es igual para todo el mundo; nada que
   dependa de quién pregunta. Las escrituras vacían lo que tocan (`@CacheEvict`) y, por si alguna
   se escapa, todo caduca solo al minuto. Los cambios de stock las vacían al confirmarse
   (`CacheDeStock`), para no seguir ofreciendo lo que se acaba de agotar. Las pruebas de
   integración corren con `spring.cache.type=none`.
3. **Dos viajes menos por transacción anónima.** `DataSourceRls` ponía el contexto RLS al coger
   cada conexión y lo borraba al devolverla: dos viajes por transacción, aunque el visitante fuera
   anónimo y el contexto fuera el vacío. Ahora una petición sin identidad no toca el contexto,
   sobre la invariante de que toda conexión que vuelve al pool está vacía; si la limpieza de una
   conexión con identidad falla, la conexión se **expulsa** del pool en vez de devolverse. Los
   `AislamientoBaseIT` lo comprueba contra Postgres real.
4. **Lo lento fuera del camino crítico.** La pantalla de carga espera a que no quede ninguna
   petición abierta, y los carruseles personalizados de descubrimiento (una treintena de
   consultas encadenadas, ~3 s) tenían la tienda tapada mientras la portada, ya descargada,
   esperaba detrás. Se piden cuando la aplicación queda estable: la tienda aparece con el catálogo
   y los carruseles llegan sobre su esqueleto. Lo mismo con «relacionados» en la ficha.

**Lo que sigue costando y por qué.** `GET /api/descubrimiento/home` sigue en ~3 s: es un
recomendador con unas treinta consultas que dependen unas de otras (sujeto, perfil, descartes,
candidatos por módulo, anotación de lo servido) y no se puede cachear porque es personal. Ya no
retrasa la pantalla, pero el carrusel tarda en llenarse. Paralelizar sus módulos bajaría el tiempo
a un tercio; es un cambio con más riesgo (propagar el contexto de seguridad a otros hilos) y no se
ha hecho. Y lo estructural: una base a 130 ms siempre será una base a 130 ms; con la base en la
misma región que el servidor, todo lo de esta tabla se divide por diez.

## Row Level Security

**La última barrera, la que vive en la base.** El código ya filtra por usuario, pero esa defensa
depende de que *cada* consulta, hoy y dentro de un año, se acuerde de poner el `WHERE`. Un
`findAll()` colado en un repositorio se lleva por delante todo el modelo de acceso. Con RLS el
filtro lo pone Postgres en el plan de ejecución.

Activo en los tres esquemas:

| Servicio | Tablas | Regla |
|---|---|---|
| `catalogo` | valoración, producto, imágenes, historial de stock | lo aprobado lo ve cualquiera; lo pendiente, solo su dueño y el personal |
| `compras` | carrito, pedido y sus partes, envíos, saga… (8) | estricta: ni el admin ve un carrito ajeno |
| `usuarios` | usuario, empleado, solicitud, documento, tokens (5) | propio + admin; los documentos, **solo** dueño y admin |

La aplicación fija tres variables de sesión al coger la conexión del pool (`DataSourceRls`):
`app.usuario_id`, `app.rol` y `app.omitir_rls`.

**Tres cosas que hacen que esto funcione de verdad y no de adorno:**

1. **`FORCE ROW LEVEL SECURITY`.** Sin él, el dueño de las tablas —que es justo con quien se
   conecta la aplicación— se salta las políticas y todo sería decorativo.
2. **Un rol sin `BYPASSRLS`.** Postgres ignora *todas* las políticas para un superusuario y no
   avisa. Por eso `VerificacionRls` lo comprueba al arrancar y grita en el log si no se cumple.
3. **Cuidado con lo que es vitrina pública.** La política de lectura de `producto` empieza por
   `estado_moderacion = 'APROBADO'` precisamente para que un visitante sin identificar siga viendo
   la tienda. Sin esa primera condición, RLS dejaría la portada vacía y sin ningún error que lo
   explicara: es el fallo más caro que puede tener ese fichero.
4. **El contexto tiene que sobrevivir entre sentencias.** Si `DB_URL` apunta a un pooler en modo
   *transaction* (el endpoint `-pooler` de Neon), cada sentencia cae en un backend distinto y el
   `SET` de sesión se evapora: RLS funcionaría a ratos. El arranque lo prueba escribiendo y
   releyendo una marca. **Usa el endpoint directo, sin `-pooler`.**

### Por qué `usuarios` es el caso raro

En catálogo y compras toda petición llega autenticada. Aquí no: **entrar y registrarse son, por
definición, operaciones sin identidad.** El login busca por correo a alguien de quien todavía no
se sabe nada, y el refresco consulta la lista de tokens revocados sin JWT en contexto.

Esos caminos se marcan con `ContextoRls.comoSistema(...)`. No es una excusa para saltarse RLS: es
que autenticar es exactamente la operación que no puede exigir identidad previa. Sin la marca, el
login diría "credenciales incorrectas" a quien las escribió bien y —peor— **un token revocado
pasaría por bueno: el fallo abriría en lugar de cerrar.**

Va en el controlador y no en el servicio por un detalle que no se ve: los métodos de
`AuthService` son `@Transactional`, así que Spring pide la conexión —y con ella se fija el
contexto— *antes* de entrar en el cuerpo del método. Marcarlo dentro llegaría tarde. Lo mismo
vale para las tareas programadas.

> **Al escribir una migración nueva:** si hace `INSERT`, `UPDATE` o `DELETE` sobre estas tablas,
> tiene que empezar por `SET LOCAL app.omitir_rls = 'on';`. El DDL no se ve afectado, pero el DML
> sí: sin esa línea tocaría cero filas y Flyway la daría por aplicada con éxito.

### El pago que nadie confirmaba

El comprador se va a MercadoPago y **puede no volver**: cierra la pestaña, se le
acaba la batería, se equivoca de botón. Ese caso estuvo mal resuelto hasta ahora y merece
explicarse, porque el fallo era del tipo caro.

La confirmación llegaba **solo** por la URL de retorno. Si el comprador no volvía, el barrendero
daba la compra por abandonada y la compensaba: pedido cancelado, stock devuelto a la tienda y el
cobro hecho. Cobrar sin entregar.

Ahora hay dos caminos, y ninguno depende del navegador:

1. **El webhook** cierra la compra en cuanto MercadoPago avisa. Es el rápido.
2. **El barrendero pregunta antes de cancelar.** Con la referencia de la compra consulta si
   existe un pago aprobado; si lo hay, la completa en vez de compensarla.

Los dos hacen falta: un webhook se puede perder, y nunca conviene depender de que llegue. Y los
dos pasan por el mismo `confirmar`, que es idempotente, así que da igual si coinciden con el
regreso del comprador.

> Si la pasarela no responde, **no se cancela nada** y se reintenta en la siguiente pasada.
> Compensar a ciegas es exactamente lo que se está evitando.

## Frontend

Angular 21 standalone, sin zonas (`zoneless`), con signals. Reemplaza por completo las
plantillas Thymeleaf: el backend quedó como una API REST pura.

### `core/` organizado igual que el backend

```
src/app/core/
├── shared/       transversal: config, errores, paginación, guards, interceptores
├── usuarios/     rutas + modelos + services de identidad
├── catalogo/     productos, categorías, marcas, chatbot
└── compras/      carrito, pedidos, pagos, envíos
```

Cada carpeta de módulo contiene **sus rutas, sus modelos y sus services**. Las páginas
importan del barrel raíz y no conocen ninguna URL:

```typescript
import { ProductoService, Producto, ErrorApi } from '../../core';
```

Eso es lo que permite reorganizar dentro de `core` sin tocar una sola página.

### Interceptores, en orden

El orden importa: en la ida se ejecutan de arriba abajo, en la vuelta al revés.

| # | Interceptor | Qué hace |
|---|---|---|
| 1 | `correlacion` | Añade `X-Correlation-Id` a todo lo que sale |
| 2 | `cache` | Responde desde memoria lo ya pedido; una escritura invalida su recurso |
| 3 | `error` | Convierte cualquier fallo en `ErrorApi` antes de que nadie lo vea |
| 4 | `reintento` | Repite los GET que fallaron por algo transitorio |
| 5 | `auth` | Adjunta el JWT; ante un 401 renueva la sesión y reintenta |

`cache` va el primero de los que tocan la petición porque un acierto corta la cadena ahí mismo:
no se reintenta, no se firma y no sale a la red. Debajo de `auth` se estaría adjuntando un
token a una petición que no se va a hacer.

`error` va antes que `reintento` y `auth` para que ambos decidan por intención
(`transitorio`, `noAutenticado`) en vez de por código HTTP.

**Renovación de sesión sin condiciones de carrera.** Si cinco peticiones reciben 401 a la vez,
solo una canjea el refresh token: como el backend lo rota y revoca el anterior, varios canjes
en paralelo harían que todos menos uno fallaran por «reúso detectado» y cerrarían la sesión sin
motivo. Las demás esperan al token nuevo y se reintentan con él.

**Reintento seguro.** Solo métodos idempotentes (GET, HEAD) y solo fallos transitorios: repetir
un POST podría crear dos pedidos o cobrar dos veces, y un 409 daría exactamente el mismo
resultado. Con un 429 respeta el `Retry-After` del servidor, pero si pide más de 3 segundos se
rinde y deja que la interfaz lo explique.

### `ErrorApi`: un solo formato de error

El interceptor normaliza el `ProblemDetail` del backend y el corte de red en el mismo objeto,
así los componentes escriben por intención:

```typescript
error: (e: ErrorApi) => {
  if (e.conflicto) { /* "Solo quedan 2 unidades de X" */ }
  if (e.limitado)  { /* esperar e.reintentarEn segundos */ }
}
```

| Campo | Cuándo |
|---|---|
| `noAutenticado` · `sinPermiso` | 401 · 403 |
| `noEncontrado` · `conflicto` | 404 · 409 |
| `entradaInvalida` | 400 / 422, con `camposInvalidos` por campo |
| `limitado` · `reintentarEn` | 429, leyendo `Retry-After` |
| `servicioCaido` | 503 o red caída (estado 0) |
| `transitorio` | Lo que merece reintento |
| `correlacionId` | Referencia para cruzar con los registros del backend |

### `EstadoPeticion`

Doce componentes repetían los mismos `cargando`, `error` y `aviso` con el mismo `setTimeout`.
Ahora es un objeto con `iniciar()`, `exito()`, `fallo(e)` que además guarda el `ErrorApi`
completo, no solo texto:

```typescript
protected estado = new EstadoPeticion();

this.estado.iniciar();
servicio.listar().subscribe({
  next: (datos) => { this.datos.set(datos); this.estado.exito(); },
  error: (e: ErrorApi) => this.estado.fallo(e),
});
```

### Caché de peticiones

El listado de categorías lo piden a la vez la cabecera, la portada, la página de categoría y
tres pantallas de admin: sin caché eran nueve peticiones idénticas por navegación.

Lo hacía `shareReplay` guardado en un campo, **copiado en cuatro `service` de Angular** —productos,
categorías, marcas y ubigeo, este último con tres cachés dentro— y con tres límites: solo
cubría la lista completa de cada recurso (el listado por categoría, la pantalla más visitada de
la tienda, no estaba cacheado en ninguna parte), no caducaba nunca —una vez leída, la lista se
quedaba fija hasta recargar la página entera— y había que acordarse de llamar a `invalidar()`
en cada escritura nueva.

Ahora es un interceptor con la política en una tabla (`politica-cache.ts`):

| Recurso | Plazo | Por qué |
|---|---|---|
| `/ubigeo/**` | 24 h | Lo cambia una migración |
| `/metodos-pago`, `/envios/tarifa` | 10 min | Los toca un administrador de vez en cuando |
| `/categorias`, `/marcas` | 5 min | Llevan cuántos productos hay; se invalidan al escribir un producto |
| `/guias`, `/preguntas`, `/valoraciones/top` | 5 min | Contenido editorial |
| `/productos`, `/productos/{id}`, `/productos/categoria/{slug}` | 1 min | Aquí viven precio, stock y descuentos |

Tres reglas lo sostienen:

1. **Es una lista blanca.** Lo que no está en la tabla no se cachea. Al revés —cachear por
   defecto con una lista de excepciones— el día que alguien añade un endpoint este se cachea sin
   que nadie lo haya decidido, y si devuelve el carrito o un pedido el fallo es serio y mudo.
2. **Solo entra lo que es igual para todo el mundo**, porque la clave es la URL y no mira quién
   pregunta. Por eso `/productos/mios` y `/productos/moderacion` quedan fuera aunque sean de la
   misma familia: son las dos rutas que enseñan cosas distintas según el usuario. Como red
   adicional, la caché se vacía entera al entrar y al salir de la cuenta.
3. **Toda escritura invalida su recurso entero.** Un `POST /api/productos/descuento` tira la
   lista y cada ficha, que es justo donde se vería el precio viejo. Esto es lo que hace que la
   caché no dependa de que nadie se acuerde de invalidarla.

Un error nunca se guarda: si se guardara, un fallo de red de un segundo dejaría la pantalla rota
durante todo el plazo. Y `SIN_CACHE` en el contexto de la petición fuerza una lectura fresca sin
desactivar el guardado, que es lo que necesita un botón de «recargar».

### La vitrina, por páginas

`GET /api/productos` devolvía una lista con **todo el catálogo aprobado**: sin tope, sin páginas
y en el endpoint más visitado de la tienda. Y no era solo el endpoint — tres pantallas se lo
descargaban entero para enseñar unas decenas de productos:

| Quién | Para qué se traía el catálogo | Ahora |
|---|---|---|
| Portada | 10 destacados, los que estuvieran en oferta y 12 por categoría | `GET /productos/portada`, las tres listas acotadas en un viaje |
| **Header** | Alimentar un desplegable de 6 sugerencias | Búsqueda en servidor con `debounceTime`, sin descarga inicial |
| Chatbot | Quedarse con 5 ofertas | `ofertas(5)`, una consulta con la vigencia en el `WHERE` |
| Panel de productos | Una tabla con filtro en memoria | 25 filas por página, búsqueda en servidor |

El header era el peor de los cuatro: está en **todas** las páginas, así que el catálogo entero
viajaba en cada visita.

El panel de descuentos también, y era el más enredado: clasifica por estado del descuento,
cuenta por sección y permite «seleccionar todo lo visible». Sus **cuatro filtros** —texto,
categoría, marca y estado— y los **conteos de las pestañas** viven ahora en
`GET /productos/descuentos`, que devuelve la página y los conteos juntos: separarlos sería un
segundo viaje para pintar la misma pantalla, y un momento en que las pestañas dicen un número y
la lista enseña otro.

Los conteos se calculan sobre TODO el catálogo, no sobre lo filtrado. Es deliberado y es lo que
hacía la versión anterior: una pestaña sirve para saber cuánto hay de cada cosa, y un número que
baila al escribir en el buscador deja de servir para eso.

Esas consultas llevan filtros opcionales (`:param IS NULL OR …`), comparan un parámetro contra
literales para elegir rama y agregan con `CASE WHEN`. Todo eso es una cadena de texto hasta que
Hibernate la traduce: **compila igual esté bien o mal**. Por eso van cubiertas por un `*IT` con
Postgres real, que en CI sí se ejecuta.

### Búsqueda y navegación por categoría, con filtros en el servidor

La navegación por categoría filtraba **solo los doce productos que ya habían llegado** al
navegador, y la búsqueda de la tienda no filtraba nada. Ahora el trabajo lo hace la base: se
filtra el catálogo entero, se ordena, se pagina y **solo entonces** se cargan las entidades de la
página. Nunca se pagina y luego se filtra en el navegador; el total refleja el conjunto filtrado
completo, no la página.

Los filtros son opcionales y se combinan: precio (min/máx), varias marcas (OR), varios atributos
—AND entre códigos distintos, OR entre valores del mismo código— y disponibilidad. El orden
—relevancia, precio, nombre, novedad— es **determinista**, siempre con desempate por `id` para
que dos páginas no repitan ni salten un producto. Se resuelve con el mismo idioma del panel de
descuentos: una consulta de IDs (`filtrar`) que deja a Postgres filtrar, ordenar y paginar, y
guardas con centinela (`:sinMarcas`, `:numAtributos`) porque un `IN ()` vacío es un error de
sintaxis.

| Endpoint | Qué hace |
|---|---|
| `GET /api/productos` | Búsqueda por texto + filtros, orden y paginación. **Sin parámetros se comporta como antes.** |
| `GET /api/productos/categoria/{slug}` | Igual, acotado a la categoría. También compatible sin filtros. |
| `GET /api/productos/facetas` | Marcas y atributos disponibles con sus **conteos sobre el conjunto filtrado entero**, no sobre la página |

Las facetas se cuentan sobre todos los resultados y no sobre los doce visibles, reusando la tabla
`producto_atributo` que ya existe: no hay una segunda representación de atributos en el navegador.
Los parámetros viajan como `precioMin`, `precioMax`, `marcaId` (repetible), `atributo` (repetible,
`codigo:valor`), `soloDisponibles` y `orden`. En el frontend, `pages/buscar` y `pages/categoria`
comparten un rail de filtros (`shared/filtros-catalogo`) y guardan el filtro y el orden en la
**URL**, para poder compartir un enlace ya filtrado y que atrás/adelante reconstruyan la vista.
No se añadió ningún índice: las consultas reusan los que ya cubren `producto_atributo(atributo_id,
valor)` y las claves de categoría y marca. Todo está cubierto por `BusquedaFiltradaIT` (Postgres
real) y por dos recorridos E2E versionados (búsqueda y categoría) en
[docs/pruebas/descubrimiento](docs/pruebas/descubrimiento/README.md).

### Los carruseles de descubrimiento en el Home

Son el bloque personalizado de la portada («Lo más popular», «Según tus intereses»…). Los
resuelve `catalogo` en **una** petición (`GET /api/descubrimiento/home`), y el Home los pinta con
un único componente, `shared/descubrimiento`, sea cual sea el módulo. Tres cosas que costaron
una vuelta:

- **Las tarjetas miden lo mismo tenga el carrusel cuatro o doce.** La pista repartía el ancho
  entre todas (`minmax(0, …)`): con doce productos cada tarjeta quedaba en un tercio del tamaño
  y con cuatro en el doble, y ningún carrusel medía lo que las secciones de catálogo de debajo.
  Ahora `--por-vista` fija cuántas caben por punto de corte y el resto se desplaza, con flechas
  que solo aparecen cuando hay algo que desplazar.
- **Se vuelven a pedir cuando cambia quién mira.** Se pedían una vez, al crear la página: quien
  entraba desde la portada seguía viendo el Home anónimo hasta navegar y volver, y quien salía
  seguía viendo sus carruseles personales en una pantalla que ya no era suya. Un `effect` sobre
  el id del usuario los recarga —y corta la petición anterior si aún estaba en vuelo—.
- **El «espacio en blanco» al iniciar sesión era latencia, no un fallo.** Con cuenta se sirven
  tres carruseles en vez de uno, y cada uno pagaba dos cuellos de botella contra Neon (~100 ms por
  viaje): anotar lo servido hacía **doce INSERT de uno en uno** —el id `IDENTITY` impide a
  Hibernate agruparlos— y componer las fichas hacía **un SELECT por atributo** (`ProductoAtributo
  → Atributo` era LAZY sin `@BatchSize`). El Home con sesión tardaba 13-17 s y el visitante veía el
  esqueleto gris hasta rendirse. `RecomendacionServida` pasa a id por secuencia en bloques de 50
  (migración V25 + `hibernate.jdbc.batch_size`) y `Atributo` lleva `@BatchSize`: de 3,5 s a 0,6 s
  en anotar, de 1,9 s a 0,5 s en las fichas, y el Home con sesión baja a ~5 s. Lo que queda es
  latencia pura —unos 35 viajes secuenciales a una base en otra región—; con la base cerca el
  mismo Home tarda menos de un segundo.

Un detalle de esa migración: `ALTER SEQUENCE … INCREMENT BY 50` deja la columna con su `DEFAULT`
y los INSERT a mano siguen funcionando (con huecos de 50 en el id, que no significan nada). Y
Hibernate comprueba al arrancar que el paso de la secuencia coincide con su tamaño de bloque, así
que si la migración faltara el servicio no arrancaría en vez de repetir ids.

### `redirectTo` y guardias no se mezclan

La entrada del panel (`/admin` sin sección) tenía `redirectTo: 'productos'` **y** una guardia que
elegía la primera sección permitida. Angular resuelve la redirección antes que las guardias, así
que la guardia nunca corría —todo el mundo caía en «productos»— y desde Angular 20 la combinación
es un error de configuración (`NG04014`) que **impide arrancar la aplicación con `ng serve`**. El
build de producción no valida las rutas, y por eso Docker seguía funcionando mientras `pnpm start`
mostraba una página vacía. La elección de sección es ahora una función de `redirectTo`
(`adminInicioRedirect`), y `app.routes.spec.ts` recorre todas las rutas para que ninguna vuelva a
combinar las dos cosas.

### Caché de los estáticos

Lo que decide **no es la extensión sino si el nombre cambia cuando cambia el contenido**, que es
la única condición que hace segura una caché eterna. Angular firma lo que compila
(`main-XW7WSHRM.js`) y copia `public/` tal cual.

| Qué | `Cache-Control` |
|---|---|
| Con hash en el nombre | `max-age=31536000, immutable` |
| `/Img/**`, `favicon.ico` | `max-age=3600, must-revalidate` |
| `index.html` y rutas del router | `no-cache` |

Estaban mal en los dos sitios, y de formas distintas:

- **En nginx, las imágenes de `/Img/` se marcaban `immutable` un año.** El bloque casaba por
  extensión, y esas imágenes no llevan hash. `immutable` significa literalmente «no vuelvas a
  preguntar», así que reemplazar un logo no lo veía nadie nunca. Comprobado sirviendo el build
  real con la configuración anterior y con la nueva: con la vieja, el navegador no vuelve a
  pedirla; con la nueva, revalida cada hora y una imagen reemplazada llega en el acto.

- **En el servidor de Spring no se cacheaba NADA**, ni siquiera los bundles con hash. Spring Security pone
  `no-cache, no-store` en todas las respuestas por defecto, y la línea que supuestamente daba
  caché larga —`spring.web.resources.cache.cachecontrol.max-age`— no llegaba a aplicarse: Boot
  solo la usa en sus propios manejadores de recursos, no en el que registra `SpaConfig`. El
  comentario decía «cache larga para los assets con hash; el index.html no se cachea» y no era
  ninguna de las dos cosas. Resultado: cada visita se volvía a descargar el bundle entero.

  Ese es el motivo de que la política la ponga un filtro, que se ejecuta antes: Spring Security
  respeta un `Cache-Control` que ya venga puesto, y así los bundles con hash sí se cachean sin
  tocar lo que hace con la API.

La regla vive en `PoliticaCache.java` con sus pruebas, y está repetida en `frontend/nginx.conf`
porque el bundle se sirve por los dos sitios según cómo se despliegue: arreglarlo en uno solo
dejaba el fallo vivo en el otro. Las dos mitades están verificadas con peticiones reales —nginx
sirviendo el build de producción, y Spring con el bundle copiado como indica el apartado de
despliegue— no solo con pruebas unitarias.

**Imágenes que no cargan.** Las de los productos eran URLs de otros sitios, y las plantillas
tenían `src="imagen || '/Img/img.png'"`, que solo cubre el caso de que no haya URL. Si la hay y
falla —el que la alojaba la borró o bloqueó el enlace desde fuera— ese operador no llega a
evaluarse y el navegador pinta el icono de imagen rota. La directiva `ImagenCaida` escucha el
`error` del elemento y pone el marcador, una sola vez por imagen para no entrar en bucle si el
propio marcador faltara.

### Fotos de producto: alojadas en la tienda, no enlazadas

El panel solo admitía **pegar URLs de otros sitios**, y las dos únicas fotos reales del catálogo
(Falabella) se veían en la primera visita y **fallaban desde la segunda**: con el service worker
ya controlando la página, cada imagen se vuelve a pedir con `fetch()` desde el worker, `fetch()`
cae bajo `connect-src`, y la CSP del worker era la del HTML (`connect-src 'self'`). El worker no
podía traerlas, `ImagenCaida` ponía el marcador y nada quedaba en ningún registro: el fallo
ocurre dentro del worker. Se reprodujo en Chromium con tres visitas seguidas al mismo perfil.

Dos arreglos, uno para cada mitad del problema:

- **El worker lleva su propia CSP** (`connect-src 'self' https:`), en nginx (`location =
  /ngsw-worker.js`) y en el backend (`DelegatingRequestMatcherHeaderWriter` sobre esa ruta, con la
  del HTML negada para el resto; con dos cabeceras el navegador aplica la intersección y el
  worker seguiría bloqueado). No amplía nada: el worker solo reenvía peticiones que la página
  inició, y esas ya están limitadas por la CSP del documento. `AplicacionIT` comprueba que cada
  respuesta lleva UNA CSP y cuál.
- **Las fotos se suben y se sirven desde aquí.** `POST /api/productos/imagenes` (multipart, quien
  pueda publicar: `PRODUCTOS_GESTIONAR` o `PRODUCTOS_PROPIOS`) guarda el archivo en el volumen
  `imagenes-productos` y devuelve una URL relativa (`/api/productos/imagenes/2026/09/<uuid>.jpg`)
  que el formulario pone en la casilla como cualquier otra. `GET` de esa URL es público, con
  `Cache-Control: immutable` un año: el nombre no se reutiliza jamás. Mismas reglas que los
  documentos de identidad —el tipo se decide **por los bytes** (JPG, PNG, WebP; un SVG se rechaza
  porque puede llevar scripts), el nombre original no toca la ruta, y la ruta pública solo admite
  la forma exacta que se genera— más un cupo propio (30 subidas cada 10 minutos) y una purga
  nocturna de lo subido que ningún producto usa pasados 7 días. La purga corre **como sistema**:
  con RLS, una tarea sin usuario no vería los productos pendientes de un colaborador y borraría
  sus fotos por «huérfanas».

Dos cosas de infraestructura que salieron al probarlo por nginx: `location /api/` era un prefijo
a secas y **la regex de estáticos (`.jpg$`) le ganaba**, así que la foto subida daba un 404 de
nginx sin llegar al backend —ahora es `location ^~ /api/`—; y sin `client_max_body_size` nginx
cortaba cualquier subida por encima de su 1 MB por defecto, lo que también afectaba a los
documentos de identidad de 5 MB.

En el panel (`/admin/productos`) y en `/vender/mis-productos` hay un botón **Subir** junto a cada
foto, con miniatura de lo que hay en la casilla antes de guardar. Los 68 productos de la semilla
nacen con el marcador; `datos/catalogo/cargar.mjs` los cambia por un catálogo con fotos.

### Nada fijo en la web: lo que se enseña sale de la API

El pie anunciaba marcas y categorías sin productos, y el teléfono, el correo y las condiciones de
envío estaban escritos en tres sitios que no coincidían. Ahora:

| Recurso | Qué alimenta |
|---|---|
| `GET /api/tienda` | Nombre, titular, foto de portada, contacto, horario y redes. Pie, portada, «¿Quiénes somos?», «Canales de atención» y el chat |
| `GET /api/preguntas` | Preguntas frecuentes |
| `GET /api/categorias`, `GET /api/marcas` | Traen `totalProductos`: la web solo enlaza lo que tiene algo detrás |
| `GET /api/envios/tarifa` | Desde cuánto es gratis el envío y cuánto cuesta |
| `GET /api/metodos-pago` | Los medios de pago del pie, de la ficha y de su página |

Se editan en el panel, en **Datos de la tienda** (permiso `TIENDA_GESTIONAR`). Un dato vacío deja de
mostrarse. La foto de cada categoría se cambia en **Categorías**.

Entrar en una categoría madre enseña también lo de sus hijas, y lo que se escribe en
«Especificaciones» de un producto pasa a filtros y comparador al guardar (`FichaTecnica`).

### Accesibilidad

El lint entró con 66 errores y sale con cero. Los dos bloques grandes eran:

- **46 etiquetas de formulario sin asociar.** La mayoría se apuntaron a su control con
  `for`/`id`. Media docena resultaron ser otra cosa: encabezaban un *grupo* —los pasos de una
  guía, las URLs de imagen de un producto, los permisos de un rol, el mapa— y una etiqueta
  apunta a **un** control. Un lector de pantalla las anunciaba como etiqueta y dejaba al
  usuario esperando un campo que no existe, así que dejaron de ser `<label>`.
- **7 botones sin nombre accesible**: el `btn-close` de Bootstrap, cuya «X» es una imagen de
  fondo. Llevan `aria-label`.

Las dos reglas están ahora en **error**, no en aviso: lo que se quiere no es haberlas cerrado,
es que no vuelvan. Siguen en aviso `click-events-have-key-events` e `interactive-supports-focus`,
que son el trabajo pendiente de teclado.

Un detalle que el lint casi hace peor: marcaba los `x != null` de las plantillas. Son correctos
—es el idioma para «ni null ni undefined»— y cambiarlos a `!==` habría roto el mapa del carrito,
donde `latitud` puede ser `undefined`. La excepción se configuró en la regla, no en el código.

### Límites replicados del backend

`limites.ts` es espejo de `Limites.java`. No sustituye a la validación del servidor —esa es la
que manda— sino que evita el viaje de ida y vuelta para un 400 que se conoce de antemano: una
búsqueda de 200 caracteres se recorta a 80, y `?size=999999` se acota a 100 sin salir del
navegador. Es duplicación consciente: si cambian en el backend, hay que cambiarlos aquí.

## OWASP Top 10 (2021)

| | Riesgo | Qué se hizo |
|---|---|---|
| **A01** | Control de acceso roto | **[Row Level Security](#row-level-security) en los tres esquemas**: el filtro por usuario lo aplica Postgres, no el `WHERE` que alguien puede olvidar; `@PreAuthorize` por endpoint; el `usuarioId` sale del token, nunca de la URL; los ítems del carrito se buscan por `id` **y** `carrito_id`; un pedido o documento ajeno responde 404 (no 403) para no confirmar que existe; la API está cerrada por defecto: lo que no se abre en `SecurityConfig` pide sesión |
| **A02** | Fallos criptográficos | BCrypt con coste 12; el arranque falla si `JWT_SECRET` tiene <32 bytes o es un valor de ejemplo; HSTS; comparación de firmas en tiempo constante |
| **A03** | Inyección | JPA parametrizado en todas las consultas; validación con Bean Validation en cada DTO; los archivos subidos —documentos de identidad y fotos de producto— se identifican **por sus primeros bytes**, no por la extensión ni el `Content-Type` que declara el cliente; el nombre original nunca construye una ruta; el chatbot escapa los nombres de producto antes de meterlos en HTML; Angular sanea con `[innerHTML]` |
| **A04** | Diseño inseguro | Saga con compensaciones; reservas de stock con caducidad; máquina de estados del pedido; importe calculado siempre en el servidor; rate limiting |
| **A05** | Configuración defectuosa | CSP, X-Frame-Options, X-Content-Type-Options, Referrer-Policy, Permissions-Policy; actuator reducido a `/health` sin detalles; sin trazas de pila ni whitelabel en errores; límites de tamaño de cuerpo y cabeceras |
| **A06** | Componentes vulnerables | Spring Boot 4.1.0 y JJWT 0.12.6 (el monolito usaba JJWT 0.11.5, con API retirada) |
| **A07** | Fallos de autenticación | Rate limit en login (10/15 min) y registro (5/h); rotación de refresh token con detección de reúso; revocación por `jti`; contraseñas 8+ con mayúscula, minúscula, número y símbolo; mensajes genéricos que no revelan si el correo existe |
| **A08** | Fallos de integridad | Firma HMAC del webhook de MercadoPago verificada; JWT con emisor y audiencia validados; idempotencia por `payment_id` y por `referencia` |
| **A09** | Registro y monitorización | `AuditoriaService` con logger propio para login, fallos, cambios de rol, borrados y **todo acceso a un documento de identidad** —incluido el del propio dueño, porque «quién miró el DNI de quién» es justo lo que hay que poder responder—; `X-Correlation-Id` en cada petición; correos ofuscados en los logs; nunca se registran tokens ni contraseñas |
| **A10** | SSRF | Las únicas llamadas salientes van a destinos fijos de configuración; el `imageUrl` de producto no se descarga en el servidor |

### Defensa frente a abuso (DDoS)

Los cupos (`RateLimitFilter`) se separan por ámbito según lo caro que sea abusar:

| Ámbito | Cupo | Por qué |
|---|---|---|
| `login` · `restablecer` | 10 / 15 min | Fuerza bruta contra la contraseña o el código |
| `registro` · `recuperar` | 5 / h | Cuentas en masa y correos a terceros |
| `autenticacion` | 20 / 15 min | El resto de `/api/auth/` que cambia estado, y `/oauth2/` |
| `pagos` | 20 / 10 min | Cada intento reserva stock real |
| `adjuntos` · `subida` | 30 / 10 min | Documentos de identidad y fotos: disco |
| `valoracion` | 10 / min | Reseñas en bucle |
| `ia` | 20 / min | Cada llamada cuesta dinero |
| `chatbot` | 30 / min | Recorre el catálogo |
| `webhook` | 300 / min | Lo llama MercadoPago; descartar un aviso es perder un cobro |
| `carrito` | 200 / min | Uso normal, con botones de + y − |
| `escritura` | 120 / min | Uso normal |
| `lectura` | 600 / min | Uso normal |

Al rechazar devuelve **429 con `Retry-After`** en segundos, que el frontend lee y respeta.
El healthcheck y los assets no consumen cupo.

**Implementación**: un **cubo de fichas** en memoria, escrito a mano (~70 líneas) en vez de
Bucket4j, para no añadir una dependencia sobre un Spring Boot recién salido. Cada clave tiene
`maximo` fichas y se repone a `maximo / ventana` de forma continua. Antes era una ventana fija
—el comentario decía «deslizante», que era la intención y no lo que hacía— y eso **regalaba el
doble del cupo en el borde**: veinte peticiones en el último segundo de una ventana y otras
veinte en el primero de la siguiente. Quien prueba contraseñas solo tenía que esperar al cambio
de ventana. El cubo no tiene bordes: la ráfaga legítima sigue cabiendo, pero a partir de ahí
solo se pasa al ritmo de reposición. De paso, el `Retry-After` ya sale de ese ritmo —«un
segundo» con 60/min— y no de la ventana entera.

Tiene un tope de 50 000 claves: si se desborda deja pasar la petición en vez de quedarse sin
memoria — el limitador nunca debe ser lo que tumbe el servicio.

**Por instancia, y es deliberado.** Con varias réplicas el cupo efectivo se multiplica.
Compartirlo exigiría un salto de red en **cada** petición, y ese salto cuesta más de lo que
protege: el cupo existe para que nadie tumbe el servicio, y cada instancia acota lo que ella
misma atiende. Lo que sí tenía que ser global es el gasto en el proveedor de IA —ahí se pierde
dinero, no CPU—, y eso está resuelto abajo sin añadir Redis.

### Topes de entrada

`Limites.java`. Cada uno cierra un vector concreto
de agotamiento de recursos:

| Tope | Valor | Qué evita |
|---|---|---|
| `MAX_PAGINA` | 100 | `?size=999999999` cargaba la tabla entera en memoria |
| `MAX_BUSQUEDA` | 80 | Un `LIKE '%…%'` con un término larguísimo |
| `MAX_LOTE` | 200 | Consultas de precios desmesuradas desde la saga |
| `TEXTO_BUSQUEDA` | regex | Términos con caracteres de control o payloads |
| `SLUG` | regex | Recorrido de rutas (`../`) en las URLs de categoría |

`@Validated` a nivel de clase es lo que hace que estas anotaciones se apliquen a
`@PathVariable` y `@RequestParam`: sin ella solo se valida el cuerpo.

### Errores: nunca crudos

Un único formato RFC 7807, cubriendo 12 tipos de error. **Regla sin
excepciones: el detalle técnico va al registro, nunca a la respuesta.** Un mensaje de Hibernate
o una traza revelan versiones, nombres de tabla y estructura interna.

```json
{"detail":"Revisa los parámetros de la petición","status":400,
 "title":"Parámetros inválidos","errores":{"size":"debe ser menor que o igual a 100"}}
```

`RespuestasSeguridad` cubre además los 401 y 403, que Spring Security devolvía con **cuerpo
vacío**. De paso suprime la cabecera `WWW-Authenticate`, que incluía
`resource_metadata` con la URL interna del servidor.

### Métricas de seguridad

El backend expone `/actuator/prometheus`, **restringido a ADMINISTRADOR**: las
métricas revelan volumen de tráfico, errores y sesiones activas.

Catálogo común (`Metricas.java`), con convención de Prometheus —
prefijo `smartzone_`, contadores en `_total`, medidores sin sufijo:

| Métrica | Tipo | Etiquetas | OWASP |
|---|---|---|---|
| `smartzone_seguridad_autenticacion_total` | contador | `resultado` `motivo` `rol` | A07 |
| `smartzone_seguridad_sesiones_activas` | medidor | — | A07 |
| `smartzone_seguridad_token_total` | contador | `evento` `motivo` | A07 |
| `smartzone_seguridad_autorizacion_denegada_total` | contador | `recurso` | A01 |
| `smartzone_seguridad_cambio_rol_total` | contador | `rol` | A01 |

Ojo con esa última: la alimentan **las dos** vías por las que cambia un rol, `PATCH /usuarios/{id}/rol` y la aprobación de un colaborador. Si solo contara una, el panel enseñaría una cifra que excluye por dónde entran casi todos y nadie sospecharía que falta la mitad.

| `smartzone_seguridad_rate_limit_total` | contador | `ambito` | A04 |
| `smartzone_seguridad_rate_limit_claves_activas` | medidor | — | A04 |
| `smartzone_seguridad_entrada_rechazada_total` | contador | `tipo` | A03 |
| `smartzone_seguridad_integridad_total` | contador | `evento` | A08 |
| `smartzone_seguridad_documento_total` | contador | `evento` | A03 |
| `smartzone_catalogo_moderacion_total` | contador | `resultado` | — |
| `smartzone_correo_total` | contador | `resultado` | A09 |
| `smartzone_compras_saga_total` | contador | `resultado` | — |

Todas llevan además `aplicacion`.

**Dos reglas que se cumplen sin excepción:**

1. **Cardinalidad baja.** Nunca la IP, el correo ni un id como etiqueta: cada valor distinto
   crea una serie temporal y acaba tumbando al recolector, además de filtrar datos personales
   a la monitorización. Hay una prueba que lo verifica.
2. **Sin métricas muertas.** Todo lo declarado se invoca de verdad. Un contador que siempre
   marca cero se lee como «no hay ataques» cuando en realidad significa «no está
   instrumentado».

**Lo que merece alerta inmediata**: cualquier valor distinto de cero en
`smartzone_seguridad_integridad_total` (reúso de refresh token, webhook falsificado, importe
manipulado) indica manipulación deliberada, no un error de usuario.

Dos más que conviene mirar, aunque no sean alarma:

- **`documento_total{evento="rechazado"}`** cuenta los archivos que decían ser una imagen y no lo
  eran. Uno suelto es un usuario confundido; una racha, alguien probando qué cuela.
- **`correo_total{resultado="fallido"}`** es la única señal de que el servidor de correo está
  caído: los avisos fallan en silencio a propósito, para no deshacer la aprobación que los
  provocó. Sin este contador, nadie se entera.

### Convención de comentarios

El código lleva comentarios **cortos**: una o dos líneas que dicen qué hace algo cuando no es
evidente por el nombre. Todo el razonamiento —por qué se eligió una opción, qué fallo cierra,
qué pasaría sin ello— está en este documento.

Densidad actual: 6-10 % de líneas de comentario, frente al 11-21 % anterior.

### Pruebas

```bash
# Backend
cd backend && ./mvnw test       # unitarias, sin Docker
cd backend && ./mvnw verify     # añade las *IT con Testcontainers (requiere Docker)

# Frontend
cd frontend && pnpm lint         # ESLint + reglas de accesibilidad de Angular (0 errores)
cd frontend && pnpm test         # 320 — estado, interceptores, caché, guards, rutas, services, modelos
```

Tres zonas que no tenían ninguna prueba y ahora sí, porque son las que más caro salen si se
rompen sin que nadie lo note:

| Qué | Por qué importaba |
|---|---|
| `JwtService` y el refresco de sesión | Emisión, rotación, reúso de refresh y corte de sesiones. Los otros módulos confían en esto sin preguntar |
| `InventarioService` | Apartar, confirmar y devolver stock. Confirmar una reserva caducada descuadra el inventario en silencio |
| `CarritoService` | Incluido el caso de que el borrado no borre, que es como falló |

**Todo esto corre solo en cada push**, en `.github/workflows/pruebas.yml`: el backend, el
frontend (lint, pruebas y compilación), la app móvil y un trabajo que aplica **todas las migraciones
desde cero** contra un Postgres real. Este último existe porque una vez se coló una migración que
rompía el descuento de stock al comprar.

`mvn test` corre solo las unitarias; `mvn verify` añade las de integración, que levantan un
PostgreSQL real con Testcontainers para verificar migraciones y consultas JPA. **Si no hay
Docker se saltan en vez de fallar**: un build roto por eso solo enseña al equipo a ignorarlo.

**Verificación de integración ejecutada antes de unir los servicios**, contra la base Neon real y la
API real de MercadoPago:

| Bloque | Resultado |
|---|---|
| Salud de los 4 servicios | 4/4 |
| Catálogo público sin token | 4/4 |
| Autenticación (login, registro, duplicados, contraseña débil) | 6/6 |
| Control de acceso por rol e IDOR | 13/13 |
| Seguridad de tokens (manipulado, refresh como acceso, rotación) | 5/5 |
| CRUD de catálogo como admin | 8/8 |
| Carrito cruzando compras → catálogo | 7/7 |
| Saga: reserva, compensación, webhook sin firma | 5/5 |
| Frontend :4200 → gateway :8080 | 4/4 |
| Alta de colaborador de punta a punta | 47/47 |
| Publicar, moderar y editar como colaborador | 13/13 |
| Checkout con dirección, teléfono y ubicación | 7/7 |
| Punto del mapa en la solicitud de venta | 11/11 |
| Rutas que usa el frontend, con RLS activo | 20/20 |

El último bloque está **automatizado** y se puede repetir:

```bash
docker compose up -d
bash docs/pruebas/colaboradores.sh
bash docs/pruebas/ubicacion.sh
python docs/pruebas/descubrimiento/ejecutar.py   # cuatro visitantes, pila aislada
```

Cubre el alta con verificación de identidad, el rechazo de archivos disfrazados, los permisos de
descarga, la aprobación y el cambio de rol. Deja usuarios y solicitudes de prueba en la base.

Recorrido real de la saga verificado en los logs:

```
stock 5 → preferencia creada (init_point real de MercadoPago) → stock 2 (reservado 3)
       → pedido #2 PENDIENTE por S/ 16 499.70 (calculado en el servidor)
       → segundo checkout: compensa el anterior (libera 3) y reserva de nuevo → stock 2
```

## Fallos del monolito que se cerraron

| Problema original | Cómo queda |
|---|---|
| Cualquier cliente podía asignarse ADMINISTRADOR vía `POST /usuarios/editar/{id}` | `PerfilUpdate` no incluye `rol`; cambiarlo es `PATCH /{id}/rol` solo-ADMIN |
| `/productos/**` era `permitAll`, dejando abiertos editar y eliminar | GET público; POST/PUT/DELETE con `@PreAuthorize("hasRole('ADMINISTRADOR')")` |
| El precio del pago venía del navegador | `POST /api/pagos/preferencia` solo recibe `metodoPagoId`; el total se recalcula del carrito |
| `confirmarPago` creaba el pedido sin verificar nada | Se consulta el pago en MercadoPago, se exige `approved` y se contrasta el importe |
| `eliminarItem(itemId)` borraba ítems de cualquier carrito | Se busca por `id` **y** `carrito_id` a la vez |
| `/pedidos/usuario/{id}` exponía pedidos ajenos | `/api/pedidos/mios`; el id sale del token |
| `JwtAuthFilter` leía el subject antes de validar → 500 | Lo hace `oauth2-resource-server` |
| Login OAuth asignaba `"Aa@12345"` a **todas** las cuentas sociales | Las cuentas OAuth se guardan **sin contraseña** (`password_hash` nulo) y `DetallesUsuarioService` rechaza el login por formulario para ellas |
| OAuth vinculaba por correo sin comprobar que estuviera verificado | Se exige `email_verified`; sin eso no se vincula ni se crea la cuenta |
| El stock nunca se descontaba | Reserva con caducidad al iniciar la compra, confirmada al pagar, con bloqueo pesimista |
| Si el pago se cobraba y algo fallaba después, no había forma de deshacerlo | Saga con compensaciones persistidas y barrendero que cierra lo que quedó a medias |
| El webhook de MercadoPago se aceptaba sin verificar | Firma HMAC comprobada en tiempo constante |
| El refresh token no se podía invalidar | Rotación con revocación por `jti` y detección de reúso |
| Sin límite de intentos de login | 10 por IP cada 15 minutos |
| N+1 en la portada | `JOIN FETCH` en todas las consultas de listado |
| Secretos en `application.properties` | Variables de entorno, sin valores por defecto |

---

## Pendiente

- **La tabla `empleado`** existe en el esquema pero no tiene entidad ni endpoints. En el
  monolito tampoco se usaba (había modelo, pero ningún repositorio). Sí tiene políticas de RLS:
  una tabla sin políticas es una puerta abierta esperando a que alguien escriba el repositorio
  que la use.
- **El móvil no conoce a los colaboradores**: la app solo compra, y tampoco pide la ubicación de
  entrega.
- **Parte de las pruebas de integración siguen siendo guiones bash** que hay que lanzar a mano
  (`docs/pruebas/colaboradores.sh`). El CI ya ejecuta las unitarias del backend, las
  del frontend y aplica todas las migraciones desde cero contra un Postgres real; falta llevar
  esos recorridos a Testcontainers.
- **El pago no se completó de extremo a extremo**: se verificó hasta la creación de la
  preferencia y la compensación. Confirmar el cobro requiere pagar de verdad en el checkout de
  MercadoPago con credenciales de prueba.
- **`auto_return` se omite cuando la URL de retorno es localhost**, porque MercadoPago exige
  una URL que pueda alcanzar. En local el comprador vuelve pulsando el enlace de la pasarela;
  en producción, con `MP_RETORNO_BASE` público, el retorno es automático.
- **El rate limiting por IP es por proceso.** Con varias instancias detrás de un balanceador el
  cupo efectivo se multiplica. Es una decisión, no un olvido: cada instancia acota lo que ella
  atiende, y compartir el contador costaría un salto de red por petición. El tope de gasto en
  IA, que sí es una factura común, se cuenta en la base y vale para todas las réplicas.
- **Revocar un rol no invalida los tokens ya emitidos**: el rol viaja dentro del JWT y sigue
  valiendo hasta que caduca (30 min para admin). Queda registrado en auditoría. Para el sentido
  contrario —*conceder* el rol de colaborador— no hace falta esperar: `POST /api/auth/refresh`
  relee al usuario de la base y emite un token con el rol nuevo.

