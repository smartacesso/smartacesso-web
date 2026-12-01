package br.com.startjob.acesso.core.domain.totem;

import lombok.*;

@ToString(exclude = "foto")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Setter
@Getter
public class CadastroTotemInput {

    private String cpf;
    private String nome;
    private Long idEmpresa;
    private String observacoes;
    private byte[] foto;
}
