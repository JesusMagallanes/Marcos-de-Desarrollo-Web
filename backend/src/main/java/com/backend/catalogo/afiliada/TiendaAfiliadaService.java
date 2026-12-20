package com.backend.catalogo.afiliada;

import com.backend.catalogo.CondicionesDeCompra;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.ConteoTienda;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTienda;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTiendaRequest;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaPublica;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaSupervisada;
import com.backend.catalogo.producto.FiltroProductos.Orden;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.PaginaResponse;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoResponse;
import com.backend.catalogo.tienda.TiendaService;
import com.backend.shared.auditoria.AuditoriaService;
import com.backend.shared.auditoria.AuditoriaService.Evento;
import com.backend.shared.config.CacheConfig;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;
import com.backend.usuarios.colaborador.AperturaDeTienda;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Las tiendas de los vendedores: su página, su ficha y la supervisión de la tienda madre. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class TiendaAfiliadaService implements AperturaDeTienda {

    /** Son rutas de la API: una tienda con ese slug no se podría abrir. */
    private static final Set<String> SLUGS_RESERVADOS = Set.of("mia", "admin");

    private final TiendaAfiliadaRepository repositorio;
    private final ProductoRepository productos;
    private final ProductoService productoService;
    private final TiendaService tiendaMadre;
    private final AuditoriaService auditoria;
    private final CondicionesDeCompra condiciones;

    /* ── Lo que ve cualquiera ── */

    @Cacheable(cacheNames = CacheConfig.LISTADOS, key = "'tiendas|' + #page + '|' + #size")
    public PaginaResponse<TiendaPublica> listar(int page, int size) {
        Page<TiendaAfiliada> pagina = repositorio.listarConVentas(PageRequest.of(page, size));
        Map<Long, ConteoTienda> conteos = conteosDe(pagina.getContent());
        return new PaginaResponse<>(
                pagina.getContent().stream().map(t -> publica(t, conteos)).toList(),
                pagina.getNumber(), pagina.getSize(), pagina.getTotalElements(), pagina.getTotalPages());
    }

    @Cacheable(cacheNames = CacheConfig.LISTADOS, key = "'tienda|' + #slug")
    public TiendaPublica porSlug(String slug) {
        TiendaAfiliada tienda = activa(slug);
        return publica(tienda, conteosDe(List.of(tienda)));
    }

    @Cacheable(cacheNames = CacheConfig.LISTADOS,
            key = "'tienda-p|' + #slug + '|' + #orden + '|' + #page + '|' + #size")
    public PaginaResponse<ProductoResponse> productosDe(String slug, Orden orden, int page, int size) {
        return productoService.deVendedor(activa(slug).getPropietarioId(), orden, page, size);
    }

    /** Vacío si el producto es de la tienda madre. */
    public Optional<TiendaPublica> delProducto(Long productoId) {
        return repositorio.buscarDelProducto(productoId)
                .map(t -> publica(t, conteosDe(List.of(t))));
    }

    /* ── Su dueño ── */

    public Optional<MiTienda> mia(Long propietarioId) {
        return repositorio.findByPropietarioId(propietarioId).map(MiTienda::desde);
    }

    /** Crea la tienda la primera vez y la edita las demás. */
    @Transactional
    @CacheEvict(cacheNames = CacheConfig.LISTADOS, allEntries = true)
    public MiTienda guardar(Long propietarioId, MiTiendaRequest dto) {
        TiendaAfiliada tienda = repositorio.findByPropietarioId(propietarioId).orElse(null);
        if (nombreOcupado(dto.nombre(), propietarioId)) {
            throw nombreRepetido();
        }
        if (tienda == null) {
            tienda = nueva(propietarioId, dto.nombre());
        }
        tienda.setNombre(dto.nombre());
        tienda.setDescripcion(dto.descripcion());
        tienda.setLogoUrl(dto.logoUrl());
        tienda.setPortadaUrl(dto.portadaUrl());
        tienda.setInformacionEnvio(dto.informacionEnvio());
        tienda.setCostoEnvio(dto.costoEnvio());
        tienda.setEnvioGratisDesde(dto.envioGratisDesde());
        try {
            return MiTienda.desde(repositorio.saveAndFlush(tienda));
        } catch (DataIntegrityViolationException ex) {
            // Dos vendedores con el mismo nombre a la vez: los frena el índice único.
            throw nombreRepetido();
        }
    }

    /**
     * Abre la tienda al aprobar a un vendedor, con el nombre que puso en su solicitud.
     *
     * <p>Si el nombre ya está cogido no la abre: frenar la aprobación por eso sería
     * peor, y el vendedor elige otro la primera vez que entra.
     */
    @Override
    @Transactional
    public void abrir(Long propietarioId, String nombreComercial) {
        if (repositorio.existsByPropietarioId(propietarioId)) {
            return;
        }
        if (nombreOcupado(nombreComercial, propietarioId)) {
            log.info("Tienda de {} sin abrir: el nombre ya está en uso", propietarioId);
            return;
        }
        repositorio.save(nueva(propietarioId, nombreComercial));
    }

    /* ── La tienda madre ── */

    public List<TiendaSupervisada> supervisar() {
        List<TiendaAfiliada> tiendas = repositorio.findAllByOrderByNombreAsc();
        Map<Long, ConteoTienda> conteos = conteosDe(tiendas);
        return tiendas.stream().map(t -> TiendaSupervisada.desde(t, conteo(t, conteos))).toList();
    }

    /** Retira la tienda y todo lo que tiene a la venta. */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS, CacheConfig.SIMILARES}, allEntries = true)
    public TiendaSupervisada suspender(Long id, String motivo, String administrador) {
        TiendaAfiliada tienda = buscar(id);
        if (!tienda.estaActiva()) {
            throw new ConflictoException("Esta tienda ya está suspendida");
        }
        tienda.suspender(motivo);
        int retirados = productos.retirarDeLaVenta(tienda.getPropietarioId());
        auditoria.registrar(Evento.TIENDA_SUSPENDIDA, administrador,
                "tienda=%d productos=%d".formatted(id, retirados));
        return supervisada(id);
    }

    /** Vuelve a la venta exactamente lo que se retiró al suspenderla. */
    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS, CacheConfig.CATEGORIAS,
            CacheConfig.MARCAS, CacheConfig.SIMILARES}, allEntries = true)
    public TiendaSupervisada reactivar(Long id, String administrador) {
        TiendaAfiliada tienda = buscar(id);
        if (tienda.estaActiva()) {
            throw new ConflictoException("Esta tienda ya está activa");
        }
        tienda.reactivar();
        int devueltos = productos.devolverALaVenta(tienda.getPropietarioId());
        auditoria.registrar(Evento.TIENDA_REACTIVADA, administrador,
                "tienda=%d productos=%d".formatted(id, devueltos));
        return supervisada(id);
    }

    /* ── Apoyo ── */

    private TiendaSupervisada supervisada(Long id) {
        TiendaAfiliada tienda = buscar(id);
        return TiendaSupervisada.desde(tienda, conteo(tienda, conteosDe(List.of(tienda))));
    }

    private TiendaAfiliada buscar(Long id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tienda " + id + " no encontrada"));
    }

    private TiendaAfiliada activa(String slug) {
        return repositorio.findBySlugAndEstado(slug, EstadoTienda.ACTIVA)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tienda '" + slug + "' no encontrada"));
    }

    private TiendaAfiliada nueva(Long propietarioId, String nombre) {
        return TiendaAfiliada.builder().propietarioId(propietarioId).nombre(nombre)
                .slug(slugLibre(nombre)).build();
    }

    /** El de otra tienda, o el de la propia tienda madre: nadie puede hacerse pasar por ella. */
    private boolean nombreOcupado(String nombre, Long propietarioId) {
        return tiendaMadre.obtener().nombre().equalsIgnoreCase(nombre)
                || repositorio.findByNombreIgnoreCase(nombre)
                        .filter(t -> !t.getPropietarioId().equals(propietarioId)).isPresent();
    }

    private static ConflictoException nombreRepetido() {
        return new ConflictoException("Ya hay una tienda con ese nombre. Elige otro.");
    }

    private String slugLibre(String nombre) {
        String base = slugDe(nombre);
        String slug = base;
        for (int n = 2; SLUGS_RESERVADOS.contains(slug) || repositorio.existsBySlug(slug); n++) {
            slug = base + "-" + n;
        }
        return slug;
    }

    /** «Tecno Ñandú & Cía.» → «tecno-nandu-cia». */
    static String slugDe(String nombre) {
        String slug = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-");
        // Margen hasta los 120 de la columna para el número que desempata.
        slug = slug.substring(0, Math.min(slug.length(), 100)).replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "tienda" : slug;
    }

    private Map<Long, ConteoTienda> conteosDe(List<TiendaAfiliada> tiendas) {
        if (tiendas.isEmpty()) {
            return Map.of();
        }
        return productos.contarPorPropietario(
                tiendas.stream().map(TiendaAfiliada::getPropietarioId).toList()).stream()
                .collect(Collectors.toMap(ConteoTienda::propietarioId, Function.identity()));
    }

    private static ConteoTienda conteo(TiendaAfiliada t, Map<Long, ConteoTienda> conteos) {
        return conteos.getOrDefault(t.getPropietarioId(), ConteoTienda.vacio(t.getPropietarioId()));
    }

    private TiendaPublica publica(TiendaAfiliada t, Map<Long, ConteoTienda> conteos) {
        return TiendaPublica.desde(t, conteo(t, conteos), condiciones);
    }
}
