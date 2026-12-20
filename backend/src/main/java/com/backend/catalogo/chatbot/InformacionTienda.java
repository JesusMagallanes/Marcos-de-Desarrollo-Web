package com.backend.catalogo.chatbot;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.backend.catalogo.CondicionesDeCompra;
import com.backend.catalogo.CondicionesDeCompra.MedioDePago;
import com.backend.catalogo.tienda.TiendaService;
import com.backend.catalogo.tienda.dto.TiendaDtos.TiendaResponse;

import lombok.RequiredArgsConstructor;

/**
 * Lo que el chat puede afirmar sobre envíos, pagos y contacto.
 *
 * <p>Eran tres textos fijos, y mentían: daban otro teléfono que el pie de página y
 * prometían transferencias y cuotas que el checkout no ofrece. Salen de lo mismo que
 * la web enseña y cobra, así que no pueden contradecirla. Las reglas y la IA usan
 * los dos este texto.
 */
@Component
@RequiredArgsConstructor
class InformacionTienda {

    private final TiendaService tienda;
    private final CondicionesDeCompra condiciones;

    String envio() {
        StringBuilder html = new StringBuilder("<b>Envíos:</b><br><br>")
                .append("Lo que vende SmartZone llega gratis en compras desde <b>").append(soles(condiciones.envioGratisDesde()))
                .append("</b>; por debajo de ese importe, ").append(soles(condiciones.costoDeEnvio()))
                .append(". Las demás tiendas cobran su propio envío: lo ves en su página y en el carrito.<br>");
        linea(html, "", tienda.obtener().informacionEnvio());
        return html.append("Puedes seguir tu pedido desde «Mis compras».").toString();
    }

    String pago() {
        List<MedioDePago> medios = condiciones.mediosDePago();
        if (medios.isEmpty()) {
            return "Ahora mismo no hay métodos de pago activos. Escríbenos y te ayudamos.";
        }
        return "<b>Puedes pagar con:</b><br><br>" + medios.stream()
                .map(m -> "<b>" + HtmlUtils.htmlEscape(m.nombre(), "UTF-8") + "</b>: "
                        + HtmlUtils.htmlEscape(m.descripcion(), "UTF-8"))
                .collect(Collectors.joining("<br>"));
    }

    String contacto() {
        TiendaResponse t = tienda.obtener();
        StringBuilder html = new StringBuilder("<b>Contáctanos:</b><br><br>");
        linea(html, "Teléfono: ", t.telefono());
        linea(html, "WhatsApp: ", t.whatsapp() == null ? null : "+" + t.whatsapp());
        linea(html, "Correo: ", t.correo());
        linea(html, "Horario: ", t.horario());
        return html.toString();
    }

    /** Lo mismo, sin HTML, para el prompt del asistente. */
    String enTexto() {
        String sinEtiquetas = (envio() + "\n" + pago() + "\n" + contacto())
                .replace("<br>", "\n")
                .replaceAll("<[^>]+>", "")
                .replaceAll("\\n\\s*\\n+", "\n")
                .trim();
        return HtmlUtils.htmlUnescape(sinEtiquetas);
    }

    private static void linea(StringBuilder html, String etiqueta, String valor) {
        if (valor != null && !valor.isBlank()) {
            html.append(etiqueta).append(HtmlUtils.htmlEscape(valor, "UTF-8").replace("\n", "<br>"))
                    .append("<br>");
        }
    }

    /** «S/ 200», y «S/ 12.50» solo cuando hay céntimos. */
    private static String soles(BigDecimal importe) {
        BigDecimal limpio = importe.stripTrailingZeros();
        return "S/ " + (limpio.scale() <= 0 ? limpio.toPlainString()
                : importe.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }
}
