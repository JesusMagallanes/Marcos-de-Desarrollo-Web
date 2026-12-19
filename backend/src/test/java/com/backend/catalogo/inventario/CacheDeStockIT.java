package com.backend.catalogo.inventario;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.categoria.Categoria;
import com.backend.catalogo.categoria.CategoriaRepository;
import com.backend.catalogo.producto.FiltroProductos;
import com.backend.catalogo.producto.FiltroProductos.Orden;
import com.backend.catalogo.producto.Producto;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;

/** Con la caché encendida, como en producción: las demás pruebas la apagan. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@TestPropertySource(properties = "spring.cache.type=caffeine")
@DisplayName("Stock y caché")
class CacheDeStockIT extends PruebaIntegracion {

    @Autowired
    private InventarioService inventario;
    @Autowired
    private ProductoService catalogo;
    @Autowired
    private ProductoRepository productos;
    @Autowired
    private CategoriaRepository categorias;
    @Autowired
    private ReservaStockRepository reservas;

    /** La base es compartida, y un producto con reservas no se deja borrar a las demás. */
    @AfterEach
    void limpiar() {
        reservas.deleteAll();
    }

    @Test
    @DisplayName("tras una compra, el listado enseña el stock nuevo y no el de hace un minuto")
    void elListadoNoSeQuedaViejo() {
        String slug = "cache-" + System.nanoTime();
        Categoria categoria = categorias.save(
                Categoria.builder().name(slug).slug(slug).description("Prueba").build());
        Long id = productos.save(Producto.builder().name("Cámara").description("Prueba")
                .precio(BigDecimal.TEN).stock(1).categoria(categoria).build()).getId();
        assertThat(stockEnListado(slug)).isEqualTo(1);

        inventario.reservar("cache-" + id, List.of(new AjusteStock(id, 1)));

        assertThat(stockEnListado(slug)).isZero();
    }

    private Integer stockEnListado(String slug) {
        return catalogo.buscar(null, slug, new FiltroProductos(null, null, List.of(), List.of(), false, Orden.RELEVANCIA), 0, 10).content().getFirst().stock();
    }
}
