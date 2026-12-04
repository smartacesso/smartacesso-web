package br.com.startjob.acesso.core.usecase.alteracaoemmassa;

import br.com.startjob.acesso.core.domain.alteracaoemmassa.AlterarDadosEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.RegraAlteracaoEmMassaInput;
import br.com.startjob.acesso.core.domain.alteracaoemmassa.ResultadoAlteracaoEmMassa;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Cargo;
import br.com.startjob.acesso.core.domain.empresa.CentroCusto;
import br.com.startjob.acesso.core.domain.empresa.Departamento;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlteracaoEmMassaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AlterarDadosEmMassaUseCaseTest {

    @Mock
    private AlteracaoEmMassaGateway alteracaoEmMassaGateway;
    @Mock
    private EmpresaGateway empresaGateway;
    @Mock
    private RegraGateway regraGateway;
    @Mock
    private UsuarioGateway usuarioGateway;
    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;
    @Mock
    private DesktopSyncGateway desktopSyncGateway;

    @InjectMocks
    private AlterarDadosEmMassaUseCase useCase;

    private Cliente cliente;
    private Usuario admin;

    @BeforeEach
    void setUp() {
        cliente = Cliente.builder().id(10L).nome("Cliente A").build();
        admin = Usuario.builder().id(1L).nome("Admin").perfil(PerfilAcesso.ADMINISTRADOR).cliente(cliente).build();
    }

    @Test
    @DisplayName("Deve alterar organização, sempreLiberado e regra de crédito em massa e notificar desktop")
    void deveAlterarDadosCompletosEmMassa() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo(),
                WebPermissao.PEDESTRE_EXCLUIR.getCodigo()
        ));

        Empresa empresa = Empresa.builder()
                .id(100L)
                .cliente(cliente)
                .departamentos(List.of(Departamento.builder().id(200L).nome("TI").build()))
                .centros(List.of(CentroCusto.builder().id(300L).nome("CC-01").build()))
                .cargos(List.of(Cargo.builder().id(400L).nome("Dev").build()))
                .build();
        when(empresaGateway.findById(100L)).thenReturn(Optional.of(empresa));

        Regra regra = Regra.builder()
                .id(500L)
                .cliente(cliente)
                .status(Status.ATIVO)
                .tipo(TipoRegra.ACESSO_CREDITO)
                .tipoPedestre(TipoPedestre.PEDESTRE)
                .qtdeDeCreditos(5L)
                .diasValidadeCredito(30L)
                .build();
        when(regraGateway.findById(500L)).thenReturn(Optional.of(regra));

        when(alteracaoEmMassaGateway.findIdsPedestresElegiveis(10L, List.of(1L, 2L)))
                .thenReturn(List.of(1L, 2L));
        when(alteracaoEmMassaGateway.aplicarAlteracaoEmMassa(
                eq(10L), eq(List.of(1L, 2L)), eq(100L), eq(200L), eq(300L), eq(400L),
                eq(true), any(RegraAlteracaoEmMassaInput.class), any()
        )).thenReturn(2);

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L, 2L, 2L))
                .idEmpresa(100L)
                .idDepartamento(200L)
                .idCentroCusto(300L)
                .idCargo(400L)
                .sempreLiberado(true)
                .regra(RegraAlteracaoEmMassaInput.builder()
                        .idRegra(500L)
                        .validade(LocalDate.of(2027, 1, 10))
                        .qtdeDeCreditos(12L)
                        .build())
                .build();

        ResultadoAlteracaoEmMassa resultado = useCase.execute(input);

        assertEquals(2, resultado.totalAtualizados());
        assertTrue(resultado.organizacaoAtualizada());
        assertTrue(resultado.sempreLiberadoAtualizado());
        assertTrue(resultado.regraAtualizada());

        ArgumentCaptor<RegraAlteracaoEmMassaInput> regraCaptor = ArgumentCaptor.forClass(RegraAlteracaoEmMassaInput.class);
        verify(alteracaoEmMassaGateway).aplicarAlteracaoEmMassa(
                eq(10L), eq(List.of(1L, 2L)), eq(100L), eq(200L), eq(300L), eq(400L),
                eq(true), regraCaptor.capture(), any()
        );
        assertEquals(12L, regraCaptor.getValue().getQtdeDeCreditos());
        assertEquals(12L, regraCaptor.getValue().getQtdeTotalDeCreditos());
        assertEquals(30L, regraCaptor.getValue().getDiasValidadeCredito());
        verify(desktopSyncGateway).notificarSyncImediato(10L);
    }

    @Test
    @DisplayName("Deve bloquear quando usuário não possui ALTERACAO_MASSA_EDITAR")
    void deveBloquearSemPermissaoAlteracaoMassa() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_VER.getCodigo()
        ));

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .idEmpresa(100L)
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertTrue(ex.getMessage().contains("permissão"));
        verifyNoInteractions(alteracaoEmMassaGateway, desktopSyncGateway);
    }

    @Test
    @DisplayName("Deve bloquear alteração de sempreLiberado sem permissão PEDESTRE_EXCLUIR")
    void deveBloquearSempreLiberadoSemPermissaoPedestreExcluir() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .sempreLiberado(true)
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertTrue(ex.getMessage().contains("Sempre liberado"));
        verifyNoInteractions(alteracaoEmMassaGateway, desktopSyncGateway);
    }

    @Test
    @DisplayName("Deve rejeitar departamento informado sem empresa")
    void deveRejeitarSubOrganizacaoSemEmpresa() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .idDepartamento(200L)
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertTrue(ex.getMessage().contains("Informe a empresa"));
    }

    @Test
    @DisplayName("Deve rejeitar quando nenhum campo de alteração é informado")
    void deveRejeitarSemCamposParaAlterar() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(input));
        assertTrue(ex.getMessage().contains("ao menos um campo"));
    }

    @Test
    @DisplayName("Deve rejeitar regra exclusiva de visitante ou ACESSO_PERIODO com datas inválidas")
    void deveValidarRegraVisitanteEPeriodo() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo()
        ));

        Regra regraVisitante = Regra.builder()
                .id(1L).cliente(cliente).status(Status.ATIVO)
                .tipo(TipoRegra.ACESSO_UNICO).tipoPedestre(TipoPedestre.VISITANTE).build();
        when(regraGateway.findById(1L)).thenReturn(Optional.of(regraVisitante));

        AlterarDadosEmMassaInput inputVisitante = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .regra(RegraAlteracaoEmMassaInput.builder().idRegra(1L).build())
                .build();
        assertThrows(BusinessException.class, () -> useCase.execute(inputVisitante));

        Regra regraPeriodo = Regra.builder()
                .id(2L).cliente(cliente).status(Status.ATIVO)
                .tipo(TipoRegra.ACESSO_PERIODO).tipoPedestre(TipoPedestre.AMBOS).build();
        when(regraGateway.findById(2L)).thenReturn(Optional.of(regraPeriodo));

        AlterarDadosEmMassaInput inputPeriodoInvalido = AlterarDadosEmMassaInput.builder()
                .idsPedestres(List.of(1L))
                .regra(RegraAlteracaoEmMassaInput.builder()
                        .idRegra(2L)
                        .dataInicioPeriodo(LocalDate.of(2027, 5, 10))
                        .dataFimPeriodo(LocalDate.of(2027, 5, 1))
                        .build())
                .build();
        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(inputPeriodoInvalido));
        assertTrue(ex.getMessage().contains("posterior"));
    }

    @Test
    @DisplayName("Deve resolver IDs por filtro quando selecionarTodosFiltrados for true")
    void deveSelecionarTodosPorFiltroComExcluidos() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(admin));
        when(webPermissaoUseCase.resolverPermissoesWeb(admin)).thenReturn(Set.of(
                WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo(),
                WebPermissao.PEDESTRE_EXCLUIR.getCodigo()
        ));

        when(alteracaoEmMassaGateway.findIdsPedestresPorFiltro(eq(10L), any(PedestreFiltro.class), eq(List.of(99L))))
                .thenReturn(List.of(11L, 12L, 13L));
        when(alteracaoEmMassaGateway.aplicarAlteracaoEmMassa(
                eq(10L), eq(List.of(11L, 12L, 13L)), isNull(), isNull(), isNull(), isNull(),
                eq(false), isNull(), any()
        )).thenReturn(3);

        AlterarDadosEmMassaInput input = AlterarDadosEmMassaInput.builder()
                .selecionarTodosFiltrados(true)
                .filtro(PedestreFiltro.builder().nome("  João  ").build())
                .idsExcluidos(List.of(99L))
                .sempreLiberado(false)
                .build();

        ResultadoAlteracaoEmMassa resultado = useCase.execute(input);

        assertEquals(3, resultado.totalAtualizados());
        verify(desktopSyncGateway).notificarSyncImediato(10L);
    }
}
