package com.backend.compras.carrito;

import java.util.Optional;
import com.backend.compras.carrito.dto.CarritoDtos.GrupoTienda;
import com.backend.compras.CatalogoInterno.Vendedor;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.compras.carrito.dto.CarritoDtos.AgregarItemRequest;
import com.backend.compras.carrito.dto.CarritoDtos.CarritoResponse;
import com.backend.compras.carrito.dto.CarritoDtos.ItemResponse;
import com.backend.catalogo.producto.dto.ProductoDtos.LineaPrecio;
import com.backend.compras.CatalogoInterno;
import com.backend.compras.envio.TarifaEnvio;
import com.backend.shared.error.ConflictoException;
import com.backend.shared.error.RecursoNoEncontradoException;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class CarritoService {

    private final CarritoRepository carritoRepositorio;
    private final CarritoItemRepository itemRepositorio;
    private final CatalogoInterno catalogo;
    private final TarifaEnvio tarifaEnvio;
    private final EntityManager entityManager;

    @Transactional
    public Carrito obtenerOCrear(Long usuarioId) {
        return carritoRepositorio.findByUsuarioId(usuarioId)
                .orElseGet(() -> carritoRepositorio.save(
                        Carrito.builder().usuarioId(usuarioId).build()));
    }

    public CarritoResponse ver(Long usuarioId) {
        return carritoRepositorio.buscarConItems(usuarioId)
                .map(this::construir)
                .orElseGet(this::vacio);
    }

    @Transactional
    public CarritoResponse agregar(Long usuarioId, AgregarItemRequest peticion) {
        Carrito carrito = obtenerOCrear(usuarioId);

        // Se valida contra catálogo antes de guardar: no se admiten productos
        // inexistentes ni cantidades por encima del stock.
        LineaPrecio linea = catalogo.precios(List.of(peticion.productoId())).stream()
                .findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "El producto " + peticion.productoId() + " no existe"));

        CarritoItem item = itemRepositorio
                .findByCarritoIdAndProductoId(carrito.getId(), peticion.productoId())
                .orElse(null);

        int cantidadFinal = (item == null ? 0 : item.getCantidad()) + peticion.cantidad();

        if (cantidadFinal > linea.stock()) {
            throw new ConflictoException(
                    "Solo quedan " + linea.stock() + " unidades de '" + linea.nombre() + "'");
        }

        if (item == null) {
            item = CarritoItem.builder()
                    .productoId(peticion.productoId())
                    .cantidad(peticion.cantidad())
                    .build();
            // Por el método de la entidad y no solo con `.carrito(carrito)`: la
            // relación es bidireccional y hay que mantener los dos lados. Con un
            // carrito recién creado, la instancia que vuelve a dar el contexto de
            // persistencia es esta misma, con su lista en memoria; si la línea no
            // entraba en ella, el primer producto de un cliente nuevo se guardaba
            // pero la respuesta decía que el carrito seguía vacío.
            carrito.agregar(item);
        } else {
            item.setCantidad(cantidadFinal);
        }

        itemRepositorio.save(item);
        return construir(obtenerOCrear(usuarioId));
    }

    @Transactional
    public CarritoResponse cambiarCantidad(Long usuarioId, Long itemId, int cantidad) {
        Carrito carrito = obtenerOCrear(usuarioId);

        CarritoItem item = itemRepositorio.findByIdAndCarritoId(itemId, carrito.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("El ítem no está en tu carrito"));

        LineaPrecio linea = catalogo.precios(List.of(item.getProductoId())).stream()
                .findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("El producto ya no está disponible"));

        if (cantidad > linea.stock()) {
            throw new ConflictoException("Solo quedan " + linea.stock() + " unidades disponibles");
        }

        item.setCantidad(cantidad);
        itemRepositorio.save(item);
        return construir(carrito);
    }

    /**
     * Quita una línea del carrito.
     *
     * <p>El borrado es una sentencia explícita y se comprueba cuántas filas
     * tocó. Antes se quitaba el ítem de la colección y se dejaba que el
     * {@code orphanRemoval} de JPA hiciera el resto, que funciona hasta que no
     * funciona: si el DELETE no alcanzaba ninguna fila, nadie se enteraba —el
     * endpoint devolvía 200 y un carrito que ya no incluía el producto, porque
     * la respuesta se construía desde la colección en memoria— y el producto
     * reaparecía al recargar la página. Un borrado que no borra tiene que dar
     * error, no un 200 optimista.
     */
    @Transactional
    public CarritoResponse eliminar(Long usuarioId, Long itemId) {
        Carrito carrito = obtenerOCrear(usuarioId);

        CarritoItem item = itemRepositorio.findByIdAndCarritoId(itemId, carrito.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("El ítem no está en tu carrito"));

        int borradas = itemRepositorio.borrarDelCarrito(item.getId(), carrito.getId());
        if (borradas == 0) {
            log.error("El ítem {} del carrito {} no se pudo borrar: la sentencia no tocó ninguna fila",
                    itemId, carrito.getId());
            throw new ConflictoException("No se pudo quitar el producto del carrito. Vuelve a intentarlo.");
        }

        // La colección en memoria todavía tiene el ítem que se acaba de borrar
        // en la base: si se construyera la respuesta con ella, se enseñaría un
        // carrito distinto del que quedó guardado. Se relee.
        return releerCarrito(usuarioId);
    }

    /**
     * Borra todas las líneas con una sentencia y saca el carrito del contexto
     * de persistencia.
     *
     * <p>El {@code detach} es lo que hace que funcione dentro del checkout. Ahí
     * el carrito ya se leyó con sus líneas (de ellas sale el pedido), así que
     * siguen en memoria después del DELETE. Vaciar la colección —lo que se
     * hacía— activaba el {@code orphanRemoval}: al confirmar, Hibernate volvía a
     * borrar esas líneas, no encontraba ninguna fila y abortaba la transacción
     * entera. Cada compra contra entrega acababa en un 409 y se deshacía.
     * Desacoplado (y por cascada, sus líneas), Hibernate deja de seguirlo; el
     * pedido y el envío de la misma transacción siguen gestionados.
     */
    @Transactional
    public CarritoResponse vaciar(Long usuarioId) {
        Carrito carrito = obtenerOCrear(usuarioId);
        itemRepositorio.borrarTodoElCarrito(carrito.getId());
        entityManager.detach(carrito);
        return vacio();
    }

    /**
     * Vuelve a leer el carrito de la base tras un borrado.
     *
     * <p>El {@code clear()} es lo que hace que sea una lectura de verdad: sin
     * él, la consulta devolvería las entidades que JPA ya tiene en memoria,
     * incluida la línea recién borrada, y la respuesta volvería a mentir.
     */
    private CarritoResponse releerCarrito(Long usuarioId) {
        entityManager.flush();
        entityManager.clear();
        return carritoRepositorio.buscarConItems(usuarioId)
                .map(this::construir)
                .orElseGet(this::vacio);
    }

    /** Enriquece los items con datos de catálogo y calcula subtotal, envío y total. */
    public CarritoResponse construir(Carrito carrito) {
        List<CarritoItem> items = carrito.getItems();
        if (items.isEmpty()) {
            return vacio();
        }

        List<Long> ids = items.stream().map(CarritoItem::getProductoId).toList();
        Map<Long, LineaPrecio> porId = new LinkedHashMap<>();
        catalogo.precios(ids).forEach(l -> porId.put(l.productoId(), l));

        List<ItemResponse> respuesta = new ArrayList<>();
        // Por vendedor, en el orden en que se añadieron. Vacío es la tienda madre.
        Map<Optional<Long>, BigDecimal> porTienda = new LinkedHashMap<>();
        BigDecimal subtotal = BigDecimal.ZERO;

        for (CarritoItem item : items) {
            LineaPrecio linea = porId.get(item.getProductoId());
            if (linea == null) {
                // El producto desapareció del catálogo: se omite en vez de romper
                // la vista del carrito.
                continue;
            }

            BigDecimal parcial = linea.precio().multiply(BigDecimal.valueOf(item.getCantidad()));
            subtotal = subtotal.add(parcial);

            respuesta.add(new ItemResponse(
                    item.getId(),
                    item.getProductoId(),
                    linea.nombre(),
                    linea.precio(),
                    item.getCantidad(),
                    linea.imageUrl(),
                    linea.stock(),
                    linea.propietarioId()));
            porTienda.merge(Optional.ofNullable(linea.propietarioId()), parcial, BigDecimal::add);
        }

        List<GrupoTienda> tiendas = porTienda.entrySet().stream()
                .map(t -> grupo(t.getKey().orElse(null), t.getValue())).toList();
        BigDecimal envio = tiendas.stream().map(GrupoTienda::costoEnvio).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CarritoResponse(respuesta, subtotal, envio, subtotal.add(envio),
                tiendas.size() == 1 ? tiendas.get(0).envioGratisDesde() : null, tiendas);
    }

    private CarritoResponse vacio() {
        return new CarritoResponse(List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                tarifaEnvio.umbralGratis(), List.of());
    }

    /** Cada tienda envía lo suyo: su costo y su umbral miran solo lo que se le compra a ella. */
    private GrupoTienda grupo(Long propietarioId, BigDecimal subtotal) {
        Vendedor vendedor = catalogo.vendedor(propietarioId);
        return new GrupoTienda(propietarioId, vendedor.nombre(), vendedor.slug(), subtotal,
                tarifaEnvio.para(subtotal, vendedor.costoEnvio(), vendedor.envioGratisDesde()),
                vendedor.costoEnvio() == null ? tarifaEnvio.umbralGratis() : vendedor.envioGratisDesde());
    }
}
