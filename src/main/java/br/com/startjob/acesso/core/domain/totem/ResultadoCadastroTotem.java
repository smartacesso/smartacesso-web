package br.com.startjob.acesso.core.domain.totem;

import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import lombok.*;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Setter
@Getter
public class ResultadoCadastroTotem {

    private StatusResultadoTotem status;
    private String mensagem;
    private Long idPedestre;
    private Long idSolicitacao;
    private String cpf;
    private String nome;
    private Long idEmpresa;
    private String nomeEmpresa;
}
