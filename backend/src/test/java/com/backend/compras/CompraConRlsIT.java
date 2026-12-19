package com.backend.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.ComprasDelCliente;
import com.backend.catalogo.categoria.Categoria;
import com.backend.catalogo.categoria.CategoriaRepository;
import com.backend.catalogo.inventario.ExpiracionReservas;
import com.backend.catalogo.producto.EstadoModeracion;
import com.backend.catalogo.producto.Producto;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.catalogo.producto.dto.ProductoDtos.AjusteStock;
import com.backend.compras.carrito.CarritoService;
import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.pago.dto.DireccionEntrega;
import com.backend.compras.pago.dto.PagoDtos.PreferenciaRequest;
import com.backend.compras.saga.CheckoutOrquestador;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.ServicioNoDisponibleException;
import com.backend.shared.seguridad.ContextoRls;

/**
 * La compra entera con Row Level Security ACTIVO, como en producción.
 *
 * <p>Las demás pruebas entran con el superusuario del contenedor, y Postgres no le
 * aplica RLS. Aquí la aplicación se conecta con un rol sin privilegios, en una
 * base aparte, porque es donde se rompe el inventario: un cliente no puede editar
 * productos, y aun así su compra tiene que descontar el stock.
 */
@EnabledIf(
        value = "com.backend.Docker#disponible",
        disabledReason = "Docker no está disponible: se omiten las pruebas de integración")
@TestPropertySource(properties = {
        "spring.datasource.url=${rls.url}",
        "spring.datasource.username=" + CompraConRlsIT.ROL,
        "spring.datasource.password=app",
})
@DisplayName("Comprar con RLS activo")
class CompraConRlsIT extends PruebaIntegracion {

    private static final String BASE = "smartzone_rls";
    static final String ROL = "app_sin_privilegios";

    private static final Long ANA = 501L;
    private static final Long LUIS = 502L;

    @DynamicPropertySource
    static void rolDeAplicacion(DynamicPropertyRegistry registro) throws SQLException {
        POSTGRES.start();
        String url = POSTGRES.getJdbcUrl().replace("/smartzone_test", "/" + BASE);

        ejecutar(POSTGRES.getJdbcUrl(),
                "CREATE DATABASE " + BASE,
                "CREATE ROLE " + ROL + " LOGIN PASSWORD 'app' NOSUPERUSER NOBYPASSRLS");
        // Antes de migrar: así los permisos alcanzan a todo lo que cree Flyway.
        ejecutar(url,
                "ALTER DEFAULT PRIVILEGES GRANT USAGE ON SCHEMAS TO " + ROL,
                "ALTER DEFAULT PRIVILEGES GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + ROL,
                "ALTER DEFAULT PRIVILEGES GRANT USAGE, SELECT ON SEQUENCES TO " + ROL);

        registro.add("rls.url", () -> url);
    }

    private static void ejecutar(String url, String... sentencias) throws SQLException {
        try (Connection conexion = DriverManager.getConnection(
                url, POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement sentencia = conexion.createStatement()) {
            for (String sql : sentencias) {
                sentencia.execute(sql);
            }
        }
    }

    @Autowired
    private CatalogoInterno catalogo;
    @Autowired
    private ExpiracionReservas expiracion;
    @Autowired
    private CheckoutOrquestador checkout;
    @Autowired
    private CarritoService carritos;
    @Autowired
    private ComprasDelCliente compras;
    @Autowired
    private ProductoRepository productos;
    @Autowired
    private CategoriaRepository categorias;
    @Autowired
    private JdbcTemplate jdbc;

    private Long producto;

    @BeforeEach
    void preparar() {
        producto = ContextoRls.comoSistema(() -> {
            Categoria categoria = categorias.save(Categoria.builder()
                    .name("RLS " + Instant.now()).slug("rls-" + System.nanoTime())
                    .description("Prueba").build());
            return productos.save(Producto.builder()
                    .name("Teclado RLS").description("Prueba").precio(new BigDecimal("100.00"))
                    .stock(10).categoria(categoria).estadoModeracion(EstadoModeracion.APROBADO)
                    .build()).getId();
        });
    }

    @AfterEach
    void salir() {
        SecurityContextHolder.clearContext();
    }

    private void entrarComo(Long usuarioId) {
        Jwt jwt = Jwt.withTokenValue("prueba").header("alg", "none")
                .claim("uid", usuarioId).claim("rol", "CLIENTE").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private int stock() {
        return productos.findById(producto).orElseThrow().getStock();
    }

    private String estadoReserva(String referencia) {
        return jdbc.queryForObject(
                "SELECT estado FROM catalogo.reserva_stock WHERE referencia = ?", String.class, referencia);
    }

    private PreferenciaRequest pagarCon(String metodoPago) {
        Long metodo = jdbc.queryForObject(
                "SELECT id FROM compras.metodopago WHERE lower(name) LIKE ?", Long.class, metodoPago + "%");
        return new PreferenciaRequest(metodo, new DireccionEntrega("Av. Arequipa", "100", null, "15046",
                "Lince", "Lima", "Lima", "PE", "Ana Pérez", "999888777", null, null));
    }

    @Test
    @DisplayName("el rol de la prueba de verdad está sujeto a RLS")
    void elRolNoSeSaltaRls() {
        entrarComo(ANA);
        assertThat(jdbc.update("UPDATE catalogo.producto SET stock = 0 WHERE id = ?", producto))
                .as("una clienta no puede tocar el stock a mano")
                .isZero();
    }

    @Test
    @DisplayName("una clienta compra contra entrega: baja el stock y la compra es solo suya")
    void compraContraEntrega() {
        entrarComo(ANA);
        carritos.agregar(ANA, new AgregarItemRequest(producto, 3));

        var respuesta = checkout.iniciar(ANA, pagarCon("contra"));

        assertThat(respuesta.pedidoId()).isNotNull();
        assertThat(stock()).isEqualTo(7);
        assertThat(carritos.ver(ANA).items()).isEmpty();
        assertThat(compras.pedidosDe(ANA).orElseThrow().pedidos())
                .hasSize(1)
                .allSatisfy(p -> assertThat(p.get("estado")).isEqualTo("CONFIRMADO"));

        // Aunque el código se equivocara y preguntara por Ana, Luis no la ve.
        entrarComo(LUIS);
        assertThat(compras.pedidosDe(ANA).orElseThrow().pedidos()).isEmpty();
    }

    @Test
    @DisplayName("si la pasarela no responde, se dice eso y el stock vuelve al momento")
    void fallaLaPasarela() {
        entrarComo(LUIS);
        carritos.agregar(LUIS, new AgregarItemRequest(producto, 3));

        // En las pruebas no hay credenciales de MercadoPago: crear la preferencia
        // falla con el stock ya reservado, que es el caso que importa.
        assertThatThrownBy(() -> checkout.iniciar(LUIS, pagarCon("mercado")))
                .isInstanceOf(ServicioNoDisponibleException.class);

        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("sin existencias suficientes no se descuenta nada")
    void sinStock() {
        entrarComo(ANA);

        assertThatThrownBy(() -> catalogo.reservarStock("rls-sin-stock-" + producto,
                List.of(new AjusteStock(producto, 11))))
                .isInstanceOf(ConflictoException.class)
                .hasMessageContaining("quedan 10");

        assertThat(stock()).isEqualTo(10);
    }

    @Test
    @DisplayName("una reserva abandonada caduca y devuelve el stock")
    void laReservaCaducadaDevuelveElStock() {
        String referencia = "rls-caducada-" + producto;
        entrarComo(ANA);
        catalogo.reservarStock(referencia, List.of(new AjusteStock(producto, 4)));
        assertThat(stock()).isEqualTo(6);

        jdbc.update("UPDATE catalogo.reserva_stock SET expira_en = now() - interval '1 minute'"
                + " WHERE referencia = ?", referencia);
        // El planificador corre sin nadie identificado.
        SecurityContextHolder.clearContext();
        expiracion.expirar();

        assertThat(estadoReserva(referencia)).isEqualTo("EXPIRADA");
        assertThat(stock()).as("las unidades vuelven a estar a la venta").isEqualTo(10);
    }
}
