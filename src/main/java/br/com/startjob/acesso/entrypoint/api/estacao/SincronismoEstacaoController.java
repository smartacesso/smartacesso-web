package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.usecase.sincronismo.SincronismoEstacaoUseCase;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Sincronismo de cadastros da estação (DesktopApiService.requestAll* do legado). O filtro de JWT já
 * conferiu que {@code client} é o cliente do token; sem {@code client}, 404 como no legado.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: sincronismo", description = "Cadastros que a estação baixa da web")
public class SincronismoEstacaoController {

    private static final String SEM_CLIENTE = "See status code";

    private final SincronismoEstacaoUseCase useCase;

    @Operation(summary = "Usuários do cliente alterados desde lastsync, inclusive removidos")
    @GetMapping("/requestAllUsers")
    public ResponseEntity<?> requestAllUsers(@RequestParam(value = "client", required = false) Long client,
                                             @RequestParam(value = "lastsync", required = false) Long lastSync,
                                             @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.usuarios(estacao.clienteId(), lastSync), SincronismoDtos.UserTO::de);
    }

    @Operation(summary = "Matriz de permissões web efetiva do cliente, por perfil")
    @GetMapping("/requestMatrizPermissoes")
    public ResponseEntity<?> requestMatrizPermissoes(@RequestParam(value = "client", required = false) Long client,
                                                     @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.matrizPermissoes(estacao.clienteId()), Function.identity());
    }

    @Operation(summary = "Locais alterados desde lastsync, com as câmeras")
    @GetMapping("/requestAllLocais")
    public ResponseEntity<?> requestAllLocais(@RequestParam(value = "client", required = false) Long client,
                                              @RequestParam(value = "lastsync", required = false) Long lastSync,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.locais(estacao.clienteId(), lastSync), SincronismoDtos.LocalTo::de);
    }

    @Operation(summary = "Empresas alteradas desde lastsync, com cargos, centros de custo e departamentos")
    @GetMapping("/requestAllEmpresas")
    public ResponseEntity<?> requestAllEmpresas(@RequestParam(value = "client", required = false) Long client,
                                                @RequestParam(value = "lastsync", required = false) Long lastSync,
                                                @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.empresas(estacao.clienteId(), lastSync), SincronismoDtos.EmpresaTO::de);
    }

    @Operation(summary = "Regras alteradas desde lastsync, com os horários")
    @GetMapping("/requestAllRegras")
    public ResponseEntity<?> requestAllRegras(@RequestParam(value = "client", required = false) Long client,
                                              @RequestParam(value = "lastsync", required = false) Long lastSync,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.regras(estacao.clienteId(), lastSync), SincronismoDtos.RegraTO::de);
    }

    @Operation(summary = "Parâmetros ativos alterados desde lastsync")
    @GetMapping("/requestAllParametros")
    public ResponseEntity<?> requestAllParametros(@RequestParam(value = "client", required = false) Long client,
                                                  @RequestParam(value = "lastsync", required = false) Long lastSync,
                                                  @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.parametros(estacao.clienteId(), lastSync),
                SincronismoDtos.ParametroTO::de);
    }

    @Operation(summary = "Planos ativos alterados desde lastsync")
    @GetMapping("/requestAllPlanos")
    public ResponseEntity<?> requestAllPlanos(@RequestParam(value = "client", required = false) Long client,
                                              @RequestParam(value = "lastsync", required = false) Long lastSync,
                                              @AuthenticationPrincipal StationPrincipal estacao) {
        return responder(client, () -> useCase.planos(estacao.clienteId(), lastSync), SincronismoDtos.PlanoTO::de);
    }

    @Operation(summary = "Pedestres alterados desde lastsync, com digitais, regras, horários e equipamentos",
            description = "Com limit > 0 pagina por id (afterId), até 200 por página. version >= 3.09 traz todas "
                    + "as digitais; antes, só as alteradas desde lastsync.")
    @GetMapping("/request")
    public ResponseEntity<?> request(@RequestParam(value = "client", required = false) Long client,
                                     @RequestParam(value = "lastsync", required = false) Long lastSync,
                                     @RequestParam(value = "version", required = false) String version,
                                     @RequestParam(value = "tipo", required = false) String tipo,
                                     @RequestParam(value = "afterId", required = false) Long afterId,
                                     @RequestParam(value = "limit", required = false) Integer limit,
                                     @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return ResponseEntity.badRequest().body(List.of());
        }
        try {
            double versao = Double.parseDouble(version);
            return ResponseEntity.ok(useCase.pedestres(estacao.clienteId(), lastSync, versao, tipo, afterId, limit)
                    .stream().map(PedestrianAccessTO::de).toList());
        } catch (RuntimeException e) {
            log.error("Erro em /access/request", e);
            return ResponseEntity.status(falhaDeBanco(e) ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", mensagemRaiz(e)));
        }
    }

    /** Como o legado: sem conexão com o banco é 503, para a estação tentar de novo no próximo ciclo. */
    private static boolean falhaDeBanco(Throwable t) {
        for (Throwable atual = t; atual != null; atual = atual.getCause()) {
            if (atual instanceof org.springframework.dao.DataAccessResourceFailureException
                    || atual instanceof org.springframework.transaction.CannotCreateTransactionException
                    || atual instanceof java.sql.SQLTransientConnectionException
                    || (atual instanceof java.sql.SQLException s && s.getSQLState() != null
                    && s.getSQLState().startsWith("08"))) {
                return true;
            }
        }
        return false;
    }

    private static String mensagemRaiz(Throwable t) {
        Throwable raiz = t;
        while (raiz.getCause() != null) {
            raiz = raiz.getCause();
        }
        return raiz.getMessage() != null ? raiz.getMessage() : raiz.getClass().getSimpleName();
    }

    private static <T, R> ResponseEntity<?> responder(Long client, Supplier<List<T>> busca, Function<T, R> paraJson) {
        if (client == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.TEXT_PLAIN).body(SEM_CLIENTE);
        }
        try {
            return ResponseEntity.ok(busca.get().stream().map(paraJson).toList());
        } catch (RuntimeException e) {
            log.error("Erro no sincronismo da estação", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(List.of());
        }
    }
}
