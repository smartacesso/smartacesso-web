package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Colunas comuns, com os mesmos tipos do legado (BaseEntity do ControleAcesso-ejb), porque os dois
 * sistemas gravam no mesmo MySQL durante a migração.
 *
 * <p>UNIQUE_ID não fica aqui: o legado só tem essa coluna em TB_PEDESTRE, TB_REGRA e TB_HORARIO.
 * Essas entidades estendem {@link BaseEntityComUniqueId}.
 */
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Setter
@Getter
@MappedSuperclass
public class BaseEntity implements Serializable {

    @UpdateTimestamp
    @Column(name = "DATA_ALTERACAO", nullable = false)
    private LocalDateTime dataAlteracao;

    @CreationTimestamp
    @Column(name = "DATA_CRIACAO", nullable = false)
    private LocalDateTime dataCriacao;

    @Version
    @Column(name = "VERSAO", columnDefinition = "integer DEFAULT 0", nullable = false)
    private Integer versao;

    // bit(1) no legado. Não usar conversor 'T'/'F': o legado lê esta coluna como booleano.
    @Column(name = "REMOVIDO")
    private Boolean removido;

    @Column(name = "DATA_REMOVIDO")
    private LocalDateTime dataRemovido;

    @PrePersist
    public void prePersist() {
        if (this.removido == null) {
            this.removido = false;
        }
    }

    public boolean isAtivoLogicamente() {
        return removido == null || !removido;
    }
}
