package br.com.startjob.acesso.core.usecase.email;

import br.com.startjob.acesso.core.domain.correspondencia.Correspondencia;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CorrespondenciaGateway;
import br.com.startjob.acesso.core.gateway.EmailGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class NotificacaoEmailUseCaseTest {

    private final EmailGateway email = mock(EmailGateway.class);
    private final CorrespondenciaGateway correspondencias = mock(CorrespondenciaGateway.class);
    private final PedestreGateway pedestres = mock(PedestreGateway.class);
    private final NotificacaoEmailUseCase useCase = new NotificacaoEmailUseCase(email, correspondencias, pedestres);

    @Test
    void semServidorOsAvisosSaoIgnorados() {
        when(email.configurado()).thenReturn(false);
        useCase.correspondenciaRecebida(1L);
        useCase.loginAppAprovado(2L, "a@b.com", "ana");
        verify(email, never()).enviarHtml(anyString(), anyString(), anyString());
        verifyNoInteractions(correspondencias, pedestres);
    }

    @Test
    void chegadaDeCorrespondenciaVaiParaODestinatarioComNomeEscapado() {
        when(email.configurado()).thenReturn(true);
        Correspondencia c = new Correspondencia();
        c.setId(5L);
        c.setTipo("PACOTE");
        c.setDataRecebimento(LocalDateTime.of(2026, 12, 9, 10, 30));
        c.setDestinatario(Pedestre.builder().id(7L).build());
        when(correspondencias.findById(5L)).thenReturn(Optional.of(c));
        when(pedestres.findById(7L)).thenReturn(Optional.of(
                Pedestre.builder().id(7L).nome("Ana <script>").email(" ana@exemplo.com ").build()));

        useCase.correspondenciaRecebida(5L);

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(email, timeout(2000)).enviarHtml(eq("ana@exemplo.com"), eq("Nova correspondência na portaria"),
                html.capture());
        assertThat(html.getValue()).contains("Ana &lt;script&gt;", "PACOTE", "09/12/2026 10:30")
                .doesNotContain("<script>");
    }

    @Test
    void destinatarioSemEmailNaoRecebe() {
        when(email.configurado()).thenReturn(true);
        Correspondencia c = new Correspondencia();
        c.setId(5L);
        c.setDestinatario(Pedestre.builder().id(7L).build());
        when(correspondencias.findById(5L)).thenReturn(Optional.of(c));
        when(pedestres.findById(7L)).thenReturn(Optional.of(Pedestre.builder().id(7L).email("sem-arroba").build()));

        useCase.correspondenciaRetirada(5L);

        verify(pedestres, timeout(2000)).findById(7L);
        verify(email, never()).enviarHtml(anyString(), anyString(), anyString());
    }

    @Test
    void linkFacialExigeEmailValidoEServidor() {
        assertThatThrownBy(() -> useCase.enviarLinkFacial("x", "Ana", "Cond", "https://l", 7))
                .isInstanceOf(BusinessException.class).hasMessageContaining("e-mail válido");
        when(email.configurado()).thenReturn(false);
        assertThatThrownBy(() -> useCase.enviarLinkFacial("ana@exemplo.com", "Ana", "Cond", "https://l", 7))
                .isInstanceOf(BusinessException.class).hasMessageContaining("não está configurado");

        when(email.configurado()).thenReturn(true);
        String para = useCase.enviarLinkFacial("ana@exemplo.com", "Ana", "Cond", "https://painel/x?a=1&b=2", 1);

        assertThat(para).isEqualTo("a***@exemplo.com");
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(email).enviarHtml(eq("ana@exemplo.com"), eq("Cadastro facial - Cond"), html.capture());
        assertThat(html.getValue()).contains("https://painel/x?a=1&amp;b=2", "1 dia");
    }

    @Test
    void falhaNoSmtpNaoEscapaDoAviso() {
        when(email.configurado()).thenReturn(true);
        when(pedestres.findById(3L)).thenReturn(Optional.empty());
        org.mockito.Mockito.doThrow(new BusinessException("fora")).when(email)
                .enviarHtml(anyString(), anyString(), any());
        useCase.loginAppAprovado(3L, "ze@exemplo.com", "ze");
        verify(email, timeout(2000)).enviarHtml(eq("ze@exemplo.com"), anyString(), anyString());
    }
}
