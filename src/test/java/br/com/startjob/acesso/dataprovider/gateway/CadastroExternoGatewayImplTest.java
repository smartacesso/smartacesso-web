package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.mapper.CadastroExternoMapper;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CadastroExternoGatewayImplTest {

    @Mock
    private CadastroExternoRepository cadastroExternoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private EmpresaRepository empresaRepository;

    @Mock
    private PedestreRepository pedestreRepository;

    @Mock
    private CadastroExternoMapper cadastroExternoMapper;

    @InjectMocks
    private CadastroExternoGatewayImpl gateway;

    @Test
    @DisplayName("save deve persistir novo CadastroExterno associando referências de cliente e empresa")
    void deveSalvarNovoCadastroExterno() {
        Cliente cliente = Cliente.builder().id(1L).nome("Cliente 1").build();
        Empresa empresa = Empresa.builder().id(5L).nome("Empresa 5").build();

        CadastroExterno domain = CadastroExterno.builder()
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("12345678901")
                .nomeVisitante("Maria Visitante")
                .token(999999L)
                .build();

        CadastroExternoEntity entity = new CadastroExternoEntity();
        ClienteEntity cliRef = new ClienteEntity();
        cliRef.setId(1L);
        EmpresaEntity empRef = new EmpresaEntity();
        empRef.setId(5L);

        when(cadastroExternoMapper.toEntity(eq(domain), any())).thenReturn(entity);
        when(clienteRepository.getReferenceById(1L)).thenReturn(cliRef);
        when(empresaRepository.getReferenceById(5L)).thenReturn(empRef);
        when(cadastroExternoRepository.save(entity)).thenReturn(entity);
        when(cadastroExternoMapper.toDomain(eq(entity), any())).thenReturn(
                CadastroExterno.builder().id(42L).cpfVisitante("12345678901").build()
        );

        CadastroExterno salvo = gateway.save(domain);

        assertNotNull(salvo);
        assertEquals(42L, salvo.getId());
        assertSame(cliRef, entity.getCliente());
        assertSame(empRef, entity.getEmpresa());
        assertEquals(Boolean.FALSE, entity.getRemovido());
        assertEquals("Empresa 5", salvo.getEmpresa().getNome());
        verify(cadastroExternoRepository).save(entity);
    }

    @Test
    @DisplayName("countTotemPendentesByCliente deve delegar para repositório com tipo TOTEM_VISITANTE e status AGUARDANDO_APROVACAO")
    void deveContarPendentesTotem() {
        when(cadastroExternoRepository.countByClienteAndTipoAndStatus(
                1L, TipoCadastroExterno.TOTEM_VISITANTE, StatusCadastroExterno.AGUARDANDO_APROVACAO
        )).thenReturn(3L);

        long total = gateway.countTotemPendentesByCliente(1L);

        assertEquals(3L, total);
    }

    @Test
    @DisplayName("findById deve buscar via findByIdComplete e mapear para domínio")
    void deveBuscarPorId() {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setId(42L);
        when(cadastroExternoRepository.findByIdComplete(42L)).thenReturn(Optional.of(entity));
        when(cadastroExternoMapper.toDomain(eq(entity), any()))
                .thenReturn(CadastroExterno.builder().id(42L).build());

        Optional<CadastroExterno> resultado = gateway.findById(42L);

        assertTrue(resultado.isPresent());
        assertEquals(42L, resultado.get().getId());
    }
}
