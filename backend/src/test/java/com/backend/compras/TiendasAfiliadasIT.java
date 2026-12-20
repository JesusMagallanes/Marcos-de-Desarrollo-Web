package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;

import com.backend.catalogo.afiliada.EstadoTienda;
import com.backend.catalogo.afiliada.TiendaAfiliadaRepository;
import com.backend.catalogo.afiliada.TiendaAfiliadaService;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.MiTiendaRequest;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaPublica;
import com.backend.catalogo.afiliada.dto.TiendaAfiliadaDtos.TiendaSupervisada;
import com.backend.catalogo.producto.FiltroProductos.Orden;
import com.backend.catalogo.producto.ProductoService;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoRequest;
import com.backend.catalogo.producto.dto.ProductoDtos.ProductoResponse;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

/** Las tiendas de los vendedores con RLS activo: cada uno lo suyo, y la madre, todo. */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@DisplayName("Tiendas afiliadas")
class TiendasAfiliadasIT extends PruebaConRls {

    private static final Long BETO = 611L;
    private static final Long CARLA = 612L;
    private static final Long ADMIN = 600L;

    @Autowired
    private TiendaAfiliadaService tiendas;
    @Autowired
    private TiendaAfiliadaRepository repositorio;
    @Autowired
    private ProductoService catalogo;
    @Autowired
    private CarritoService carritos;

    @BeforeEach
    void sinTiendas() {
        comoDueno("DELETE FROM catalogo.tienda_afiliada", "DELETE FROM catalogo.reserva_stock",
                "DELETE FROM catalogo.producto WHERE propietario_id IS NOT NULL");
    }

    private static MiTiendaRequest ficha(String nombre) {
        return new MiTiendaRequest(nombre, "Vendemos de todo", "/logo.webp", null, "Enviamos a Lima", null, null);
    }

    private void comoMadre() {
        entrarComo(ADMIN, "ADMINISTRADOR");
    }

    private Long publicar(Long vendedor, String nombre) {
        entrarComo(vendedor, "COLABORADOR");
        Long categoria = categorias.findAll().get(0).getId();
        return catalogo.crearComoColaborador(vendedor, new ProductoRequest(nombre, "Prueba", null,
                new BigDecimal("50.00"), List.of(), 4, categoria, null)).id();
    }

    private Long publicarYAprobar(Long vendedor, String nombre) {
        Long id = publicar(vendedor, nombre);
        comoMadre();
        catalogo.aprobarModeracion(id, ADMIN);
        return id;
    }

    private void abrir(Long vendedor, String nombre) {
        entrarComo(vendedor, "COLABORADOR");
        tiendas.guardar(vendedor, ficha(nombre));
    }

    private TiendaSupervisada supervisada(String nombre) {
        comoMadre();
        return tiendas.supervisar().stream().filter(t -> t.nombre().equals(nombre)).findFirst().orElseThrow();
    }

    private List<String> enLaPagina(String slug) {
        return tiendas.productosDe(slug, Orden.RELEVANCIA, 0, 12).content().stream()
                .map(ProductoResponse::name).toList();
    }

    @Test
    @DisplayName("la página de una tienda enseña solo lo suyo, y solo lo aprobado")
    void paginaDeLaTienda() {
        abrir(BETO, "Tecno Beto");
        abrir(CARLA, "Carla PC");
        publicarYAprobar(BETO, "Mouse de Beto");
        publicar(BETO, "Sin revisar");
        publicarYAprobar(CARLA, "Teclado de Carla");

        entrarComo(ANA);
        assertThat(enLaPagina("tecno-beto")).containsExactly("Mouse de Beto");
        TiendaPublica beto = tiendas.porSlug("tecno-beto");
        assertThat(beto.nombre()).isEqualTo("Tecno Beto");
        assertThat(beto.totalProductos()).isEqualTo(1);
    }

    @Test
    @DisplayName("el directorio no enseña tiendas vacías")
    void directorio() {
        abrir(BETO, "Tecno Beto");
        abrir(CARLA, "Carla PC");
        publicarYAprobar(CARLA, "Teclado de Carla");

        entrarComo(ANA);
        assertThat(tiendas.listar(0, 24).content()).extracting(TiendaPublica::slug)
                .containsExactly("carla-pc");
    }

    @Test
    @DisplayName("la ficha del producto dice quién lo vende; lo de la madre no tiene tienda")
    void quienLoVende() {
        abrir(BETO, "Tecno Beto");
        Long mouse = publicarYAprobar(BETO, "Mouse de Beto");

        entrarComo(ANA);
        assertThat(tiendas.delProducto(mouse)).map(TiendaPublica::slug).contains("tecno-beto");
        assertThat(tiendas.delProducto(producto)).isEmpty();
    }

    @Test
    @DisplayName("suspender retira la tienda y sus productos, hasta del carrito; reactivar los devuelve")
    void suspenderYReactivar() {
        abrir(BETO, "Tecno Beto");
        Long mouse = publicarYAprobar(BETO, "Mouse de Beto");
        Long pendiente = publicar(BETO, "Sin revisar");
        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(mouse, 1));

        Long id = supervisada("Tecno Beto").id();
        TiendaSupervisada suspendida = tiendas.suspender(id, "Vende artículos falsificados", "admin@t.com");
        assertThat(suspendida.estado()).isEqualTo(EstadoTienda.SUSPENDIDA);
        assertThat(suspendida.enVenta()).isZero();
        assertThat(suspendida.total()).isEqualTo(2);
        assertThatThrownBy(() -> catalogo.aprobarModeracion(pendiente, ADMIN))
                .isInstanceOf(ConflictoException.class);

        entrarComo(ANA);
        assertThatThrownBy(() -> tiendas.porSlug("tecno-beto"))
                .isInstanceOf(RecursoNoEncontradoException.class);
        assertThatThrownBy(() -> catalogo.obtener(mouse)).isInstanceOf(RecursoNoEncontradoException.class);
        assertThat(carritos.ver(ANA).items()).as("ya no se puede comprar").isEmpty();

        entrarComo(BETO, "COLABORADOR");
        assertThat(tiendas.mia(BETO).orElseThrow().motivoSuspension()).contains("falsificados");

        comoMadre();
        tiendas.reactivar(id, "admin@t.com");
        entrarComo(ANA);
        assertThat(enLaPagina("tecno-beto")).containsExactly("Mouse de Beto");
        assertThat(carritos.ver(ANA).items()).hasSize(1);
    }

    @Test
    @DisplayName("la madre ve cuánto tiene cada tienda y cuánto le falta revisar")
    void conteos() {
        abrir(BETO, "Tecno Beto");
        publicarYAprobar(BETO, "Mouse de Beto");
        publicar(BETO, "Sin revisar");

        TiendaSupervisada beto = supervisada("Tecno Beto");
        assertThat(beto.enVenta()).isEqualTo(1);
        assertThat(beto.pendientes()).isEqualTo(1);
        assertThat(beto.unidades()).isEqualTo(8);
    }

    @Test
    @DisplayName("el nombre es único y no puede ser el de la tienda madre; el enlace no cambia")
    void nombres() {
        abrir(BETO, "Tecno Beto");

        entrarComo(CARLA, "COLABORADOR");
        assertThatThrownBy(() -> tiendas.guardar(CARLA, ficha("TECNO beto")))
                .isInstanceOf(ConflictoException.class);
        assertThatThrownBy(() -> tiendas.guardar(CARLA, ficha("smartzone")))
                .isInstanceOf(ConflictoException.class);
        // Otro nombre, pero el mismo enlace: se desempata con un número.
        assertThat(tiendas.guardar(CARLA, ficha("Tecno Beto!")).slug()).isEqualTo("tecno-beto-2");

        entrarComo(BETO, "COLABORADOR");
        assertThat(tiendas.guardar(BETO, ficha("Beto Store")).slug()).isEqualTo("tecno-beto");
    }

    @Test
    @DisplayName("un nombre que chocaría con una ruta de la API recibe otro enlace")
    void enlaceReservado() {
        abrir(BETO, "Admin");
        entrarComo(BETO, "COLABORADOR");
        assertThat(tiendas.mia(BETO).orElseThrow().slug()).isEqualTo("admin-2");
    }

    @Test
    @DisplayName("al aprobar a un vendedor se le abre la tienda; si el nombre está cogido, no se frena nada")
    void apertura() {
        comoMadre();
        tiendas.abrir(BETO, "Tecno Beto");
        tiendas.abrir(CARLA, "Tecno Beto");
        tiendas.abrir(BETO, "Otro nombre");

        assertThat(tiendas.mia(BETO).orElseThrow().nombre()).isEqualTo("Tecno Beto");
        assertThat(tiendas.mia(CARLA)).isEmpty();
    }

    @Test
    @DisplayName("aunque el código se equivocara, la base no deja tocar la tienda de otro")
    void aislamiento() {
        abrir(BETO, "Tecno Beto");

        entrarComo(CARLA, "COLABORADOR");
        assertThat(jdbc.update("UPDATE catalogo.tienda_afiliada SET nombre = 'Robada'")).isZero();
        assertThat(jdbc.update("DELETE FROM catalogo.tienda_afiliada")).isZero();
    }

    @Test
    @DisplayName("el logo y la portada cuentan como fotos en uso para la purga")
    void fotosEnUso() {
        abrir(BETO, "Tecno Beto");
        assertThat(repositorio.imagenesQueEmpiezanPor("/logo")).containsExactly("/logo.webp");
    }
}
