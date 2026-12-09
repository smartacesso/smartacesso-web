package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.domain.relatorio.Presenca;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.convite.ConviteVisitanteUseCase;
import br.com.startjob.acesso.core.usecase.loginapp.AprovacaoLoginAppUseCase;
import br.com.startjob.acesso.core.usecase.relatorio.ConsultarPortariaUseCase;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.entrypoint.api.security.StationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Portaria ao vivo, convites e aprovação de login do app pelo desktop (DesktopParidadeApi do legado), com o
 * cliente do JWT de estação e o JSON do legado (datas "dd/MM/yyyy HH:mm"). Usa os casos de uso das telas web.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: portaria e app", description = "Quem está dentro, convites e logins do app")
public class PortariaAppEstacaoController {

    /** PRESENCA_MAX_MINUTOS do legado: acima disso a permanência é anormal. */
    static final long PRESENCA_MAX_MINUTOS = 24 * 60;
    static final int LIMITE_LISTA = 1000;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ConsultarPortariaUseCase portaria;
    private final ConviteVisitanteUseCase convites;
    private final AprovacaoLoginAppUseCase loginApp;
    private final DesktopSyncGateway desktopSyncGateway;

    public record PresencaItem(Long id, String nome, String tipo, String empresa, String entrada, long minutos,
                               boolean alerta) {
        static PresencaItem de(Presenca p) {
            long minutos = p.entrada() == null ? 0
                    : Math.max(0, Duration.between(p.entrada(), LocalDateTime.now()).toMinutes());
            return new PresencaItem(p.idPedestre(), p.nome() == null ? "" : p.nome(),
                    p.tipoPedestre() == null ? "" : p.tipoPedestre().name(), p.empresa() == null ? "" : p.empresa(),
                    data(p.entrada()), minutos, minutos > PRESENCA_MAX_MINUTOS);
        }
    }

    public record ConviteRequest(Long empresaId, String nome, String documento, String inicio, String fim, String modo) {
    }

    public record ConviteItem(Long id, String nome, String documento, String empresa, String inicio, String fim,
                              String link, String qr) {
        static ConviteItem de(Convite c) {
            return new ConviteItem(c.id(), vazio(c.nome()), vazio(c.documento()), vazio(c.empresa()), data(c.inicio()),
                    data(c.fim()), vazio(c.linkFacial()), vazio(c.qrCode()));
        }
    }

    public record LoginAppItem(Long id, String nome, String login, String email, String documento) {
    }

    public record LoginAppRequest(Long pedestreId, String perfil, String motivo) {
    }

    @Operation(summary = "Quem está dentro agora (última passagem liberada foi entrada)")
    @GetMapping("/portaria/dentro")
    public ResponseEntity<?> dentro(@RequestParam(value = "client", required = false) Long client,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> portaria.resumo(estacao.clienteId()).dentro().stream().map(PresencaItem::de).toList());
    }

    @GetMapping("/portaria/convites")
    public ResponseEntity<?> convites(@RequestParam(value = "client", required = false) Long client,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> convites.vigentesNoCliente(estacao.clienteId()).stream().map(ConviteItem::de).toList());
    }

    @Operation(summary = "Cria convite de visitante (modo QR ou FACE); datas só com dia valem o dia inteiro")
    @PostMapping("/portaria/convites")
    public ResponseEntity<?> criarConvite(@RequestBody(required = false) ConviteRequest b,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Dados do convite inválidos.");
        }
        return executar(() -> {
            Convite c = convites.criarNoCliente(estacao.clienteId(), b.nome(), b.documento(), b.empresaId(),
                    dataConvite(b.inicio(), false), dataConvite(b.fim(), true), b.modo());
            desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            return ConviteItem.de(c);
        });
    }

    @GetMapping("/login-app/pendentes")
    public ResponseEntity<?> loginPendentes(@RequestParam(value = "client", required = false) Long client,
                                            @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> loginApp.pendentesNoCliente(estacao.clienteId(), PageRequest.of(0, LIMITE_LISTA))
                .getContent().stream()
                .map(s -> new LoginAppItem(s.id(), vazio(s.nome()), vazio(s.login()), vazio(s.email()),
                        vazio(s.documento())))
                .toList());
    }

    @GetMapping("/login-app/pendentes/count")
    public ResponseEntity<?> loginPendentesCount(@RequestParam(value = "client", required = false) Long client,
                                                 @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> Map.of("total", loginApp.contarNoCliente(estacao.clienteId())));
    }

    @Operation(summary = "Aprova o login do app no cadastro escolhido (perfil RESPONSAVEL se não vier)")
    @PostMapping("/login-app/{id}/aprovar")
    public ResponseEntity<?> aprovarLogin(@PathVariable Long id, @RequestBody(required = false) LoginAppRequest b,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.pedestreId() == null) {
            return erro("Selecione o cadastro que receberá o login.");
        }
        return executar(() -> {
            PerfilAcessoApp perfil;
            try {
                perfil = b.perfil() == null || b.perfil().isBlank() ? PerfilAcessoApp.RESPONSAVEL
                        : PerfilAcessoApp.valueOf(b.perfil().trim());
            } catch (IllegalArgumentException e) {
                throw new BusinessException("Perfil inválido.");
            }
            loginApp.aprovarNoCliente(estacao.clienteId(), id, b.pedestreId(), perfil);
            desktopSyncGateway.notificarSyncImediato(estacao.clienteId());
            return Map.of("status", "OK", "message", "Login aprovado.");
        });
    }

    @PostMapping("/login-app/{id}/recusar")
    public ResponseEntity<?> recusarLogin(@PathVariable Long id, @RequestBody(required = false) LoginAppRequest b,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null || b.motivo() == null || b.motivo().isBlank()) {
            return erro("Informe o motivo da recusa.");
        }
        return executar(() -> {
            loginApp.recusarNoCliente(estacao.clienteId(), id, b.motivo());
            return Map.of("status", "OK", "message", "Solicitação recusada.");
        });
    }

    /** "yyyy-MM-dd'T'HH:mm[:ss]" como veio; só o dia vira início ou fim do dia, como no legado. */
    static LocalDateTime dataConvite(String v, boolean fim) {
        if (v == null || v.isBlank()) {
            return null;
        }
        if (v.contains("T")) {
            String t = v.length() == 16 ? v + ":00" : v;
            return LocalDateTime.parse(t.substring(0, 19));
        }
        LocalDate d = LocalDate.parse(v.substring(0, 10));
        return fim ? d.atTime(LocalTime.of(23, 59, 59)) : d.atStartOfDay();
    }

    private static String data(LocalDateTime d) {
        return d == null ? "" : d.format(DATA);
    }

    private static String vazio(String s) {
        return s == null ? "" : s;
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro na portaria pela estação", e);
            return erro("Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
