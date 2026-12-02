package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.TableGenerator;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

@ToString(exclude = {"pedestre"})
@EqualsAndHashCode(callSuper = false, onlyExplicitlyIncluded = true)
@NoArgsConstructor
@AllArgsConstructor
@Setter
@Getter
@Entity
@Table(name = "TB_DEVICE_TOKEN", indexes = {
        @Index(name = "UK_DEVICE_TOKEN_FCM", columnList = "FCM_TOKEN", unique = true),
        @Index(name = "IDX_DEVICE_TOKEN_PEDESTRE", columnList = "ID_PEDESTRE")
})
public class DeviceTokenEntity extends BaseEntity {

    @Id
    @EqualsAndHashCode.Include
    @GeneratedValue(strategy = GenerationType.TABLE, generator = "device_token_gen")
    @TableGenerator(
            name = "device_token_gen",
            table = "TB_ID_GENERATOR",
            pkColumnName = "GEN_NAME",
            valueColumnName = "GEN_VALUE",
            pkColumnValue = "TB_DEVICE_TOKEN",
            allocationSize = 50
    )
    @Column(name = "ID_DEVICE_TOKEN", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ID_PEDESTRE", nullable = false)
    private PedestreEntity pedestre;

    @Column(name = "FCM_TOKEN", nullable = false, length = 512, unique = true)
    private String fcmToken;

    @Column(name = "PLATFORM", nullable = false, length = 20)
    private String platform;

    @Column(name = "ATUALIZADO_EM", nullable = false)
    private LocalDateTime atualizadoEm = LocalDateTime.now();

    @Column(name = "ATIVO", nullable = false)
    private Boolean ativo = Boolean.TRUE;

    @Column(name = "APP_VERSION", length = 50)
    private String appVersion;
}
