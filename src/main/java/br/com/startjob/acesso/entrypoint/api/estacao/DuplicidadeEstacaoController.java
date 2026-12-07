package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.gateway.DuplicidadeEstacaoGateway;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Antes de salvar na portaria, a estação pergunta se CPF, RG, cartão ou matrícula já são de outro pedestre
 * ativo do cliente (checkDuplicates do legado). {@code excludeId} é o próprio cadastro na web e
 * {@code excludeIdTemp} o id provisório dele na estação.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/access")
@Tag(name = "API da estação: duplicidade", description = "Checagem de documento e cartão repetidos")
public class DuplicidadeEstacaoController {

    private final DuplicidadeEstacaoGateway gateway;

    /** CheckDuplicatesTO do legado. */
    public record CheckDuplicatesTO(boolean cpf, boolean rg, boolean cardNumber, boolean matricula) {
    }

    @Operation(summary = "Diz quais dados já pertencem a outro pedestre ativo do cliente")
    @GetMapping(value = "/checkDuplicates", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> checkDuplicates(@RequestParam(value = "client", required = false) Long client,
                                             @RequestParam(value = "cpf", required = false) String cpf,
                                             @RequestParam(value = "rg", required = false) String rg,
                                             @RequestParam(value = "cardNumber", required = false) String cartao,
                                             @RequestParam(value = "matricula", required = false) String matricula,
                                             @RequestParam(value = "excludeId", required = false) Long excludeId,
                                             @RequestParam(value = "excludeIdTemp", required = false) Long excludeIdTemp,
                                             @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return ResponseEntity.badRequest().contentType(MediaType.TEXT_PLAIN).body("client is required");
        }
        try {
            Long c = estacao.clienteId();
            String k = cartaoNormalizado(cartao);
            return ResponseEntity.ok(new CheckDuplicatesTO(
                    outro(gateway.ativosCom(c, "CPF", variantesCpf(cpf)), excludeId, excludeIdTemp),
                    !vazio(rg) && outro(gateway.ativosCom(c, "RG", List.of(rg.trim())), excludeId, excludeIdTemp),
                    k != null && outro(gateway.ativosComCartao(c, k), excludeId, excludeIdTemp),
                    !vazio(matricula) && outro(gateway.ativosCom(c, "MATRICULA", List.of(matricula.trim())),
                            excludeId, excludeIdTemp)));
        } catch (RuntimeException e) {
            log.error("Erro em /access/checkDuplicates", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.TEXT_PLAIN)
                    .body(e.getMessage());
        }
    }

    private static boolean outro(List<Long[]> achados, Long excludeId, Long excludeIdTemp) {
        return achados.stream().anyMatch(a -> !(excludeId != null && excludeId.equals(a[0]))
                && !(excludeIdTemp != null && excludeIdTemp.equals(a[1])));
    }

    /** CPF como veio, só dígitos e com máscara. */
    static List<String> variantesCpf(String cpf) {
        if (vazio(cpf)) {
            return List.of();
        }
        Set<String> v = new LinkedHashSet<>();
        String t = cpf.trim();
        v.add(t);
        String d = t.replaceAll("\\D", "");
        if (!d.isEmpty()) {
            v.add(d);
            if (d.length() == 11) {
                v.add(d.substring(0, 3) + "." + d.substring(3, 6) + "." + d.substring(6, 9) + "-" + d.substring(9));
            }
        }
        return new ArrayList<>(v);
    }

    /** Só dígitos, sem zeros à esquerda; null se não sobrar número. */
    static String cartaoNormalizado(String cartao) {
        if (vazio(cartao)) {
            return null;
        }
        String d = cartao.replaceAll("\\D", "").replaceFirst("^0+(?!$)", "");
        return d.isEmpty() || "0".equals(d) ? null : d;
    }

    private static boolean vazio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
