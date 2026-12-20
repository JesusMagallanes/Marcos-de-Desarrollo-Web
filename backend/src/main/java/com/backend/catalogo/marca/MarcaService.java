package com.backend.catalogo.marca;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;

import com.backend.shared.config.CacheConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.catalogo.categoria.Categoria;
import com.backend.catalogo.categoria.CategoriaService;
import com.backend.catalogo.marca.dto.MarcaDtos.MarcaRequest;
import com.backend.catalogo.marca.dto.MarcaDtos.MarcaResponse;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MarcaService {

    private final MarcaRepository repositorio;
    private final CategoriaService categoriaService;

    @Cacheable(cacheNames = CacheConfig.MARCAS, key = "'todas'")
    public List<MarcaResponse> listar() {
        return responder(repositorio.listarConCategorias());
    }

    @Cacheable(cacheNames = CacheConfig.MARCAS, key = "'categoria:' + #categoriaId")
    public List<MarcaResponse> listarPorCategoria(Long categoriaId) {
        return responder(repositorio.listarPorCategoria(categoriaId));
    }

    private List<MarcaResponse> responder(List<Marca> marcas) {
        Map<Long, Long> totales = repositorio.contarProductos().stream()
                .collect(Collectors.toMap(f -> (Long) f[0], f -> (Long) f[1]));
        return marcas.stream()
                .map(m -> MarcaResponse.desde(m, totales.getOrDefault(m.getId(), 0L)))
                .toList();
    }

    public Marca buscar(Long id) {
        return repositorio.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Marca " + id + " no encontrada"));
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MARCAS, allEntries = true)
    public MarcaResponse crear(MarcaRequest dto) {
        if (repositorio.existsByName(dto.name())) {
            throw new ConflictoException("Ya existe una marca con ese nombre");
        }
        Marca marca = Marca.builder()
                .name(dto.name())
                .descripcion(dto.descripcion())
                .categorias(resolverCategorias(dto))
                .build();

        return responder(List.of(repositorio.save(marca))).get(0);
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MARCAS, allEntries = true)
    public MarcaResponse actualizar(Long id, MarcaRequest dto) {
        Marca marca = buscar(id);

        if (!marca.getName().equals(dto.name()) && repositorio.existsByName(dto.name())) {
            throw new ConflictoException("Ya existe una marca con ese nombre");
        }

        marca.setName(dto.name());
        marca.setDescripcion(dto.descripcion());

        // Se reemplaza el contenido en vez del Set entero: Hibernate necesita
        // seguir gestionando la misma coleccion para calcular el delta de la
        // tabla intermedia.
        marca.getCategorias().clear();
        marca.getCategorias().addAll(resolverCategorias(dto));

        return responder(List.of(repositorio.save(marca))).get(0);
    }

    /**
     * Traduce los ids de la peticion a categorias existentes.
     *
     * <p>Exige al menos una: una marca que no vende en ninguna categoria no
     * aparece en ningun listado, y crearla asi es casi siempre un formulario a
     * medio enviar, no una intencion.
     */
    private LinkedHashSet<Categoria> resolverCategorias(MarcaRequest dto) {
        List<Long> ids = dto.categoriasPedidas();
        if (ids.isEmpty()) {
            throw new ConflictoException("La marca necesita al menos una categoria");
        }
        return ids.stream()
                .map(categoriaService::buscar)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Transactional
    @CacheEvict(cacheNames = CacheConfig.MARCAS, allEntries = true)
    public void eliminar(Long id) {
        if (!repositorio.existsById(id)) {
            throw new RecursoNoEncontradoException("Marca " + id + " no encontrada");
        }
        repositorio.deleteById(id);
    }
}
