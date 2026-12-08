package br.com.startjob.acesso.entrypoint.api.app;

import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.usecase.app.ContaAppUseCase;
import br.com.startjob.acesso.core.usecase.app.DispositivoAppUseCase;
import br.com.startjob.acesso.entrypoint.api.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Conta do usuário do app: /me, /credenciais, /solicitar-login, /device-token e /push (AppRequestService). */
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/app")
@Tag(name = "App mobile: conta", description = "Conta, credenciais e aparelho do usuário do app")
public class AppContaController {

    private final ContaAppUseCase contas;
    private final DispositivoAppUseCase dispositivos;

    public record SolicitarLoginRequest(String cliente, String nome, String email, String login, String senha) {
    }

    public record CredenciaisRequest(String senhaAtual, String login, String novaSenha, String confirmarSenha) {
    }

    public record DeviceTokenRequest(String fcmToken, String platform, String appVersion) {
    }

    public record PushTestRequest(String fcmToken, String title, String body) {
    }

    @GetMapping("/me")
    public ResponseEntity<Object> me(@AuthenticationPrincipal AppPrincipal app) {
        return AppRespostas.executar(401, "Token inválido", "TOKEN_INVALID",
                () -> contas.me(app.pedestreId(), app.clienteId(), app.perfil()));
    }

    @Operation(summary = "Troca login e/ou senha do app, conferindo a senha atual")
    @PostMapping("/credenciais")
    public ResponseEntity<Object> credenciais(@RequestBody(required = false) CredenciaisRequest b,
                                              @AuthenticationPrincipal AppPrincipal app) {
        CredenciaisRequest r = b == null ? new CredenciaisRequest(null, null, null, null) : b;
        return AppRespostas.interno("Erro ao atualizar login e senha", () -> contas.alterarCredenciais(
                app.pedestreId(), app.clienteId(), r.senhaAtual(), r.login(), r.novaSenha(), r.confirmarSenha()));
    }

    @Operation(summary = "Pede acesso ao app (sem token); a gestão aprova depois")
    @PostMapping("/solicitar-login")
    public ResponseEntity<Object> solicitarLogin(@RequestBody(required = false) SolicitarLoginRequest b) {
        if (b == null) {
            return AppRespostas.erro(400, "Parâmetros inválidos", "INVALID_PARAMS");
        }
        ResponseEntity<Object> r = AppRespostas.interno("Erro ao enviar a solicitação", () -> {
            contas.solicitarLogin(b.cliente(), b.nome(), b.email(), b.login(), b.senha());
            return Map.of("message", "Solicitação enviada. Você receberá um e-mail quando o acesso for aprovado.",
                    "status", "PENDING");
        });
        return r.getStatusCode().is2xxSuccessful() ? ResponseEntity.status(HttpStatus.ACCEPTED).body(r.getBody()) : r;
    }

    @PostMapping("/device-token")
    public ResponseEntity<Object> registrarToken(@RequestBody(required = false) DeviceTokenRequest b,
                                                 @AuthenticationPrincipal AppPrincipal app) {
        if (b == null) {
            return AppRespostas.erro(400, "fcmToken é obrigatório", "INVALID_PARAMS");
        }
        return AppRespostas.interno("Erro ao registrar device token",
                () -> dispositivos.registrar(app.pedestreId(), b.fcmToken(), b.platform(), b.appVersion()));
    }

    @DeleteMapping("/device-token")
    public ResponseEntity<Object> removerToken(@RequestBody(required = false) DeviceTokenRequest b,
                                               @AuthenticationPrincipal AppPrincipal app) {
        ResponseEntity<Object> r = AppRespostas.interno("Erro ao invalidar device token", () -> {
            dispositivos.remover(app.pedestreId(), b == null ? null : b.fcmToken());
            return "";
        });
        return r.getStatusCode().is2xxSuccessful() ? ResponseEntity.ok().build() : r;
    }

    @GetMapping("/push/status")
    public ResponseEntity<Object> pushStatus(@AuthenticationPrincipal AppPrincipal app) {
        return AppRespostas.interno("Erro ao consultar status de push", () -> dispositivos.status(app.pedestreId()));
    }

    @Operation(summary = "Push de teste para um token (perfil gerencial)")
    @PostMapping("/push/test")
    public ResponseEntity<Object> pushTest(@RequestBody(required = false) PushTestRequest b,
                                           @AuthenticationPrincipal AppPrincipal app) {
        if (!app.gerencial()) {
            return AppRespostas.proibido();
        }
        return AppRespostas.interno("Erro ao enviar push de teste", () -> {
            if (b == null) {
                throw AppApiException.invalido("fcmToken é obrigatório", "INVALID_PARAMS");
            }
            String id = dispositivos.testar(b.fcmToken(), b.title(), b.body());
            Map<String, Object> ok = new java.util.HashMap<>();
            ok.put("ok", true);
            ok.put("messageId", id);
            return ok;
        });
    }
}
