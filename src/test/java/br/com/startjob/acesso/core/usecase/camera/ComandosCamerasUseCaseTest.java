package br.com.startjob.acesso.core.usecase.camera;

import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CamerasEstacaoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.relatorio.ContextoRelatorio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ComandosCamerasUseCaseTest {

    private final ContextoRelatorio contexto = mock(ContextoRelatorio.class);
    private final DesktopSyncGateway desktop = mock(DesktopSyncGateway.class);
    private final CamerasEstacaoGateway cameras = mock(CamerasEstacaoGateway.class);
    private final ComandosCamerasUseCase useCase = new ComandosCamerasUseCase(contexto, desktop, cameras);

    @BeforeEach
    void permissoes() {
        ContextoRelatorio.Contexto ctx = new ContextoRelatorio.Contexto(10L, Set.of());
        when(contexto.exigir(any())).thenReturn(ctx);
        when(cameras.listar(10L)).thenReturn(List.of(new CamerasEstacaoGateway.Camera("Portão", "DEV1", 5L)));
    }

    @Test
    void situacaoLeStatusDaPrincipal() {
        when(desktop.isClienteConectado(10L)).thenReturn(true);
        when(desktop.isPrincipalConectado(10L)).thenReturn(true);
        when(desktop.enviarComandoPrincipal(eq(10L), any())).thenReturn(ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.OK).hikivisionOnline(true).cameraCount(1).build());

        ComandosCamerasUseCase.Situacao s = useCase.situacao();

        assertThat(s.hikivisionOnline()).isTrue();
        assertThat(s.cameraCount()).isEqualTo(1);
        assertThat(s.cameras()).hasSize(1);
    }

    @Test
    void situacaoSemPrincipalNaoManda() {
        ComandosCamerasUseCase.Situacao s = useCase.situacao();
        assertThat(s.principalConectada()).isFalse();
        assertThat(s.hikivisionOnline()).isNull();
        verify(desktop, never()).enviarComandoPrincipal(any(), any());
    }

    @Test
    void sincronizarFacesMandaPeriodoNoFormatoDoLegadoEDispositivos() {
        when(desktop.enviarComandoPrincipal(eq(10L), any())).thenReturn(ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.OK).build());

        ComandosCamerasUseCase.Resposta r = useCase.geral("sincronizar-faces", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 9), List.of("DEV1"));

        assertThat(r.ok()).isTrue();
        ArgumentCaptor<ComandoDesktop> c = ArgumentCaptor.forClass(ComandoDesktop.class);
        verify(desktop).enviarComandoPrincipal(eq(10L), c.capture());
        assertThat(c.getValue().action()).isEqualTo(ComandoDesktop.SYNC_FACES);
        assertThat(c.getValue().dataInicio()).isEqualTo("01/12/2026 00:00");
        assertThat(c.getValue().dataFim()).isEqualTo("09/12/2026 23:59");
        assertThat(c.getValue().devicesToSync()).containsExactly("DEV1");
    }

    @Test
    void periodoInvertidoEComandoDesconhecidoSaoRecusados() {
        assertThatThrownBy(() -> useCase.geral("sincronizar-faces", LocalDate.of(2026, 12, 9),
                LocalDate.of(2026, 12, 1), null)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> useCase.geral("formatar", null, null, null)).isInstanceOf(BusinessException.class);
    }

    @Test
    void testarCameraUsaAEstacaoDonaEDevolveMensagemDoCore() {
        when(desktop.enviarComandoPrincipal(eq(10L), any())).thenReturn(ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.OK).detalhe("Câmera online").build());

        assertThat(useCase.daCamera("testar", "DEV1").mensagem()).isEqualTo("Câmera online");
        ArgumentCaptor<ComandoDesktop> c = ArgumentCaptor.forClass(ComandoDesktop.class);
        verify(desktop).enviarComandoPrincipal(eq(10L), c.capture());
        assertThat(c.getValue().action()).isEqualTo(ComandoDesktop.TEST_CAMERA);
        assertThat(c.getValue().deviceId()).isEqualTo("DEV1");
        assertThat(c.getValue().usuarioId()).isEqualTo(5L);
    }

    @Test
    void cameraForaDoInventarioERespostasDeFalha() {
        assertThatThrownBy(() -> useCase.daCamera("liberar", "OUTRA")).isInstanceOf(BusinessException.class);
        assertThat(ComandosCamerasUseCase.resposta(ResultadoComandoDesktop.falha("timeout"), "x").mensagem())
                .contains("não respondeu");
        assertThat(ComandosCamerasUseCase.resposta(ResultadoComandoDesktop.falha("principal_offline"), "x").ok())
                .isFalse();
        when(desktop.liberarHikivision(10L, "DEV1")).thenReturn(true);
        assertThat(useCase.daCamera("liberar", "DEV1").ok()).isTrue();
    }
}
