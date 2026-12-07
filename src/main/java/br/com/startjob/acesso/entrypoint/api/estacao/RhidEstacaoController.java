package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.rhid.SalvarConfiguracaoRhid;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Configuração da integração RHID pelo desktop (GET/POST /access/rhid do DesktopParidadeApi), com o cliente do
 * JWT de estação. A senha nunca volta na listagem; vazia no POST mantém a gravada.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access/rhid", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: RHID", description = "Configuração da integração RHID pelo desktop")
public class RhidEstacaoController {

    private final ConfiguracaoRhidGateway rhid;
    private final DesktopSyncGateway desktopSyncGateway;

    public record RhidItem(Long id, String email, String senha, String dominio, String urlBase,
                           Integer intervaloMinutos, Boolean exportacaoAutomatica) {
    }

    @GetMapping
    public ResponseEntity<?> listar(@RequestParam(value = "client", required = false) Long client,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        try {
            return ResponseEntity.ok(rhid.listar(estacao.clienteId()).stream()
                    .map(c -> new RhidItem(c.id(), c.email(), null, c.dominio(), c.urlBase(), c.intervaloMinutos(),
                            c.exportacaoAutomatica()))
                    .toList());
        } catch (RuntimeException e) {
            log.error("Erro em GET /access/rhid", e);
            return erro("Não foi possível listar a configuração RHID.");
        }
    }

    @Operation(summary = "Cria ou altera a configuração RHID do cliente")
    @PostMapping
    public ResponseEntity<?> salvar(@RequestBody(required = false) RhidItem b,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.email() == null || b.email().isBlank()) {
            return erro("E-mail é obrigatório.");
        }
        try {
            rhid.salvar(estacao.clienteId(), new SalvarConfiguracaoRhid(b.id(), b.email(), b.senha(), b.dominio(),
                    b.urlBase(), b.intervaloMinutos(), b.exportacaoAutomatica()));
            desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            return ResponseEntity.ok(Map.of("status", "OK", "message", "Configuração RHID salva."));
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro em POST /access/rhid", e);
            return erro("Não foi possível salvar a configuração RHID.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
