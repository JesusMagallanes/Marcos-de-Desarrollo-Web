package com.backend.catalogo.atributo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.categoria.CategoriaService;
import com.backend.catalogo.categoria.dto.CategoriaDtos.CategoriaRequest;
import com.backend.catalogo.producto.FiltroProductos;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.AtributoValor;
import com.backend.catalogo.producto.dto.ProductoDtos.FacetaAtributo;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;

import jakarta.persistence.EntityManager;

/**
 * Lo que se escribe en el panel llega a los filtros y al comparador.
 *
 * <p>Los atributos solo los rellenaba la migración V20: un producto dado de alta
 * por la API guardaba el texto y no aparecía al filtrar por RAM o por color.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@Transactional
@DisplayName("Ficha técnica a partir de las especificaciones")
class FichaTecnicaIT extends PruebaIntegracion {

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private ProductoService productos;

    @Autowired
    private EntityManager em;

    private Long categoria;

    @BeforeEach
    void preparar() {
        categoria = categorias.crear(
                new CategoriaRequest("ficha-it", "ficha-it", "x", null, null, null)).id();
    }

    private ProductoRequest pedido(String especificaciones) {
        return new ProductoRequest("Portátil", "x", especificaciones, new BigDecimal("10"), List.of(), 3,
                categoria, null);
    }

    private List<AtributoValor> releer(Long id) {
        em.flush();
        em.clear();
        return productos.obtener(id).atributos();
    }

    @Test
    @DisplayName("al crear, cada línea conocida queda como atributo y se puede filtrar")
    void alCrear() {
        Long id = productos.crear(pedido("""
                · **Memoria RAM**: 16 GB
                · **Color**: Gris
                · **Puertos**: 2 USB-C"""), 1L).id();

        assertThat(releer(id)).extracting(AtributoValor::codigo, AtributoValor::valor)
                .containsExactly(tuple("ram_gb", "16"), tuple("color", "Gris"));
        assertThat(productos.facetas(null, "ficha-it", new FiltroProductos(null, null, null, null, false,
                FiltroProductos.Orden.RELEVANCIA)).atributos())
                .extracting(FacetaAtributo::codigo).contains("ram_gb", "color");
    }

    @Test
    @DisplayName("al editar se actualiza lo que cambió y se quita lo que ya no está")
    void alEditar() {
        Long id = productos.crear(pedido("· **Memoria RAM**: 16 GB\n· **Color**: Gris"), 1L).id();
        releer(id);

        productos.actualizar(id, pedido("· **Procesador**: Apple M2\n· **Memoria RAM**: 24 GB"));

        assertThat(releer(id)).extracting(AtributoValor::codigo, AtributoValor::valor)
                .containsExactly(tuple("procesador", "Apple M2"), tuple("ram_gb", "24"));
    }
}
