package com.backend.catalogo.inventario;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.backend.shared.seguridad.ContextoRls;

import lombok.RequiredArgsConstructor;

/**
 * Devuelve a la venta el stock de quien empezó a pagar y no volvió.
 *
 * <p>Está separado de {@link InventarioService} porque el contexto de sistema tiene
 * que existir ANTES de que se abra la transacción. Sin él, la política de
 * {@code producto} esconde la fila al querer actualizarla: la reserva quedaba
 * EXPIRADA y las unidades no volvían nunca.
 */
@Component
@RequiredArgsConstructor
public class ExpiracionReservas {

    private final InventarioService inventario;

    @Scheduled(fixedDelay = 60_000)
    public void expirar() {
        ContextoRls.comoSistema(inventario::expirarReservas);
    }
}
