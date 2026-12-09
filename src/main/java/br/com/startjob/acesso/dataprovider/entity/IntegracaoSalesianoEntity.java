package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** TB_INTEGRACAO_SALESIANO: data da última importação do TOTVS Educacional (linha 1, como no legado). */
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_INTEGRACAO_SALESIANO")
public class IntegracaoSalesianoEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_IMPORTACAO_SALESIANO", nullable = false)
    private Long id;

    @Column(name = "DATA_ULT_IMPORTACAO")
    private LocalDateTime ultimaImportacao;
}
