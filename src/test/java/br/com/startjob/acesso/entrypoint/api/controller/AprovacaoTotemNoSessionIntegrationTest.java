package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.entity.WebPerfilPermissaoEntity;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.ParametroRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.RegraRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.dataprovider.repository.WebPerfilPermissaoRepository;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Testa o fluxo de aprovação do totem SEM {@code @Transactional} na classe de teste,
 * reproduzindo fielmente o comportamento em runtime com {@code spring.jpa.open-in-view=false}
 * (onde não há sessão Hibernate aberta fora dos métodos transacionais dos gateways).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AprovacaoTotemNoSessionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private ParametroRepository parametroRepository;

    @Autowired
    private WebPerfilPermissaoRepository webPerfilPermissaoRepository;

    @Autowired
    private CadastroExternoRepository cadastroExternoRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private RegraRepository regraRepository;

    @Autowired
    private JwtService jwtService;

    @AfterEach
    void tearDown() {
        cadastroExternoRepository.deleteAll();
        pedestreRepository.deleteAll();
        regraRepository.deleteAll();
        parametroRepository.deleteAll();
        webPerfilPermissaoRepository.deleteAll();
        empresaRepository.deleteAll();
        usuarioRepository.deleteAll();
        clienteRepository.deleteAll();
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar e link público não devem lançar LazyInitializationException sem sessão aberta")
    void deveAprovarInternoEPublicoSemSessaoHibernateAberta() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("Cliente Sem Sessão");
        cliente.setNomeUnidadeOrganizacional("totem-nosession-test");
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.save(cliente);

        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setNome("Admin Teste");
        usuario.setLogin("admin.nosession");
        usuario.setSenha("hash-teste");
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(PerfilAcesso.ADMINISTRADOR);
        usuario.setCliente(cliente);
        usuario = usuarioRepository.save(usuario);

        WebPerfilPermissaoEntity perm = new WebPerfilPermissaoEntity();
        perm.setCliente(cliente);
        perm.setPerfil(PerfilAcesso.ADMINISTRADOR);
        perm.setCodigoPermissao(WebPermissao.APROVACAO_TOTEM_EDITAR.getCodigo());
        perm.setHabilitado(true);
        webPerfilPermissaoRepository.save(perm);

        ParametroEntity param = new ParametroEntity();
        param.setCliente(cliente);
        param.setNome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido());
        param.setValor("false");
        parametroRepository.save(param);

        EmpresaEntity empresa = new EmpresaEntity();
        empresa.setNome("Empresa Teste");
        empresa.setStatus(Status.ATIVO);
        empresa.setAutoAtendimentoLiberado(false);
        empresa.setCliente(cliente);
        empresa = empresaRepository.save(empresa);

        CadastroExternoEntity solInterna = new CadastroExternoEntity();
        solInterna.setCliente(cliente);
        solInterna.setEmpresa(empresa);
        solInterna.setTipo(TipoCadastroExterno.TOTEM_VISITANTE);
        solInterna.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        solInterna.setCpfVisitante("12345678901");
        solInterna.setNomeVisitante("Visitante Interno");
        solInterna.setPrimeiraFoto(new byte[]{1, 2, 3});
        solInterna.setToken(System.currentTimeMillis() + 600_000L);
        solInterna = cadastroExternoRepository.save(solInterna);

        String jwt = jwtService.generate(
                usuario.getId(),
                cliente.getNomeUnidadeOrganizacional(),
                usuario.getPerfil().name()
        );

        mockMvc.perform(post("/api/v1/aprovacoes-totem/{id}/aprovar", solInterna.getId())
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.idPedestre").isNumber());

        long tokenPublico = System.currentTimeMillis() + 600_000L;
        CadastroExternoEntity solPublica = new CadastroExternoEntity();
        solPublica.setCliente(cliente);
        solPublica.setEmpresa(empresa);
        solPublica.setTipo(TipoCadastroExterno.TOTEM_VISITANTE);
        solPublica.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        solPublica.setCpfVisitante("98765432100");
        solPublica.setNomeVisitante("Visitante Público");
        solPublica.setPrimeiraFoto(new byte[]{4, 5, 6});
        solPublica.setToken(tokenPublico);
        cadastroExternoRepository.save(solPublica);

        String body = """
                {
                    "cliente": %d,
                    "token": %d
                }
                """.formatted(cliente.getId(), tokenPublico);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.idPedestre").isNumber());
    }
}
