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
import jakarta.persistence.UniqueConstraint;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** TB_CONFIG_RHID_MAPA: vínculo (domínio, id externo) → id da pessoa no RHID, como o MapaIdRhidEntity do legado. */
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_CONFIG_RHID_MAPA", uniqueConstraints = @UniqueConstraint(name = "UK_CONFIG_RHID_MAPA",
        columnNames = {"ID_CONFIG_RHID", "NOME_DOMINIO", "ID_EXTERNO"}))
public class MapaIdRhidEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_MAPA_RHID", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CONFIG_RHID", nullable = false)
    private ConfiguracaoRhidEntity configuracao;

    @Column(name = "NOME_DOMINIO", nullable = false, length = 255)
    private String nomeDominio;

    @Column(name = "ID_EXTERNO", nullable = false, length = 50)
    private String idExterno;

    @Column(name = "ID_RHID", nullable = false)
    private Integer idRhid;
}
