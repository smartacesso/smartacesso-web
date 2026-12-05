package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.login.EstacaoAutenticada;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.EstacaoLoginUseCase;
import br.com.startjob.acesso.core.usecase.login.LoginUseCase;
import br.com.startjob.acesso.entrypoint.api.dto.LoginEstacaoDtos;
import br.com.startjob.acesso.entrypoint.api.dto.ResponseServiceTO;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

/**
 * {@code /restful-services/login}, no contrato atual do legado (LoginApiService).
 *
 * <p>{@code GET /do} e {@code GET /interno} respondem 405. O login é {@code POST /do} (usuário),
 * {@code POST /estacao} (máquina da estação) e {@code POST /station-refresh} (renovação sem senha), todos
 * com JWT de estação no mesmo formato do JwtUtil do legado. Falha de qualquer tipo responde 401 com a mesma
 * mensagem, sem dizer se foi a unidade, o login ou a senha.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/login")
@Tag(name = "Login desktop", description = "Contrato legado do login das estações")
public class LoginApiController {

    static final String MSG_NAO_AUTORIZADO = "Usuário não autorizado!";
    static final String MSG_SEM_SEGREDO = "Servidor sem jwt.secret válido (mín. 32 caracteres)";

    private final LoginUseCase loginUseCase;
    private final EstacaoLoginUseCase estacaoLoginUseCase;
    private final UsuarioGateway usuarioGateway;
    private final JwtService jwtService;

    @GetMapping(value = "/action", produces = MediaType.TEXT_PLAIN_VALUE)
    @Operation(summary = "Health check do login desktop")
    public ResponseEntity<String> action() {
        return ResponseEntity.ok("working");
    }

    @GetMapping(value = "/do", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Removido no legado: use POST /login/do")
    public ResponseEntity<ResponseServiceTO> loginGetRemovido() {
        return metodoNaoPermitido("Use POST /login/do com JSON no corpo.");
    }

    @GetMapping(value = "/interno", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Removido no legado: use POST /login/do")
    public ResponseEntity<ResponseServiceTO> loginInternoGetRemovido() {
        return metodoNaoPermitido("Use POST /login/do.");
    }

    @PostMapping(value = "/do", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Login do operador pela estação: devolve o usuário com JWT de estação")
    public ResponseEntity<ResponseServiceTO> login(@RequestBody(required = false) LoginEstacaoDtos.Credenciais c,
                                                   @RequestHeader(value = "User-Agent", required = false) String ua) {
        if (c == null || c.unidadeName() == null || c.resolveLogin() == null || c.passwd() == null) {
            return naoAutorizado();
        }
        try {
            Usuario u = loginUseCase.authenticateDesktop(c.unidadeName(), c.resolveLogin(), c.passwd(), false,
                    LoginUseCase.ACCESS_API, ua == null ? "API" : ua);
            return okUsuario(u);
        } catch (IllegalStateException e) {
            return semSegredo();
        } catch (Exception e) {
            return naoAutorizado();
        }
    }

    @PostMapping(value = "/estacao", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Login da máquina da estação: devolve a estação, a configuração e o JWT de estação")
    public ResponseEntity<ResponseServiceTO> loginEstacao(@RequestBody(required = false) LoginEstacaoDtos.Credenciais c) {
        if (c == null || c.unidadeName() == null || c.resolveLogin() == null || c.passwd() == null) {
            return naoAutorizado();
        }
        try {
            return okEstacao(estacaoLoginUseCase.entrar(c.unidadeName(), c.resolveLogin(), c.passwd()));
        } catch (IllegalStateException e) {
            return semSegredo();
        } catch (Exception e) {
            return naoAutorizado();
        }
    }

    @PostMapping(value = "/station-refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Renova o JWT de estação (aceita o token vencido há até 30 dias da emissão)")
    public ResponseEntity<ResponseServiceTO> refreshStation(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        try {
            String token = authorization == null ? null : authorization.trim();
            if (token != null && token.regionMatches(true, 0, "Bearer ", 0, 7)) {
                token = token.substring(7).trim();
            }
            if (token == null || token.chars().filter(ch -> ch == '.').count() != 2) {
                return naoAutorizado();
            }
            Claims claims = jwtService.parseForStationRefresh(token);
            Long clienteId = longClaim(claims.get("clienteId"));
            Long estacaoId = longClaim(claims.get("estacaoId"));
            Long subjectId = estacaoId != null ? estacaoId : longClaim(claims.getSubject());
            if (subjectId == null || clienteId == null) {
                return naoAutorizado();
            }
            Optional<EstacaoAutenticada> estacao = estacaoLoginUseCase.renovar(subjectId, clienteId);
            if (estacao.isPresent()) {
                return okEstacao(estacao.get());
            }
            // Token de operador (POST /login/do): renova o usuário, como o legado.
            Usuario u = usuarioGateway.findById(subjectId).orElse(null);
            if (u == null || u.getCliente() == null || !clienteId.equals(u.getCliente().getId())
                    || Status.INATIVO.equals(u.getStatus()) || Boolean.TRUE.equals(u.getRemovido())) {
                return naoAutorizado();
            }
            return okUsuario(u);
        } catch (IllegalStateException e) {
            return semSegredo();
        } catch (Exception e) {
            return naoAutorizado();
        }
    }

    private ResponseEntity<ResponseServiceTO> okUsuario(Usuario u) {
        Long clienteId = u.getCliente() != null ? u.getCliente().getId() : null;
        String perfil = u.getPerfil() != null ? u.getPerfil().name() : "OPERADOR";
        String token = jwtService.generateStationToken(u.getId(), clienteId, perfil);
        return ok(LoginEstacaoDtos.UsuarioLogin.de(u, token, loginUseCase.loadExtras(u)));
    }

    private ResponseEntity<ResponseServiceTO> okEstacao(EstacaoAutenticada e) {
        String token = jwtService.generateEstacaoToken(e.id(), e.clienteId(), e.nome(), e.login());
        return ok(LoginEstacaoDtos.Estacao.de(e, token, loginUseCase.loadExtrasCliente(e.clienteId())));
    }

    private static ResponseEntity<ResponseServiceTO> ok(java.io.Serializable corpo) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .body(new ResponseServiceTO(HttpStatus.OK.getReasonPhrase(), null, corpo));
    }

    private static ResponseEntity<ResponseServiceTO> naoAutorizado() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                .body(new ResponseServiceTO(HttpStatus.UNAUTHORIZED.getReasonPhrase(), MSG_NAO_AUTORIZADO, null));
    }

    private static ResponseEntity<ResponseServiceTO> semSegredo() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON)
                .body(new ResponseServiceTO(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase(), MSG_SEM_SEGREDO,
                        null));
    }

    private static ResponseEntity<ResponseServiceTO> metodoNaoPermitido(String mensagem) {
        // Mesmo envelope do legado: status é o texto do HTTP status do JAX-RS ("Method Not Allowed").
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ResponseServiceTO(HttpStatus.METHOD_NOT_ALLOWED.getReasonPhrase(), mensagem, null));
    }

    private static Long longClaim(Object raw) {
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw instanceof String s && !s.isBlank()) {
            try {
                return Long.valueOf(s.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }
}
