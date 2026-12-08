package br.com.startjob.acesso.entrypoint.api.app;

import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.function.Supplier;

/** Respostas da API do app no formato do AppApiResponses do legado: erro {message, code}. */
@Slf4j
final class AppRespostas {

    private AppRespostas() {
    }

    static ResponseEntity<Object> erro(int status, String message, String code) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", message, "code", code));
    }

    static ResponseEntity<Object> proibido() {
        return erro(403, "Perfil não autorizado", "FORBIDDEN");
    }

    /**
     * Executa a ação: AppApiException vira o erro dela, BusinessException vira 400 INVALID_PARAMS e o resto vira
     * o erro genérico do endpoint (status e code do legado).
     */
    static ResponseEntity<Object> executar(int statusFalha, String falha, String codeFalha, Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (AppApiException e) {
            return erro(e.getStatus(), e.getMessage(), e.getCode());
        } catch (BusinessException e) {
            return erro(400, e.getMessage(), "INVALID_PARAMS");
        } catch (RuntimeException e) {
            log.error("Erro na API do app: {}", falha, e);
            return erro(statusFalha, falha, codeFalha);
        }
    }

    static ResponseEntity<Object> interno(String falha, Supplier<Object> acao) {
        return executar(500, falha, "INTERNAL_ERROR", acao);
    }
}
