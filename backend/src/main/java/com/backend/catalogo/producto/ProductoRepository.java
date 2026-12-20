package com.backend.catalogo.producto;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.ConteoTienda;
import com.backend.catalogo.inventario.dto.InventarioDtos.ItemInventario;
import com.backend.catalogo.inventario.dto.InventarioDtos.ResumenInventario;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

public interface ProductoRepository extends JpaRepository<Producto, Long> {

    /**
     * `JOIN FETCH` en todas las lecturas de listado: sin esto cada producto
     * dispara dos consultas extra (categoría y marca), que era el N+1 que
     * tenía la portada del monolito.
     */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.id = :id
            """)
    Optional<Producto> buscarConRelaciones(@Param("id") Long id);

    @Query(value = """
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria c
            LEFT JOIN FETCH p.marca
            WHERE c.id IN :categorias
              AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            ORDER BY p.id
            """,
            countQuery = """
                    SELECT COUNT(p) FROM Producto p
                    WHERE p.categoria.id IN :categorias
                      AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                    """)
    Page<Producto> listarPorCategorias(@Param("categorias") List<Long> categorias, Pageable pageable);

    /**
     * La vitrina, por páginas.
     *
     * <p>Antes esto devolvía una {@code List} con TODO el catálogo aprobado, y
     * era la respuesta más pesada del endpoint más visitado: la portada se
     * descargaba cada producto de la tienda para enseñar diez, y el panel de
     * administración lo mismo para pintar una tabla.
     *
     * <p><b>El {@code ORDER BY} es lo que hace que paginar signifique algo.</b>
     * Sin él Postgres no promete ningún orden entre dos consultas, así que la
     * página 2 podía repetir productos de la página 1 y saltarse otros que no
     * aparecían en ninguna. No se nota con pocos productos y empieza a doler
     * justo cuando la tienda crece.
     */
    @Query(value = """
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            ORDER BY p.id
            """,
            countQuery = """
                    SELECT COUNT(p) FROM Producto p
                    WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                    """)
    Page<Producto> listarConRelaciones(Pageable pageable);

    @Query(value = """
            SELECT p FROM Producto p LEFT JOIN p.marca m
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
              AND (LOWER(p.name) LIKE LOWER(CONCAT('%', :texto, '%'))
                   OR LOWER(p.description) LIKE LOWER(CONCAT('%', :texto, '%'))
                   OR LOWER(p.categoria.name) LIKE LOWER(CONCAT('%', :texto, '%'))
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :texto, '%')))
            ORDER BY p.id
            """,
            countQuery = """
                    SELECT COUNT(p) FROM Producto p LEFT JOIN p.marca m
                    WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                      AND (LOWER(p.name) LIKE LOWER(CONCAT('%', :texto, '%'))
                           OR LOWER(p.description) LIKE LOWER(CONCAT('%', :texto, '%'))
                           OR LOWER(p.categoria.name) LIKE LOWER(CONCAT('%', :texto, '%'))
                           OR LOWER(m.name) LIKE LOWER(CONCAT('%', :texto, '%')))
                    """)
    Page<Producto> buscarPorTexto(@Param("texto") String texto, Pageable pageable);

    /**
     * Lo que tiene descuento vigente AHORA, para el carrusel de ofertas.
     *
     * <p>El filtro va aquí y no en el navegador: la portada se traía el catálogo
     * entero para quedarse con los que estaban en oferta, que suelen ser un
     * puñado. La vigencia es la misma regla que aplica {@code precioEfectivo}:
     * hay precio de oferta y la fecha de hoy cae dentro, con los extremos
     * abiertos cuando no se han fijado.
     */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
              AND p.precioOferta IS NOT NULL
              AND (p.ofertaInicio IS NULL OR p.ofertaInicio <= :ahora)
              AND (p.ofertaFin IS NULL OR p.ofertaFin >= :ahora)
            ORDER BY p.id
            """)
    List<Producto> listarEnOferta(@Param("ahora") Instant ahora, Pageable pageable);

    /** Los N primeros de una categoría, para los bloques de la portada. */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria c
            LEFT JOIN FETCH p.marca
            WHERE c.id = :categoriaId
              AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            ORDER BY p.id
            """)
    List<Producto> listarDeCategoria(@Param("categoriaId") Long categoriaId, Pageable pageable);

    /**
     * Los primeros {@code porCategoria} productos aprobados de CADA categoría, en
     * una sola consulta. Filas [id, categoriaId].
     *
     * <p>La portada los pedía con una consulta por categoría: diecisiete viajes
     * a una base que está a ~130 ms, más las colecciones de cada uno. Con una
     * ventana ({@code ROW_NUMBER() OVER (PARTITION BY categoria)}) Postgres los
     * recorta todos de una vez y aquí solo quedan los ids; las entidades se
     * cargan después en bloque con {@link #buscarConImagenes}.
     */
    @Query(value = """
            SELECT id, categoria_id
              FROM (SELECT p.id, p.categoria_id,
                           ROW_NUMBER() OVER (PARTITION BY p.categoria_id ORDER BY p.id) AS n
                      FROM catalogo.producto p
                     WHERE p.estado_moderacion = 'APROBADO') t
             WHERE n <= :porCategoria
             ORDER BY categoria_id, id
            """, nativeQuery = true)
    List<Object[]> primerosPorCategoria(@Param("porCategoria") int porCategoria);

    /* ── Panel de descuentos ── */

    /**
     * El listado del panel de descuentos, con sus cuatro filtros en el servidor.
     *
     * <p>Se filtraba entero en el navegador sobre el catálogo completo. Los
     * cuatro filtros van opcionales: un {@code null} desactiva el suyo, que es
     * el idioma de JPQL para esto y evita tener cuatro consultas casi iguales.
     *
     * <p>El estado del descuento es la misma regla que aplica la tienda:
     * <b>activo</b> si hay precio de oferta y hoy cae dentro de la vigencia,
     * <b>programado</b> si la vigencia aún no ha empezado, e <b>inactivo</b> si
     * no hay descuento o ya venció.
     */
    @Query(value = """
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
              AND (:categoriaId IS NULL OR p.categoria.id = :categoriaId)
              AND (:marcaId IS NULL OR p.marca.id = :marcaId)
              AND (:texto IS NULL
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:texto AS String), '%')))
              AND (:estado = 'todos'
                   OR (:estado = 'activo' AND p.precioOferta IS NOT NULL
                       AND (p.ofertaInicio IS NULL OR p.ofertaInicio <= :ahora)
                       AND (p.ofertaFin IS NULL OR p.ofertaFin >= :ahora))
                   OR (:estado = 'programado' AND p.precioOferta IS NOT NULL
                       AND p.ofertaInicio IS NOT NULL AND p.ofertaInicio > :ahora)
                   OR (:estado = 'inactivo' AND (p.precioOferta IS NULL
                       OR (p.ofertaFin IS NOT NULL AND p.ofertaFin < :ahora))))
            ORDER BY p.id
            """,
            countQuery = """
                    SELECT COUNT(p) FROM Producto p
                    WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                      AND (:categoriaId IS NULL OR p.categoria.id = :categoriaId)
                      AND (:marcaId IS NULL OR p.marca.id = :marcaId)
                      AND (:texto IS NULL
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:texto AS String), '%')))
                      AND (:estado = 'todos'
                           OR (:estado = 'activo' AND p.precioOferta IS NOT NULL
                               AND (p.ofertaInicio IS NULL OR p.ofertaInicio <= :ahora)
                               AND (p.ofertaFin IS NULL OR p.ofertaFin >= :ahora))
                           OR (:estado = 'programado' AND p.precioOferta IS NOT NULL
                               AND p.ofertaInicio IS NOT NULL AND p.ofertaInicio > :ahora)
                           OR (:estado = 'inactivo' AND (p.precioOferta IS NULL
                               OR (p.ofertaFin IS NOT NULL AND p.ofertaFin < :ahora))))
                    """)
    Page<Producto> listarParaDescuentos(
            @Param("estado") String estado,
            @Param("categoriaId") Long categoriaId,
            @Param("marcaId") Long marcaId,
            @Param("texto") String texto,
            @Param("ahora") Instant ahora,
            Pageable pageable);

    /**
     * Cuántos hay en cada sección, sobre TODO el catálogo aprobado.
     *
     * <p>Deliberadamente sin los filtros de la pantalla: las pestañas cuentan
     * el catálogo entero, igual que cuando esto se calculaba en el navegador.
     * Si contaran lo filtrado, el número bailaría al escribir en el buscador y
     * dejaría de servir para lo que sirve, que es saber cuánto hay de cada cosa.
     *
     * <p>El `COALESCE` no es adorno: sin filas, `SUM` devuelve null y el
     * conteo llegaría vacío en vez de en cero.
     */
    @Query("""
            SELECT
              COALESCE(SUM(CASE WHEN p.precioOferta IS NOT NULL
                                 AND (p.ofertaInicio IS NULL OR p.ofertaInicio <= :ahora)
                                 AND (p.ofertaFin IS NULL OR p.ofertaFin >= :ahora)
                            THEN 1 ELSE 0 END), 0) AS activos,
              COALESCE(SUM(CASE WHEN p.precioOferta IS NOT NULL
                                 AND p.ofertaInicio IS NOT NULL AND p.ofertaInicio > :ahora
                            THEN 1 ELSE 0 END), 0) AS programados,
              COALESCE(SUM(CASE WHEN p.precioOferta IS NULL
                                 OR (p.ofertaFin IS NOT NULL AND p.ofertaFin < :ahora)
                            THEN 1 ELSE 0 END), 0) AS inactivos,
              COUNT(p) AS todos
            FROM Producto p
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            """)
    ConteoDescuentos contarPorEstadoDeDescuento(@Param("ahora") Instant ahora);

    /** Proyección de los cuatro conteos del panel de descuentos. */
    interface ConteoDescuentos {
        long getActivos();

        long getProgramados();

        long getInactivos();

        long getTodos();
    }

    List<Producto> findByIdIn(List<Long> ids);

    /**
     * Carga productos con galería completa para una página ya resuelta.
     *
     * <p>La query paginada no puede hacer JOIN FETCH de `imagenes` porque
     * multiplica las filas y rompe LIMIT/OFFSET. En su lugar se pagina con
     * IDs y se cargan las entidades completas aquí.
     */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            LEFT JOIN FETCH p.imagenes
            WHERE p.id IN :ids
            """)
    List<Producto> buscarConImagenes(@Param("ids") List<Long> ids);

    /** Bloqueo pesimista para el descuento de stock desde el servicio de compras. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Producto p WHERE p.id = :id")
    Optional<Producto> buscarParaActualizarStock(@Param("id") Long id);

    String FILTRO_INVENTARIO = """
            WHERE LOCATE(LOWER(:texto), LOWER(p.name)) > 0
              AND (:situacion = 'TODO'
                   OR (:situacion = 'AGOTADO' AND p.stock = 0)
                   OR (:situacion = 'BAJO' AND p.stock > 0 AND p.stock <= p.stockMinimo)
                   OR (:situacion = 'NORMAL' AND p.stock > p.stockMinimo))
            """;

    /** El panel de inventario. {@code situacion}: TODO, AGOTADO, BAJO o NORMAL. */
    @Query(value = """
            SELECT new com.backend.catalogo.inventario.dto.InventarioDtos$ItemInventario(
                p.id, p.name, p.imageUrl, p.stock,
                (SELECT COALESCE(SUM(r.cantidad), 0L) FROM ReservaStock r
                 WHERE r.productoId = p.id
                   AND r.estado = com.backend.catalogo.inventario.ReservaStock$Estado.ACTIVA),
                p.stockMinimo)
            FROM Producto p
            """ + FILTRO_INVENTARIO + " ORDER BY p.stock, p.id",
            countQuery = "SELECT COUNT(p) FROM Producto p " + FILTRO_INVENTARIO)
    Page<ItemInventario> listarInventario(@Param("texto") String texto,
            @Param("situacion") String situacion, Pageable pagina);

    @Query("""
            SELECT new com.backend.catalogo.inventario.dto.InventarioDtos$ResumenInventario(
                COUNT(p), COALESCE(SUM(p.stock), 0L),
                COALESCE(SUM(CASE WHEN p.stock > 0 AND p.stock <= p.stockMinimo THEN 1 ELSE 0 END), 0L),
                COALESCE(SUM(CASE WHEN p.stock = 0 THEN 1 ELSE 0 END), 0L))
            FROM Producto p
            """)
    ResumenInventario resumenInventario();

    boolean existsByCategoriaId(Long categoriaId);

    boolean existsByMarcaId(Long marcaId);

    /* ── Productos de colaborador (SZ-B08) ── */

    /**
     * Lo que ve el colaborador en su panel: todo lo suyo, esté aprobado o no.
     *
     * <p>A diferencia de las de arriba, esta NO filtra por estado: el dueño tiene
     * que ver sus rechazados para saber qué corregir.
     */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.propietarioId = :propietarioId
            ORDER BY p.id DESC
            """)
    List<Producto> listarDelPropietario(@Param("propietarioId") Long propietarioId);

    /** La cola de moderación. Lo más antiguo primero: nadie debe quedarse atrás. */
    @Query("""
            SELECT p FROM Producto p
            LEFT JOIN FETCH p.categoria
            LEFT JOIN FETCH p.marca
            WHERE p.estadoModeracion = :estado
              AND p.propietarioId IS NOT NULL
            ORDER BY p.id ASC
            """)
    List<Producto> listarPorEstadoModeracion(@Param("estado") EstadoModeracion estado);

    /** Las imágenes principales alojadas aquí; ver {@code PurgaImagenes}. */
    @Query("SELECT p.imageUrl FROM Producto p WHERE p.imageUrl LIKE CONCAT(:prefijo, '%')")
    List<String> imagenesPrincipalesQueEmpiezanPor(@Param("prefijo") String prefijo);

    /* ══════════════ Búsqueda y filtrado con facetas ══════════════ */

    /**
     * IDs de una página de resultados filtrados, ordenados en la BASE.
     *
     * <p>Solo IDs por lo mismo que {@link #buscarConImagenes}: paginar con
     * {@code JOIN FETCH} de colecciones rompe el {@code LIMIT}. El orden lo pone
     * el {@code Sort} del {@code Pageable} sobre el alias {@code p}, asi un
     * metodo sirve para precio, nombre y novedad; el servicio desempata por id.
     *
     * <p>Marcas y atributos llegan con centinela y guardian ({@code :sinMarcas},
     * {@code :numAtributos}) porque {@code IN ()} es un error de sintaxis; es el
     * idioma de {@code NINGUNO} de descubrimiento. La subconsulta exige que el
     * producto tenga TODOS los codigos pedidos, no cualquiera.
     */
    @Query(value = """
            SELECT p.id FROM Producto p LEFT JOIN p.marca m
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
              AND (:todasLasCategorias = TRUE OR p.categoria.id IN :categorias)
              AND (CAST(:texto AS string) IS NULL
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(p.categoria.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%')))
              AND (:precioMin IS NULL OR p.precio >= :precioMin)
              AND (:precioMax IS NULL OR p.precio <= :precioMax)
              AND (:sinMarcas = TRUE OR p.marca.id IN :marcaIds)
              AND (:soloDisponibles = FALSE OR p.stock > 0)
              AND (:numAtributos = 0 OR (
                    SELECT COUNT(DISTINCT pa.atributo.codigo)
                      FROM ProductoAtributo pa
                     WHERE pa.producto = p
                       AND CONCAT(pa.atributo.codigo, ':', pa.valor) IN :atributos
                   ) = :numAtributos)
            """,
            countQuery = """
                    SELECT COUNT(p) FROM Producto p LEFT JOIN p.marca m
                    WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                      AND (:todasLasCategorias = TRUE OR p.categoria.id IN :categorias)
                      AND (CAST(:texto AS string) IS NULL
                           OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                           OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                           OR LOWER(p.categoria.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                           OR LOWER(m.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%')))
                      AND (:precioMin IS NULL OR p.precio >= :precioMin)
                      AND (:precioMax IS NULL OR p.precio <= :precioMax)
                      AND (:sinMarcas = TRUE OR p.marca.id IN :marcaIds)
                      AND (:soloDisponibles = FALSE OR p.stock > 0)
                      AND (:numAtributos = 0 OR (
                            SELECT COUNT(DISTINCT pa.atributo.codigo)
                              FROM ProductoAtributo pa
                                     WHERE pa.producto = p
                                       AND CONCAT(pa.atributo.codigo, ':', pa.valor) IN :atributos
                           ) = :numAtributos)
                    """)
    Page<Long> filtrar(@Param("texto") String texto,
            @Param("todasLasCategorias") boolean todasLasCategorias,
            @Param("categorias") List<Long> categorias,
            @Param("precioMin") java.math.BigDecimal precioMin,
            @Param("precioMax") java.math.BigDecimal precioMax,
            @Param("sinMarcas") boolean sinMarcas, @Param("marcaIds") List<Long> marcaIds,
            @Param("soloDisponibles") boolean soloDisponibles,
            @Param("numAtributos") int numAtributos, @Param("atributos") List<String> atributos,
            Pageable pageable);

    /**
     * Todos los IDs que cumplen el filtro, para calcular las facetas sobre el
     * conjunto ENTERO y no sobre la pagina visible. Son IDs, no entidades.
     */
    @Query(value = """
            SELECT p.id FROM Producto p LEFT JOIN p.marca m
            WHERE p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
              AND (:todasLasCategorias = TRUE OR p.categoria.id IN :categorias)
              AND (CAST(:texto AS string) IS NULL
                   OR LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(p.description) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(p.categoria.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%'))
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', CAST(:texto AS string), '%')))
              AND (:precioMin IS NULL OR p.precio >= :precioMin)
              AND (:precioMax IS NULL OR p.precio <= :precioMax)
              AND (:sinMarcas = TRUE OR p.marca.id IN :marcaIds)
              AND (:soloDisponibles = FALSE OR p.stock > 0)
              AND (:numAtributos = 0 OR (
                    SELECT COUNT(DISTINCT pa.atributo.codigo)
                      FROM ProductoAtributo pa
                     WHERE pa.producto = p
                       AND CONCAT(pa.atributo.codigo, ':', pa.valor) IN :atributos
                   ) = :numAtributos)
            """)
    List<Long> filtrarTodos(@Param("texto") String texto,
            @Param("todasLasCategorias") boolean todasLasCategorias,
            @Param("categorias") List<Long> categorias,
            @Param("precioMin") java.math.BigDecimal precioMin,
            @Param("precioMax") java.math.BigDecimal precioMax,
            @Param("sinMarcas") boolean sinMarcas, @Param("marcaIds") List<Long> marcaIds,
            @Param("soloDisponibles") boolean soloDisponibles,
            @Param("numAtributos") int numAtributos, @Param("atributos") List<String> atributos);

    /** Cuantos productos del conjunto tiene cada marca. Filas [marcaId, nombre, conteo]. */
    @Query("""
            SELECT p.marca.id, m.name, COUNT(p)
              FROM Producto p LEFT JOIN p.marca m
             WHERE p.id IN :ids AND p.marca IS NOT NULL
             GROUP BY p.marca.id, m.name
             ORDER BY COUNT(p) DESC, m.name ASC
            """)
    List<Object[]> conteoMarcas(@Param("ids") List<Long> ids);

    /**
     * Cuantos del conjunto tienen cada valor de cada atributo.
     * Filas [codigo, nombre, unidad, valor, conteo]. La unidad va aparte del
     * valor porque asi esta guardada; sin ella el filtro decia «512» y «16» y
     * el cliente tenia que adivinar si eran gigas, pulgadas o meses.
     */
    @Query("""
            SELECT pa.atributo.codigo, pa.atributo.nombre, pa.atributo.unidad, pa.valor, COUNT(pa)
              FROM ProductoAtributo pa
             WHERE pa.producto.id IN :ids
             GROUP BY pa.atributo.codigo, pa.atributo.nombre, pa.atributo.unidad, pa.valor
             ORDER BY pa.atributo.nombre ASC, COUNT(pa) DESC, pa.valor ASC
            """)
    List<Object[]> conteoAtributos(@Param("ids") List<Long> ids);

    /** Cuantos del conjunto tienen stock, para la faceta de disponibilidad. */
    @Query("SELECT COUNT(p) FROM Producto p WHERE p.id IN :ids AND p.stock > 0")
    long contarDisponibles(@Param("ids") List<Long> ids);

    /** Cuántos lleva publicados, para el tope por colaborador. */
    long countByPropietarioId(Long propietarioId);

    /* ── Tiendas afiliadas ── */

    /** Lo que una tienda tiene a la venta, por páginas. Solo ids, como {@link #filtrar}. */
    @Query("""
            SELECT p.id FROM Producto p
            WHERE p.propietarioId = :propietarioId
              AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            """)
    Page<Long> idsEnVentaDe(@Param("propietarioId") Long propietarioId, Pageable pagina);

    @Query("""
            SELECT new com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos$ConteoTienda(
                p.propietarioId,
                SUM(CASE WHEN p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
                         THEN 1L ELSE 0L END),
                SUM(CASE WHEN p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.PENDIENTE
                         THEN 1L ELSE 0L END),
                COUNT(p), SUM(p.stock))
            FROM Producto p
            WHERE p.propietarioId IN :propietarios
            GROUP BY p.propietarioId
            """)
    List<ConteoTienda> contarPorPropietario(@Param("propietarios") List<Long> propietarios);

    /** Al suspender su tienda. Lo pendiente y lo rechazado se queda como está. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE VERSIONED Producto p
            SET p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.SUSPENDIDO
            WHERE p.propietarioId = :propietarioId
              AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            """)
    int retirarDeLaVenta(@Param("propietarioId") Long propietarioId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE VERSIONED Producto p
            SET p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.APROBADO
            WHERE p.propietarioId = :propietarioId
              AND p.estadoModeracion = com.backend.catalogo.producto.EstadoModeracion.SUSPENDIDO
            """)
    int devolverALaVenta(@Param("propietarioId") Long propietarioId);
}
