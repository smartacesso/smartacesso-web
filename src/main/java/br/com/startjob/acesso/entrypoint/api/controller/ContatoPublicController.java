package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.usecase.contato.ContatoComercialUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1/public/contato")
@Tag(name = "Fale conosco (público)", description = "Formulário de contato da página inicial")
public class ContatoPublicController {

    /** Por endereço de origem, numa hora. */
    static final int LIMITE_POR_IP = 5;
    /** De todo mundo junto, numa hora: protege a caixa de e-mail contra enxurrada. */
    static final int LIMITE_GERAL = 60;
    private static final Duration JANELA = Duration.ofHours(1);

    private final ContatoComercialUseCase useCase;
    private final Map<String, Deque<Long>> porIp = new ConcurrentHashMap<>();
    private final Deque<Long> geral = new ArrayDeque<>();

    public ContatoPublicController(ContatoComercialUseCase useCase) {
        this.useCase = useCase;
    }

    /** {@code site} é um campo oculto do formulário: gente não preenche, robô sim. */
    public record ContatoRequest(String nome, String telefone, String email, String mensagem, String site) {
    }

    @Operation(summary = "Envia o pedido de contato ao e-mail comercial")
    @PostMapping
    public ResponseEntity<Map<String, String>> enviar(@RequestBody(required = false) ContatoRequest r,
                                                      HttpServletRequest request) {
        if (!permitir(origem(request))) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("message",
                    "Muitos envios seguidos. Tente mais tarde ou escreva para " + useCase.destino() + "."));
        }
        useCase.enviar(r == null ? null
                : new ContatoComercialUseCase.Pedido(r.nome(), r.telefone(), r.email(), r.mensagem(), r.site()));
        return ResponseEntity.ok(Map.of("message", "Recebemos seu contato. Retornaremos em breve."));
    }

    synchronized boolean permitir(String ip) {
        long agora = System.currentTimeMillis();
        long corte = agora - JANELA.toMillis();
        descartarAntigos(geral, corte);
        porIp.values().forEach(d -> descartarAntigos(d, corte));
        porIp.values().removeIf(Deque::isEmpty);
        Deque<Long> doIp = porIp.computeIfAbsent(ip, k -> new ArrayDeque<>());
        if (doIp.size() >= LIMITE_POR_IP || geral.size() >= LIMITE_GERAL) {
            return false;
        }
        doIp.addLast(agora);
        geral.addLast(agora);
        return true;
    }

    private static void descartarAntigos(Deque<Long> d, long corte) {
        while (!d.isEmpty() && d.peekFirst() < corte) {
            d.pollFirst();
        }
    }

    /**
     * Atrás do Nginx o endereço real é o último do X-Forwarded-For ($proxy_add_x_forwarded_for acrescenta no fim);
     * os anteriores vêm do cliente e podem ser inventados.
     */
    private static String origem(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            String[] partes = fwd.split(",");
            return partes[partes.length - 1].trim();
        }
        return request.getRemoteAddr();
    }
}
