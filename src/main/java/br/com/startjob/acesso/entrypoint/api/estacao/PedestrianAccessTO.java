package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.sincronismo.PedestreSincronismo;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static br.com.startjob.acesso.entrypoint.api.estacao.DatasLegado.dia;
import static br.com.startjob.acesso.entrypoint.api.estacao.DatasLegado.instante;

/**
 * JSON de /access/request com os nomes de campo do PedestrianAccessTO do legado (o Core lê como
 * PedestreFromWebTo). Colunas DATE descem como "yyyy-MM-dd" e DATETIME como instante UTC, como o Jackson
 * do legado serializava java.sql.Date e java.sql.Timestamp. Senha, login e foto sempre null.
 */
public record PedestrianAccessTO(
        Long id, Long idTemp, Long idUsuario, String name, String cardNumber, String status,
        String dataNascimento, String dataCriacao, String tipo, String email, String cpf, String genero, String rg,
        String telefone, String celular, String responsavel, List<ResponsavelResumoTO> responsaveis,
        String observacoes, String matricula, Boolean removido, Boolean sempreLiberado, Boolean acessoLivre,
        Boolean habilitarTeclado, String qrCodeParaAcesso, Boolean cadastroFacialObrigatorio,
        String cep, String logradouro, String numero, String complemento, String bairro, String cidade,
        String estado, List<String> templates, Long idRegra, Long quantidadeCreditos, String validadeCreditos,
        String dataInicioPeriodo, String dataFimPeriodo, String tipoTurno, String inicioTurno,
        String luxandIdentifier, Boolean bloqueado, Boolean enviaSmsAoPassarNaCatraca, Long idLocal,
        String uuidLocal, String uniqueId, Long idEmpresa, Long idCargo, Long idCentroCusto, Long idDepartamento,
        List<AllowedTimeTO> horariosPermitidos, List<PedestrianEquipamentTO> equipamentos,
        List<PedestrianMessagesTO> mensagens, List<PedestreRegraTO> pedestreRegras, List<DocumentoTo> documentos,
        Integer qtdAcessoAntesSinc, String login, String senha, String tipoQRCode,
        String dataCadastroFotoNaHikivision, String fotoBase64, String dataInicioPeriodoAgendamento,
        String dataFimPeriodoAgendamento, String justificativa, Boolean agendamentoLiberado
) {

    public static PedestrianAccessTO de(PedestreSincronismo p) {
        PedestreSincronismo.Endereco e = p.endereco();
        return new PedestrianAccessTO(
                p.id(), p.idTemp(), p.idUsuario(), p.nome(), p.cartao(), p.status(),
                dia(p.dataNascimento()), instante(p.dataCriacao()), p.tipo(), p.email(), p.cpf(), p.genero(), p.rg(),
                p.telefone(), p.celular(), null,
                p.responsaveis() == null ? null : p.responsaveis().stream().map(ResponsavelResumoTO::de).toList(),
                p.observacoes(), p.matricula(), p.removido(), p.sempreLiberado(), p.acessoLivre(),
                p.habilitarTeclado(), p.qrCodeParaAcesso(), p.cadastroFacialObrigatorio(),
                e.cep(), e.logradouro(), e.numero(), e.complemento(), e.bairro(), e.cidade(), e.estado(),
                p.templates() == null ? null : p.templates().stream().map(t -> Base64.getEncoder().encodeToString(t)).toList(),
                p.idRegra(), p.quantidadeCreditos(),
                // o legado manda "hoje + DIAS_VALIDADE_CREDITO", calculado na hora do download
                p.diasValidadeCredito() == null ? null : instante(LocalDateTime.now().plusDays(p.diasValidadeCredito())),
                dia(p.dataInicioPeriodo()), dia(p.dataFimPeriodo()), p.tipoTurno(), instante(p.inicioTurno()),
                p.luxandIdentifier(), p.bloqueado(), p.enviaSmsAoPassarNaCatraca(), p.idLocal(),
                p.uuidLocal(), p.uniqueId(), p.idEmpresa(), p.idCargo(), p.idCentroCusto(), p.idDepartamento(),
                lista(p.horariosPermitidos(), AllowedTimeTO::de), lista(p.equipamentos(), PedestrianEquipamentTO::de),
                lista(p.mensagens(), PedestrianMessagesTO::de), lista(p.pedestreRegras(), PedestreRegraTO::de),
                lista(p.documentos(), DocumentoTo::de),
                p.qtdAcessoAntesSinc(), null, null, p.tipoQRCode(),
                instante(p.dataCadastroFotoNaHikivision()), null, instante(p.dataInicioPeriodoAgendamento()),
                instante(p.dataFimPeriodoAgendamento()), p.justificativa(), p.agendamentoLiberado());
    }

    private static <T, R> List<R> lista(List<T> origem, java.util.function.Function<T, R> converter) {
        return origem == null ? null : origem.stream().map(converter).toList();
    }

    public record ResponsavelResumoTO(Long id, String nome, String cpf) {
        static ResponsavelResumoTO de(PedestreSincronismo.Responsavel r) {
            return new ResponsavelResumoTO(r.id(), r.nome(), r.cpf());
        }
    }

    public record AllowedTimeTO(String inicio, String fim, String diasPermitidos) {
        static AllowedTimeTO de(PedestreSincronismo.HorarioPermitido h) {
            return new AllowedTimeTO(h.inicio(), h.fim(), h.diasPermitidos());
        }
    }

    public record PedestrianEquipamentTO(Long id, String idEquipamento, String validadeEquipamento,
                                         String nomeEquipamento) {
        static PedestrianEquipamentTO de(PedestreSincronismo.Equipamento e) {
            return new PedestrianEquipamentTO(e.id(), e.identificador(), dia(e.validade()), e.nome());
        }
    }

    public record PedestrianMessagesTO(Long id, String nome, String status, String mensagem, Long quantidade,
                                       String validade) {
        static PedestrianMessagesTO de(PedestreSincronismo.Mensagem m) {
            return new PedestrianMessagesTO(m.id(), m.nome(), m.status(), m.mensagem(), m.quantidade(),
                    dia(m.validade()));
        }
    }

    /** PedestreRegraTO montado pelo construtor de 8 campos do legado: tipo, escala e turno ficam null. */
    public record PedestreRegraTO(Long id, Long idRegra, String validade, Long qtdeDeCreditos,
                                  Long qtdeTotalDeCreditos, Long diasValidadeCredito, String dataInicioPeriodo,
                                  String dataFimPeriodo, String dataInicioEscala3_3, String tipo, String tipoEscala,
                                  String horarioInicioTurno, List<HorarioTO> horarios) {
        static PedestreRegraTO de(PedestreSincronismo.PedestreRegra r) {
            return new PedestreRegraTO(r.id(), r.idRegra(), dia(r.validade()), r.qtdeDeCreditos(),
                    r.qtdeTotalDeCreditos(), r.diasValidadeCredito(), dia(r.dataInicioPeriodo()),
                    dia(r.dataFimPeriodo()), null, null, null, null, lista(r.horarios(), HorarioTO::de));
        }
    }

    public record HorarioTO(Long id, String nome, String status, String diasSemana, String horarioInicio,
                            String horarioFim, Boolean removed, String dataRemovido, Long qtdeDeCreditos,
                            Long idPedestreRegra, String uniqueId) {
        static HorarioTO de(PedestreSincronismo.Horario h) {
            return new HorarioTO(h.id(), h.nome(), h.status(), h.diasSemana(), instante(h.inicio()),
                    instante(h.fim()), null, null, h.qtdeDeCreditos(), h.idPedestreRegra(), null);
        }
    }

    public record DocumentoTo(Long id, String nome, String arquivo, String validade) {
        static DocumentoTo de(PedestreSincronismo.Documento d) {
            return new DocumentoTo(d.id(), d.nome(), null, dia(d.validade()));
        }
    }
}
