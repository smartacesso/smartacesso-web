package br.com.startjob.acesso.core.domain.sincronismo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * O que desce para a estação no sincronismo (/access/requestAll*), nos campos dos TOs do legado
 * (UserTO, LocalTo, EmpresaTO, RegraTO, HorarioTO e as entidades de parâmetro e plano).
 */
public final class DadosSincronismo {

    private DadosSincronismo() {
    }

    public record Usuario(Long id, String email, String login, String status, LocalDateTime dataCriacao, String nome,
                          Boolean removido, LocalDateTime dataRemovido, String perfil, Boolean cadastroSimples) {
    }

    public record Local(Long id, String nome, Long clienteId, String uuid, List<String> cameras, Boolean removido,
                        LocalDateTime dataRemovido) {
    }

    /** Cargo, centro de custo ou departamento da empresa. */
    public record ItemEmpresa(Long id, String nome, String status, Boolean removido, LocalDateTime dataRemovido) {
    }

    public record Empresa(Long id, String nome, String cnpj, String email, String telefone, String celular,
                          String status, Boolean removido, LocalDateTime dataRemovido, Boolean autoAtendimentoLiberado,
                          List<ItemEmpresa> cargos, List<ItemEmpresa> centros, List<ItemEmpresa> departamentos) {
    }

    public record Horario(Long id, String nome, String status, String diasSemana, LocalDateTime inicio,
                          LocalDateTime fim, Boolean removido, LocalDateTime dataRemovido, Long qtdeDeCreditos,
                          Long idPedestreRegra, String uniqueId) {
    }

    public record Regra(Long id, String nome, LocalDate validade, Long idEmpresa, String tipo, String tipoPedestre,
                        String descricao, LocalDate dataInicioPeriodo, LocalDate dataFimPeriodo, String tipoEscala,
                        LocalDateTime horarioInicioTurno, Long qtdeDeCreditos, Long diasValidadeCredito,
                        Integer idTemplate, Integer idPlano, String uniqueId, String status, Boolean removido,
                        LocalDateTime dataRemovido, List<Horario> horarios) {
    }

    public record Parametro(Long id, String nome, String valor, LocalDateTime dataAlteracao,
                            LocalDateTime dataCriacao, Boolean removido, LocalDateTime dataRemovido, Integer versao) {
    }

    public record Plano(Long id, String nome, String status, LocalDateTime inicio, LocalDateTime fim,
                        String periodicidadeCobranca, Long diaVencimento, Double valor, LocalDateTime dataAlteracao,
                        LocalDateTime dataCriacao, Boolean removido, LocalDateTime dataRemovido, Integer versao) {
    }

    public record PerfilPermissoes(String perfilAcesso, List<String> permissoes) {
    }
}
