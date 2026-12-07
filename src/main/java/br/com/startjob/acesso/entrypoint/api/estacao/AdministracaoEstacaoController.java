package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.permissao.WebPermissaoLinha;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.administracao.AdministracaoEstacaoUseCase;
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

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Usuários, estações, parâmetros e matriz de permissões pelo desktop da portaria (DesktopParidadeApi do legado),
 * no mesmo JSON: erro 400 {"message"} e gravação {"status":"OK","message"}. A senha nunca sai.
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(value = "/restful-services/access", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "API da estação: administração", description = "Usuários, estações, parâmetros e permissões pelo desktop")
public class AdministracaoEstacaoController {

    private final AdministracaoEstacaoUseCase useCase;

    public record UsuarioItem(Long id, String nome, String login, String email, String perfil, String status,
                              String senha) {
    }

    public record NomeItem(Long id, String nome, String extra, String status) {
    }

    public record ParametroItem(Long id, String nome, String valor) {
    }

    /** Perfil ausente no corpo vale false, como no legado. */
    public record PermissaoItem(String codigo, Boolean administrador, Boolean gerente, Boolean operador,
                                Boolean porteiro, Boolean cuidador, Boolean responsavel) {
        static PermissaoItem de(WebPermissaoLinha l) {
            return new PermissaoItem(l.getCodigo(), l.isAdministrador(), l.isGerente(), l.isOperador(),
                    l.isPorteiro(), l.isCuidador(), l.isResponsavel());
        }

        WebPermissaoLinha paraLinha() {
            return WebPermissaoLinha.builder().codigo(codigo).administrador(sim(administrador)).gerente(sim(gerente))
                    .operador(sim(operador)).porteiro(sim(porteiro)).cuidador(sim(cuidador))
                    .responsavel(sim(responsavel)).build();
        }

        private static boolean sim(Boolean b) {
            return Boolean.TRUE.equals(b);
        }
    }

    @Operation(summary = "Usuários do cliente (sem senha)")
    @GetMapping("/usuarios")
    public ResponseEntity<?> usuarios(@RequestParam(value = "client", required = false) Long client,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.usuarios(estacao.clienteId()).stream()
                .map(u -> new UsuarioItem(u.getId(), u.getNome(), u.getLogin(), u.getEmail(),
                        u.getPerfil() == null ? null : u.getPerfil().name(),
                        u.getStatus() == null ? null : u.getStatus().name(), null))
                .toList());
    }

    @Operation(summary = "Cria ou edita usuário; senha nova segue a política da web")
    @PostMapping("/usuarios")
    public ResponseEntity<?> salvarUsuario(@RequestBody(required = false) UsuarioItem b,
                                           @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Nome e login são obrigatórios.");
        }
        return gravar("Usuário salvo.", () -> useCase.salvarUsuario(estacao.clienteId(), b.id(), b.nome(), b.login(),
                b.email(), b.perfil(), b.status(), b.senha()));
    }

    @GetMapping("/estacoes")
    public ResponseEntity<?> estacoes(@RequestParam(value = "client", required = false) Long client,
                                      @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.estacoes(estacao.clienteId()).stream()
                .map(e -> new NomeItem(e.id(), e.nome(), null, e.status() == null ? null : e.status().name()))
                .toList());
    }

    @Operation(summary = "Renomeia ou muda o status de uma estação (criar só pela web)")
    @PostMapping("/estacoes")
    public ResponseEntity<?> salvarEstacao(@RequestBody(required = false) NomeItem b,
                                           @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Nome é obrigatório.");
        }
        return gravar("Registro salvo.", () -> useCase.salvarEstacao(estacao.clienteId(), b.id(), b.nome(), b.status()));
    }

    @GetMapping("/parametros")
    public ResponseEntity<?> parametros(@RequestParam(value = "client", required = false) Long client,
                                        @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.parametros(estacao.clienteId()).stream()
                .map(p -> new ParametroItem(p.getId(), p.getNome(), p.getValor())).toList());
    }

    @PostMapping("/parametros")
    public ResponseEntity<?> salvarParametro(@RequestBody(required = false) ParametroItem b,
                                             @AuthenticationPrincipal StationPrincipal estacao) {
        if (b == null) {
            return erro("Nome é obrigatório.");
        }
        return gravar("Parâmetro salvo.", () -> useCase.salvarParametro(estacao.clienteId(), b.id(), b.nome(), b.valor()));
    }

    public record OpcaoItem(String valor, String rotulo) {
    }

    /** editor: booleano | numero | texto | selecao | multipla. */
    public record CampoParametro(String nome, String rotulo, String valor, String editor, Integer min, Integer max,
                                 String ajuda, List<OpcaoItem> opcoes) {
    }

    public record SecaoTela(String id, String titulo, List<CampoParametro> parametros) {
    }

    public record ParametrosTela(List<SecaoTela> secoes, List<OpcaoItem> locais, List<OpcaoItem> camposObrigatorios) {
    }

    public record ParametroValorItem(String nome, String valor) {
    }

    @Operation(summary = "Tela de parâmetros: mesmas seções, rótulos e tipos de campo da web")
    @GetMapping("/parametros/tela")
    public ResponseEntity<?> telaParametros(@RequestParam(value = "client", required = false) Long client,
                                            @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> {
            AdministracaoEstacaoUseCase.TelaParametros t = useCase.telaParametros(estacao.clienteId());
            List<OpcaoItem> locais = t.locais().entrySet().stream()
                    .map(e -> new OpcaoItem(e.getKey(), e.getValue())).toList();
            List<OpcaoItem> obrigatorios = ParametroCatalogo.CAMPOS_OBRIGATORIOS_CADASTRO_PEDESTRE.getOpcoes() == null
                    ? List.of()
                    : ParametroCatalogo.CAMPOS_OBRIGATORIOS_CADASTRO_PEDESTRE.getOpcoes().stream()
                    .map(o -> new OpcaoItem(o.valor(), o.rotulo())).toList();
            List<SecaoTela> secoes = t.secoes().stream()
                    .map(s -> new SecaoTela(s.getSecao() == null ? null : s.getSecao().name(), s.getTitulo(),
                            s.getParametros() == null ? List.of()
                                    : s.getParametros().stream().map(p -> campo(p, locais)).toList()))
                    .toList();
            return new ParametrosTela(secoes, locais, obrigatorios);
        });
    }

    @Operation(summary = "Grava os valores da tela de uma vez; nome que a tela não mostra é ignorado")
    @PostMapping("/parametros/tela")
    public ResponseEntity<?> salvarTelaParametros(@RequestBody(required = false) List<ParametroValorItem> valores,
                                                  @AuthenticationPrincipal StationPrincipal estacao) {
        if (valores == null) {
            return erro("Cliente e valores são obrigatórios.");
        }
        return executar(() -> {
            Map<String, String> mapa = new java.util.LinkedHashMap<>();
            valores.stream().filter(v -> v != null && v.nome() != null).forEach(v -> mapa.put(v.nome(), v.valor()));
            int n = useCase.salvarTelaParametros(estacao.clienteId(), mapa);
            return Map.of("status", "OK", "message", n == 0 ? "Nenhuma alteração." : "Parâmetros salvos.");
        });
    }

    /** Local padrão vira seleção com os locais do cliente, como na tela do legado. */
    private static CampoParametro campo(br.com.startjob.acesso.core.domain.parametro.ParametroItem p,
                                        List<OpcaoItem> locais) {
        ParametroCatalogo spec = ParametroCatalogo.porCodigoOuNome(p.getCodigo());
        String valor;
        try {
            valor = spec == null || p.getValor() == null ? (p.getValor() == null ? "" : String.valueOf(p.getValor()))
                    : spec.validarEFormatarParaPersistencia(p.getValor());
        } catch (RuntimeException e) {
            valor = String.valueOf(p.getValor());
        }
        boolean local = spec == ParametroCatalogo.LOCAL_PADRAO_PEDESTRE || spec == ParametroCatalogo.LOCAL_PADRAO_VISITANTE;
        String editor = local ? "selecao" : switch (p.getTipo()) {
            case BOOLEAN -> "booleano";
            case INTEGER -> "numero";
            case SELECT -> "selecao";
            case LISTA_STRING -> "multipla";
            default -> "texto";
        };
        List<OpcaoItem> opcoes = local ? locais : p.getOpcoes() == null ? null
                : p.getOpcoes().stream().map(o -> new OpcaoItem(o.valor(), o.rotulo())).toList();
        return new CampoParametro(p.getNome(), p.getRotulo(), valor, editor, p.getMin(), p.getMax(), null, opcoes);
    }

    @Operation(summary = "Matriz de permissões web efetiva do cliente, uma linha por permissão")
    @GetMapping("/matriz-permissoes")
    public ResponseEntity<?> matriz(@RequestParam(value = "client", required = false) Long client,
                                    @AuthenticationPrincipal StationPrincipal estacao) {
        if (client == null) {
            return erro("Cliente é obrigatório.");
        }
        return executar(() -> useCase.matriz(estacao.clienteId()).stream().map(PermissaoItem::de).toList());
    }

    @PostMapping("/matriz-permissoes")
    public ResponseEntity<?> salvarMatriz(@RequestBody(required = false) List<PermissaoItem> linhas,
                                          @AuthenticationPrincipal StationPrincipal estacao) {
        if (linhas == null) {
            return erro("Matriz é obrigatória.");
        }
        return gravar("Permissões salvas.", () -> useCase.salvarMatriz(estacao.clienteId(),
                linhas.stream().map(PermissaoItem::paraLinha).toList()));
    }

    private static ResponseEntity<?> executar(Supplier<Object> acao) {
        try {
            return ResponseEntity.ok(acao.get());
        } catch (BusinessException e) {
            return erro(e.getMessage());
        } catch (RuntimeException e) {
            log.error("Erro na administração pela estação", e);
            return erro("Não foi possível concluir a operação.");
        }
    }

    private static ResponseEntity<?> gravar(String mensagem, Runnable acao) {
        return executar(() -> {
            acao.run();
            return Map.of("status", "OK", "message", mensagem);
        });
    }

    private static ResponseEntity<Map<String, String>> erro(String mensagem) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", mensagem));
    }
}
