package br.com.startjob.acesso.core.domain.totem;

import lombok.*;

@NoArgsConstructor
@AllArgsConstructor
@Builder
@Setter
@Getter
public class VerificacaoCpfTotem {

    private boolean existe;
    private boolean visitante;
    private Long idPedestre;
    private String nome;
    private Long idEmpresa;
    private String empresaVisitada;
}
