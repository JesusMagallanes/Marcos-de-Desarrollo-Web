# DIAGNOSTICO GENERAL - SmartZone

> **Documento histórico.** Describe el proyecto cuando eran cuatro servicios (`usuarios`, `catalogo`,
> `compras` y `web-gateway`). Hoy es un monolito modular: ver el [README](../README.md#de-microservicios-a-monolito).

> Auditoria completa del proyecto realizada el 2026-08-27
> Cubre: microservicios, frontend, movil, Docker, tests, seguridad, dependencias, documentacion

---

## RESUMEN EJECUTIVO

SmartZone es un e-commerce de tecnologia (Perú) con arquitectura de microservicios:
3 servicios Spring Boot 4.1 + Gateway + Angular 21 + Flutter.

**Calificacion general: 8/10** -- Muy bien diseñado, con areas claras de mejora.

| Componente | Calificacion | Nota |
|-----------|-------------|------|
| Arquitectura | 9/10 | Saga, RLS, circuit breaker, defense-in-depth |
| Seguridad | 9/10 | OWASP Top 10 cubierto, JWT en cada capa |
| Tests | 7/10 | 371 tests, faltan contract tests y E2E automatizados |
| Docker | 8/10 | Bien orquestado, falta Dockerfile individual por servicio |
| Documentacion | 9/10 | README excepcional, contratos API, comentarios en codigo |
| Dependencias | 7/10 | Boot 4.1 muy reciente, Resilience4j escrito a mano |
| Cache/Redis | 3/10 | No existe Redis, cache HTTP basico en frontend |

---

## 1. HALLAZGOS CRITICOS

### 1.1 Credenciales de produccion en historial de git
- **Archivo:** `.env` (gitignored, pero versionado antes)
- **Contenido:** Neon DB, JWT, Google OAuth, Facebook, MercadoPago PRODUCTION
- **Estado:** El monolito retirado admite: "Estas credenciales estuvieron versionadas en git"
- **Accion:** Rotar TODAS las credenciales

### 1.2 Rate limiting in-memory no escala
- **Servicios afectados:** usuarios, catalogo, compras, web-gateway
- **Problema:** `ConcurrentHashMap` por instancia. En multi-replica, un atacante multiplica su tasa
- **Solucion:** para el CUPO POR IP se mantiene en memoria a proposito (cada
  instancia acota lo que atiende; compartirlo cuesta un salto de red por
  peticion). Para el TOPE DE GASTO de IA, que es una factura comun, ya no: se
  cuenta en la base y vale para todas las replicas. Ver `PresupuestoIa`
- **Ademas (2026-09-19):** el limitador era una ventana fija, no deslizante como
  decia su comentario, y regalaba el doble del cupo en el borde de la ventana.
  Ahora es un cubo de fichas con reposicion continua

### 1.3 Cache
- **Frontend:** dos capas. `CacheLecturaService` (IndexedDB, sobrevive a recargar)
  para el catalogo, y `cacheInterceptor` (memoria) para ubigeo, metodos de pago y guias
- **Backend:** sin cache. Cada request golpea la base de datos
- **Estado:** el arreglo de `reintentoInterceptor` que figuraba aqui es **real pero
  NO es una correccion de cache**: ese interceptor reintenta peticiones, no las
  guarda. La causa de "el cache no funciona" sigue **sin diagnosticar**.
  Lo que si estaba roto en `reintentoInterceptor`, y ya no: leia `error.transitorio`,
  que lo pone `errorInterceptor` y en la cadena va por FUERA, asi que aqui el error
  todavia es un `HttpErrorResponse` crudo y `transitorio` siempre era `undefined`
  (nunca se reintentaba nada). Corregido ademas para no reintentar lo que no es una
  respuesta HTTP: un `TypeError` mas adentro de la cadena se ejecutaba tres veces.

### 1.4 Imagenes de producto al navegar a categoria
- **Problema reportado:** Al entrar a una categoria, las imagenes desaparecen
- **Estado:** `listarPorCategoria` usa ahora `buscarConImagenes()` con
  `LEFT JOIN FETCH p.imagenes`. Es una mejora de rendimiento (evita el N+1), **no
  la causa del fallo**: `Producto.imagenes` es LAZY con `@BatchSize(100)` y el
  servicio es `@Transactional(readOnly = true)`, asi que la coleccion se cargaba
  igual. Las imagenes no faltaban por esto.
- **Diagnosticado (2026-09-13).** La causa real es el DATO, no la carga: **68 de 71**
  productos tienen `image_url = /Img/img.png` guardado en la base, es decir la foto
  almacenada *es* el placeholder; la tarjeta pinta lo que hay. De los pocos con URL
  externa real (Falabella), ninguna carga por dos motivos a la vez: (1) el service
  worker de Angular (`ngsw-worker.js`) reemite la imagen como `fetch()`, que cae bajo
  `connect-src 'self'` de la CSP en `frontend/nginx.conf` y queda bloqueada, y (2) el
  origen responde **504** (hotlink). Arreglo real: poblar `image_url` con imagenes que
  carguen, preferentemente **mismo-origen** (asi `'self'` cubre `img-src` y `connect-src`
  y el service worker no choca con la CSP). No es un fallo del codigo de la tienda.
- **Resuelto (2026-09-13, cuarta revision).** Las dos mitades: el service worker tiene
  su propia CSP (`connect-src 'self' https:`) en nginx y en el gateway, con lo que las
  URL externas vuelven a cargar en la segunda visita (reproducido y verificado en
  Chromium); y el panel puede **subir** fotos, que se guardan en el volumen
  `imagenes-productos` y se sirven desde `/api/productos/imagenes/**` (mismo origen).
  Los 68 productos de la semilla siguen con el marcador hasta que alguien les suba foto.

---

## 2. BUGS ENCONTRADOS

### CRITICOS - segunda revision (2026-08-27)

Encontrados al repasar servicio por servicio los cambios de la primera pasada.
Los dos primeros los **introdujo** esa misma pasada.

| # | Bug | Servicio | Estado |
|---|-----|----------|--------|
| A | Coordenadas de la tienda con el signo cambiado: `${TIENDA_LATITUD:-12.046374}` se leyo como sintaxis de bash y se "corrigio" a positivo. Lima es negativa en las dos. La tienda pasaba a estar en el sur de la India y **cada envio salia a ~19 000 km** | compras | **FIX** + `CoordenadasTiendaTest` |
| B | `MetodoPagoRequest` no llevaba el `tipo` nuevo: todo metodo creado desde el panel nacia `OTRO` y el checkout lo cerraba **como contra entrega, sin cobrar**. Antes lo salvaba el emparejado por nombre, que este cambio retiro | compras + frontend | **FIX** - `tipo` en el DTO, en el formulario y en el modelo del frontend |
| C | `AuthService.cortarSesiones()` escribia y `refrescar()` lanzaba `BadCredentialsException` acto seguido, dentro de la **misma** transaccion: el rollback deshacia el corte. La mitigacion contra el reuso de refresh tokens **no llegaba nunca a la base**. La prueba con mocks lo tapaba | usuarios | **FIX** - `REQUIRES_NEW` por `ObjectProvider`, como en `CheckoutOrquestador` |
| D | `/api/sync/**` sin enrutar en el gateway: la cola de valoraciones sin conexion recibia el `index.html` de la SPA en vez de JSON y nunca publicaba lo guardado. Tampoco funcionaba con `ng serve` (el proxy apunta al gateway) | web-gateway | **FIX** + `RutasConfigTest` |
| E | Consultas paginadas de producto sin `ORDER BY`: Postgres no promete orden entre consultas, asi que la pagina 2 podia repetir productos de la 1 y saltarse otros | catalogo | **FIX** - `ORDER BY p.id` en las cuatro |
| F | `Cortacircuitos`: si la peticion de prueba moria con un `Error` (no `RuntimeException`), `pruebasEnCurso` se quedaba en 1 y el circuito rechazaba todo para siempre | compras | **FIX** |

### CUARTA revision (2026-09-13) - el Home con sesion

Salio de un sintoma reportado como «al iniciar sesion "lo mas popular" ya no
sale y deja un espacio en blanco, con todos los roles». No era que no saliera:
era que **tardaba 13-17 segundos**, y lo que se veia era el esqueleto gris.
Confirmado cruzando el log de nginx con `recomendacion_servida`: la peticion
del Home con sesion de las 09:50 termino a las 09:51:00, cuando el usuario ya
habia cerrado sesion.

| # | Bug | Servicio | Estado |
|---|-----|----------|--------|
| K | `RegistroRecomendacionService` anotaba lo servido con `saveAll` sobre un id `IDENTITY`: Hibernate no puede agrupar esos INSERT y mandaba **doce, uno por viaje** (~3,5 s por carrusel contra Neon). Con sesion son tres carruseles | catalogo | **FIX** - id por secuencia en bloques de 50 (V25) + `hibernate.jdbc.batch_size`: 0,6 s |
| L | `ProductoAtributo -> Atributo` era LAZY sin `@BatchSize`: componer doce fichas hacia **un SELECT por atributo** (~1,9 s por carrusel) | catalogo | **FIX** - `@BatchSize(100)` en `Atributo`: 0,5 s |
| M | El Home pedia los carruseles UNA vez al crearse: quien entraba desde la portada seguia viendo el Home anonimo, y quien salia seguia viendo sus carruseles personales | frontend | **FIX** - `effect` sobre el id del usuario, que recarga y corta la peticion en vuelo |
| N | La pista de `carrusel-descubrimiento` usaba `minmax(0, …)`: con doce tarjetas se aplastaban a un tercio y con cuatro se doblaban | frontend | **FIX** - ancho fijo por `--por-vista`, flechas solo si desborda, alineado con las secciones de catalogo |
| O | `/admin` (sin seccion) combinaba `redirectTo` con `canActivate`. La guardia nunca corria y, desde Angular 20, es `NG04014`: **`pnpm start` arrancaba con la pagina en blanco**. El build de produccion no valida rutas, por eso Docker funcionaba | frontend | **FIX** - funcion de `redirectTo` (`adminInicioRedirect`) + prueba que recorre todas las rutas |
| P | El rail de filtros se pinta dos veces en la categoria (columna y panel movil) con `id` fijos; dos etiquetas sin control asociado (lint en rojo desde el ultimo commit) | frontend | **FIX** - sufijo por instancia |
| Q | Las fotos de producto con URL externa cargaban en la primera visita y **fallaban desde la segunda**: el service worker las reemite con `fetch()` y su CSP era la del HTML (`connect-src 'self'`). Sin rastro en ningun log | nginx + web-gateway | **FIX** - CSP propia para `/ngsw-worker.js` (`connect-src 'self' https:`), una sola cabecera por respuesta; `PasarelaIT` lo vigila |
| R | El panel solo admitia pegar URLs ajenas; no habia forma de darle a un producto una foto propia | catalogo + frontend | **FIX** - `POST /api/productos/imagenes` (bytes verificados, volumen, cupo, purga como sistema) + boton Subir en `/admin/productos` y `/vender/mis-productos` |
| S | En nginx la regex de estaticos ganaba a `location /api/`: cualquier `/api/...x.jpg` era un 404 de nginx. Y sin `client_max_body_size`, toda subida >1 MB moria con 413 antes del gateway, incluidos los documentos de identidad | nginx | **FIX** - `location ^~ /api/` y `client_max_body_size 6m` |

Lo que queda del Home con sesion (~5 s aqui, <1 s con la base en la misma
region) es latencia pura: unos 35 viajes secuenciales a ~100 ms. Bajarlo mas
exige reorganizar el pipeline (menos consultas o modulos en paralelo), no un
arreglo local.

### QUINTA revision (2026-09-16) - IA aplicada

La IA de la rama `mobile` (chatbot con Groq sobre el monolito) se llevo a los
microservicios y a todo el negocio. Detalle en README, «IA aplicada». Lo que
salio al construirlo y probarlo:

| # | Hallazgo | Servicio | Estado |
|---|----------|----------|--------|
| T | El `PromptSecurityFilter` de `mobile` bloqueaba mensajes normales («imprime», «--», «escape», «type c») | monolito → catalogo/usuarios | **FIX** - `GuardiaPrompt`: solo frases de manipulacion; la defensa principal es estructural (delimitar, validar, escapar) |
| U | El cliente de IA mandaba el cuerpo con `Transfer-Encoding: chunked` y sin `Content-Length`: la IA fallaba siempre y todo caia a reglas sin avisar. Solo se vio con un proveedor falso de extremo a extremo | catalogo + usuarios | **FIX** - JSON serializado con longitud fija; `ClienteIaTest` lo exige |
| V | `ChatbotService` era `@Transactional` de clase: con IA habria retenido una conexion del pool (10) mientras espera al proveedor | catalogo | **FIX** - sin transaccion de clase; cada consulta abre la suya |
| W | «¿Por que lo veo?» creaba un sujeto por peticion anonima sin identificador | catalogo | **FIX** - como `similares`: sin JWT ni identificador, explicacion generica y ninguna fila |
| X | «Completa tu compra» daba 500 si un producto del carrito no tenia relacionados: `similares` devuelve `null`, no un carrusel vacio | catalogo | **FIX** - se salta ese producto; `FuncionesInteraccionTest.sinRelacionados` |
| Y | La pantalla «Cargando SmartZone» espera a que no quede ninguna peticion HTTP abierta, y las llamadas de IA que se lanzan solas (resumen de resenas, interpretar la busqueda, complementos) tardan segundos: la tienda ya lista quedaba tapada hasta que respondia el modelo | frontend | **FIX** - `IaService` las lanza cuando la aplicacion queda estable; `ia.service.spec` lo comprueba |

| Z | Repaso de metricas (2026-09-19). Una respuesta ilegible se contaba a la vez como `ok` y como `invalida`: el porcentaje de aciertos salia inflado. Ademas `smartzone_ia_segundos` no publicaba cubos (sin percentiles, solo media y maximo), no habia medida de tokens —es decir, del gasto— ni forma de saber si el cortacircuitos esta abierto AHORA, y el unico tope era por IP, que no acota la factura | catalogo + usuarios | **FIX** - `ok` solo cuando la respuesta sirve; cubos 0,5/1/2/4/8 s; `smartzone_ia_tokens_total{funcion,tipo}`; medidor `smartzone_ia_circuito_abierto`; tope global `IA_MAX_POR_MINUTO` (120). Cinco pruebas nuevas por servicio y comprobado en vivo |
| Z2 | Lo que faltaba para que la IA se pueda operar, no solo ejecutar (2026-09-19). Las metricas no las recogia nadie: `/actuator/prometheus` exige rol ADMINISTRADOR y un recolector no puede tener un JWT que caduca en minutos. Comparar, completar el carrito y preguntar a la ficha llamaban al modelo aunque fuera la misma pregunta sobre los mismos datos. Y la redaccion de fichas tiraba en silencio toda linea que no llevara el formato exacto, asi que el vendedor veia el campo vacio | 4 servicios | **FIX** - `AccesoMetricas` (secreto `METRICAS_TOKEN` en `X-Metricas-Token`, comparacion en tiempo constante, identica en los 4 y vigilada por el guardian); Prometheus con perfil `observabilidad` y 5 alertas (`docker/alertas.yml`); `CacheIa` con huella de lo enviado; normalizacion de especificaciones. Comprobado: scrape en verde desde un Prometheus real, 401 sin el secreto |

### SEXTA revision (2026-09-19) - diseno del frontend, mirado en pantalla

Se levanto la tienda entera y se fotografiaron las pantallas principales en
escritorio (1400 px) y movil (420 px), antes y despues. Lo que salio:

| # | Hallazgo | Donde | Estado |
|---|----------|-------|--------|
| D1 | El marcador de «sin foto» era el LOGO de la tienda a tamano completo: con 68 de 71 productos sin foto, la portada, la busqueda y el carrito eran una pared de logos y ninguna foto real se distinguia | `public/Img/img.png` | **FIX** - marcador neutro («Sin foto», gris), que es lo que la base ya apunta en esos 68 productos |
| D2 | Buscar «laptop» o «asus» devolvia **cero resultados**: la busqueda miraba solo nombre y descripcion, y ningun producto se llama «laptop»; la categoria si | catalogo `ProductoRepository` | **FIX** - tambien categoria y marca, con `LEFT JOIN` para no excluir productos sin marca; caso en `BusquedaFiltradaIT` |
| D3 | Ficha de producto: en el movil el precio y «Agregar al carrito» quedaban dos pantallas mas abajo, tras la descripcion y las caracteristicas; el boton de comprar era de contorno, igual que «Comparar»; las caracteristicas iban en una caja de 200 px con su propio scroll; todo centrado; iconos de pago enlazados a seeklogo, icons8, wikipedia y una miniatura de Google (uno fallaba y aparecia el logo); moneda «S/.» aqui y «S/» en las tarjetas | frontend `producto-detalle` | **FIX** - caja de compra primero (precio, stock, cantidad, boton solido), caracteristicas sin scroll, descripcion en fila propia, iconos locales, titulos de bloque con clase en vez de `style=`, `S/` |
| D4 | Carrito vacio: una frase perdida en una caja de 400 px fijos; con productos, el importe de linea en rojo y repitiendo el unitario aunque hubiera dos unidades; total en azul | frontend `carrito` | **FIX** - estado vacio con icono y salida; importe = precio x cantidad; verde como el resto |
| D5 | Portada: tres jerarquias de titulo distintas en la misma pagina (h4 suelto, h2 con etiqueta y subtitulo, etc.); la tarjeta promo recortaba la foto y dejaba un bloque verde vacio; el banner en movil se recortaba a un tercio y no se leia; `alt="..."` en los tres banners | frontend `home` | **FIX** - `.seccion-titulo` comun, promo con foto entera, banner completo en movil, textos alternativos |
| D6 | Los filtros de la busqueda decian «512», «16», «12» sin unidad: gigas, pulgadas o meses, a adivinar | catalogo facetas + frontend filtros | **FIX** - la unidad viaja en la faceta y se pinta «512 GB» |

| D7 | Remasterizacion (misma fecha): cinco verdes distintos para una marca, grises sueltos, la cabecera gris sobre fondo gris, botones y formularios con el aspecto por defecto de Bootstrap, precios escritos a mano (`S/ 5499.9`) | frontend | **FIX** - `src/styles/tema.css` con tokens y overrides de Bootstrap cargado el ultimo; Inter autoalojada; cabecera fija, blanca, buscador en pildora; tarjeta, pie y ficha sobre los tokens; `currency` en todos los precios. Detalle en `frontend/README.md`, «Tema visual» |
| D8 | El pie listaba las 17 categorias, incluidas la raiz y las intermedias | frontend `footer` | **FIX** - solo hojas, maximo 8, en dos columnas |

| D9 | Tiempo de carga (misma fecha). La base esta a ~130 ms por viaje y la portada hacia 64 consultas (8,9 s); `DataSourceRls` gastaba dos viajes por transaccion aunque el visitante fuera anonimo; nada publico se cacheaba; la pantalla de carga esperaba al recomendador (3 s) | catalogo, compras, usuarios, frontend | **FIX** - portada en 10 consultas con ventana; cache Caffeine de 60 s para lo publico (`CacheConfig`); contexto RLS solo cuando hay identidad, con expulsion del pool si la limpieza falla; descubrimiento y relacionados fuera del camino critico. Portada 4,4 s → 1,2 s en visitas siguientes. Tabla completa en README, «Tiempo de carga» |

| D10 | Portada: tres carruseles de Bootstrap distintos (ofertas, top, categorias) troceados en diapositivas, con flechas negras encima de las tarjetas, huecos entre descripcion y precio porque la fila se estiraba a la altura del tile promocional, y un tile «REPUBLIC OF GAMERS» en verde ajeno a la marca que llevaba a la propia portada | frontend `home` | **FIX** - una sola pieza «estante» (cabecera con etiqueta, titulo, subtitulo, «ver todo» y flechas; carril con scroll-snap) para las tres secciones y todos los tamanos; tile promocional con degradado de marca que enlaza a Laptops |

| D11 | Modelo de datos, revisado contra la base real: 12 columnas de fecha sin zona horaria en `usuarios` y `compras` (`pedido.creado_en`, `token_revocado.expira_en`, `usuario.tokens_validos_desde`…; `catalogo` ya lo habia corregido en V17) y 6 claves foraneas sin indice | usuarios V13, compras V13, catalogo V27 | **FIX** - TIMESTAMPTZ y entidades en `Instant`; indices en las 6. Comprobado en la base real: 0 columnas sin zona, 0 FK sin indice. 40 tablas de negocio en 3 esquemas, todas con clave primaria, 30 FK, 30 politicas RLS |

Sin cambios: el panel de administracion (limpio y coherente) y el chat.
Pendiente de verdad: fotos reales para los 68 productos de la semilla; el
marcador nuevo solo hace que su ausencia no parezca un fallo.

Verificado despues (2026-09-17):
- **Pruebas de integracion** con Docker Desktop encendido: catalogo 270, compras 16,
  usuarios 4; ninguna saltada, ninguna fallida.
- **Chat con pedidos reales** en una base desechable: responde con el numero del
  pedido propio y al modelo no le llegan receptor, telefono, calle, referencia ni
  pedidos de otro cliente (8/8).
- **Las 13 funciones de IA ejercitadas contra el proveedor falso** (2026-09-19),
  mirando las metricas resultantes. Unica que no llego al modelo: «¿por que lo
  veo?» con una cuenta sin historial, que es lo correcto —sin señales, frase
  generica y ninguna llamada—; con perfil si llama (visto en el navegador).

Pendiente real: **no se ha probado con una clave de Groq**, solo con un proveedor
falso que habla el mismo protocolo (texto y vision). En el repositorio no hay
ninguna clave; hace falta `GROQ_API_KEY` en el `.env`.

### CRITICOS - tercera revision (CI en rojo)

Salieron cuando CI ejecuto `verify` por primera vez de verdad. **Ninguno lo
introdujo el commit anterior**: llevaban ahi y estaban tapados.

| # | Bug | Servicio | Estado |
|---|-----|----------|--------|
| G | `ValidacionArranque` se registra por `spring.factories`, asi que corre tambien en los tests, y exige las variables CRUDAS `DB_URL`, `DB_USER`, `DB_PASSWORD` y `JWT_SECRET`. Las pruebas solo inyectan `spring.datasource.*`. En un portatil pasaba porque el `.env` del repo las trae; en CI no hay `.env`, asi que **las 29 pruebas de integracion fallaban de golpe** con «Failed to load ApplicationContext», sin decir por que | catalogo + compras | **FIX** - las cuatro se declaran en `@SpringBootTest(properties=...)` de `PruebaIntegracion` |
| H | `spring.flyway.user` sale de `${DB_MIGRACION_USER:${DB_USER}}`, de modo que en un portatil con `.env` Flyway intentaba migrar el **contenedor de pruebas con las credenciales de la base REAL de Neon**: «password authentication failed for user "neondb_owner"» | catalogo + compras | **FIX** - `@DynamicPropertySource` fija `spring.flyway.user/password` al contenedor |
| I | `listarParaDescuentos` con el filtro de texto vacio revienta contra Postgres: `LOWER(CONCAT('%', :texto, '%'))` con `:texto` nulo y sin tipo se resuelve como `lower(bytea)`. Y el panel llama con `null` cuando no se busca nada, o sea **el panel de descuentos daba 500 al abrirlo** | catalogo | **FIX** - `CAST(:texto AS String)` |
| J | `Sesion.registrar()` hacia `return entrar(...)` sin `await` dentro de un `try`: el `catch` quedaba fuera de alcance y un `ErrorApi` al entrar tras registrarse se propagaba como excepcion en vez de volver como valor, que es lo que espera quien llama | movil | **FIX** - `return await` |

Ademas, la V11 se habia editado despues de existir. Editar una migracion que
pudo aplicarse ya le cambia el checksum y Flyway responde «Validate failed:
Migrations have failed validation» — se reprodujo en local. El cambio se movio a
una **V12** nueva y la V11 quedo como estaba.

### Entorno, no codigo

- **Las pruebas de integracion NO se ejecutan en esta maquina.** Docker Desktop 29.5
  responde `400` al cliente de Testcontainers 1.21.3, el guard `@EnabledIf` las salta
  y el build sale **verde con 0 ejecutadas** (15 en catalogo, 14 en compras). Las
  migraciones V11 y V17 y el `@Formula` de `Guia` **no estan validados contra
  Postgres real** en local. En CI (`ubuntu-latest`) si deberian correr.
  *Resuelto:* `docker.api.version=1.41` en los `pom.xml`; el 2026-09-17 corrieron
  las 290 en local, en verde.

### CRITICOS - primera revision

| # | Bug | Servicio | Archivo | Estado |
|---|-----|----------|---------|--------|
| 1 | `LocalDateTime.now()` sin timezone en reserva de stock | catalogo | `InventarioService.java` | **FIX** - Instant/TIMESTAMPTZ |
| 2 | `EnvioService.cambiarEstado()` permite cualquier transicion (ENTREGADO->PENDIENTE) | compras | `EnvioService.java` | **FIX** - puedePasarA() |

### MEDIOS

| # | Bug | Servicio | Archivo | Estado |
|---|-----|----------|---------|--------|
| 3 | `Pedido.eliminar()` borra sin verificar envios/saga | compras | `PedidoService.java` | **FIX** - verifica envio |
| 4 | `ProductoService.aplicarDescuento()` no valida IDs duplicados | catalogo | `ProductoService.java` | **FIX** - deduplica |
| 5 | Race condition en `Cortacircuitos.permitePasar()` | compras | `Cortacircuitos.java` | **FIX** - pruebasEnCurso |
| 6 | `TokenServicio.emitir()` retorna null en fallo | compras | `TokenServicio.java` | **FIX** - lanza excepcion |
| 7 | ~~`${:-}` shell syntax en Spring properties~~ | compras | `application.properties` | **NO ERA UN BUG.** `${VAR:defecto}` es la sintaxis de Spring y el `-` era el signo del numero. "Corregirlo" rompio las coordenadas: ver bug A |
| 8 | JSON construido con `String.formatted()` | todos | `RespuestasSeguridad.java` | **FIX** - escaparJson(). Defensivo: los cuatro `titulo`/`detalle` son literales del codigo, nunca entrada del usuario, asi que no era explotable |

### BAJOS

| # | Bug | Servicio | Estado |
|---|-----|----------|--------|
| 9 | `uidDe(Jwt)` copiado en 4 controllers | catalogo | **FIX** - JwtUtils |
| 10 | Controllers sin `@Validated` ni validacion en PathVariable | catalogo | **FIX** - @Validated + @Positive |
| 11 | `ReservaStock.creadoEn` usa TIMESTAMP no TIMESTAMPTZ | catalogo | **FIX** - V17 migration |
| 12 | `ChatbotService.singular()` malpluraliza | catalogo | Documentado |
| 13 | N+1 queries en `GuiaResumen.desde()` | catalogo | **FIX** - @Formula totalPasos |
| 14 | `MetodoPago.esMercadoPago()` string matching fragil | compras | **FIX** - TipoPasarela enum |
| 15 | `CarritoService.ver()` abre read-write para lectura | compras | **FIX** - read-only |
| 16 | `normalizar()` duplicado en 2 servicios | usuarios | **FIX** - Saneador.normalizarEmail() |

---

## 3. DEPENDENCIAS

### Backend
| Dependencia | Version | Estado |
|-------------|---------|--------|
| Spring Boot | 4.1.0 | Muy reciente, Resilience4j escrito a mano |
| Spring Cloud (Oakwood) | 2025.1.2 | OK, primera release compatible Boot 4.1 |
| Java | 21 LTS | OK |
| JJWT | 0.12.6 | OK |
| Testcontainers | 1.21.3 | OK |
| Flyway | starter Boot 4 | Cuidado: requiere starter, no solo core |

### Frontend
| Dependencia | Version | Estado |
|-------------|---------|--------|
| Angular | 21.2.0 | Ultimo release |
| TypeScript | 5.9.2 | OK |
| pnpm | 11.1.2 | OK |
| Bootstrap | 5.3.8 | OK |
| Dexie | 4.4.5 | OK |
| Vitest | 4.0.8 | OK |

---

## 4. DOCKER

### Estado
- **docker-compose.yml:** 7 servicios, healthchecks, memory limits, perfiles
- **Dockerfiles:** 2 compartidos (`Dockerfile.jvm`, `Dockerfile.frontend`)
- **Preflight:** `verificador` valida `.env` antes de arrancar

### Problemas
- Los 3 microservicios usan `Dockerfile.jvm` compartido (funcional pero los `.dockerignore` individuales sugieren Dockerfile propio)
- `compras` depende de `catalogo` con `service_started` (no `service_healthy`)

---

## 5. TESTS

| Servicio | Unit | Integration | Total |
|----------|------|-------------|-------|
| usuarios | ~71 | Testcontainers | ~71 |
| catalogo | ~71 | Testcontainers | ~71 |
| compras | 55 | 5 | 60 |
| web-gateway | 13 | 0 | 13 |
| frontend | 151 | 0 | 151 |
| movil | ~5 | 0 | ~5 |
| **TOTAL** | **~366** | **~5+** | **~371** |

### Faltantes
- Contract testing entre servicios
- Tests E2E automatizados en CI (scripts bash manuales)
- Tests de routing/JWT en web-gateway
- Tests de UI en movil

---

## 6. DOCUMENTACION

| Documento | Lineas | Calidad |
|-----------|--------|---------|
| README.md | 1123 | Excepcional |
| docs/contrato-colaboradores.md | 418 | Excelente |
| docs/avance-colaboradores.md | 521 | Muy bueno |
| docs/pruebas/*.sh | 399 | Bueno (manual) |

---

## 7. PLAN DE ACCION

### Urgente - COMPLETADO
- [x] Fix: `EnvioService.cambiarEstado()` - maquina de estados con `puedePasarA()`
- [x] Fix: `InventarioService.reservar()` - usa `Instant.now()` + `TIMESTAMPTZ` (V17 migration)
- [x] Fix: Imagenes se eliminan al navegar a categoria - `buscarConImagenes()` con JOIN FETCH
- [x] Fix: Cache no funciona - `reintentoInterceptor` ahora verifica status codes directamente

### Importante - COMPLETADO
- [x] Fix: `Pedido.eliminar()` - verifica envio asociado antes de borrar
- [x] Fix: `ProductoService.aplicarDescuento()` - deduplica IDs antes del check
- [x] Fix: Race condition en `Cortacircuitos` - contador `pruebasEnCurso` para SEMIABIERTO
- [x] Fix: `TokenServicio.emitir()` - lanza excepcion en vez de retornar null
- [x] Fix: `${:-}` syntax en properties - corregido a `${:}`
- [x] Fix: JSON con `String.formatted()` - `escaparJson()` en los 4 servicios
- [x] Extraer `uidDe(Jwt)` a `JwtUtils` compartido en catalogo
- [x] Agregar `@Validated` y `@Positive` a CategoriaController y MarcaController

### Mejoras - COMPLETADO
- [x] Corregir N+1 en guias - `@Formula` para `totalPasos`
- [x] `MetodoPago.esMercadoPago()` - enum `TipoPasarela` con columna `tipo` (V11 migration)
- [x] `CarritoService.ver()` - ahora es read-only, no crea carrito
- [x] `normalizar()` duplicado - `Saneador.normalizarEmail()` compartido

### Segunda revision - COMPLETADO
- [x] Fix A: coordenadas de la tienda, con `CoordenadasTiendaTest` que vigila el signo
- [x] Fix B: `tipo` de pasarela en el DTO, el formulario del panel y el modelo del frontend
- [x] Fix C: `cortarSesiones()` en `REQUIRES_NEW`, invocado por el proxy
- [x] Fix D: `/api/sync/**` enrutado, con `RutasConfigTest` que recorre cada familia de la API
- [x] Fix E: `ORDER BY p.id` en las cuatro consultas paginadas de producto
- [x] Fix F: el cortacircuitos suelta el contador de pruebas tambien ante un `Error`

### Pendiente (requiere decision del equipo)
- [x] **Diagnosticar de verdad "el cache no funciona" y "las imagenes desaparecen".**
      Hecho: la cache (1.3) y las imagenes (1.4) quedan diagnosticadas en sus secciones.
      Las imagenes son un problema de DATOS (`image_url` = placeholder en 68/71) mas CSP +
      service worker + 504 en las pocas URLs externas; no es un fallo del codigo.
- [ ] **Hacer que las pruebas de integracion corran en local**, o que su ausencia
      no deje el build en verde. Hoy 29 pruebas se saltan sin que nada avise
- [x] **Tope de gasto de IA distribuido, sin Redis** (2026-09-19). Se cuenta en la
      base con un UPSERT atomico (`ia_presupuesto`), asi que vale para todas las
      replicas; comprobado con 20 hilos contra Postgres real. El cupo por IP sigue
      siendo por instancia a proposito: un salto de red por peticion cuesta mas de
      lo que protege
- [ ] Redis para cache distribuida (el cupo por IP no lo necesita; ver README)
- [ ] Automatizar tests E2E en CI
- [ ] Agregar contract testing entre servicios
- [ ] Rotar credenciales expuestas en historial de git
