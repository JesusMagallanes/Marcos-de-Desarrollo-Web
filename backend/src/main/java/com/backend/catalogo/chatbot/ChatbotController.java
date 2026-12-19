package com.backend.catalogo.chatbot;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.backend.catalogo.chatbot.dto.ChatbotDtos.MensajeRequest;
import com.backend.catalogo.chatbot.dto.ChatbotDtos.RespuestaChat;

import com.backend.shared.seguridad.JwtUtils;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/chatbot")
@RequiredArgsConstructor
public class ChatbotController {

    private final ChatbotService servicio;

    @PostMapping("/mensaje")
    /**
     * Público. Si llega con sesión, se usa para una sola cosa: que el
     * asistente pueda consultar los pedidos de ESA persona.
     */
    public RespuestaChat mensaje(@Valid @RequestBody MensajeRequest peticion,
            @AuthenticationPrincipal Jwt jwt) {
        return servicio.responder(peticion.mensaje(), peticion.historialOVacio(),
                jwt == null ? null : JwtUtils.uidDe(jwt));
    }
}
