package com.backend.catalogo.tienda.dto;

import java.util.EnumMap;
import java.util.Map;

import com.backend.catalogo.tienda.PreguntaFrecuente;
import com.backend.catalogo.tienda.RedSocial;
import com.backend.catalogo.tienda.Tienda;
import com.backend.shared.validacion.Saneador;
import com.backend.shared.validacion.UrlSegura;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class TiendaDtos {

    private TiendaDtos() {
    }

    public record TiendaResponse(
            String nombre,
            String titular,
            String presentacion,
            String portadaUrl,
            String descripcion,
            String informacionEnvio,
            String telefono,
            String whatsapp,
            String correo,
            String horario,
            Map<RedSocial, String> redes) {

        public static TiendaResponse desde(Tienda t) {
            // Copia, y no la colección de Hibernate: la respuesta se guarda en caché
            // y sobrevive a la transacción. Como EnumMap, siempre en el mismo orden.
            Map<RedSocial, String> redes = new EnumMap<>(RedSocial.class);
            redes.putAll(t.getRedes());
            return new TiendaResponse(t.getNombre(), t.getTitular(), t.getPresentacion(),
                    t.getPortadaUrl(), t.getDescripcion(), t.getInformacionEnvio(), t.getTelefono(),
                    t.getWhatsapp(), t.getCorreo(), t.getHorario(), redes);
        }
    }

    /** Los topes son los de las columnas. Lo opcional que llega en blanco se guarda como nulo. */
    public record TiendaRequest(
            @NotBlank @Size(max = 80) String nombre,
            @NotBlank @Size(max = 80) String titular,
            @NotBlank @Size(max = 300) String presentacion,
            @Size(max = 1000) @UrlSegura String portadaUrl,
            @Size(max = 2000) String descripcion,
            @Size(max = 500) String informacionEnvio,
            @Size(max = 40) @Pattern(regexp = "^[0-9+() -]+$",
                    message = "El teléfono solo admite números, espacios y los signos + ( ) -") String telefono,
            @Pattern(regexp = "^[1-9][0-9]{9,14}$",
                    message = "El WhatsApp va con el código de país, por ejemplo 51 999 888 777") String whatsapp,
            @Size(max = 150) @Email(message = "El correo no es válido") String correo,
            @Size(max = 160) String horario,
            Map<@NotNull RedSocial, @Size(max = 300) @Pattern(regexp = "^https://[^\\s]+$",
                    message = "El enlace de una red tiene que empezar por https://") String> redes) {

        public TiendaRequest {
            nombre = Saneador.texto(nombre);
            titular = Saneador.texto(titular);
            presentacion = Saneador.textoMultilinea(presentacion);
            portadaUrl = Saneador.textoONulo(portadaUrl);
            descripcion = Saneador.textoMultilineaONulo(descripcion);
            informacionEnvio = Saneador.textoMultilineaONulo(informacionEnvio);
            telefono = Saneador.textoONulo(telefono);
            whatsapp = whatsapp == null ? null : Saneador.textoONulo(whatsapp.replaceAll("[\\s+()-]", ""));
            correo = Saneador.textoONulo(correo);
            horario = Saneador.textoONulo(horario);
            redes = sinVacias(redes);
        }

        private static Map<RedSocial, String> sinVacias(Map<RedSocial, String> redes) {
            Map<RedSocial, String> limpias = new EnumMap<>(RedSocial.class);
            if (redes != null) {
                redes.forEach((red, url) -> {
                    String limpia = Saneador.textoONulo(url);
                    if (limpia != null) {
                        limpias.put(red, limpia);
                    }
                });
            }
            return limpias;
        }
    }

    public record PreguntaResponse(Long id, String pregunta, String respuesta, Integer posicion,
            Boolean publicada) {

        public static PreguntaResponse desde(PreguntaFrecuente p) {
            return new PreguntaResponse(p.getId(), p.getPregunta(), p.getRespuesta(),
                    p.getPosicion(), p.getPublicada());
        }
    }

    public record PreguntaRequest(
            @NotBlank @Size(max = 200) String pregunta,
            @NotBlank @Size(max = 2000) String respuesta,
            @NotNull @Min(0) @Max(999) Integer posicion,
            @NotNull Boolean publicada) {

        public PreguntaRequest {
            pregunta = Saneador.texto(pregunta);
            respuesta = Saneador.textoMultilinea(respuesta);
        }
    }
}
