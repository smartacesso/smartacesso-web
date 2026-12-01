package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ListarEmpresasTotemUseCaseTest {

    @Mock
    private EmpresaGateway empresaGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private ListarEmpresasTotemUseCase useCase;

    @Test
    @DisplayName("Deve listar empresas ativas do cliente quando usuário tem permissão TOTEM_AUTO_VER")
    void deveListarEmpresasComSucesso() {
        Usuario usuario = criarUsuario(10L);
        List<Empresa> empresas = List.of(
                Empresa.builder().id(1L).nome("Empresa Alfa").autoAtendimentoLiberado(true).build(),
                Empresa.builder().id(2L).nome("Empresa Beta").autoAtendimentoLiberado(false).build()
        );

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(empresaGateway.findAllAtivasByCliente(10L)).thenReturn(empresas);

        List<Empresa> resultado = useCase.execute();

        assertEquals(2, resultado.size());
        assertEquals("Empresa Alfa", resultado.get(0).getNome());
        assertEquals(Boolean.TRUE, resultado.get(0).getAutoAtendimentoLiberado());
        verify(empresaGateway, times(1)).findAllAtivasByCliente(10L);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não está logado")
    void deveLancarExcecaoQuandoUsuarioNaoLogado() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());
        assertEquals("Usuário não está logado.", ex.getMessage());
        verifyNoInteractions(empresaGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão TOTEM_AUTO_VER")
    void deveLancarExcecaoQuandoSemPermissao() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());
        assertEquals("Você não possui permissão para acessar o totem de visitantes.", ex.getMessage());
        verifyNoInteractions(empresaGateway);
    }

    private Usuario criarUsuario(Long idCliente) {
        return Usuario.builder()
                .id(1L)
                .nome("Operador Totem")
                .cliente(Cliente.builder().id(idCliente).nome("Cliente Teste").build())
                .build();
    }
}
