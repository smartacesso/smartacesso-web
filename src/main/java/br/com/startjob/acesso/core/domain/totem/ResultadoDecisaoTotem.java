package br.com.startjob.acesso.core.domain.totem;

import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import lombok.*;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Setter
@Getter
public class ResultadoDecisaoTotem {

    private StatusDecisaoTotem status;
    private String mensagem;
    private Long idSolicitacao;
    private Long idPedestre;
    private String nomeVisitante;
    private String cpfVisitante;
    private Long idEmpresa;
    private String nomeEmpresa;
}
