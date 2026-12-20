package com.backend.compras;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;

import com.backend.catalogo.CondicionesDeCompra;
import com.backend.compras.envio.TarifaEnvio;
import com.backend.compras.metodopago.MetodoPagoRepository;

import lombok.RequiredArgsConstructor;

/** Le cuenta al catálogo las condiciones con las que de verdad se cobra. */
@Service
@RequiredArgsConstructor
class CondicionesDeCompraService implements CondicionesDeCompra {

    private final TarifaEnvio tarifa;
    private final MetodoPagoRepository metodos;

    @Override
    public BigDecimal envioGratisDesde() {
        return tarifa.umbralGratis();
    }

    @Override
    public BigDecimal costoDeEnvio() {
        return tarifa.costo();
    }

    @Override
    public List<MedioDePago> mediosDePago() {
        return metodos.findAllByOrderByIdAsc().stream()
                .map(m -> new MedioDePago(m.getName(), m.getDescription()))
                .toList();
    }
}
