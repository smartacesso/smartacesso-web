package br.com.startjob.acesso.core.domain.pedestre;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Pedestre ou visitante criado ou editado na portaria e enviado em /access/uploadVisitantes
 * (UploadVisitantesData do Core). Os campos vêm como a estação manda: texto vazio quer dizer "sem valor".
 * Login e senha do app não vêm daqui: a estação não os tem (a web não os desce) e o envio do legado
 * apagava o acesso ao app a cada edição na portaria.
 *
 * @param idTemp        id provisório da estação (idTemp ou idDesktop), relógio dela em ms
 * @param responsaveis  null quando a estação não mandou a lista (não mexe); vazia apaga os vínculos
 * @param equipamentos  null quando a estação não mandou a lista (não mexe)
 */
public record CadastroDaEstacao(
        Long id,
        Long idCliente,
        Long idTemp,
        String uniqueId,
        String nome,
        LocalDateTime dataNascimento,
        String email,
        String cpf,
        String genero,
        String rg,
        String telefone,
        String celular,
        String observacoes,
        Long idLocal,
        String uuidLocal,
        String tipo,
        Long idEmpresaVisitada,
        String empresaVisitada,
        Long idEmpresa,
        Long idDepartamento,
        Long idCentroCusto,
        Long idCargo,
        Long idUsuario,
        byte[] foto,
        String status,
        String matricula,
        String numeroCartao,
        boolean sempreLiberado,
        boolean acessoLivre,
        boolean habilitarTeclado,
        boolean enviaSmsAoPassarNaCatraca,
        String justificativa,
        Boolean agendamentoLiberado,
        String luxandIdentifier,
        Integer qtdeAcessosAntesSinc,
        Endereco endereco,
        String tipoQRCode,
        String qrCodeParaAcesso,
        LocalDateTime dataCadastroFotoNaHikivision,
        LocalDateTime dataInicioPeriodoAgendamento,
        LocalDateTime dataFimPeriodoAgendamento,
        LocalDateTime sincronizadoAteWeb,
        Long idRegra,
        Long qtdeCreditos,
        boolean reporAcessoVisitante,
        List<Regra> regras,
        List<Documento> documentos,
        List<Mensagem> mensagens,
        List<Responsavel> responsaveis,
        List<Equipamento> equipamentos,
        List<Acesso> acessos,
        List<Biometria> biometrias
) {

    public record Endereco(String cep, String logradouro, String numero, String complemento, String bairro,
                           String cidade, String estado) {
        public boolean vazio() {
            return branco(cep) && branco(logradouro) && branco(numero) && branco(complemento) && branco(bairro)
                    && branco(cidade) && branco(estado);
        }
    }

    /**
     * Vínculo de regra. Com {@code loteConsumo} e {@code consumos} (Core novo) a web desconta só o que ainda
     * não aplicou; sem eles grava o saldo absoluto {@code qtdeCreditos}.
     */
    public record Regra(boolean removido, Long idPedestreRegra, Long idRegra, LocalDateTime validade,
                        Long qtdeCreditos, Long qtdeTotalCreditos, Long diasValidadeCredito,
                        LocalDateTime dataInicioPeriodo, LocalDateTime dataFimPeriodo, String loteConsumo,
                        Long consumos) {
    }

    public record Documento(boolean removido, Long idDocumento, String nome, LocalDateTime validade, byte[] arquivo) {
    }

    public record Mensagem(boolean removido, Long idMensagem, String nome, String status, String mensagem,
                           Long quantidade, LocalDateTime validade) {
    }

    public record Responsavel(Long id, String uniqueId) {
    }

    public record Equipamento(boolean removido, String identificador, String nome, LocalDateTime validade) {
    }

    public record Acesso(LocalDateTime data, String status, String local, String razao, String sentido,
                         String equipamento) {
    }

    public record Biometria(String dedo, byte[] template, byte[] sample) {
    }

    public boolean temLoteDeConsumo() {
        return regras != null && regras.stream().anyMatch(r -> !branco(r.loteConsumo()));
    }

    static boolean branco(String s) {
        return s == null || s.trim().isEmpty();
    }
}
