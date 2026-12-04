package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoJustificativaEmMassa;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.SalvarJustificativaEmMassaInput;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalvarJustificativaEmMassaUseCaseTest {

    @Mock
    private AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    @Mock
    private UsuarioGateway usuarioGateway;
    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;
    @Mock
    private DesktopSyncGateway desktopSyncGateway;

    @InjectMocks
    private SalvarJustificativaEmMassaUseCase useCase;

    private Usuario admin;

    @BeforeEach
    void setUp() {
        Cliente cliente = Cliente.builder().id(10L).nome("Cliente A").build();
        admin = Usuario.builder().id(1L).nome("Admin").perfil(PerfilAcesso.ADMINISTRADOR).cliente(cliente).build();
    }

    @Test
    @DisplayName("Deve liberar imediatamente quando dentro do período e truncar justificativa em 30 caracteres")
    void deveLiberarImediatamenteDentroDoPeriodoETruncarJustificativa() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));
        when(alteracaoEmMassaGateway.findIdsPedestresElegiveis(10L, List.of(1L, 2L)))
                .thenReturn(List.of(1L, 2L));

        LocalDateTime agora = LocalDateTime.of(2026, 12, 4, 14, 0, 0);
        LocalDateTime inicio = LocalDateTime.of(2026, 12, 4, 13, 0, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 4, 18, 0, 0);
        String justificativaLonga = "Justificativa muito longa com mais de trinta caracteres para teste";
        String esperada30 = justificativaLonga.substring(0, 30);
        String obsEsperada = "Agendamento liberado | inicio : 04/12/2026 13:00:00, fim : 04/12/2026 18:00:00 | JUSTIFICATIVA: " + esperada30;

        when(alteracaoEmMassaGateway.aplicarAgendamentoJustificativaEmMassa(
                10L, List.of(1L, 2L), inicio, fim, esperada30, obsEsperada, true, agora
        )).thenReturn(2);

        SalvarJustificativaEmMassaInput input = SalvarJustificativaEmMassaInput.builder()
                .idsPedestres(List.of(1L, 2L))
                .dataInicio(inicio)
                .dataFim(fim)
                .justificativa(justificativaLonga)
                .build();

        ResultadoJustificativaEmMassa resultado = useCase.execute(input, agora);

        assertEquals(2, resultado.totalAtualizados());
        assertTrue(resultado.liberadoImediatamente());
        verify(desktopSyncGateway).notificarSyncImediato(10L);
    }

    @Test
    @DisplayName("Deve liberar imediatamente quando dataInicio e dataFim estão no mesmo minuto (regra legada)")
    void deveLiberarImediatamenteQuandoMesmoMinuto() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));
        when(alteracaoEmMassaGateway.findIdsPedestresElegiveis(10L, List.of(5L)))
                .thenReturn(List.of(5L));

        LocalDateTime agora = LocalDateTime.of(2026, 12, 4, 10, 0, 0);
        LocalDateTime inicio = LocalDateTime.of(2026, 12, 5, 14, 30, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 5, 14, 30, 45);

        when(alteracaoEmMassaGateway.aplicarAgendamentoJustificativaEmMassa(
                eq(10L), eq(List.of(5L)), eq(inicio), eq(fim), eq("Evento"), anyString(), eq(true), eq(agora)
        )).thenReturn(1);

        ResultadoJustificativaEmMassa resultado = useCase.execute(
                SalvarJustificativaEmMassaInput.builder()
                        .idsPedestres(List.of(5L))
                        .dataInicio(inicio)
                        .dataFim(fim)
                        .justificativa("Evento")
                        .build(),
                agora
        );

        assertTrue(resultado.liberadoImediatamente());
        assertEquals(1, resultado.totalAtualizados());
    }

    @Test
    @DisplayName("Não deve liberar imediatamente quando período for futuro com início e fim em minutos diferentes")
    void naoDeveLiberarImediatamenteQuandoFuturo() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));
        when(alteracaoEmMassaGateway.findIdsPedestresElegiveis(10L, List.of(5L)))
                .thenReturn(List.of(5L));

        LocalDateTime agora = LocalDateTime.of(2026, 12, 4, 10, 0, 0);
        LocalDateTime inicio = LocalDateTime.of(2026, 12, 5, 8, 0, 0);
        LocalDateTime fim = LocalDateTime.of(2026, 12, 5, 18, 0, 0);

        when(alteracaoEmMassaGateway.aplicarAgendamentoJustificativaEmMassa(
                eq(10L), eq(List.of(5L)), eq(inicio), eq(fim), isNull(), anyString(), eq(false), eq(agora)
        )).thenReturn(1);

        ResultadoJustificativaEmMassa resultado = useCase.execute(
                SalvarJustificativaEmMassaInput.builder()
                        .idsPedestres(List.of(5L))
                        .dataInicio(inicio)
                        .dataFim(fim)
                        .build(),
                agora
        );

        assertFalse(resultado.liberadoImediatamente());
        verify(desktopSyncGateway).notificarSyncImediato(10L);
    }

    @Test
    @DisplayName("Deve rejeitar quando dataInicio for posterior a dataFim")
    void deveRejeitarDatasInvertidas() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));

        SalvarJustificativaEmMassaInput input = SalvarJustificativaEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .dataInicio(LocalDateTime.of(2026, 12, 6, 10, 0))
                .dataFim(LocalDateTime.of(2026, 12, 5, 10, 0))
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertTrue(ex.getMessage().contains("antes da data de fim"));
        verifyNoInteractions(alteracaoEmMassaGateway, desktopSyncGateway);
    }
}
