package br.com.startjob.acesso.core.usecase.linkfacial;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.usecase.pedestre.SalvarPedestreUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cadastro facial pelo link público (cadastroFacialPorLink.xhtml do legado), sem login:
 * <ul>
 *   <li>pré-cadastro: o link traz o pedestre (idPedestre); a pessoa só manda a foto;</li>
 *   <li>convite: o link traz a empresa visitada; a pessoa informa o CPF (e o nome, se for nova) e manda a foto.
 *   CPF de colaborador é recusado.</li>
 * </ul>
 * O link vale até o token (epoch ms) e enquanto o cadastro externo estiver aguardando. A foto vai à estação
 * principal e a web espera a confirmação; só então o link é dado como usado. Se a estação não confirmar, a pessoa
 * fica gravada e o link continua valendo para tentar de novo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CadastroFacialLinkUseCase {

    static final String INVALIDO = "Este link de cadastro facial não é válido ou já expirou. Peça um novo link.";
    static final int MAX_NOME = 255;
    static final int MAX_FOTO_BYTES = 5 * 1024 * 1024;

    private final CadastroExternoGateway cadastros;
    private final PedestreGateway pedestres;
    private final RegraGateway regras;
    private final ParametroGateway parametros;
    private final DesktopSyncGateway desktopSync;

    /** O que a página mostra ao abrir o link. */
    public record Link(String modo, String nome, String empresa, String nomeCliente) {
    }

    /** Resultado da conferência do CPF no convite. {@code nome} vem preenchido quando a pessoa já existe. */
    public record Cpf(boolean cadastrado, String nome) {
    }

    /** {@code fotoNasCameras}: a estação confirmou o envio às câmeras. */
    public record Resultado(boolean fotoNasCameras, String mensagem) {
    }

    public Link abrir(Long cliente, Long token, Long idPedestre, Long idEmpresa) {
        CadastroExterno c = link(cliente, token, idPedestre, idEmpresa);
        if (idPedestre != null) {
            Pedestre p = pedestres.findById(idPedestre).orElseThrow(() -> new BusinessException(INVALIDO));
            return new Link("PRECADASTRO", p.getNome(), null, nomeCliente(c));
        }
        return new Link("CONVITE", null, c.getEmpresa().getNome(), nomeCliente(c));
    }

    public Cpf conferirCpf(Long cliente, Long token, Long idEmpresa, String cpf) {
        link(cliente, token, null, idEmpresa);
        String limpo = cpf(cpf);
        return pedestres.findByCpfAndCliente(limpo, cliente)
                .map(p -> {
                    if (p.isPedestre()) {
                        throw new BusinessException(
                                "Este CPF é de um colaborador. Fale com a portaria para cadastrar a face.");
                    }
                    return new Cpf(true, primeiroNome(p.getNome()));
                })
                .orElse(new Cpf(false, null));
    }

    public Resultado enviar(Long cliente, Long token, Long idPedestre, Long idEmpresa, String cpf, String nome,
                            byte[] foto) {
        CadastroExterno c = link(cliente, token, idPedestre, idEmpresa);
        if (foto == null || foto.length == 0) {
            throw new BusinessException("Tire a foto antes de enviar.");
        }
        if (foto.length > MAX_FOTO_BYTES) {
            throw new BusinessException("A foto pode ter no máximo 5 MB.");
        }
        Pedestre pessoa = idPedestre != null
                ? pedestres.findById(idPedestre).orElseThrow(() -> new BusinessException(INVALIDO))
                : visitanteDoConvite(c, cpf(cpf), nome);
        pessoa.setFoto(foto);
        pessoa.setDataAlteracaoFoto(LocalDateTime.now());
        Pedestre salvo = pedestres.save(pessoa);

        boolean temFacial = facialLigado(cliente);
        ResultadoSyncDesktop envio = desktopSync.notificarCadastroAguardandoFacial(salvo, temFacial, true);
        if (envio == null || !envio.entregaOkParaFluxo(temFacial)) {
            log.warn("Link facial: foto gravada mas não confirmada pela estação. cliente={} pedestre={} detalhe={}",
                    cliente, salvo.getId(), envio == null ? null : envio.detalhe());
            return new Resultado(false, "Sua foto foi recebida, mas não chegou às câmeras agora. "
                    + "Tente enviar de novo em alguns minutos; o link continua valendo.");
        }
        LocalDateTime agora = LocalDateTime.now();
        c.setDataCadastroDaFace(agora);
        c.setToken(null);
        c.setStatusCadastroExterno(StatusCadastroExterno.CADASTRADO);
        if (c.getPedestre() == null) {
            c.setPedestre(salvo);
        }
        cadastros.save(c);
        log.info("Cadastro facial por link concluído. cliente={} pedestre={} modo={}", cliente, salvo.getId(),
                idPedestre != null ? "PRECADASTRO" : "CONVITE");
        return new Resultado(true, "Pronto! Sua foto foi cadastrada.");
    }

    /** Valida o link: token no prazo e cadastro externo aguardando, do cliente e do modo certo. */
    private CadastroExterno link(Long cliente, Long token, Long idPedestre, Long idEmpresa) {
        if (cliente == null || token == null || token < System.currentTimeMillis()) {
            throw new BusinessException(INVALIDO);
        }
        if (idPedestre != null) {
            return cadastros.findLinkPrecadastroAtivo(cliente, idPedestre, token)
                    .orElseThrow(() -> new BusinessException(INVALIDO));
        }
        CadastroExterno c = cadastros.findLinkConviteAtivo(cliente, token)
                .orElseThrow(() -> new BusinessException(INVALIDO));
        Empresa empresa = c.getEmpresa();
        if (empresa == null || empresa.getId() == null || (idEmpresa != null && !idEmpresa.equals(empresa.getId()))) {
            throw new BusinessException(INVALIDO);
        }
        return c;
    }

    private Pedestre visitanteDoConvite(CadastroExterno c, String cpf, String nome) {
        Cliente cliente = c.getCliente();
        Pedestre existente = pedestres.findByCpfAndCliente(cpf, cliente.getId()).orElse(null);
        if (existente != null && existente.isPedestre()) {
            throw new BusinessException("Este CPF é de um colaborador. Fale com a portaria para cadastrar a face.");
        }
        Pedestre p = existente;
        if (p == null) {
            String n = nome == null ? "" : nome.trim();
            if (n.isEmpty()) {
                throw new BusinessException("Informe seu nome.");
            }
            if (n.length() > MAX_NOME) {
                throw new BusinessException("O nome pode ter no máximo " + MAX_NOME + " caracteres.");
            }
            p = new Pedestre();
            p.setTipo(TipoPedestre.VISITANTE);
            p.setStatus(Status.ATIVO);
            p.setCliente(cliente);
            p.setCpf(cpf);
            p.setNome(n);
            p.setRemovido(false);
            p.setSempreLiberado(false);
            p.setHabilitarTeclado(false);
            p.setCadastroFacialObrigatorio(false);
            p.setEnviaSmsAoPassarNaCatraca(false);
            p.setCodigoCartaoAcesso(cpf);
            p.setObservacoes("Cadastro facial por link de convite");
            regraPadrao(p, cliente);
        }
        p.aplicarEmpresaVisitadaInformada(c.getEmpresa());
        return p;
    }

    /** Regra ACESSO_UNICO_VISITANTE (um acesso), criada se o cliente ainda não tiver, como no legado. */
    private void regraPadrao(Pedestre visitante, Cliente cliente) {
        Regra regra = regras.findByNomeAndCliente(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, cliente.getId())
                .orElseGet(() -> regras.save(Regra.builder()
                        .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                        .tipoPedestre(TipoPedestre.VISITANTE)
                        .tipo(TipoRegra.ACESSO_UNICO)
                        .status(Status.ATIVO)
                        .qtdeDeCreditos(1L)
                        .cliente(cliente)
                        .removido(false)
                        .build()));
        List<PedestreRegra> lista = new ArrayList<>();
        lista.add(PedestreRegra.builder().regra(regra).qtdeDeCreditos(1L).qtdeTotalDeCreditos(1L).removido(false)
                .build());
        visitante.setRegras(lista);
    }

    private boolean facialLigado(Long cliente) {
        String nome = ParametroCatalogo.ENVIO_FACIAL.getNomePersistido();
        String valor = ParametroCatalogo.ENVIO_FACIAL.getValorPadraoPersistido();
        for (Parametro p : parametros.findAllByCliente(cliente)) {
            if (p != null && p.getNome() != null && nome.equals(ParametroCatalogo.normalizarNomeLegado(p.getNome()))
                    && p.getValor() != null) {
                valor = p.getValor();
                break;
            }
        }
        return Boolean.TRUE.equals(ParametroCatalogo.ENVIO_FACIAL.converterPersistidoParaTipado(valor));
    }

    private static String cpf(String cpf) {
        String limpo = cpf == null ? "" : cpf.replaceAll("\\D", "");
        if (limpo.length() != 11) {
            throw new BusinessException("Informe um CPF válido, com 11 números.");
        }
        return limpo;
    }

    /** Só o primeiro nome: quem tem o link não precisa ver o cadastro inteiro. */
    static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank()) {
            return null;
        }
        return nome.trim().split("\\s+")[0];
    }

    private static String nomeCliente(CadastroExterno c) {
        return c.getCliente() == null ? null : c.getCliente().getNome();
    }
}
