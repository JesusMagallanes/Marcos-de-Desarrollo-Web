package com.backend.compras.envio.dto;

import java.util.List;
import com.backend.compras.pedido.dto.PedidoDtos.PedidoResponse;
import com.backend.compras.pedido.dto.PedidoDtos.DetalleResponse;
import com.backend.compras.pedido.PedidoTienda;
import java.math.BigDecimal;
import java.time.Instant;

import com.backend.compras.envio.Distancia;
import com.backend.compras.envio.Envio;
import com.backend.compras.envio.EstadoEnvio;

import jakarta.validation.constraints.NotNull;

public final class EnvioDtos {

    private EnvioDtos() {
    }

    public record TarifaResponse(BigDecimal umbralGratis, BigDecimal costo) {
    }

    public record EnvioResponse(
            Long id,
            Long pedidoId,
            /** El mismo número que ve quien compró. */
            String numeroPedido,
            Instant fecha,

            /* Quién lo envía y qué va dentro. Sin vendedor, la tienda madre. */
            Long parteId,
            Long propietarioId,
            String tienda,
            List<DetalleResponse> articulos,
            BigDecimal subtotal,
            BigDecimal costoEnvio,
            boolean contraEntrega,
            /** Lo que hay que cobrar en la puerta; cero si ya se pagó, se cobró o se canceló. */
            BigDecimal aCobrar,

            String direccion,
            String referencia,
            String telefonoContacto,

            /*
             * Quién recibe y dónde, en partes.
             *
             * La respuesta solo llevaba `direccion`, la línea de una etiqueta.
             * Con eso el comprador no puede comprobar a dónde va su pedido —ni
             * el distrito, ni el código postal, ni a nombre de quién— que es
             * justo lo que querría mirar cuando lo manda a otra persona, y quien
             * reparte tampoco tenía el nombre por el que preguntar al llegar.
             */
            String receptorNombre,
            String calle,
            String numero,
            String codigoPostal,
            String distrito,
            String provincia,
            String departamento,
            String pais,

            EstadoEnvio estadoEnvio,
            Instant fechaEnvioProgramado,
            Instant fechaEnvioEntregado,

            /*
             * Épica 3: a qué distancia está el destino de la tienda y cuánto se
             * tarda. Son null si el comprador no compartió su ubicación.
             *
             * `distanciaEsEstimada` no es decoración: el cálculo es en línea
             * recta con un ajuste, NO una ruta real. Enseñar "23 min" sin decir
             * que es una estimación sería mentirle a quien organiza el reparto.
             */
            Double distanciaKm,
            Integer minutosEstimados,
            Boolean distanciaEsEstimada) {

        public static EnvioResponse desde(Envio e) {
            return desde(e, null);
        }

        public static EnvioResponse desde(Envio e, Distancia.Estimacion estimacion) {
            PedidoTienda parte = e.getParte();
            return new EnvioResponse(
                    e.getId(),
                    e.getPedido().getId(),
                    PedidoResponse.numeroDe(e.getPedido().getId()),
                    parte.getCreadoEn(),
                    parte.getId(),
                    parte.getPropietarioId(),
                    parte.getTiendaNombre(),
                    parte.getDetalles().stream().map(DetalleResponse::desde).toList(),
                    parte.getSubtotal(),
                    parte.getCostoEnvio(),
                    parte.isContraEntrega(),
                    parte.isContraEntrega() && e.sigueEnCurso() ? parte.total() : BigDecimal.ZERO,
                    e.getDireccion(),
                    e.getReferencia(),
                    e.getTelefonoContacto(),
                    e.getReceptorNombre(),
                    e.getCalle(),
                    e.getNumero(),
                    e.getCodigoPostal(),
                    e.getDistrito(),
                    e.getProvincia(),
                    e.getDepartamento(),
                    e.getPais(),
                    e.getEstadoEnvio(),
                    e.getFechaEnvioProgramado(),
                    e.getFechaEnvioEntregado(),
                    estimacion == null ? null : estimacion.kilometros(),
                    estimacion == null ? null : estimacion.minutos(),
                    estimacion == null ? null : estimacion.esEstimacion());
        }
    }

    public record CambioEstadoEnvio(@NotNull EstadoEnvio estadoEnvio) {
    }
}
