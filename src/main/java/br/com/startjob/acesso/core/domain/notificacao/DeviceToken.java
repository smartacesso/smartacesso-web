package br.com.startjob.acesso.core.domain.notificacao;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@ToString(exclude = {"pedestre"})
@EqualsAndHashCode(callSuper = true, exclude = {"pedestre"})
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Setter
@Getter
public class DeviceToken extends BaseDomain {

    private Long id;
    private Pedestre pedestre;
    private String fcmToken;
    private String platform;
    private LocalDateTime atualizadoEm;

    @Builder.Default
    private Boolean ativo = Boolean.TRUE;

    private String appVersion;
}
