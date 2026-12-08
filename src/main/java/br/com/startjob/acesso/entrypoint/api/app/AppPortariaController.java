package br.com.startjob.acesso.entrypoint.api.app;

import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.usecase.app.PortariaAppUseCase;
import br.com.startjob.acesso.entrypoint.api.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Portaria pela gestão no app (perfil GERENCIAL): visitante, convites, link de convite e exceções. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/app")
@Tag(name = "App mobile: portaria", description = "Visitantes, convites e exceções pela gestão no app")
public class AppPortariaController {

    private final PortariaAppUseCase portaria;

    public record CadastroRequest(String nome, String cpf, String celular, String oberservacao) {
    }

    public record ConviteRequest(String nome, String documento, Long idEmpresa, Long inicio, Long fim, String modo) {
    }

    public record DecidirRequest(Boolean aprovar, String motivo) {
    }

    public record LinkConviteRequest(Long idEmpresa) {
    }

    @Operation(summary = "Visitante simples (nome, CPF, celular)")
    @PostMapping("/cadastrar")
    public ResponseEntity<Object> cadastrar(@RequestBody(required = false) CadastroRequest b,
                                            @AuthenticationPrincipal AppPrincipal app) {
        if (!app.gerencial()) {
            return AppRespostas.proibido();
        }
        if (b == null) {
            return AppRespostas.erro(400, "Corpo da requisição vazio", "INVALID_BODY");
        }
        ResponseEntity<Object> r = AppRespostas.interno("Erro ao salvar cadastro",
                () -> portaria.cadastrar(app.clienteId(), b.nome(), b.cpf(), b.celular(), b.oberservacao()));
        return r.getStatusCode().is2xxSuccessful() ? ResponseEntity.status(HttpStatus.CREATED).body(r.getBody()) : r;
    }

    @GetMapping("/empresas")
    public ResponseEntity<Object> empresas(@AuthenticationPrincipal AppPrincipal app) {
        return gerencial(app, "Erro ao listar empresas", () -> portaria.empresas(app.pedestreId(), app.clienteId()));
    }

    @PostMapping("/visitante/convite")
    public ResponseEntity<Object> convite(@RequestBody(required = false) ConviteRequest b,
                                          @AuthenticationPrincipal AppPrincipal app) {
        ConviteRequest r = b == null ? new ConviteRequest(null, null, null, null, null, null) : b;
        return gerencial(app, "Erro ao criar convite", () -> item(portaria.criarConvite(app.clienteId(), r.nome(),
                r.documento(), r.idEmpresa(), r.inicio(), r.fim(), r.modo()), "FACE".equalsIgnoreCase(r.modo())));
    }

    @GetMapping("/visitante/convites")
    public ResponseEntity<Object> convites(@AuthenticationPrincipal AppPrincipal app) {
        return gerencial(app, "Erro ao listar convites", () -> portaria.convites(app.clienteId()).stream()
                .map(c -> item(c, c.qrCode() == null)).toList());
    }

    @Operation(summary = "Link de convite facial de uma empresa")
    @PostMapping("/visitante/link-convite")
    public ResponseEntity<Object> linkConvite(@RequestBody(required = false) LinkConviteRequest b,
                                              @AuthenticationPrincipal AppPrincipal app) {
        if (!app.gerencial()) {
            return AppRespostas.erro(403, "Perfil não autorizado a gerar link de visitante", "FORBIDDEN");
        }
        return AppRespostas.interno("Erro ao gerar link",
                () -> portaria.linkConvite(app.clienteId(), app.pedestreId(), b == null ? null : b.idEmpresa()));
    }

    @Operation(summary = "Exceções de acesso aguardando decisão")
    @GetMapping("/excecoes")
    public ResponseEntity<Object> excecoes(@AuthenticationPrincipal AppPrincipal app) {
        return gerencial(app, "Erro ao listar exceções", () -> portaria.excecoes(app.clienteId()).stream()
                .map(p -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", p.id());
                    m.put("nome", p.nome());
                    m.put("equipamento", p.equipamento());
                    m.put("motivo", p.motivo());
                    m.put("data", epoch(p.data()));
                    return m;
                }).toList());
    }

    @Operation(summary = "Aprova (libera a catraca) ou recusa uma exceção")
    @PostMapping("/excecoes/{id}/decidir")
    public ResponseEntity<Object> decidir(@PathVariable Long id, @RequestBody(required = false) DecidirRequest b,
                                          @AuthenticationPrincipal AppPrincipal app) {
        return gerencial(app, "Erro ao decidir exceção", () -> {
            portaria.decidir(app.clienteId(), id, app.pedestreId(), b != null && Boolean.TRUE.equals(b.aprovar()),
                    b == null ? null : b.motivo());
            return Map.of("ok", true);
        });
    }

    private static ResponseEntity<Object> gerencial(AppPrincipal app, String falha, Supplier<Object> acao) {
        if (!app.gerencial()) {
            return AppRespostas.proibido();
        }
        return AppRespostas.interno(falha, acao);
    }

    private static Map<String, Object> item(Convite c, boolean comLink) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", c.id());
        m.put("nome", c.nome());
        m.put("qr", c.qrCode());
        m.put("link", comLink ? c.linkFacial() : null);
        m.put("fim", epoch(c.fim()));
        return m;
    }

    private static Long epoch(LocalDateTime d) {
        return d == null ? null : d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
