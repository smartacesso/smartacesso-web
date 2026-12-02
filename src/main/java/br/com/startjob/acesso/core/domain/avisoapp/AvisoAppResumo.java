package br.com.startjob.acesso.core.domain.avisoapp;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvisoAppResumo {

    private Long id;
    private String titulo;
    private String descricao;
    private LocalDateTime dataPublicacao;
    private Boolean possuiImagem;
    private LocalDateTime dataCriacao;
    private LocalDateTime dataAlteracao;
}
