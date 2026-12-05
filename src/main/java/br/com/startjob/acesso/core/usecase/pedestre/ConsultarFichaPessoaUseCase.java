package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.domain.pedestre.FichaPessoa;
import br.com.startjob.acesso.core.domain.pedestre.FichaPessoa.Acessos;
import br.com.startjob.acesso.core.domain.pedestre.FichaPessoa.RegraAtual;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.relatorio.CalculoOcupacao;
import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.ContagemBruta;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.TipoAcesso;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AcessoConsultaGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ficha da pessoa: o cadastro em leitura, a regra que vale hoje e como ela tem passado na catraca.
 *
 * <p>Os avisos só descrevem o que está gravado (regra vencida, sem crédito...). Quem decide o acesso
 * continua sendo o Core da estação, com o Derby sincronizado.
 */
@Component
@RequiredArgsConstructor
public class ConsultarFichaPessoaUseCase {

    static final int DIAS = 30;
    static final int ULTIMOS = 20;
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ConsultaPedestreUseCase consulta;
    private final AcessoConsultaGateway acessos;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final Clock clock;

    public FichaPessoa execute(Long id) {
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        Pedestre p = consulta.buscarPorId(id);
        boolean visitante = p.getTipo() == TipoPedestre.VISITANTE;
        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuario);
        WebPermissao ver = visitante ? WebPermissao.VISITANTE_VER : WebPermissao.PEDESTRE_VER;
        if (!permissoes.contains(ver.getCodigo())) {
            throw new BusinessException("Você não possui permissão para ver este cadastro.");
        }
        WebPermissao relatorio = visitante ? WebPermissao.RELATORIO_VISITANTE_VER : WebPermissao.RELATORIO_PEDESTRE_VER;
        Long cliente = p.getCliente().getId();
        LocalDate hoje = LocalDate.now(clock);

        PedestreRegra ativa = p.getRegras() == null ? null : p.getRegras().stream()
                .filter(r -> r != null && !Boolean.TRUE.equals(r.getRemovido()) && r.getRegra() != null)
                .max(Comparator.comparing(r -> r.getId() == null ? 0L : r.getId()))
                .orElse(null);
        RegraAtual regra = ativa == null ? null : new RegraAtual(
                ativa.getRegra().getNome(),
                ativa.getRegra().getTipo() == null ? null : ativa.getRegra().getTipo().getDescricao(),
                ativa.getValidade() != null ? ativa.getValidade() : ativa.getRegra().getValidade(),
                ativa.getQtdeDeCreditos(),
                ativa.getQtdeTotalDeCreditos(),
                ativa.getDataInicioPeriodo(),
                ativa.getDataFimPeriodo());

        return new FichaPessoa(
                p.getId(), p.getNome(), p.getTipo(), p.getStatus(), p.getMatricula(), p.getCodigoCartaoAcesso(),
                p.getEmpresa() == null ? null : p.getEmpresa().getNome(),
                p.getDepartamento() == null ? null : p.getDepartamento().getNome(),
                p.getCentroCusto() == null ? null : p.getCentroCusto().getNome(),
                p.getCargo() == null ? null : p.getCargo().getNome(),
                p.getEmpresaVisitadaRef() != null ? p.getEmpresaVisitadaRef().getNome() : p.getEmpresaVisitada(),
                p.getFoto() == null || p.getFoto().length == 0 ? null : p.getFoto(),
                Boolean.TRUE.equals(p.getSempreLiberado()),
                p.getBiometrias() == null ? 0 : (int) p.getBiometrias().stream()
                        .filter(b -> b != null && !Boolean.TRUE.equals(b.getRemovido())).count(),
                p.getLogin() != null && !p.getLogin().isBlank(),
                p.getDataCriacao(),
                p.getDataAlteracao(),
                regra,
                avisos(p, ativa, regra, hoje),
                permissoes.contains(relatorio.getCodigo()) ? acessos(cliente, p.getId(), hoje) : null);
    }

    static List<String> avisos(Pedestre p, PedestreRegra ativa, RegraAtual regra, LocalDate hoje) {
        List<String> avisos = new ArrayList<>();
        if (p.getStatus() == Status.INATIVO) {
            avisos.add("Cadastro inativo");
        }
        if (Boolean.TRUE.equals(p.getSempreLiberado())) {
            avisos.add("Sempre liberado: a catraca não olha regra, horário nem crédito");
            return avisos;
        }
        if (regra == null) {
            avisos.add("Sem regra de acesso");
            return avisos;
        }
        if (ativa.getRegra().getStatus() == Status.INATIVO) {
            avisos.add("A regra \"" + regra.nome() + "\" está inativa");
        }
        if (regra.validade() != null && regra.validade().isBefore(hoje)) {
            avisos.add("Regra vencida em " + DATA.format(regra.validade()));
        }
        if (regra.fimPeriodo() != null && regra.fimPeriodo().isBefore(hoje)) {
            avisos.add("Período terminou em " + DATA.format(regra.fimPeriodo()));
        } else if (regra.inicioPeriodo() != null && regra.inicioPeriodo().isAfter(hoje)) {
            avisos.add("Período começa em " + DATA.format(regra.inicioPeriodo()));
        }
        if (regra.creditos() != null && regra.creditos() <= 0) {
            avisos.add("Sem créditos");
        }
        if (Boolean.TRUE.equals(ativa.getBloqueado())) {
            avisos.add("Regra bloqueada");
        }
        return avisos;
    }

    private Acessos acessos(Long cliente, Long id, LocalDate hoje) {
        LocalDateTime agora = LocalDateTime.now(clock);
        LocalDateTime inicio = hoje.minusDays(DIAS - 1L).atStartOfDay();
        LocalDateTime fim = hoje.plusDays(1).atStartOfDay();

        Map<String, Contagem> porDia = new LinkedHashMap<>();
        for (LocalDate d = hoje.minusDays(DIAS - 1L); !d.isAfter(hoje); d = d.plusDays(1)) {
            porDia.put(d.toString(), Contagem.vazia(d.toString()));
        }
        for (ContagemBruta c : acessos.porDiaDoPedestre(cliente, id, inicio, fim)) {
            porDia.computeIfPresent(c.chave(), (k, v) -> v.somar(TipoAcesso.de(c.tipo()), c.quantidade()));
        }
        List<Contagem> dias = List.copyOf(porDia.values());

        List<Contagem> motivos = new ArrayList<>();
        Map<String, Long> somados = new LinkedHashMap<>();
        for (ContagemBruta c : acessos.negacoesDoPedestrePorRazao(cliente, id, inicio, fim)) {
            String chave = c.chave() == null || c.chave().isBlank() ? "Sem motivo informado" : c.chave().trim();
            somados.merge(chave, c.quantidade(), Long::sum);
        }
        somados.forEach((k, v) -> motivos.add(new Contagem(k, 0, v, 0)));
        motivos.sort(Comparator.comparingLong(Contagem::negados).reversed());

        List<EventoPresenca> passagens = acessos.passagensDoPedestre(cliente, id, agora.minusDays(1), agora.plusMinutes(1));
        LocalDateTime dentroDesde = CalculoOcupacao.dentro(passagens, agora.plusMinutes(1)).stream()
                .map(EventoPresenca::data).filter(Objects::nonNull).findFirst().orElse(null);

        List<LinhaAcesso> ultimos = acessos.ultimosDoPedestre(cliente, id, ULTIMOS);
        LocalDateTime ultimaPassagem = ultimos.stream()
                .filter(l -> "ATIVO".equals(l.tipo()))
                .map(LinhaAcesso::data).filter(Objects::nonNull).findFirst().orElse(null);

        return new Acessos(
                DIAS,
                dentroDesde,
                ultimaPassagem,
                dias.stream().filter(c -> c.liberados() > 0).count(),
                dias.stream().mapToLong(Contagem::liberados).sum(),
                dias.stream().mapToLong(Contagem::negados).sum(),
                dias,
                motivos,
                ultimos);
    }
}
