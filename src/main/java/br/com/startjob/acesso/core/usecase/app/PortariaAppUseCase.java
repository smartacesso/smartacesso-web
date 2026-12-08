package br.com.startjob.acesso.core.usecase.app;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.exception.AppApiException;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConviteGateway;
import br.com.startjob.acesso.core.gateway.ConviteGateway.EmpresaResumo;
import br.com.startjob.acesso.core.gateway.ConviteGateway.VisitanteCadastrado;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway.Decisao;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway.PedidoPendente;
import br.com.startjob.acesso.core.usecase.convite.ConviteVisitanteUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * O que a gestão faz pelo app (perfil GERENCIAL, conferido no controller): visitante simples, convites, link de
 * convite facial e exceções de acesso (AppRequestService e PortariaOperacaoService do legado).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PortariaAppUseCase {

    static final String RELEASE_TURNSTILE = "RELEASE_TURNSTILE";
    static final int MAX_MOTIVO = 200;

    private final ConviteGateway convites;
    private final ConviteVisitanteUseCase conviteUseCase;
    private final SolicitacaoLiberacaoGateway solicitacoes;
    private final DesktopSyncGateway desktopSync;
    private final SmartAcessoProperties properties;

    public record LinkConvite(String link, Long token, Long idEmpresa) {
    }

    public VisitanteCadastrado cadastrar(Long idCliente, String nome, String cpf, String celular, String observacao) {
        String doc = cpf == null ? null : cpf.replaceAll("\\D", "");
        VisitanteCadastrado v = convites.cadastrarVisitante(idCliente, nome, doc, celular, observacao);
        desktopSync.notificarSyncImediato(idCliente);
        return v;
    }

    public List<EmpresaResumo> empresas(Long pedestreId, Long idCliente) {
        return convites.empresaDoPedestre(pedestreId, idCliente).map(List::of).orElse(List.of());
    }

    /** inicio e fim em epoch ms, como o app manda. */
    public Convite criarConvite(Long idCliente, String nome, String documento, Long idEmpresa, Long inicio, Long fim,
                                String modo) {
        if (nome == null || inicio == null || fim == null) {
            throw AppApiException.invalido("Nome, início e fim são obrigatórios", "INVALID_PARAMS");
        }
        try {
            return conviteUseCase.criarNoCliente(idCliente, nome, documento, idEmpresa, data(inicio), data(fim), modo);
        } catch (BusinessException e) {
            throw AppApiException.invalido(e.getMessage(), "INVALID_PARAMS");
        }
    }

    public List<Convite> convites(Long idCliente) {
        return conviteUseCase.vigentesNoCliente(idCliente);
    }

    public LinkConvite linkConvite(Long idCliente, Long pedestreId, Long idEmpresa) {
        if (idEmpresa == null) {
            throw AppApiException.invalido("idEmpresa é obrigatório", "INVALID_PARAMS");
        }
        if (!convites.empresaDoCliente(idEmpresa, idCliente)) {
            throw AppApiException.invalido("Empresa inválida para este cliente", "INVALID_PARAMS");
        }
        if (convites.pedestreDoCliente(idCliente, pedestreId).isEmpty()) {
            throw new AppApiException(401, "Pedestre gerador não encontrado", "INVALID_CREDENTIALS");
        }
        Integer dias = convites.diasValidadeLinkFacial(idCliente);
        long token = LocalDateTime.now().plusDays(dias == null || dias < 1 ? 1 : dias)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        convites.gravarLinkConvite(idCliente, idEmpresa, pedestreId, token);
        String base = properties.getLegado().getUrlPublica();
        base = base == null ? "" : base.endsWith("/") ? base : base + "/";
        return new LinkConvite(base + "cadastroFacialPorLink.xhtml?cliente=" + idCliente + "&idEmpresa=" + idEmpresa
                + "&token=" + token, token, idEmpresa);
    }

    public List<PedidoPendente> excecoes(Long idCliente) {
        return solicitacoes.pendentes(idCliente);
    }

    /** Aprovada: grava o acesso e pede às estações que liberem a catraca do pedido, sem esperar a resposta. */
    public void decidir(Long idCliente, Long id, Long aprovador, boolean aprovar, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw AppApiException.invalido("Motivo obrigatório", "INVALID_PARAMS");
        }
        String m = motivo.trim();
        Decisao d = solicitacoes.decidir(idCliente, id, aprovador, aprovar,
                        m.length() > MAX_MOTIVO ? m.substring(0, MAX_MOTIVO) : m, LocalDateTime.now())
                .orElseThrow(() -> AppApiException.invalido("Solicitação não encontrada", "INVALID_PARAMS"));
        if (d.mudou() && "APROVADA".equals(d.status()) && d.equipamento() != null && !d.equipamento().isBlank()) {
            liberar(idCliente, d);
        }
    }

    /**
     * Como o liberarEquipamento do legado: RELEASE_TURNSTILE pelo canal de comando. Vai a todas as estações do
     * cliente; só a que tem a catraca libera (as outras respondem que não a conhecem).
     */
    private void liberar(Long idCliente, Decisao d) {
        ComandoDesktop comando = ComandoDesktop.builder().action(RELEASE_TURNSTILE).identifier(d.equipamento())
                .deviceId(d.equipamento()).usuarioId(d.idEstacao()).build();
        CompletableFuture.runAsync(() -> {
            try {
                var r = desktopSync.enviarComandoTodasEstacoes(idCliente, comando);
                log.info("Liberação da exceção {}: {}", d.id(), r == null ? "sem resposta" : r.tipo());
            } catch (RuntimeException e) {
                log.warn("Falha ao liberar a catraca da exceção {}", d.id(), e);
            }
        });
    }

    private static LocalDateTime data(long epoch) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneId.systemDefault());
    }
}
