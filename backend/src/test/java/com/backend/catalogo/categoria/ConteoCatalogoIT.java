package com.backend.catalogo.categoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.categoria.dto.CategoriaDtos.CategoriaRequest;
import com.backend.catalogo.marca.MarcaService;
import com.backend.catalogo.marca.dto.MarcaDtos.MarcaRequest;
import com.backend.catalogo.producto.FiltroProductos;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoResponse;

/**
 * Cuántos productos hay de verdad detrás de cada categoría y cada marca.
 *
 * <p>El pie de página anunciaba marcas y categorías que no llevaban a nada. Con el
 * número en la respuesta, la web enseña solo lo que existe.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@Transactional
@DisplayName("Conteo de productos por categoría y marca")
class ConteoCatalogoIT extends PruebaIntegracion {

    @Autowired
    private CategoriaService categorias;

    @Autowired
    private MarcaService marcas;

    @Autowired
    private ProductoService productos;

    private Long abuela;
    private Long madre;
    private Long hija;
    private Long vacia;
    private Long conProductos;
    private Long sinProductos;

    @BeforeEach
    void preparar() {
        abuela = categoria("cnt-abuela", null);
        madre = categoria("cnt-madre", abuela);
        hija = categoria("cnt-hija", madre);
        vacia = categoria("cnt-vacia", null);
        conProductos = marcas.crear(new MarcaRequest("CNT-Con", "x", hija, null)).id();
        sinProductos = marcas.crear(new MarcaRequest("CNT-Sin", "x", hija, null)).id();
        producto("En la hija", hija);
        producto("En la madre", madre);
    }

    private Long categoria(String slug, Long padre) {
        return categorias.crear(new CategoriaRequest(slug, slug, "x", null, null, padre)).id();
    }

    private void producto(String nombre, Long categoria) {
        productos.crear(new ProductoRequest(nombre, "x", null, new BigDecimal("10"), List.of(), 3,
                categoria, conProductos), 1L);
    }

    private long total(Long id) {
        return categorias.listar().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow()
                .totalProductos();
    }

    @Test
    @DisplayName("una categoría cuenta lo suyo y lo que cuelga de ella")
    void categoriaConDescendientes() {
        assertThat(total(hija)).isEqualTo(1);
        assertThat(total(madre)).isEqualTo(2);
        assertThat(total(abuela)).isEqualTo(2);
        assertThat(total(vacia)).isZero();
    }

    @Test
    @DisplayName("una marca sin productos cuenta cero")
    void marca() {
        assertThat(marcas.listar()).filteredOn(m -> m.id().equals(conProductos))
                .singleElement().satisfies(m -> assertThat(m.totalProductos()).isEqualTo(2));
        assertThat(marcas.listar()).filteredOn(m -> m.id().equals(sinProductos))
                .singleElement().satisfies(m -> assertThat(m.totalProductos()).isZero());
    }

    @Test
    @DisplayName("entrar en una categoría madre enseña lo de sus hijas")
    void listadoDeLaRama() {
        FiltroProductos sinFiltro = new FiltroProductos(null, null, null, null, false,
                FiltroProductos.Orden.RELEVANCIA);

        assertThat(productos.buscar(null, "cnt-abuela", sinFiltro, 0, 12).content())
                .extracting(ProductoResponse::name)
                .containsExactlyInAnyOrder("En la hija", "En la madre");
        assertThat(productos.facetas(null, "cnt-abuela", sinFiltro).marcas())
                .singleElement().satisfies(m -> assertThat(m.conteo()).isEqualTo(2));
        assertThat(productos.listarPorCategoria("cnt-abuela", 0, 12).totalElements()).isEqualTo(2);
        assertThat(productos.buscar(null, "cnt-hija", sinFiltro, 0, 12).totalElements()).isEqualTo(1);
        assertThat(productos.buscar(null, "no-existe", sinFiltro, 0, 12).totalElements()).isZero();
    }

    @Test
    @DisplayName("la foto de la categoría se guarda y se devuelve")
    void foto() {
        categorias.actualizar(vacia,
                new CategoriaRequest("cnt-vacia", "cnt-vacia", "x", null, "/Img/fotos/audio.webp", null));
        assertThat(categorias.obtener(vacia).imagenUrl()).isEqualTo("/Img/fotos/audio.webp");
    }
}
