package com.backend.compras;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import com.backend.PruebaIntegracion;
import com.backend.catalogo.categoria.Categoria;
import com.backend.catalogo.categoria.CategoriaRepository;
import com.backend.catalogo.producto.EstadoModeracion;
import com.backend.catalogo.producto.Producto;
import com.backend.catalogo.producto.ProductoRepository;
import com.backend.compras.pago.dto.DireccionEntrega;
import com.backend.compras.pago.dto.PagoDtos.PreferenciaRequest;
import com.backend.shared.seguridad.ContextoRls;

/**
 * Pruebas con Row Level Security ACTIVO, como en producción.
 *
 * <p>Las demás pruebas entran con el superusuario del contenedor, y Postgres no le
 * aplica RLS. Aquí la aplicación se conecta con un rol sin privilegios, en una
 * base aparte, porque es donde se rompe el inventario: un cliente no puede editar
 * productos, y aun así su compra tiene que descontar el stock.
 *
 * <p>Cada clase concreta repite {@code @EnabledIf}: JUnit no la hereda.
 */
@TestPropertySource(properties = {
        "spring.datasource.url=${rls.url}",
        "spring.datasource.username=" + PruebaConRls.ROL,
        "spring.datasource.password=app",
})
abstract class PruebaConRls extends PruebaIntegracion {

    private static final String BASE = "smartzone_rls";
    static final String ROL = "app_sin_privilegios";

    static final Long ANA = 501L;
    static final Long LUIS = 502L;

    @DynamicPropertySource
    static void rolDeAplicacion(DynamicPropertyRegistry registro) throws SQLException {
        POSTGRES.start();
        String url = urlRls();

        // Se rehace entera: si Spring tuviera que crear el contexto otra vez, la
        // base de la vez anterior seguiría ahí.
        ejecutar(POSTGRES.getJdbcUrl(),
                "DROP DATABASE IF EXISTS " + BASE + " WITH (FORCE)",
                "DROP ROLE IF EXISTS " + ROL,
                "CREATE DATABASE " + BASE,
                "CREATE ROLE " + ROL + " LOGIN PASSWORD 'app' NOSUPERUSER NOBYPASSRLS");
        // Antes de migrar: así los permisos alcanzan a todo lo que cree Flyway.
        ejecutar(url,
                "ALTER DEFAULT PRIVILEGES GRANT USAGE ON SCHEMAS TO " + ROL,
                "ALTER DEFAULT PRIVILEGES GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO " + ROL,
                "ALTER DEFAULT PRIVILEGES GRANT USAGE, SELECT ON SEQUENCES TO " + ROL);

        registro.add("rls.url", () -> url);
    }

    private static String urlRls() {
        return POSTGRES.getJdbcUrl().replace("/smartzone_test", "/" + BASE);
    }

    /** Como superusuario y en la base de estas pruebas: para preparar lo que la app no puede. */
    static void comoDueno(String... sentencias) {
        try {
            ejecutar(urlRls(), sentencias);
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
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
    ProductoRepository productos;
    @Autowired
    CategoriaRepository categorias;
    @Autowired
    JdbcTemplate jdbc;

    Long producto;

    @BeforeEach
    void preparar() {
        producto = crearProducto(10);
    }

    @AfterEach
    void salir() {
        SecurityContextHolder.clearContext();
    }

    Long crearProducto(int stock) {
        return crearProducto(stock, null);
    }

    Long crearProducto(int stock, Long propietarioId) {
        return ContextoRls.comoSistema(() -> {
            Categoria categoria = categorias.save(Categoria.builder()
                    .name("RLS " + Instant.now()).slug("rls-" + System.nanoTime())
                    .description("Prueba").build());
            return productos.save(Producto.builder()
                    .name("Teclado RLS").description("Prueba").precio(new BigDecimal("100.00"))
                    .stock(stock).categoria(categoria).estadoModeracion(EstadoModeracion.APROBADO)
                    .propietarioId(propietarioId)
                    .build()).getId();
        });
    }

    void entrarComo(Long usuarioId) {
        entrarComo(usuarioId, "CLIENTE");
    }

    void entrarComo(Long usuarioId, String rol) {
        Jwt jwt = Jwt.withTokenValue("prueba").header("alg", "none")
                .claim("uid", usuarioId).claim("rol", rol).build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    int stock() {
        return stockDe(producto);
    }

    int stockDe(Long id) {
        return productos.findById(id).orElseThrow().getStock();
    }

    String estadoReserva(String referencia) {
        return jdbc.queryForObject(
                "SELECT estado FROM catalogo.reserva_stock WHERE referencia = ?", String.class, referencia);
    }

    void caducar(String referencia) {
        jdbc.update("UPDATE catalogo.reserva_stock SET expira_en = now() - interval '1 minute'"
                + " WHERE referencia = ?", referencia);
    }

    PreferenciaRequest pagarCon(String metodoPago) {
        Long metodo = jdbc.queryForObject(
                "SELECT id FROM compras.metodopago WHERE lower(name) LIKE ?", Long.class, metodoPago + "%");
        return new PreferenciaRequest(metodo, new DireccionEntrega("Av. Arequipa", "100", null, "15046",
                "Lince", "Lima", "Lima", "PE", "Ana Pérez", "999888777", null, null));
    }
}
