package br.com.startjob.acesso.core.usecase.convite;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConviteGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Convite de visitante, como o ConviteVisitanteController/PortariaOperacaoService do legado: cria o
 * visitante com o período, liga à regra "Convite de visitante" e devolve o QR de acesso ou o link do
 * pré-cadastro facial. As estações recebem no sincronismo; as conectadas são chamadas na hora.
 */
@Component
@RequiredArgsConstructor
public class ConviteVisitanteUseCase {

    static final int MAX_NOME = 255;
    /** O legado usa 1 dia quando o parâmetro de validade do link não existe. */
    static final int DIAS_VALIDADE_LINK_PADRAO = 1;
    static final Duration MAX_PERIODO = Duration.ofDays(366);

    private final ConviteGateway convites;
    private final DesktopSyncGateway desktopSync;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final SmartAcessoProperties properties;

    public List<Convite> vigentes() {
        return convites.vigentes(cliente(WebPermissao.VISITANTE_VER), LocalDateTime.now());
    }

    @Transactional
    public Convite criar(String nome, String documento, Long idEmpresa, LocalDateTime inicio, LocalDateTime fim,
                         String modo) {
        return criarNoCliente(cliente(WebPermissao.VISITANTE_EDITAR), nome, documento, idEmpresa, inicio, fim, modo);
    }

    /** Mesmas validações, sem a permissão web: para o desktop da portaria, com o cliente do JWT de estação. */
    public List<Convite> vigentesNoCliente(Long cliente) {
        return convites.vigentes(cliente, LocalDateTime.now());
    }

    @Transactional
    public Convite criarNoCliente(Long cliente, String nome, String documento, Long idEmpresa, LocalDateTime inicio,
                                  LocalDateTime fim, String modo) {
        String n = nome == null ? "" : nome.trim();
        if (n.isEmpty()) {
            throw new BusinessException("Informe o nome do visitante.");
        }
        if (n.length() > MAX_NOME) {
            throw new BusinessException("O nome pode ter no máximo " + MAX_NOME + " caracteres.");
        }
        if (inicio == null || fim == null) {
            throw new BusinessException("Informe o início e o fim da visita.");
        }
        if (!fim.isAfter(inicio)) {
            throw new BusinessException("O fim da visita precisa ser depois do início.");
        }
        LocalDateTime agora = LocalDateTime.now();
        if (!fim.isAfter(agora)) {
            throw new BusinessException("O fim da visita já passou.");
        }
        if (Duration.between(inicio, fim).compareTo(MAX_PERIODO) > 0) {
            throw new BusinessException("O convite pode durar no máximo um ano.");
        }
        if (idEmpresa != null && !convites.empresaDoCliente(idEmpresa, cliente)) {
            throw new BusinessException("Empresa não encontrada.");
        }
        boolean facial = "FACE".equalsIgnoreCase(modo);
        if (!facial && modo != null && !modo.isBlank() && !"QR".equalsIgnoreCase(modo)) {
            throw new BusinessException("Modo do convite inválido. Use QR ou FACE.");
        }
        String doc = documento == null || documento.isBlank() ? null : documento.trim();
        boolean liberadoAgora = !agora.isBefore(inicio) && !agora.isAfter(fim);

        Integer dias = convites.diasValidadeLinkFacial(cliente);
        long validade = agora.plusDays(dias == null || dias < 1 ? DIAS_VALIDADE_LINK_PADRAO : dias)
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        String base = properties.getLegado().getUrlPublica();
        if (base != null && !base.endsWith("/")) {
            base = base + "/";
        }
        Convite criado = convites.criar(cliente, idEmpresa, n, doc, inicio, fim, liberadoAgora, facial, base,
                validade);
        desktopSync.notificarSyncImediato(cliente);
        return criado;
    }

    /** Link de pré-cadastro facial de um pedestre já cadastrado, com a URL do legado. */
    public record LinkFacial(String url, String nome, String celular, String email, long validadeDias) {
    }

    /**
     * Gera (ou renova) o link de cadastro facial do pedestre do cliente, como o /pedestres/{id}/link-facial do
     * legado: exige celular ou e-mail no cadastro, para o operador ter por onde mandar o link.
     */
    public LinkFacial linkPrecadastroNoCliente(Long cliente, Long idPedestre) {
        ConviteGateway.ContatoPedestre p = convites.pedestreDoCliente(cliente, idPedestre)
                .orElseThrow(() -> new BusinessException("Pedestre não encontrado."));
        if (semValor(p.celular()) && semValor(p.email())) {
            throw new BusinessException("Informe o celular ou o e-mail no cadastro para gerar o link.");
        }
        Integer dias = convites.diasValidadeLinkFacial(cliente);
        int validadeDias = dias == null || dias < 1 ? DIAS_VALIDADE_LINK_PADRAO : dias;
        long validade = LocalDateTime.now().plusDays(validadeDias).atZone(ZoneId.systemDefault()).toInstant()
                .toEpochMilli();
        convites.gravarLinkPrecadastro(cliente, p.id(), validade);
        String base = properties.getLegado().getUrlPublica();
        if (base == null) {
            base = "";
        } else if (!base.endsWith("/")) {
            base = base + "/";
        }
        String url = base + "cadastroFacialPorLink.xhtml?cliente=" + cliente + "&idPedestre=" + p.id() + "&token="
                + validade;
        return new LinkFacial(url, p.nome(), semValor(p.celular()) ? null : p.celular().trim(),
                semValor(p.email()) ? null : p.email().trim(), validadeDias);
    }

    private static boolean semValor(String v) {
        return v == null || v.isBlank();
    }

    private Long cliente(WebPermissao permissao) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(permissao.getCodigo())) {
            throw new BusinessException("Você não possui permissão para esta ação.");
        }
        return usuario.getCliente().getId();
    }
}
