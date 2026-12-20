package com.backend.catalogo.categoria;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;

import com.backend.shared.config.CacheConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.categoria.dto.CategoriaDtos.CategoriaRequest;
import com.backend.catalogo.categoria.dto.CategoriaDtos.CategoriaResponse;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoriaService {

    private final CategoriaRepository repositorio;

    @Cacheable(CacheConfig.CATEGORIAS)
    public List<CategoriaResponse> listar() {
        List<Categoria> todas = repositorio.findAllByOrderByNameAsc();
        Map<Long, Long> totales = totales(todas);
        return todas.stream()
                .map(c -> CategoriaResponse.desde(c, totales.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    /**
     * La categoría y todo lo que cuelga de ella, por id. Vacía si el slug no existe.
     *
     * <p>Los productos se dan de alta en las hojas («Laptops»), así que quien entra en
     * «Computación» veía una página vacía.
     */
    @Cacheable(cacheNames = CacheConfig.CATEGORIAS, key = "'rama:' + #slug")
    public List<Long> rama(String slug) {
        List<Categoria> todas = repositorio.findAllByOrderByNameAsc();
        List<Long> rama = new ArrayList<>(todas.stream()
                .filter(c -> c.getSlug().equals(slug)).map(Categoria::getId).toList());
        for (int i = 0; i < rama.size(); i++) {
            Long padre = rama.get(i);
            todas.stream()
                    .filter(c -> c.getPadre() != null && c.getPadre().getId().equals(padre))
                    .map(Categoria::getId)
                    .forEach(rama::add);
        }
        return List.copyOf(rama);
    }

    /** Productos por categoría, sumando hacia arriba: los de «Laptops» cuentan en «Computación». */
    private Map<Long, Long> totales(List<Categoria> todas) {
        Map<Long, Long> padreDe = new HashMap<>();
        todas.forEach(c -> padreDe.put(c.getId(), c.getPadre() == null ? null : c.getPadre().getId()));

        Map<Long, Long> totales = new HashMap<>();
        for (Object[] fila : repositorio.contarProductos()) {
            for (Long id = (Long) fila[0]; id != null; id = padreDe.get(id)) {
                totales.merge(id, (Long) fila[1], Long::sum);
            }
        }
        return totales;
    }

    private CategoriaResponse responder(Categoria categoria) {
        return CategoriaResponse.desde(categoria,
                totales(repositorio.findAllByOrderByNameAsc()).getOrDefault(categoria.getId(), 0L));
    }

    public CategoriaResponse obtener(Long id) {
        return responder(buscar(id));
    }

    public CategoriaResponse obtenerPorSlug(String slug) {
        return repositorio.findBySlug(slug)
                .map(this::responder)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría '" + slug + "' no encontrada"));
    }

    /** Comprobación que NO lanza. */
    public boolean existePorSlug(String slug) {
        return slug != null && repositorio.findBySlug(slug).isPresent();
    }

    public Categoria buscar(Long id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Categoría " + id + " no encontrada"));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.CATEGORIAS, CacheConfig.PORTADA, CacheConfig.LISTADOS}, allEntries = true)
    public CategoriaResponse crear(CategoriaRequest dto) {
        if (repositorio.existsByName(dto.name())) {
            throw new ConflictoException("Ya existe una categoría con ese nombre");
        }
        if (repositorio.existsBySlug(dto.slug())) {
            throw new ConflictoException("Ya existe una categoría con ese slug");
        }

        Categoria categoria = Categoria.builder()
                .name(dto.name())
                .slug(dto.slug())
                .description(dto.description())
                .icono(dto.icono())
                .imagenUrl(dto.imagenUrl())
                .padre(dto.padreId() == null ? null : buscar(dto.padreId()))
                .build();

        return responder(repositorio.save(categoria));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.CATEGORIAS, CacheConfig.PORTADA, CacheConfig.LISTADOS}, allEntries = true)
    public CategoriaResponse actualizar(Long id, CategoriaRequest dto) {
        Categoria categoria = buscar(id);

        if (!categoria.getName().equals(dto.name()) && repositorio.existsByName(dto.name())) {
            throw new ConflictoException("Ya existe una categoría con ese nombre");
        }
        if (!categoria.getSlug().equals(dto.slug()) && repositorio.existsBySlug(dto.slug())) {
            throw new ConflictoException("Ya existe una categoría con ese slug");
        }

        categoria.setName(dto.name());
        categoria.setSlug(dto.slug());
        categoria.setDescription(dto.description());
        categoria.setIcono(dto.icono());
        categoria.setImagenUrl(dto.imagenUrl());
        categoria.setPadre(resolverPadre(categoria, dto.padreId()));

        return responder(repositorio.save(categoria));
    }

    /**
     * El padre pedido, comprobando que no se cierre un ciclo.
     *
     * <p>Un ciclo deja el arbol irrecorrible: pintar las migas de pan o bajar
     * por los hijos se convierte en un bucle infinito. La base atrapa el caso de
     * un solo nodo (`ck_categoria_no_es_su_padre`), pero no el de A -> B -> A,
     * que necesita recorrer la cadena y por eso se comprueba aqui.
     */
    private Categoria resolverPadre(Categoria categoria, Long padreId) {
        if (padreId == null) {
            return null;
        }
        if (padreId.equals(categoria.getId())) {
            throw new ConflictoException("Una categoria no puede colgar de si misma");
        }

        Categoria padre = buscar(padreId);
        for (Categoria a = padre; a != null; a = a.getPadre()) {
            if (a.getId().equals(categoria.getId())) {
                throw new ConflictoException(
                        "Ese movimiento dejaria un ciclo: '%s' ya cuelga de '%s'"
                                .formatted(padre.getName(), categoria.getName()));
            }
        }
        return padre;
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheConfig.CATEGORIAS, CacheConfig.PORTADA, CacheConfig.LISTADOS}, allEntries = true)
    public void eliminar(Long id) {
        if (!repositorio.existsById(id)) {
            throw new RecursoNoEncontradoException("Categoría " + id + " no encontrada");
        }
        /*
         * Una categoria con hijas no se borra.
         *
         * La FK lo impediria igualmente, pero devolviendo un 500 con un error de
         * Postgres. Aqui se responde 409 diciendo QUE pasa y cuantas cuelgan, que
         * es lo que necesita quien esta en el panel. Y no se borra en cascada a
         * proposito: llevarse un subarbol entero por un clic es justo el tipo de
         * borrado que nadie deshace.
         */
        long hijas = repositorio.countByPadreId(id);
        if (hijas > 0) {
            throw new ConflictoException(
                    "No se puede eliminar: hay %d categoria(s) colgando de esta. Muevelas o borralas antes."
                            .formatted(hijas));
        }
        // La FK lo impediría igualmente, pero así el mensaje es claro.
        repositorio.deleteById(id);
    }
}
