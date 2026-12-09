package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/** TB_DOMINIO_RHID: domínios (parâmetro domain do login RHID) de uma configuração, como no legado. */
@ToString(exclude = "configuracao")
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_DOMINIO_RHID")
public class DominioRhidEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_DOMINIO_RHID", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CONFIG_RHID", nullable = false)
    private ConfiguracaoRhidEntity configuracao;

    @Column(name = "NOME_DOMINIO", nullable = false, length = 255)
    private String nomeDominio;
}
