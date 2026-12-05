package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoDesktopEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.PlanoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import br.com.startjob.acesso.entrypoint.api.security.password.PasswordHasher;
import com.jayway.jsonpath.JsonPath;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class LoginEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private PasswordHasher passwordHasher;
    @Value("${smartacesso.security.jwt.secret}")
    private String segredo;

    private ClienteEntity cliente;
    private EstacaoEntity estacao;
    private UsuarioEntity operador;
    private String unidade;

    @BeforeEach
    void dados() {
        unidade = "est" + System.nanoTime();
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Estação");
        cliente.setNomeUnidadeOrganizacional(unidade);
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        PlanoEntity plano = new PlanoEntity();
        plano.setCliente(cliente);
        plano.setNome("Mensal");
        plano.setStatus(Status.ATIVO);
        plano.setInicio(LocalDateTime.now().minusDays(1));
        plano.setFim(LocalDateTime.now().plusYears(1));
        em.persist(plano);
        ConfiguracaoDesktopEntity cfg = new ConfiguracaoDesktopEntity();
        cfg.setCliente(cliente);
        cfg.setPrincipalMode("SIM");
        cfg.setTopdataUrl("http://localhost:8080");
        em.persist(cfg);
        estacao = new EstacaoEntity();
        estacao.setCliente(cliente);
        estacao.setNome("Portaria 1");
        estacao.setLogin("portaria1");
        estacao.setSenha(passwordHasher.sha256Hex("segredo1"));
        estacao.setStatus(Status.ATIVO);
        estacao.setConfiguracao(cfg);
        em.persist(estacao);
        operador = new UsuarioEntity();
        operador.setNome("Operador");
        operador.setLogin("operador");
        operador.setSenha(passwordHasher.hash("segredo2"));
        operador.setStatus(Status.ATIVO);
        operador.setPerfil(PerfilAcesso.OPERADOR);
        operador.setCliente(cliente);
        em.persist(operador);
        em.flush();
    }

    @Test
    @DisplayName("Login da estação devolve config e JWT do legado; senha antiga vira PBKDF2; token abre /access")
    void loginEstacao() throws Exception {
        String corpo = mockMvc.perform(post("/restful-services/login/estacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unidadeName\":\"%s\",\"loginName\":\"portaria1\",\"passwd\":\"segredo1\"}"
                                .formatted(unidade.toUpperCase())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.object.tipo").value("ESTACAO"))
                .andExpect(jsonPath("$.object.cliente.nomeUnidadeOrganizacional").value(unidade))
                .andExpect(jsonPath("$.object.configuracoesDesktop.topdataUrl").value("http://localhost:8080"))
                .andExpect(jsonPath("$.object.senha").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = JsonPath.read(corpo, "$.object.token");
        Claims c = jwtService.parse(token);
        assertThat(c.get("typ", String.class)).isEqualTo("station");
        assertThat(c.get("clienteId", Long.class)).isEqualTo(cliente.getId());
        assertThat(c.get("estacaoId", Long.class)).isEqualTo(estacao.getId());
        assertThat(c.get("perfil", String.class)).isEqualTo("ESTACAO");
        assertThat(c.get("login", String.class)).isEqualTo("portaria1");
        em.flush();
        em.clear();
        assertThat(PasswordHasher.isPbkdf2(em.find(EstacaoEntity.class, estacao.getId()).getSenha())).isTrue();

        // O token da estação não serve na web nova.
        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/restful-services/login/estacao").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unidadeName\":\"%s\",\"login\":\"portaria1\",\"passwd\":\"errada\"}"
                                .formatted(unidade)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Usuário não autorizado!"));
    }

    @Test
    @DisplayName("Refresh aceita token vencido até 30 dias da emissão e recusa estação inativa ou de outro cliente")
    void refresh() throws Exception {
        String vencido = tokenEstacao(Instant.now().minus(3, ChronoUnit.DAYS), cliente.getId());
        mockMvc.perform(post("/restful-services/login/station-refresh").header("Authorization", "Bearer " + vencido))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.id").value(estacao.getId()));

        String velho = tokenEstacao(Instant.now().minus(31, ChronoUnit.DAYS), cliente.getId());
        mockMvc.perform(post("/restful-services/login/station-refresh").header("Authorization", "Bearer " + velho))
                .andExpect(status().isUnauthorized());

        String outroCliente = tokenEstacao(Instant.now(), cliente.getId() + 999);
        mockMvc.perform(post("/restful-services/login/station-refresh").header("Authorization", "Bearer " + outroCliente))
                .andExpect(status().isUnauthorized());

        estacao.setStatus(Status.INATIVO);
        em.flush();
        mockMvc.perform(post("/restful-services/login/station-refresh")
                        .header("Authorization", "Bearer " + tokenEstacao(Instant.now(), cliente.getId())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /login/do devolve o operador com permissões e JWT de estação")
    void loginOperador() throws Exception {
        String corpo = mockMvc.perform(post("/restful-services/login/do").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unidadeName\":\"%s\",\"loginName\":\"operador\",\"passwd\":\"segredo2\"}"
                                .formatted(unidade)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.object.login").value("operador"))
                .andExpect(jsonPath("$.object.perfil").value("OPERADOR"))
                .andExpect(jsonPath("$.object.cliente.id").value(cliente.getId()))
                .andExpect(jsonPath("$.object.permissoes").isArray())
                .andExpect(jsonPath("$.object.senha").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Claims c = jwtService.parse(JsonPath.read(corpo, "$.object.token"));
        assertThat(c.get("typ", String.class)).isEqualTo("station");
        assertThat(c.getSubject()).isEqualTo(String.valueOf(operador.getId()));
    }

    @Test
    @DisplayName("Canais separados: token do app e de estação não são usuário web; /access exige JWT de estação")
    void canaisSeparados() throws Exception {
        String tokenApp = jwtService.generateApp(operador.getId(), unidade, PerfilAcessoApp.GERENCIAL.name());
        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + tokenApp))
                .andExpect(status().isUnauthorized());
        String tokenWeb = jwtService.generate(operador.getId(), unidade, "OPERADOR");
        mockMvc.perform(get("/api/v1/locais").header("Authorization", "Bearer " + tokenWeb))
                .andExpect(status().isOk());

        mockMvc.perform(get("/restful-services/access/requestAllUsers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("nao autorizado"));
        mockMvc.perform(get("/restful-services/access/requestAllUsers").header("Authorization", "Bearer " + tokenWeb))
                .andExpect(status().isUnauthorized());
        String tokenEstacao = jwtService.generateEstacaoToken(estacao.getId(), cliente.getId(), "Portaria 1", "portaria1");
        mockMvc.perform(get("/restful-services/access/requestAllUsers")
                        .param("client", String.valueOf(cliente.getId() + 1))
                        .header("Authorization", "Bearer " + tokenEstacao))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/restful-services/access/action")).andExpect(status().isOk());
    }

    /** Token de estação emitido em {@code iat} com vida de 24 h, como o legado. */
    private String tokenEstacao(Instant iat, Long clienteId) {
        return Jwts.builder()
                .subject(String.valueOf(estacao.getId()))
                .claim("typ", "station")
                .claim("clienteId", clienteId)
                .claim("estacaoId", estacao.getId())
                .claim("perfil", "ESTACAO")
                .issuedAt(Date.from(iat))
                .expiration(Date.from(iat.plus(24, ChronoUnit.HOURS)))
                .signWith(Keys.hmacShaKeyFor(segredo.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
