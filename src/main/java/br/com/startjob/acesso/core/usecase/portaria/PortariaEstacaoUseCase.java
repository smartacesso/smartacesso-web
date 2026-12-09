package br.com.startjob.acesso.core.usecase.portaria;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.correspondencia.Correspondencia;
import br.com.startjob.acesso.core.domain.correspondencia.CorrespondenciaFiltro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.CorrespondenciaGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.email.NotificacaoEmailUseCase;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Correspondências e avisos do app operados pelo desktop da portaria (DesktopModulosApi do legado). O cliente é
 * o do JWT de estação; quem libera menus é o Core, pelas permissões do operador, como no legado. Mesmos gateways
 * das telas web.
 * <p>
 * O e-mail de nova correspondência e de retirada do legado ainda não foi portado: só o push vai.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PortariaEstacaoUseCase {

    /** O legado devolvia tudo; os gateways da web paginam. Teto alto para a tela do desktop. */
    static final int LIMITE_LISTA = 1000;

    private final CorrespondenciaGateway correspondenciaGateway;
    private final AvisoAppGateway avisoAppGateway;
    private final PedestreGateway pedestreGateway;
    private final UsuarioGateway usuarioGateway;
    private final AppPushNotificationUseCase push;
    private final NotificacaoEmailUseCase emails;

    /** Não removidas, mais recentes primeiro; {@code retirada} "S"/"N" e {@code dia} filtram. */
    public List<Correspondencia> correspondencias(Long idCliente, String retirada, LocalDate dia) {
        CorrespondenciaFiltro filtro = CorrespondenciaFiltro.builder()
                .confirmaRetirada(retirada == null || retirada.isBlank() ? null : retirada.trim().toUpperCase())
                .dataRecebimento(dia)
                .build();
        return correspondenciaGateway.buscarCorrespondencias(idCliente, filtro, PageRequest.of(0, LIMITE_LISTA)).getContent();
    }

    public Optional<Correspondencia> correspondencia(Long idCliente, Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return correspondenciaGateway.findById(id)
                .filter(c -> !Boolean.TRUE.equals(c.getRemovido()))
                .filter(c -> c.getCliente() != null && idCliente.equals(c.getCliente().getId()));
    }

    /** Nova (id null) ou edição. Nova recebe data de agora, "N" e o usuário que recebeu; avisa o destinatário. */
    public Correspondencia salvarCorrespondencia(Long idCliente, Long idUsuario, Long id, Long idDestinatario,
                                                 String tipo, String codigoRastreio, String observacao, byte[] foto) {
        if (idDestinatario == null || tipo == null || tipo.isBlank()) {
            throw new BusinessException("Destinatário e tipo são obrigatórios.");
        }
        Pedestre destinatario = pedestreGateway.findById(idDestinatario)
                .filter(p -> p.getCliente() != null && idCliente.equals(p.getCliente().getId()))
                .orElseThrow(() -> new BusinessException("Destinatário não encontrado."));
        boolean nova = id == null;
        Correspondencia c = nova ? new Correspondencia()
                : correspondencia(idCliente, id).orElseThrow(() -> new NaoEncontrado("Correspondência não encontrada."));
        c.setCliente(Cliente.builder().id(idCliente).build());
        c.setDestinatario(destinatario);
        c.setTipo(tipo.trim());
        c.setCodigoRastreio(aparar(codigoRastreio));
        c.setObservacao(aparar(observacao));
        if (c.getDataRecebimento() == null) {
            c.setDataRecebimento(LocalDateTime.now());
        }
        if (c.getConfirmaRetirada() == null) {
            c.setConfirmaRetirada("N");
        }
        if (c.getUsuarioRecebeu() == null && idUsuario != null) {
            usuarioGateway.findById(idUsuario)
                    .filter(u -> u.getCliente() != null && idCliente.equals(u.getCliente().getId()))
                    .ifPresent(c::setUsuarioRecebeu);
        }
        if (foto != null && foto.length > 0) {
            c.setFotoVolume(foto);
            c.setExtensaoFoto("jpg");
        }
        c.setRemovido(false);
        Correspondencia salva = correspondenciaGateway.save(c);
        if (nova) {
            avisarEncomenda(salva);
            emails.correspondenciaRecebida(salva.getId());
        }
        return salva;
    }

    public Correspondencia confirmarRetirada(Long idCliente, Long id, String nome, String documento) {
        if (nome == null || nome.isBlank()) {
            throw new BusinessException("Informe quem retirou.");
        }
        Correspondencia c = correspondencia(idCliente, id)
                .orElseThrow(() -> new NaoEncontrado("Correspondência não encontrada."));
        c.setConfirmaRetirada("S");
        c.setDataRetirada(LocalDateTime.now());
        c.setNomeQuemRetirou(nome.trim());
        c.setDocumentoQuemRetirou(aparar(documento));
        Correspondencia salva = correspondenciaGateway.save(c);
        emails.correspondenciaRetirada(salva.getId());
        return salva;
    }

    public void excluirCorrespondencia(Long idCliente, Long id) {
        Correspondencia c = correspondencia(idCliente, id)
                .orElseThrow(() -> new NaoEncontrado("Correspondência não encontrada."));
        c.setRemovido(true);
        c.setDataRemovido(LocalDateTime.now());
        correspondenciaGateway.save(c);
    }

    public List<AvisoAppResumo> avisos(Long idCliente) {
        return avisoAppGateway.buscarAvisos(idCliente, null, PageRequest.of(0, LIMITE_LISTA)).getContent();
    }

    public Optional<AvisoApp> aviso(Long idCliente, Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return avisoAppGateway.findById(id)
                .filter(a -> !Boolean.TRUE.equals(a.getRemovido()))
                .filter(a -> a.getCliente() != null && idCliente.equals(a.getCliente().getId()));
    }

    /** Sem data de publicação, agora. Imagem: remover, trocar ou, sem nenhuma das duas, manter a gravada. */
    public AvisoApp salvarAviso(Long idCliente, Long id, String titulo, String descricao, LocalDateTime publicacao,
                                byte[] imagem, boolean removerImagem) {
        if (titulo == null || titulo.isBlank()) {
            throw new BusinessException("Título é obrigatório.");
        }
        boolean novo = id == null;
        AvisoApp existente = novo ? null
                : aviso(idCliente, id).orElseThrow(() -> new NaoEncontrado("Aviso não encontrado."));
        AvisoApp a = new AvisoApp();
        a.setId(id);
        a.setCliente(Cliente.builder().id(idCliente).build());
        a.setTitulo(titulo.trim());
        a.setDescricao(aparar(descricao));
        a.setDataPublicacao(publicacao != null ? publicacao : LocalDateTime.now());
        if (removerImagem) {
            a.setImagem(null);
        } else if (imagem != null && imagem.length > 0) {
            a.setImagem(imagem);
        } else if (existente != null) {
            a.setImagem(existente.getImagem());
        }
        if (existente != null) {
            a.setDataCriacao(existente.getDataCriacao());
        }
        a.setRemovido(false);
        AvisoApp salvo = avisoAppGateway.save(a);
        push.notificarAviso(salvo, novo);
        return salvo;
    }

    public void excluirAviso(Long idCliente, Long id) {
        AvisoApp a = aviso(idCliente, id).orElseThrow(() -> new NaoEncontrado("Aviso não encontrado."));
        a.setRemovido(true);
        a.setDataRemovido(LocalDateTime.now());
        avisoAppGateway.save(a);
    }

    /** Push "Nova encomenda" para o destinatário (AppPushNotificationService.notificarEncomenda do legado). */
    private void avisarEncomenda(Correspondencia c) {
        try {
            String titulo = "Nova encomenda";
            String corpo = c.getTipo() != null && !c.getTipo().isBlank()
                    ? "Nova correspondência: " + c.getTipo().trim()
                    : "Você recebeu uma correspondência na portaria";
            Map<String, String> dados = AppPushNotificationUseCase.montarPayload("encomenda", "/entregas", c.getId(),
                    titulo, corpo);
            push.enviarParaPedestres(Collections.singletonList(c.getDestinatario().getId()), titulo, corpo, dados);
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar push de encomenda id={}", c.getId(), e);
        }
    }

    private static String aparar(String s) {
        return s == null ? null : s.trim();
    }

    /** O desktop distingue 404 de 400, como no legado. */
    public static class NaoEncontrado extends BusinessException {
        public NaoEncontrado(String mensagem) {
            super(mensagem);
        }
    }
}
