package com.backend.compras.pedido;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * La parte de un pedido que vende y envía una tienda.
 *
 * <p>Guarda lo que se cobró en su momento: la tienda puede cambiar luego de nombre o de
 * tarifa, y el pedido no.
 */
@Entity
@Table(schema = "compras", name = "pedido_tienda")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PedidoTienda {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false, updatable = false)
    private Pedido pedido;

    /** El vendedor. {@code null} es la tienda madre, igual que en el producto. */
    @Column(name = "propietario_id", updatable = false)
    private Long propietarioId;

    @Column(name = "tienda_nombre", nullable = false, updatable = false, length = 120)
    private String tiendaNombre;

    @Column(nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "costo_envio", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal costoEnvio;

    /** Se paga en efectivo al recibir. El vendedor no ve el pedido, así que va aquí. */
    @Column(name = "contra_entrega", nullable = false, updatable = false)
    private boolean contraEntrega;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;

    @OneToMany(mappedBy = "parte")
    @Builder.Default
    private List<DetallePedido> detalles = new ArrayList<>();

    public BigDecimal total() {
        return subtotal.add(costoEnvio);
    }
}
