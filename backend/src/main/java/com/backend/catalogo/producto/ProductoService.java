package com.backend.catalogo.producto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.afiliada.TiendaAfiliada;
import com.backend.catalogo.afiliada.TiendaAfiliadaRepository;
import com.backend.catalogo.atributo.FichaTecnica;
import com.backend.catalogo.categoria.CategoriaService;
import com.backend.catalogo.marca.MarcaService;
import com.backend.catalogo.producto.dto.ProductoDtos.AplicarDescuentoRequest;
import com.backend.catalogo.producto.ProductoRepository.ConteoDescuentos;
import com.backend.catalogo.producto.dto.ProductoDtos.BloqueCategoria;
import com.backend.catalogo.producto.dto.ProductoDtos.ConteosDescuento;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaDescuentos;
import com.backend.catalogo.producto.dto.ProductoDtos.PortadaResponse;
import com.backend.catalogo.producto.dto.ProductoDtos.LineaPrecio;
import com.backend.catalogo.inventario.RegistroStock;
import com.backend.catalogo.inventario.ReservaStockRepository;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaResponse;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import com.backend.catalogo.producto.dto.ProductoDtos.Facetas;
import com.backend.catalogo.producto.dto.ProductoDtos.FacetaAtributo;
import com.backend.catalogo.producto.dto.ProductoDtos.FacetaMarca;
import com.backend.catalogo.producto.dto.ProductoDtos.FacetaValor;
import com.backend.shared.config.CacheConfig;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.metricas.MetricasSeguridad;
import com.backend.shared.error.RecursoNoEncontradoException;
import com.backend.catalogo.valoracion.ValoracionRepository;
import com.backend.catalogo.valoracion.ValoracionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class ProductoService {

    private final ProductoRepository repositorio;
    private final CategoriaService categoriaService;
    private final MarcaService marcaService;
    private final ValoracionService valoracionService;
    private final MetricasSeguridad metricas;
    private final RegistroStock registroStock;
    private final ReservaStockRepository reservas;
    private final FichaTecnica fichaTecnica;
    private final TiendaAfiliadaRepository tiendas;

    /** Cuántas ofertas caben en el carrusel de la portada. */
    private static final int MAX_OFERTAS_PORTADA = 24;

    /** Cuántos productos se enseñan por categoría en la portada. */
    private static final int PRODUCTOS_POR_BLOQUE = 12;

    /** Cuántos van en «Productos Top». */
    private static final int DESTACADOS_PORTADA = 10;

    /**
     * La vitrina, por páginas.
     *
     * <p>Devolvía una lista con TODO el catálogo aprobado. Era la respuesta más
     * pesada del endpoint más visitado y crecía con la tienda aunque la pantalla
     * que la consumía enseñara siempre lo mismo.
     */
    public PaginaResponse<ProductoResponse> listar(String busqueda, int page, int size) {
        Pageable pagina = PageRequest.of(page, size);

        Page<Producto> productos = (busqueda == null || busqueda.isBlank())
                ? repositorio.listarConRelaciones(pagina)
                : repositorio.buscarPorTexto(busqueda.trim(), pagina);

        return aPagina(productos);
    }

    /**
     * Búsqueda y navegación con filtros, orden y paginación, todo en la BASE.
     *
     * <p>La secuencia es la que exige el bloque: filtrar el catálogo entero,
     * ordenar, paginar y solo entonces cargar las entidades de la página. Nada
     * de traerse todo y filtrar en memoria.
     *
     * <p>Sirve igual para la búsqueda (texto) y para la categoría (slug): son
     * el mismo problema con un predicado de más. Sin filtros ni texto ni slug,
     * devuelve la vitrina igual que {@link #listar}, así el contrato viejo se
     * conserva.
     *
     * @param texto términos de búsqueda, o {@code null}
     * @param slug categoría, o {@code null}
     */
    /*
     * <p>Cacheado un minuto, con la petición entera como clave. Un listado de
     * categoría o una búsqueda no dependen de quién pregunta, y son tres o
     * cuatro viajes a la base cada uno; la segunda persona que abra «Laptops»
     * en ese minuto no debería pagarlos otra vez. Las escrituras de producto
     * vacían la caché igual que la portada.
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.LISTADOS,
            key = "'p|' + #texto + '|' + #slug + '|' + #filtro + '|' + #page + '|' + #size")
    public PaginaResponse<ProductoResponse> buscar(String texto, String slug,
            FiltroProductos filtro, int page, int size) {

        Pageable pagina = PageRequest.of(page, size, filtro.comoSort());
        Page<Long> ids = repositorio.filtrar(
                limpiar(texto), slug == null, rama(slug), filtro.precioMin(), filtro.precioMax(),
                filtro.sinMarcas(), filtro.marcasParaConsulta(), filtro.soloDisponibles(),
                filtro.numCodigos(), filtro.atributosParaConsulta(), pagina);

        List<ProductoResponse> contenido = enOrden(ids.getContent());
        return new PaginaResponse<>(contenido, ids.getNumber(), ids.getSize(),
                ids.getTotalElements(), ids.getTotalPages());
    }

    /**
     * Las facetas del MISMO conjunto filtrado, para el rail de filtros.
     *
     * <p>Se cuentan sobre todos los resultados, no sobre la página: se piden
     * los IDs del conjunto entero —enteros, no entidades— y se agrega sobre
     * ellos. Si el conjunto es vacío, no hay nada que ofrecer.
     */
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.LISTADOS, key = "'f|' + #texto + '|' + #slug + '|' + #filtro")
    public Facetas facetas(String texto, String slug, FiltroProductos filtro) {
        List<Long> ids = repositorio.filtrarTodos(
                limpiar(texto), slug == null, rama(slug), filtro.precioMin(), filtro.precioMax(),
                filtro.sinMarcas(), filtro.marcasParaConsulta(), filtro.soloDisponibles(),
                filtro.numCodigos(), filtro.atributosParaConsulta());

        if (ids.isEmpty()) {
            return new Facetas(0, 0, List.of(), List.of());
        }

        List<FacetaMarca> marcas = repositorio.conteoMarcas(ids).stream()
                .map(f -> new FacetaMarca(((Number) f[0]).longValue(), (String) f[1],
                        ((Number) f[2]).longValue()))
                .toList();

        // Los valores de cada atributo se agrupan bajo su codigo, conservando el
        // orden que ya trajo la consulta (por nombre, luego por conteo).
        Map<String, FacetaAtributo> porCodigo = new LinkedHashMap<>();
        for (Object[] f : repositorio.conteoAtributos(ids)) {
            String codigo = (String) f[0];
            String nombre = (String) f[1];
            String unidad = (String) f[2];
            FacetaValor valor = new FacetaValor((String) f[3], ((Number) f[4]).longValue());
            porCodigo.computeIfAbsent(codigo,
                    c -> new FacetaAtributo(codigo, nombre, unidad, new ArrayList<>()))
                    .valores().add(valor);
        }

        return new Facetas(ids.size(), repositorio.contarDisponibles(ids),
                marcas, List.copyOf(porCodigo.values()));
    }

    /** La categoría pedida y sus descendientes; sin categoría, la consulta no mira la lista. */
    private List<Long> rama(String slug) {
        return slug == null ? List.of() : categoriaService.rama(slug);
    }

    /** Carga las entidades de la página conservando el orden que dio la base. */
    private List<ProductoResponse> enOrden(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Producto> porId = repositorio.buscarConImagenes(ids).stream()
                .collect(Collectors.toMap(Producto::getId, prod -> prod));
        return aRespuestas(ids.stream().map(porId::get).filter(Objects::nonNull).toList());
    }

    private String limpiar(String texto) {
        return (texto == null || texto.isBlank()) ? null : texto.trim();
    }

    /**
     * Los que tienen descuento vigente ahora mismo, como mucho {@code limite}.
     *
     * <p>El filtro es una consulta y no un `filter` sobre el catálogo completo:
     * tanto la portada como el chatbot se traían todos los productos para
     * quedarse con un puñado que estuviera en oferta.
     */
    public List<ProductoResponse> ofertas(int limite) {
        return aRespuestas(repositorio.listarEnOferta(Instant.now(), PageRequest.of(0, limite)));
    }

    /**
     * Lo que enseña la portada, resuelto en el servidor y acotado.
     *
     * <p>Las tres listas se calculaban en el navegador a partir del catálogo
     * completo: los diez primeros, los que tuvieran descuento vigente y doce por
     * categoría. Ninguna necesitaba el catálogo entero, y el catálogo entero es
     * justo lo que se descargaba.
     */
    /*
     * <p>Una transacción y un puñado de consultas. Antes eran 64 consultas en
     * 64 transacciones —una por categoría, y las colecciones de cada bloque por
     * separado— que contra una base a ~130 ms de distancia sumaban ocho
     * segundos de portada. Ahora: los ids de todos los bloques salen de UNA
     * consulta con ventana, las entidades se cargan en bloque y las
     * valoraciones se resumen en una sola pasada.
     */
    @Transactional(readOnly = true)
    @Cacheable(CacheConfig.PORTADA)
    public PortadaResponse portada() {
        List<Producto> destacados = repositorio
                .listarConRelaciones(PageRequest.of(0, DESTACADOS_PORTADA)).getContent();

        List<ProductoResponse> ofertas = ofertas(MAX_OFERTAS_PORTADA);

        Map<Long, List<Long>> idsPorCategoria = new LinkedHashMap<>();
        for (Object[] fila : repositorio.primerosPorCategoria(PRODUCTOS_POR_BLOQUE)) {
            idsPorCategoria.computeIfAbsent(((Number) fila[1]).longValue(), k -> new ArrayList<>())
                    .add(((Number) fila[0]).longValue());
        }
        Map<Long, ProductoResponse> porId = enOrden(idsPorCategoria.values().stream()
                .flatMap(List::stream).toList()).stream()
                .collect(Collectors.toMap(ProductoResponse::id, r -> r));

        // En el orden de las categorías, como siempre; sin productos, sin bloque.
        List<BloqueCategoria> bloques = categoriaService.listar().stream()
                .map(categoria -> new BloqueCategoria(categoria,
                        idsPorCategoria.getOrDefault(categoria.id(), List.of()).stream()
                                .map(porId::get).filter(Objects::nonNull).toList()))
                .filter(bloque -> !bloque.productos().isEmpty())
                .toList();

        return new PortadaResponse(aRespuestas(destacados), ofertas, bloques);
    }

    // La ficha es la misma para todos y son cuatro viajes: un minuto en memoria. Salvo la
    // que aún no está aprobada, que solo la puede ver su dueño o el personal.
    @Cacheable(cacheNames = CacheConfig.LISTADOS, key = "'d|' + #id",
            unless = "!#result.estadoModeracion().esVisibleAlPublico()")
    public ProductoResponse obtener(Long id) {
        Producto producto = repositorio.buscarConRelaciones(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto " + id + " no encontrado"));

        ValoracionRepository.ResumenValoracion resumen = resumenDe(List.of(id)).get(id);
        return aRespuesta(producto, Instant.now(), resumen);
    }

    /** Lo que un vendedor tiene a la venta, para la página de su tienda. */
    public PaginaResponse<ProductoResponse> deVendedor(Long propietarioId,
            FiltroProductos.Orden orden, int page, int size) {
        FiltroProductos filtro = new FiltroProductos(null, null, null, null, false, orden);
        Page<Long> ids = repositorio.idsEnVentaDe(propietarioId,
                PageRequest.of(page, size, filtro.comoSort()));
        return new PaginaResponse<>(enOrden(ids.getContent()), ids.getNumber(), ids.getSize(),
                ids.getTotalElements(), ids.getTotalPages());
    }

    public PaginaResponse<ProductoResponse> listarPorCategoria(String slug, int page, int size) {
        List<Long> rama = categoriaService.rama(slug);
        if (rama.isEmpty()) {
            throw new RecursoNoEncontradoException("Categoría '" + slug + "' no encontrada");
        }

        // Paso 1: paginar por IDs (sin JOIN FETCH de imágenes, que rompe LIMIT/OFFSET).
        Page<Producto> pagina = repositorio.listarPorCategorias(rama, PageRequest.of(page, size));

        // Paso 2: cargar las entidades completas con galería de imágenes.
        List<Long> ids = pagina.getContent().stream().map(Producto::getId).toList();
        List<Producto> conImagenes = ids.isEmpty()
                ? List.of()
                : repositorio.buscarConImagenes(ids);

        // Mantener el orden de la paginación (los IDs vienen ordenados por la query).
        Map<Long, Producto> porId = conImagenes.stream()
                .collect(Collectors.toMap(Producto::getId, p -> p));
        List<Producto> ordenados = ids.stream()
                .map(porId::get)
                .filter(Objects::nonNull)
                .toList();

        return new PaginaResponse<>(
                aRespuestas(ordenados),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages());
    }

    /**
     * El listado del panel de descuentos: página y conteos, en un viaje.
     *
     * <p>El panel se traía el catálogo completo y hacía aquí los cuatro filtros
     * y los cuatro conteos. Con unos miles de productos eran varios megas por
     * abrir la pantalla, y una tabla que el navegador tenía que pintar entera.
     */
    public PaginaDescuentos paraDescuentos(String estado, Long categoriaId, Long marcaId,
            String texto, int page, int size) {

        Instant ahora = Instant.now();
        String busqueda = (texto == null || texto.isBlank()) ? null : texto.trim();

        Page<Producto> pagina = repositorio.listarParaDescuentos(
                estado, categoriaId, marcaId, busqueda, ahora, PageRequest.of(page, size));

        ConteoDescuentos conteo = repositorio.contarPorEstadoDeDescuento(ahora);

        return new PaginaDescuentos(
                aRespuestas(pagina.getContent()),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages(),
                new ConteosDescuento(conteo.getTodos(), conteo.getActivos(),
                        conteo.getProgramados(), conteo.getInactivos()));
    }

    /**
     * Los productos indicados, EN EL ORDEN PEDIDO.
     *
     * <p>Lo usa el descubrimiento: el recomendador decide un orden por score y
     * necesita hidratarlo sin perderlo. `buscarConImagenes` devuelve lo que hay,
     * en el orden que quiera la base, así que se reordena aquí.
     *
     * <p>Reutiliza `aRespuestas`, de modo que estos productos llegan con la
     * misma forma —valoraciones, oferta vigente, galería— que los del catálogo.
     * Duplicar el mapeo habría hecho que las tarjetas del Home se comportaran
     * distinto que las del listado.
     */
    public List<ProductoResponse> porIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Producto> porId = repositorio.buscarConImagenes(ids).stream()
                .collect(Collectors.toMap(Producto::getId, p -> p));
        return aRespuestas(ids.stream().map(porId::get).filter(Objects::nonNull).toList());
    }

    /** Traduce una página de JPA a la forma que espera el frontend. */
    private PaginaResponse<ProductoResponse> aPagina(Page<Producto> pagina) {
        return new PaginaResponse<>(
                aRespuestas(pagina.getContent()),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages());
    }

    /** Lo usa `compras`, vía CatalogoInterno, para calcular el total en el servidor. */
    public List<LineaPrecio> precios(List<Long> ids) {
        return repositorio.findByIdIn(ids).stream().map(LineaPrecio::desde).toList();
    }

    private List<ProductoResponse> aRespuestas(List<Producto> productos) {
        Instant ahora = Instant.now();
        Map<Long, ValoracionRepository.ResumenValoracion> resumenes =
                resumenDe(productos.stream().map(Producto::getId).toList());
        return productos.stream()
                .map(p -> aRespuesta(p, ahora, resumenes.get(p.getId())))
                .toList();
    }

    private ProductoResponse aRespuesta(Producto p, Instant ahora,
            ValoracionRepository.ResumenValoracion resumen) {
        return ProductoResponse.desde(p, ahora,
                resumen == null ? null : resumen.getPromedio(),
                resumen == null ? null : resumen.getCantidad());
    }

    private Map<Long, ValoracionRepository.ResumenValoracion> resumenDe(List<Long> productoIds) {
        return valoracionService.resumenPorProductos(productoIds);
    }

    /**
     * Aplica un descuento (porcentaje o monto) a un lote de productos. El
     * precio de oferta se calcula y guarda en el momento; `precio` (el de
     * lista) no cambia, para poder mostrar el "antes" en la tienda.
     */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public List<ProductoResponse> aplicarDescuento(AplicarDescuentoRequest dto) {
        if (dto.fin().isBefore(dto.inicio())) {
            throw new ConflictoException("La fecha de fin debe ser posterior a la de inicio");
        }
        if (!"PORCENTAJE".equals(dto.tipo()) && !"MONTO".equals(dto.tipo())) {
            throw new ConflictoException("Tipo de descuento no válido");
        }

        // Deduplicar IDs: findAllById ya lo hace internamente, pero el check
        // de tamaño fallaría si la lista original tiene duplicados.
        List<Long> idsUnicos = dto.productoIds().stream().distinct().toList();

        List<Producto> productos = repositorio.findAllById(idsUnicos);
        if (productos.size() != idsUnicos.size()) {
            throw new RecursoNoEncontradoException("Algunos productos no existen");
        }

        BigDecimal cien = new BigDecimal("100");
        for (Producto p : productos) {
            BigDecimal oferta = "PORCENTAJE".equals(dto.tipo())
                    ? p.getPrecio()
                            .multiply(BigDecimal.ONE
                                    .subtract(dto.valor().divide(cien, 10, RoundingMode.HALF_UP)))
                            .setScale(2, RoundingMode.HALF_UP)
                    : p.getPrecio().subtract(dto.valor()).setScale(2, RoundingMode.HALF_UP);

            if (oferta.compareTo(BigDecimal.ZERO) < 0) {
                throw new ConflictoException(
                        "El descuento no puede superar el precio de '" + p.getName() + "'");
            }

            p.setPrecioOferta(oferta);
            p.setDescuentoTipo(dto.tipo());
            p.setDescuentoValor(dto.valor());
            p.setOfertaInicio(dto.inicio());
            p.setOfertaFin(dto.fin());
        }

        return productos.stream().map(ProductoResponse::desde).toList();
    }

    /** Quita el descuento del lote indicado; el precio de lista queda vigente. */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public List<ProductoResponse> quitarDescuento(List<Long> productoIds) {
        List<Producto> productos = repositorio.findAllById(productoIds);
        for (Producto p : productos) {
            p.setPrecioOferta(null);
            p.setDescuentoTipo(null);
            p.setDescuentoValor(null);
            p.setOfertaInicio(null);
            p.setOfertaFin(null);
        }
        return productos.stream().map(ProductoResponse::desde).toList();
    }

    /**
     * Alta desde el panel: producto de la tienda, sin dueño y ya publicado.
     * Para el alta de un colaborador está {@link #crearComoColaborador}.
     */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse crear(ProductoRequest dto, Long usuarioId) {
        Producto producto = Producto.builder()
                .name(dto.name())
                .description(dto.description())
                .specifications(dto.specifications())
                .precio(dto.precio())
                .stock(dto.stock() == null ? 0 : dto.stock())
                .categoria(categoriaService.buscar(dto.categoriaId()))
                .marca(dto.marcaId() != null ? marcaService.buscar(dto.marcaId()) : null)
                .build();
        aplicarImagenes(producto, dto.imagenes());
        fichaTecnica.aplicar(producto);

        return ProductoResponse.desde(guardarNuevo(producto, usuarioId));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse actualizar(Long id, ProductoRequest dto) {
        Producto producto = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto " + id + " no encontrado"));

        producto.setName(dto.name());
        producto.setDescription(dto.description());
        producto.setSpecifications(dto.specifications());
        producto.setPrecio(dto.precio());
        producto.setCategoria(categoriaService.buscar(dto.categoriaId()));
        producto.setMarca(dto.marcaId() != null ? marcaService.buscar(dto.marcaId()) : null);
        aplicarImagenes(producto, dto.imagenes());
        fichaTecnica.aplicar(producto);

        return ProductoResponse.desde(repositorio.save(producto));
    }


    /* ── Productos de colaborador (SZ-B08) ── */

    /**
     * Tope de productos por colaborador.
     *
     * <p>No es una regla de negocio caprichosa: sin tope, una cuenta aprobada
     * puede llenar la cola de moderación de basura y dejar a los demás sin que
     * nadie les revise nada. El número es alto para no estorbar a quien vende de
     * verdad.
     */
    private static final long MAXIMO_POR_COLABORADOR = 200;

    /** Lo que ve el colaborador en su panel: todo lo suyo, aprobado o no. */
    public List<ProductoResponse> mios(Long propietarioId) {
        return aRespuestas(repositorio.listarDelPropietario(propietarioId));
    }

    /** La cola de revisión. Lo más antiguo primero. */
    public List<ProductoResponse> enModeracion(EstadoModeracion estado) {
        return aRespuestas(repositorio.listarPorEstadoModeracion(
                estado == null ? EstadoModeracion.PENDIENTE : estado));
    }

    /**
     * Publica un producto a nombre de un colaborador. Nace PENDIENTE: nadie
     * publica en la tienda sin que lo mire una persona.
     */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse crearComoColaborador(Long propietarioId, ProductoRequest dto) {
        exigirTiendaActiva(propietarioId);
        if (repositorio.countByPropietarioId(propietarioId) >= MAXIMO_POR_COLABORADOR) {
            throw new ConflictoException(
                    "Has alcanzado el máximo de %d productos. Elimina alguno para publicar otro."
                            .formatted(MAXIMO_POR_COLABORADOR));
        }

        Producto producto = Producto.builder()
                .name(dto.name())
                .description(dto.description())
                .specifications(dto.specifications())
                .precio(dto.precio())
                .stock(dto.stock() == null ? 0 : dto.stock())
                .categoria(categoriaService.buscar(dto.categoriaId()))
                .marca(dto.marcaId() != null ? marcaService.buscar(dto.marcaId()) : null)
                .propietarioId(propietarioId)
                .build();
        producto.enviarAModeracion();
        aplicarImagenes(producto, dto.imagenes());
        fichaTecnica.aplicar(producto);

        log.info("Producto de colaborador {} enviado a moderación", propietarioId);
        return ProductoResponse.desde(guardarNuevo(producto, propietarioId));
    }

    private Producto guardarNuevo(Producto producto, Long usuarioId) {
        Producto guardado = repositorio.save(producto);
        registroStock.alta(guardado, usuarioId);
        return guardado;
    }

    /**
     * Edita un producto propio. <b>Vuelve a PENDIENTE.</b>
     *
     * <p>Eso es lo que hace útil la moderación: si al editar conservara el visto
     * bueno, bastaría con publicar algo inocuo, esperar la aprobación y cambiarlo
     * después por otra cosa.
     */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse actualizarComoColaborador(Long id, Long propietarioId, ProductoRequest dto) {
        Producto producto = exigirPropio(id, propietarioId);
        exigirTiendaActiva(propietarioId);

        producto.setName(dto.name());
        producto.setDescription(dto.description());
        producto.setSpecifications(dto.specifications());
        producto.setPrecio(dto.precio());
        producto.setCategoria(categoriaService.buscar(dto.categoriaId()));
        producto.setMarca(dto.marcaId() != null ? marcaService.buscar(dto.marcaId()) : null);
        aplicarImagenes(producto, dto.imagenes());
        fichaTecnica.aplicar(producto);
        producto.enviarAModeracion();

        return ProductoResponse.desde(repositorio.save(producto));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public void eliminarComoColaborador(Long id, Long propietarioId) {
        Producto producto = exigirPropio(id, propietarioId);
        exigirSinVentas(id);
        repositorio.delete(producto);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse aprobarModeracion(Long id, Long moderadorId) {
        Producto producto = buscarParaModerar(id);
        // Aprobarlo lo pondría a la venta en una tienda que se retiró.
        if (tiendas.findByPropietarioId(producto.getPropietarioId())
                .filter(t -> !t.estaActiva()).isPresent()) {
            throw new ConflictoException("La tienda de este vendedor está suspendida");
        }
        producto.aprobarModeracion(moderadorId);
        log.info("Producto {} aprobado por {}", id, moderadorId);
        metricas.moderacionProducto("aprobado");
        return ProductoResponse.desde(repositorio.save(producto));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public ProductoResponse rechazarModeracion(Long id, Long moderadorId, String motivo) {
        Producto producto = buscarParaModerar(id);
        producto.rechazarModeracion(moderadorId, motivo);
        log.info("Producto {} rechazado por {}", id, moderadorId);
        // Una tasa de rechazo alta avisa de dos cosas posibles: colaboradores
        // que no entienden qué se pide, o alguien colando basura.
        metricas.moderacionProducto("rechazado");
        return ProductoResponse.desde(repositorio.save(producto));
    }

    /**
     * El producto tiene que existir Y ser suyo.
     *
     * <p>Se responde 404 y no 403 cuando es de otro: un 403 confirmaría que ese
     * id existe, y probando números se sabría qué publica la competencia antes de
     * que se apruebe.
     */
    private Producto exigirPropio(Long id, Long propietarioId) {
        Producto producto = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto " + id + " no encontrado"));

        if (!producto.perteneceA(propietarioId)) {
            throw new RecursoNoEncontradoException("Producto " + id + " no encontrado");
        }
        return producto;
    }

    /** Quien compra tiene que poder ver a quién le compra: sin tienda no se publica. */
    private void exigirTiendaActiva(Long propietarioId) {
        TiendaAfiliada tienda = tiendas.findByPropietarioId(propietarioId)
                .orElseThrow(() -> new ConflictoException("Primero crea tu tienda en «Mi tienda»"));
        if (!tienda.estaActiva()) {
            throw new ConflictoException("Tu tienda está suspendida y no puede publicar ni editar productos");
        }
    }

    private Producto buscarParaModerar(Long id) {
        Producto producto = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto " + id + " no encontrado"));

        if (producto.esDeLaTienda()) {
            throw new ConflictoException("Los productos de la tienda no pasan por moderación");
        }
        return producto;
    }

    /**
     * Reemplaza la galería del producto. La primera imagen queda también en
     * `imageUrl` (imagen principal) para no romper tarjetas ni el carrito, que
     * consumen una única imagen.
     *
     * Las filas existentes se REUTILIZAN en vez de borrarlas y volver a
     * insertarlas: dentro de un mismo flush Hibernate emite los INSERT antes que
     * los DELETE, así que un `clear()` + `add()` chocaba contra el índice único
     * `uk_producto_imagen_producto_posicion` y la edición moría con un 409.
     */
    private void aplicarImagenes(Producto producto, List<String> urls) {
        List<String> limpias = urls == null ? List.of()
                : urls.stream().map(String::trim).filter(u -> !u.isBlank()).toList();

        List<ProductoImagen> actuales = producto.getImagenes();

        for (int i = 0; i < limpias.size(); i++) {
            if (i < actuales.size()) {
                ProductoImagen existente = actuales.get(i);
                existente.setUrl(limpias.get(i));
                existente.setPosicion(i);
            } else {
                actuales.add(ProductoImagen.builder()
                        .producto(producto)
                        .url(limpias.get(i))
                        .posicion(i)
                        .build());
            }
        }

        // Las que sobran desaparecen por orphanRemoval.
        if (actuales.size() > limpias.size()) {
            actuales.subList(limpias.size(), actuales.size()).clear();
        }

        producto.setImageUrl(limpias.isEmpty() ? null : limpias.get(0));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS}, allEntries = true)
    public void eliminar(Long id) {
        if (!repositorio.existsById(id)) {
            throw new RecursoNoEncontradoException("Producto " + id + " no encontrado");
        }
        exigirSinVentas(id);
        repositorio.deleteById(id);
    }

    private void exigirSinVentas(Long id) {
        if (reservas.existsByProductoId(id)) {
            throw new ConflictoException("Este producto ya tiene ventas y no se puede borrar. "
                    + "Para retirarlo, deja su stock en 0.");
        }
    }
}
