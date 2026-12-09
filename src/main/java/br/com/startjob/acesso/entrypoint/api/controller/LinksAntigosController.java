package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Links públicos enviados antes da migração (https://host/sistema/cadastroFacialPorLink.xhtml?...): redireciona
 * para a mesma página no painel novo, com os mesmos parâmetros. cadastroAutoatendimento.xhtml era só um
 * redirecionamento para ela no legado.
 */
@Hidden
@RestController
@RequiredArgsConstructor
public class LinksAntigosController {

    static final String PAGINA = "cadastroFacialPorLink.xhtml";

    private final SmartAcessoProperties properties;

    @GetMapping({"/" + PAGINA, "/cadastroAutoatendimento.xhtml"})
    public ResponseEntity<String> cadastroFacial(HttpServletRequest request) {
        String base = properties.getLegado().getUrlPublica();
        if (base == null || base.isBlank()) {
            return indisponivel();
        }
        String destino = (base.endsWith("/") ? base : base + "/") + PAGINA
                + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
        // Configuração errada (URL pública apontando para este próprio backend) daria um laço de redirecionamento.
        if (destino.startsWith(request.getRequestURL().toString())) {
            return indisponivel();
        }
        return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, destino).build();
    }

    private static ResponseEntity<String> indisponivel() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.TEXT_PLAIN)
                .body("Página de cadastro facial indisponível. Avise a portaria.");
    }
}
