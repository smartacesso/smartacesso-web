package br.com.startjob.acesso.entrypoint.api.app;

import br.com.startjob.acesso.core.domain.app.ConsultasApp.AcessoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.AvisoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.EncomendaApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.Pagina;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.app.ConsultasAppUseCase;
import br.com.startjob.acesso.core.usecase.portaria.PortariaEstacaoUseCase;
import br.com.startjob.acesso.entrypoint.api.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;

/** Listas do app: acessos, resumo, encomendas e avisos (AppRequestService do legado). */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/restful-services/app")
@Tag(name = "App mobile: consultas", description = "Acessos, encomendas e avisos do usuário do app")
public class AppConsultasController {

    /** Como o JacksonConfig do legado (datas em texto ISO, em UTC). */
    static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSxxx");

    private final ConsultasAppUseCase consultas;
    private final PortariaEstacaoUseCase portaria;

    public record AcessosRequest(String dataInicio, String dataFim, String sentido, String busca, Integer pagina,
                                 Integer tamanho) {
    }

    public record EncomendaRequest(String dataInicio, String dataFim, String status, String busca, Integer pagina,
                                   Integer tamanho) {
    }

    public record ConfirmarRetiradaRequest(Long id, String nomeQuemRetirou, String documentoQuemRetirou) {
    }

    public record AvisosRequest(String busca, Integer pagina, Integer tamanho) {
    }

    public record AvisoSalvarRequest(Long id, String titulo, String descricao, String dataPublicacao,
                                     String imagemBase64) {
    }

    public record Paginado<T>(List<T> content, long total, int pagina, int tamanho, boolean hasMore) {
        static <A, T> Paginado<T> de(Pagina<A> p, int pagina, int tamanho, Function<A, T> conversor) {
            return new Paginado<>(p.itens().stream().map(conversor).toList(), p.total(), pagina, tamanho,
                    (long) (pagina + 1) * tamanho < p.total());
        }
    }

    public record PedestreResumo(String nome, String foto) {
    }

    public record AcessoItem(String sentido, String data, String local, PedestreResumo pedestre) {
        static AcessoItem de(AcessoApp a) {
            return new AcessoItem(a.sentido(), iso(a.data()), a.local(), new PedestreResumo(a.nome(), null));
        }
    }

    public record Destinatario(Long id, String nome) {
    }

    public record EncomendaItem(Long id, String dataRecebimento, String dataRetirada, String tipo,
                                String codigoRastreio, String confirmaRetirada, String nomeQuemRetirou,
                                String documentoQuemRetirou, Destinatario destinatario, Boolean podeConfirmarRetirada) {
        static EncomendaItem de(EncomendaApp e, AppPrincipal app) {
            return new EncomendaItem(e.id(), iso(e.dataRecebimento()), iso(e.dataRetirada()), e.tipo(),
                    e.codigoRastreio(), e.confirmaRetirada(), e.nomeQuemRetirou(), e.documentoQuemRetirou(),
                    e.destinatarioId() == null ? null : new Destinatario(e.destinatarioId(), e.destinatarioNome()),
                    ConsultasAppUseCase.podeConfirmarRetirada(e, app.pedestreId(), app.perfil()));
        }
    }

    public record AvisoItem(Long id, String titulo, String descricao, String dataPublicacao, boolean temImagem) {
        static AvisoItem de(AvisoApp a) {
            return new AvisoItem(a.id(), a.titulo(), a.descricao(), iso(a.dataPublicacao()), a.temImagem());
        }
    }

    @PostMapping("/acessos")
    public ResponseEntity<Object> acessos(@RequestBody(required = false) AcessosRequest b,
                                          @AuthenticationPrincipal AppPrincipal app) {
        if (b == null) {
            return AppRespostas.erro(400, "Corpo da requisição vazio", "INVALID_BODY");
        }
        int pagina = pagina(b.pagina());
        int tamanho = tamanho(b.tamanho());
        return consulta(() -> Paginado.de(consultas.acessos(app.pedestreId(), app.clienteId(), app.perfil(),
                b.dataInicio(), b.dataFim(), b.sentido(), b.busca(), pagina, tamanho), pagina, tamanho, AcessoItem::de));
    }

    @PostMapping("/resumo")
    public ResponseEntity<Object> resumo(@AuthenticationPrincipal AppPrincipal app) {
        return consulta(() -> consultas.resumo(app.pedestreId(), app.clienteId(), app.perfil()));
    }

    @Operation(summary = "Encomendas do usuário (gerencial: do cliente todo)")
    @PostMapping("/encomendas")
    public ResponseEntity<Object> encomendas(@RequestBody(required = false) EncomendaRequest b,
                                             @AuthenticationPrincipal AppPrincipal app) {
        if (b == null) {
            return AppRespostas.erro(400, "Corpo da requisição vazio", "INVALID_BODY");
        }
        int pagina = pagina(b.pagina());
        int tamanho = tamanho(b.tamanho());
        return consulta(() -> Paginado.de(consultas.encomendas(app.pedestreId(), app.clienteId(), app.perfil(),
                        b.dataInicio(), b.dataFim(), b.status(), b.busca(), pagina, tamanho), pagina, tamanho,
                e -> EncomendaItem.de(e, app)));
    }

    @PostMapping("/encomendas/confirmar-retirada")
    public ResponseEntity<Object> confirmarRetirada(@RequestBody(required = false) ConfirmarRetiradaRequest b,
                                                    @AuthenticationPrincipal AppPrincipal app) {
        ConfirmarRetiradaRequest r = b == null ? new ConfirmarRetiradaRequest(null, null, null) : b;
        return AppRespostas.interno("Erro ao confirmar retirada", () -> EncomendaItem.de(
                consultas.confirmarRetirada(app.pedestreId(), app.clienteId(), app.perfil(), r.id(),
                        r.nomeQuemRetirou(), r.documentoQuemRetirou()), app));
    }

    @PostMapping("/avisos")
    public ResponseEntity<Object> avisos(@RequestBody(required = false) AvisosRequest b,
                                         @AuthenticationPrincipal AppPrincipal app) {
        int pagina = b == null ? 0 : pagina(b.pagina());
        int tamanho = tamanho(b == null ? null : b.tamanho());
        String busca = b == null ? "" : b.busca();
        return consulta(() -> Paginado.de(consultas.avisos(app.clienteId(), busca, pagina, tamanho), pagina, tamanho,
                AvisoItem::de));
    }

    @Operation(summary = "Cria ou edita aviso (perfil gerencial); push aos moradores")
    @PostMapping("/avisos/salvar")
    public ResponseEntity<Object> salvarAviso(@RequestBody(required = false) AvisoSalvarRequest b,
                                              @AuthenticationPrincipal AppPrincipal app) {
        if (!app.gerencial()) {
            return AppRespostas.proibido();
        }
        if (b == null || b.titulo() == null || b.titulo().isBlank()) {
            return AppRespostas.erro(400, "Título é obrigatório", "INVALID_PARAMS");
        }
        byte[] imagem = null;
        if (b.imagemBase64() != null && !b.imagemBase64().isBlank()) {
            try {
                imagem = base64(b.imagemBase64());
            } catch (IllegalArgumentException e) {
                return AppRespostas.erro(400, "imagemBase64 inválida", "INVALID_PARAMS");
            }
        }
        try {
            var salvo = portaria.salvarAviso(app.clienteId(), b.id(), b.titulo(), b.descricao(),
                    publicacao(b.dataPublicacao()), imagem, false);
            return ResponseEntity.ok(new AvisoItem(salvo.getId(), salvo.getTitulo(), salvo.getDescricao(),
                    iso(salvo.getDataPublicacao()), salvo.getImagem() != null && salvo.getImagem().length > 0));
        } catch (PortariaEstacaoUseCase.NaoEncontrado e) {
            return AppRespostas.erro(400, "Aviso não encontrado", "NOT_FOUND");
        } catch (RuntimeException e) {
            log.error("Erro ao salvar aviso pelo app", e);
            return AppRespostas.erro(400, "Erro ao salvar aviso", "SAVE_ERROR");
        }
    }

    @DeleteMapping("/avisos/{id}")
    public ResponseEntity<Object> excluirAviso(@PathVariable Long id, @AuthenticationPrincipal AppPrincipal app) {
        if (!app.gerencial()) {
            return AppRespostas.proibido();
        }
        try {
            portaria.excluirAviso(app.clienteId(), id);
            return ResponseEntity.ok().build();
        } catch (PortariaEstacaoUseCase.NaoEncontrado e) {
            return AppRespostas.erro(404, "Aviso não encontrado", "NOT_FOUND");
        } catch (RuntimeException e) {
            log.error("Erro ao excluir aviso pelo app", e);
            return AppRespostas.erro(400, "Erro ao excluir aviso", "DELETE_ERROR");
        }
    }

    @GetMapping("/avisos/{id}/imagem")
    public ResponseEntity<byte[]> imagemAviso(@PathVariable Long id, @AuthenticationPrincipal AppPrincipal app) {
        byte[] imagem = consultas.imagemAviso(app.clienteId(), id);
        if (imagem == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(imagem);
    }

    /** Erro de consulta: 400 para dado inválido, 401 TOKEN_INVALID para o resto, como o legado. */
    private static ResponseEntity<Object> consulta(java.util.function.Supplier<Object> acao) {
        return AppRespostas.executar(401, "Token inválido ou erro na consulta", "TOKEN_INVALID", acao);
    }

    static String iso(LocalDateTime d) {
        return d == null ? null : d.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC).format(ISO);
    }

    private static int pagina(Integer p) {
        return p == null || p < 0 ? 0 : p;
    }

    private static int tamanho(Integer t) {
        return t != null && t > 0 ? t : 20;
    }

    private static byte[] base64(String v) {
        String s = v.trim();
        int virgula = s.indexOf(',');
        if (s.startsWith("data:") && virgula > 0) {
            s = s.substring(virgula + 1);
        }
        return Base64.getMimeDecoder().decode(s);
    }

    /** "yyyy-MM-dd HH:mm:ss", ISO com fuso ou "yyyy-MM-ddTHH:mm:ss"; vazio, agora. */
    private static LocalDateTime publicacao(String v) {
        if (v == null || v.isBlank()) {
            return LocalDateTime.now();
        }
        String t = v.trim();
        try {
            if (t.length() > 10 && t.charAt(10) == ' ') {
                return LocalDateTime.parse(t.replace(' ', 'T'));
            }
            try {
                return OffsetDateTime.parse(t).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
            } catch (DateTimeParseException e) {
                return LocalDateTime.parse(t);
            }
        } catch (DateTimeParseException e) {
            throw new BusinessException("Data de publicação inválida.");
        }
    }
}
