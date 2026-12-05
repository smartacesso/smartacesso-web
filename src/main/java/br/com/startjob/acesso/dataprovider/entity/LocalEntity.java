package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

import java.util.ArrayList;
import java.util.List;

/**
 * Local da portaria (bloco, torre, garagem...), como o LocalEntity do legado. O UUID é a identidade
 * que as estações usam no sincronismo; a pessoa aponta para ele em TB_PEDESTRE.UUID_LOCAL. As câmeras
 * Hikvision do local ficam em tb_hikivision_devices_name (nome exato da tabela no legado).
 */
@ToString(exclude = "cliente")
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_LOCAL")
public class LocalEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_LOCAL", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @Column(name = "NOME", length = 255)
    private String nome;

    @Column(name = "UUID", length = 36, unique = true)
    private String uuid;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "tb_hikivision_devices_name", joinColumns = @JoinColumn(name = "ID_LOCAL"))
    @Column(name = "DEVICE_NAME", nullable = false)
    private List<String> hikivisionDeviceNames = new ArrayList<>();
}
