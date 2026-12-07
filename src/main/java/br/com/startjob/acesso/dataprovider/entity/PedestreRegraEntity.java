package br.com.startjob.acesso.dataprovider.entity;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "RE_PEDESTRE_REGRA")
public class PedestreRegraEntity extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_PEDESTRE_REGRA", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_REGRA")
    private RegraEntity regra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE")
    private PedestreEntity pedestre;

    // datetime no legado (java.util.Date + TIMESTAMP)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "VALIDADE", secondPrecision = 6)
    private LocalDate validade;

    @Column(name = "QTDE_CREDITOS")
    private Long qtdeDeCreditos;

    @Column(name = "QTDE_TOTAL_CREDITOS")
    private Long qtdeTotalDeCreditos;

    @Column(name = "DIAS_VALIDADE_CREDITO")
    private Long diasValidadeCredito;

    @Column(name = "BLOQUEADO")
    private Boolean bloqueado;

    // datetime no legado (java.util.Date + TIMESTAMP)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "DATA_INICIO_PERIODO", secondPrecision = 6)
    private LocalDate dataInicioPeriodo;

    // datetime no legado (java.util.Date + TIMESTAMP)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "DATA_FIM_PERIODO", secondPrecision = 6)
    private LocalDate dataFimPeriodo;

    // datetime no legado (java.util.Date + TIMESTAMP)
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "DATA_INICIO_ESCALA_3_3", secondPrecision = 6)
    private LocalDate dataInicioEscala3_3;

    /** Último lote de consumo de crédito aplicado (UUID que a estação manda no upload). 023-pedestre-regra-lote. */
    @Column(name = "ULTIMO_LOTE_CONSUMO")
    private String ultimoLoteConsumo;

    @Column(name = "QTDE_LOTE_CONSUMO")
    private Long qtdeLoteConsumo;

    @BatchSize(size = 50)
    @SQLRestriction("removido = 0 or removido is null")
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE_REGRA")
    private List<HorarioEntity> horarios = new ArrayList<>();
}
