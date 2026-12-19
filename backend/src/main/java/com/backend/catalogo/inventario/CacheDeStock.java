package com.backend.catalogo.inventario;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.backend.shared.config.CacheConfig;

/**
 * Vacía los listados cuando cambia el stock, para que la tienda no siga ofreciendo
 * durante un minuto lo que se acaba de agotar.
 *
 * <p>Después de confirmar, no antes: entre medias otra visita volvería a guardar en
 * la caché el número viejo.
 */
@Component
public class CacheDeStock {

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @CacheEvict(cacheNames = {CacheConfig.PORTADA, CacheConfig.LISTADOS}, allEntries = true)
    public void alCambiar(RegistroStock.StockCambiado cambio) {
        // Todo el trabajo lo hace la anotación.
    }
}
