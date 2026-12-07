package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.estacao.PedidosEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * solicitarExcecao, garantirUniqueId e preencherUniqueIds do DesktopApiService do legado, chamados pelo Core,
 * com o cliente do JWT de estação e as mesmas respostas.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: pedidos", description = "Exceção de acesso e unique id de pedestres")
public class PedidosEstacaoController {

    /** Ids a partir daqui são temporários da estação (13 dígitos) e não existem na web. */
    static final long ID_TEMPORARIO = 1_000_000_000_000L;

    private final PedidosEstacaoUseCase pedidos;
    private final DesktopSyncGateway desktopSyncGateway;

    public record ExcecaoRequest(Long idPedestre, String equipamento, String motivo, String cartao) {
    }

    public record GarantirRequest(Long idUser) {
    }

    public record PreencherRequest(Boolean avisar) {
    }

    @Operation(summary = "Pedido de exceção de acesso para a gestão aprovar no app")
    @PostMapping("/solicitarExcecao")
    public ResponseEntity<?> solicitarExcecao(@RequestBody(required = false) ExcecaoRequest b,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        ExcecaoRequest r = b == null ? new ExcecaoRequest(null, null, null, null) : b;
        try {
            Long idEstacao = estacao.estacaoId() != null ? estacao.estacaoId() : estacao.usuarioOuEstacaoId();
            Long id = pedidos.solicitarExcecao(estacao.clienteId(), r.idPedestre(), r.equipamento(), idEstacao,
                    r.motivo(), r.cartao());
            return ResponseEntity.ok(Map.of("id", id));
        } catch (BusinessException e) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro em /access/solicitarExcecao", e);
            return ResponseEntity.internalServerError().contentType(MediaType.TEXT_PLAIN)
                    .body("Não foi possível registrar o pedido.");
        }
    }

    @Operation(summary = "Unique id do pedestre, gerado se faltar")
    @PostMapping("/garantirUniqueId")
    public ResponseEntity<Map<String, String>> garantirUniqueId(@RequestBody(required = false) GarantirRequest b,
                                                                @AuthenticationPrincipal StationPrincipal estacao) {
        Long id = b == null ? null : b.idUser();
        if (id == null || id <= 0 || id >= ID_TEMPORARIO) {
            return ResponseEntity.badRequest().body(Map.of("message", "Pedestre invalido."));
        }
        try {
            String uniqueId = pedidos.garantirUniqueId(estacao.clienteId(), id);
            if (uniqueId == null || uniqueId.isBlank()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Pedestre nao encontrado."));
            }
            return ResponseEntity.ok(Map.of("uniqueId", uniqueId));
        } catch (RuntimeException e) {
            log.error("Erro em /access/garantirUniqueId", e);
            return ResponseEntity.internalServerError().body(Map.of("message", "Falha ao garantir unique id."));
        }
    }

    @Operation(summary = "Gera o unique id de todos os pedestres do cliente que não têm",
            description = "Com avisar=true, as estações conectadas sincronizam em seguida.")
    @PostMapping("/preencherUniqueIds")
    public ResponseEntity<Map<String, Object>> preencherUniqueIds(@RequestBody(required = false) PreencherRequest b,
                                                                  @AuthenticationPrincipal StationPrincipal estacao) {
        try {
            int atualizados = pedidos.preencherUniqueIds(estacao.clienteId());
            if (b != null && Boolean.TRUE.equals(b.avisar())) {
                desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            }
            return ResponseEntity.ok(Map.of("atualizados", atualizados));
        } catch (RuntimeException e) {
            log.error("Erro em /access/preencherUniqueIds", e);
            return ResponseEntity.internalServerError().body(Map.of("message", "Falha ao preencher unique ids."));
        }
    }
}
