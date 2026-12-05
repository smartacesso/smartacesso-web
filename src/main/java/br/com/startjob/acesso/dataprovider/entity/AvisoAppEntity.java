package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

@ToString(exclude = {"cliente", "imagem"})
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_AVISO_APP", indexes = {
        @Index(name = "IDX_AVISO_APP_CLIENTE_DATA", columnList = "ID_CLIENTE, DATA_PUBLICACAO")
})
public class AvisoAppEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_AVISO_APP", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE", nullable = false)
    private ClienteEntity cliente;

    @Column(name = "TITULO", nullable = false, length = 255)
    private String titulo;

    @Column(name = "DESCRICAO", length = 2000)
    private String descricao;

    @Column(name = "DATA_PUBLICACAO", nullable = false)
    private LocalDateTime dataPublicacao;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(name = "IMAGEM", length = Integer.MAX_VALUE) // longblob; ver 014-blobs-longblob
    private byte[] imagem;
}
