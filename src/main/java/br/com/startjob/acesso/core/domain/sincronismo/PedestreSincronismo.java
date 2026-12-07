package br.com.startjob.acesso.core.domain.sincronismo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Pedestre como a estação baixa em /access/request (PedestrianAccessTO do legado). Os campos de regra
 * soltos (idRegra, quantidadeCreditos...) vêm do primeiro vínculo de regra válido, como a primeira linha
 * da consulta do legado.
 */
public record PedestreSincronismo(
        Long id,
        Long idTemp,
        Long idUsuario,
        String nome,
        String cartao,
        String status,
        LocalDateTime dataNascimento,
        LocalDateTime dataCriacao,
        String tipo,
        String email,
        String cpf,
        String genero,
        String rg,
        String telefone,
        String celular,
        String observacoes,
        String matricula,
        boolean removido,
        boolean sempreLiberado,
        boolean acessoLivre,
        boolean habilitarTeclado,
        String qrCodeParaAcesso,
        boolean cadastroFacialObrigatorio,
        Endereco endereco,
        List<byte[]> templates,
        Long idRegra,
        Long quantidadeCreditos,
        Long diasValidadeCredito,
        LocalDateTime dataInicioPeriodo,
        LocalDateTime dataFimPeriodo,
        String tipoTurno,
        LocalDateTime inicioTurno,
        String luxandIdentifier,
        boolean bloqueado,
        boolean enviaSmsAoPassarNaCatraca,
        Long idLocal,
        String uuidLocal,
        String uniqueId,
        Long idEmpresa,
        Long idCargo,
        Long idCentroCusto,
        Long idDepartamento,
        List<HorarioPermitido> horariosPermitidos,
        List<Equipamento> equipamentos,
        List<Mensagem> mensagens,
        List<PedestreRegra> pedestreRegras,
        List<Documento> documentos,
        Integer qtdAcessoAntesSinc,
        String tipoQRCode,
        LocalDateTime dataCadastroFotoNaHikivision,
        LocalDateTime dataInicioPeriodoAgendamento,
        LocalDateTime dataFimPeriodoAgendamento,
        String justificativa,
        boolean agendamentoLiberado,
        List<Responsavel> responsaveis
) {

    public record Endereco(String cep, String logradouro, String numero, String complemento, String bairro,
                           String cidade, String estado) {
    }

    /** Horário da regra, já em "HH:mm" como o DATE_FORMAT do legado. */
    public record HorarioPermitido(String inicio, String fim, String diasPermitidos) {
    }

    public record Equipamento(Long id, String identificador, LocalDateTime validade, String nome) {
    }

    public record Mensagem(Long id, String nome, String status, String mensagem, Long quantidade,
                           LocalDateTime validade) {
    }

    public record PedestreRegra(Long id, Long idRegra, LocalDateTime validade, Long qtdeDeCreditos,
                                Long qtdeTotalDeCreditos, Long diasValidadeCredito, LocalDateTime dataInicioPeriodo,
                                LocalDateTime dataFimPeriodo, List<Horario> horarios) {
    }

    public record Horario(Long id, String nome, String status, String diasSemana, LocalDateTime inicio,
                          LocalDateTime fim, Long qtdeDeCreditos, Long idPedestreRegra) {
    }

    public record Documento(Long id, String nome, LocalDateTime validade) {
    }

    public record Responsavel(Long id, String nome, String cpf) {
    }
}
