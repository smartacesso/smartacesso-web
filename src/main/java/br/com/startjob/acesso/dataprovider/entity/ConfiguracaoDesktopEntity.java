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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Configuração que a estação baixa ao entrar (requestStationConfig), como o
 * ConfiguracoesDesktopEntity do legado. DEVICES e PREFERENCES são o backup que a estação sobe; esta
 * tela não mexe neles. A senha ISAPI nunca volta para a tela.
 */
@ToString(exclude = {"cliente", "backupDevices", "backupPreferences", "hikivisionPassword"})
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_CONFIGURACAO_DESKTOP")
public class ConfiguracaoDesktopEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ID_CONFIGURACAO_DESKTOP", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_CLIENTE")
    private ClienteEntity cliente;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "DEVICES")
    private String backupDevices;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "PREFERENCES")
    private String backupPreferences;

    /** "auto", "true" (controla as catracas) ou "false" (só cadastro e consulta). */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "PRINCIPAL_MODE")
    private String principalMode;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "TOPDATA_URL")
    private String topdataUrl;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "HIKIVISION_BASE_URL")
    private String hikivisionBaseUrl;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "HIKIVISION_USERNAME")
    private String hikivisionUsername;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "HIKIVISION_PASSWORD")
    private String hikivisionPassword;
}
