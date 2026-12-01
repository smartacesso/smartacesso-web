package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListarAprovacoesTotemPendentesUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private ListarAprovacoesTotemPendentesUseCase useCase;

    @Test
    @DisplayName("Deve listar solicitações pendentes mantendo CPF quando usuário tem permissão de dados sensíveis")
    void deveListarPendentesComPermissaoSensivel() {
        Usuario usuario = criarUsuario(10L);
        Pageable pageable = PageRequest.of(0, 15);
        CadastroExterno pendente = CadastroExterno.builder()
                .id(100L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .empresa(Empresa.builder().id(5L).nome("StartJob").build())
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .dataCriacao(LocalDateTime.of(2026, 12, 1, 10, 0))
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of(
                WebPermissao.APROVACAO_TOTEM_VER.getCodigo(),
                WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER.getCodigo()
        ));
        when(cadastroExternoGateway.findTotemPendentesByCliente(10L, pageable))
                .thenReturn(new PageImpl<>(List.of(pendente), pageable, 1));

        Page<CadastroExterno> resultado = useCase.execute(pageable);

        assertEquals(1, resultado.getTotalElements());
        assertEquals("12345678901", resultado.getContent().get(0).getCpfVisitante());
        assertEquals("Maria Visitante", resultado.getContent().get(0).getNomeVisitante());
        verify(cadastroExternoGateway, times(1)).findTotemPendentesByCliente(10L, pageable);
    }

    @Test
    @DisplayName("Deve mascarar cpfVisitante quando usuário não possui permissão PEDESTRE_DADOS_SENSIVEIS_VER")
    void deveMascararCpfQuandoSemPermissaoSensivel() {
        Usuario usuario = criarUsuario(10L);
        Pageable pageable = PageRequest.of(0, 15);
        CadastroExterno pendente = CadastroExterno.builder()
                .id(101L)
                .nomeVisitante("João Visitante")
                .cpfVisitante("98765432100")
                .empresa(Empresa.builder().id(5L).nome("StartJob").build())
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of(
                WebPermissao.APROVACAO_TOTEM_VER.getCodigo()
        ));
        when(cadastroExternoGateway.findTotemPendentesByCliente(10L, pageable))
                .thenReturn(new PageImpl<>(List.of(pendente), pageable, 1));

        Page<CadastroExterno> resultado = useCase.execute(pageable);

        assertEquals(1, resultado.getTotalElements());
        assertEquals(ListarAprovacoesTotemPendentesUseCase.CPF_MASCARADO,
                resultado.getContent().get(0).getCpfVisitante());
        verify(cadastroExternoGateway, times(1)).findTotemPendentesByCliente(10L, pageable);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão APROVACAO_TOTEM_VER")
    void deveLancarExcecaoQuandoSemPermissaoAprovacaoTotemVer() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of(
                WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER.getCodigo()
        ));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(PageRequest.of(0, 15)));

        assertEquals("Você não possui permissão para visualizar aprovações pendentes do totem.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não está logado")
    void deveLancarExcecaoQuandoUsuarioNaoLogado() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(PageRequest.of(0, 15)));

        assertEquals("Usuário não está logado.", ex.getMessage());
        verifyNoInteractions(webPermissaoUseCase, cadastroExternoGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário logado não possui cliente associado")
    void deveLancarExcecaoQuandoUsuarioSemCliente() {
        Usuario usuarioSemCliente = Usuario.builder().id(1L).nome("Sem Cliente").build();
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioSemCliente));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> useCase.execute(PageRequest.of(0, 15)));

        assertEquals("Usuário logado não possui cliente associado.", ex.getMessage());
        verifyNoInteractions(webPermissaoUseCase, cadastroExternoGateway);
    }

    private Usuario criarUsuario(Long idCliente) {
        return Usuario.builder()
                .id(1L)
                .nome("Gerente Totem")
                .cliente(Cliente.builder().id(idCliente).nome("Cliente Teste").build())
                .build();
    }
}
