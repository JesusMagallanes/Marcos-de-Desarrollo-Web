package com.backend.compras.envio;

import java.util.List;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.backend.compras.envio.dto.EnvioDtos.EnvioResponse;
import com.backend.compras.pedido.Pedido;
import com.backend.compras.pedido.PedidoTienda;
import com.backend.compras.saga.SagaCheckout;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class EnvioService {

    private final EnvioRepository repositorio;

    /*
     * Desde dónde salen los repartos. Se configura porque una tienda se muda y
     * dejarlo escrito en el código obligaría a recompilar; el valor por defecto
     * es el centro de Lima, que sirve para desarrollo.
     *
     * <p>Las dos son NEGATIVAS: Lima está en el hemisferio sur y al oeste de
     * Greenwich. El `-` va pegado al número y no es la sintaxis `${VAR:-x}` de
     * bash; el separador de Spring es el `:` que lo precede.
     */
    @Value("${compras.tienda.latitud:-12.046374}")
    private BigDecimal tiendaLat;

    @Value("${compras.tienda.longitud:-77.042793}")
    private BigDecimal tiendaLon;

    public List<EnvioResponse> listar(EstadoEnvio estado) {
        // La lista del panel SÍ lleva la distancia: es la pantalla desde la que
        // se organizan los repartos.
        return repositorio.listar(estado).stream().map(this::conDistancia).toList();
    }

    /** Lo que un vendedor tiene que enviar: su parte de cada pedido, y nada más. */
    public List<EnvioResponse> ventasDe(Long vendedorId) {
        return repositorio.listarPorVendedor(vendedorId).stream().map(EnvioResponse::desde).toList();
    }

    public List<EnvioResponse> misEnvios(Long usuarioId) {
        // Al comprador no se le calcula la distancia: es información para quien
        // reparte, y a él solo le diría a qué distancia está de la tienda un
        // paquete que ya pidió.
        return repositorio.listarPorUsuario(usuarioId).stream().map(EnvioResponse::desde).toList();
    }

    /**
     * Con la distancia desde la tienda: es lo que necesita quien organiza los
     * repartos para agruparlos por zona y decidir qué sale antes.
     */
    public EnvioResponse conDistancia(Envio envio) {
        // Lo de una afiliada sale de su local, no de la tienda madre.
        if (envio.getParte().getPropietarioId() != null) {
            return EnvioResponse.desde(envio);
        }
        return EnvioResponse.desde(envio,
                Distancia.desdeLaTienda(tiendaLat, tiendaLon, envio.getLatitud(), envio.getLongitud()));
    }

    /**
     * Uno por tienda. Se crean al confirmarse el pago, con el destino que el comprador eligió al
     * iniciar el checkout. No se le vuelve a preguntar: en ese momento ya no
     * está en la tienda, y antes esto ponía la cadena literal "Por confirmar",
     * con lo que cada pedido pagado era un pedido que no se podía entregar.
     */
    @Transactional
    public void crearParaPedido(Pedido pedido, SagaCheckout saga) {
        if (repositorio.existsByPedidoId(pedido.getId())) {
            return;
        }
        for (PedidoTienda parte : pedido.getPartes()) {
            repositorio.save(Envio.builder()
                    .pedido(pedido)
                    .parte(parte)
                    .direccion(saga.getDireccionEnvio())
                    .referencia(saga.getReferenciaEnvio())
                    .telefonoContacto(saga.getTelefonoContacto())
                    .calle(saga.getCalle())
                    .numero(saga.getNumero())
                    .codigoPostal(saga.getCodigoPostal())
                    .distrito(saga.getDistrito())
                    .provincia(saga.getProvincia())
                    .departamento(saga.getDepartamento())
                    .pais(saga.getPais())
                    .receptorNombre(saga.getReceptorNombre())
                    .latitud(saga.getLatitud())
                    .longitud(saga.getLongitud())
                    .estadoEnvio(EstadoEnvio.PENDIENTE)
                    .build());
        }
        log.info("{} envíos creados para el pedido {}", pedido.getPartes().size(), pedido.getId());
    }
}
