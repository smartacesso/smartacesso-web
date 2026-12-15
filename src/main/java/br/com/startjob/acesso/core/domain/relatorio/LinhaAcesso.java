package br.com.startjob.acesso.core.domain.relatorio;

import br.com.startjob.acesso.core.enumeration.TipoPedestre;

import java.time.LocalDateTime;

public record LinhaAcesso(
        Long id,
        LocalDateTime data,
        Long idPedestre,
        String nome,
        TipoPedestre tipoPedestre,
        String matricula,
        String empresa,
        String equipamento,
        String local,
        String sentido,
        String tipo,
        String razao,
        String cartao
) {
    public LinhaAcesso comEquipamento(String outro) {
        return new LinhaAcesso(id, data, idPedestre, nome, tipoPedestre, matricula, empresa, outro, local, sentido,
                tipo, razao, cartao);
    }
}
