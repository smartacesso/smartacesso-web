package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;

import java.util.List;

import static br.com.startjob.acesso.entrypoint.api.estacao.DatasLegado.dia;
import static br.com.startjob.acesso.entrypoint.api.estacao.DatasLegado.instante;

/** JSON do sincronismo nos nomes de campo dos TOs do legado (é o que o Core da estação lê). */
public final class SincronismoDtos {

    private SincronismoDtos() {
    }

    /** UserTO. {@code password} sempre null, como no legado. */
    public record UserTO(Long id, String email, String loginName, String password, String status, String creationDate,
                         String name, String idClient, Boolean removed, String dataRemovido, String perfilAcesso,
                         Boolean cadastroSimples) {
        public static UserTO de(DadosSincronismo.Usuario u) {
            return new UserTO(u.id(), u.email(), u.login(), null, u.status(), instante(u.dataCriacao()), u.nome(),
                    null, u.removido(), instante(u.dataRemovido()), u.perfil(), u.cadastroSimples());
        }
    }

    /** LocalTo. */
    public record LocalTo(Long id, String nome, String idClient, String uuid, List<String> hikivisionDeviceNames,
                          Boolean removed, String dataRemovido) {
        public static LocalTo de(DadosSincronismo.Local l) {
            return new LocalTo(l.id(), l.nome(), String.valueOf(l.clienteId()), l.uuid(), l.cameras(), l.removido(),
                    instante(l.dataRemovido()));
        }
    }

    /** CargoTO, CentroTO e DepartamentoTO têm os mesmos campos. */
    public record ItemTO(Long id, String nome, String status, Boolean removed, String dataRemovido) {
        static List<ItemTO> de(List<DadosSincronismo.ItemEmpresa> itens) {
            return itens.stream().map(i -> new ItemTO(i.id(), i.nome(), i.status(), i.removido(),
                    instante(i.dataRemovido()))).toList();
        }
    }

    /** EmpresaTO. */
    public record EmpresaTO(Long id, String nome, String cnpj, String email, String telefone, String celular,
                            String status, Boolean removed, Boolean autoAtendimentoLiberado, String dataRemovido,
                            List<ItemTO> cargos, List<ItemTO> centros, List<ItemTO> departamentos) {
        public static EmpresaTO de(DadosSincronismo.Empresa e) {
            return new EmpresaTO(e.id(), e.nome(), e.cnpj(), e.email(), e.telefone(), e.celular(), e.status(),
                    e.removido(), e.autoAtendimentoLiberado(), instante(e.dataRemovido()), ItemTO.de(e.cargos()),
                    ItemTO.de(e.centros()), ItemTO.de(e.departamentos()));
        }
    }

    /** HorarioTO. */
    public record HorarioTO(Long id, String nome, String status, String diasSemana, String horarioInicio,
                            String horarioFim, Boolean removed, String dataRemovido, Long qtdeDeCreditos,
                            Long idPedestreRegra, String uniqueId) {
        static HorarioTO de(DadosSincronismo.Horario h) {
            return new HorarioTO(h.id(), h.nome(), h.status(), h.diasSemana(), instante(h.inicio()),
                    instante(h.fim()), h.removido(), instante(h.dataRemovido()), h.qtdeDeCreditos(),
                    h.idPedestreRegra(), h.uniqueId());
        }
    }

    /** RegraTO. Datas de dia (validade e período) saem como "yyyy-MM-dd". */
    public record RegraTO(Long id, String nome, String validade, Long idEmpresa, String tipo, String tipoPedestre,
                          String descricao, String dataInicioPeriodo, String dataFimPeriodo, String tipoEscala,
                          String horarioInicioTurno, Long qtdeDeCreditos, Long diasValidadeCredito, Integer idTemplate,
                          Integer idPlano, String uniqueId, String status, Boolean removed, String dataRemovido,
                          List<HorarioTO> horarios) {
        public static RegraTO de(DadosSincronismo.Regra r) {
            return new RegraTO(r.id(), r.nome(), dia(r.validade()), r.idEmpresa(), r.tipo(), r.tipoPedestre(),
                    r.descricao(), dia(r.dataInicioPeriodo()), dia(r.dataFimPeriodo()), r.tipoEscala(),
                    instante(r.horarioInicioTurno()), r.qtdeDeCreditos(), r.diasValidadeCredito(), r.idTemplate(),
                    r.idPlano(), r.uniqueId(), r.status(), r.removido(), instante(r.dataRemovido()),
                    r.horarios() == null ? null : r.horarios().stream().map(HorarioTO::de).toList());
        }
    }

    /** ParametroEntity serializada (sem o cliente). */
    public record ParametroTO(Long id, String nome, String valor, Boolean existente, String dataAlteracao,
                              String dataCriacao, Boolean removido, String dataRemovido, Integer versao,
                              Boolean alterado) {
        public static ParametroTO de(DadosSincronismo.Parametro p) {
            return new ParametroTO(p.id(), p.nome(), p.valor(), false, instante(p.dataAlteracao()),
                    instante(p.dataCriacao()), p.removido(), instante(p.dataRemovido()), p.versao(), false);
        }
    }

    /** PlanoEntity serializada (sem o cliente). */
    public record PlanoTO(Boolean existente, String dataAlteracao, String dataCriacao, Boolean removido,
                          String dataRemovido, Integer versao, Boolean alterado, Long id, String nome, String status,
                          String inicio, String fim, String periodicidadeCobranca, Long diaVencimento, Double valor) {
        public static PlanoTO de(DadosSincronismo.Plano p) {
            return new PlanoTO(false, instante(p.dataAlteracao()), instante(p.dataCriacao()), p.removido(),
                    instante(p.dataRemovido()), p.versao(), false, p.id(), p.nome(), p.status(), instante(p.inicio()),
                    instante(p.fim()), p.periodicidadeCobranca(), p.diaVencimento(), p.valor());
        }
    }
}
