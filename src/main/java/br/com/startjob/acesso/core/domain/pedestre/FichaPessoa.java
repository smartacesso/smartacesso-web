package br.com.startjob.acesso.core.domain.pedestre;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Ficha da pessoa em leitura: cadastro, regra que vale hoje, presença e frequência.
 *
 * <p>{@code acessos} é nulo para quem não tem permissão de relatório do tipo da pessoa.
 *
 * @param avisos o que pode fazer a catraca negar ou merece conferir (regra vencida, sem crédito...)
 */
public record FichaPessoa(
        Long id,
        String nome,
        TipoPedestre tipo,
        Status status,
        String matricula,
        String cartao,
        String empresa,
        String departamento,
        String centroCusto,
        String cargo,
        String empresaVisitada,
        byte[] foto,
        boolean sempreLiberado,
        int biometrias,
        boolean acessoApp,
        LocalDateTime cadastradoEm,
        LocalDateTime alteradoEm,
        RegraAtual regra,
        List<String> avisos,
        Acessos acessos
) {

    /** Regra ativa da pessoa, com o que foi gravado nela (validade, créditos, período). */
    public record RegraAtual(
            String nome,
            String tipo,
            LocalDate validade,
            Long creditos,
            Long creditosTotais,
            LocalDate inicioPeriodo,
            LocalDate fimPeriodo
    ) {
    }

    /**
     * @param dentroDesde entrada que ainda vale (mesma regra de presença da portaria), ou nulo
     * @param diasComAcesso dias com ao menos uma passagem liberada nos {@code dias} últimos dias
     * @param porDia um ponto por dia, do mais antigo para hoje
     */
    public record Acessos(
            int dias,
            LocalDateTime dentroDesde,
            LocalDateTime ultimaPassagem,
            long diasComAcesso,
            long liberados,
            long negados,
            List<Contagem> porDia,
            List<Contagem> motivosNegacao,
            List<LinhaAcesso> ultimos
    ) {
    }
}
