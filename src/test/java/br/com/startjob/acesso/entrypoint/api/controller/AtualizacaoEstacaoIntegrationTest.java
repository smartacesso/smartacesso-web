package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AtualizacaoEstacaoIntegrationTest {

    private static final Path PASTA;

    static {
        try {
            PASTA = Files.createTempDirectory("atualizacoes-teste");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @DynamicPropertySource
    static void pasta(DynamicPropertyRegistry r) {
        r.add("smartacesso.atualizacao-estacao.pasta", PASTA::toString);
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private String tokenAdmin;
    private String tokenSemPermissao;
    private final byte[] instalador = "MZ instalador de teste".getBytes();

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Cliente atualização");
        cliente.setNomeUnidadeOrganizacional("atu-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        tokenAdmin = token(usuario(PerfilAcesso.ADMINISTRADOR));
        tokenSemPermissao = token(usuario(PerfilAcesso.RESPONSAVEL));
        em.flush();
    }

    @Test
    @DisplayName("Publica; estação mais antiga recebe versão, SHA-256 e o arquivo; a que está em dia recebe 204")
    void publicaEEstacaoBaixa() throws Exception {
        publicar("1.0.40", "TODAS", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").value("1.0.40"))
                .andExpect(jsonPath("$.tamanho").value(instalador.length));

        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(instalador));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.39")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").value("1.0.40"))
                .andExpect(jsonPath("$.sha256").value(sha));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.40")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isNoContent());
        // Sem versão informada (instalação antiga): atualiza.
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk());

        byte[] baixado = mockMvc.perform(get("/restful-services/access/atualizacao-estacao/arquivo")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(baixado).isEqualTo(instalador);

        mockMvc.perform(get("/api/v1/estacoes/atualizacao").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.alcance").value("TODAS"));
        mockMvc.perform(delete("/api/v1/estacoes/atualizacao").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.1")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Voltar versão: sem a opção a estação mais nova fica; com ela, toda estação diferente recebe a publicada")
    void voltarVersao() throws Exception {
        publicar("1.10.41", "TODAS", null).andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.42")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isNoContent());

        mockMvc.perform(multipart("/api/v1/estacoes/atualizacao")
                        .file(new MockMultipartFile("arquivo", "SmartAcesso-Setup-1.10.41.exe",
                                "application/octet-stream", instalador))
                        .param("versao", "1.10.41").param("alcance", "TODAS").param("reverter", "true")
                        .header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reverter").value(true));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.42")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").value("1.10.41"));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.40")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.41")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Sem novo upload: Atualizar agora inclui a estação no piloto e Liberar para todas estende a todas")
    void alcanceSemNovoUpload() throws Exception {
        publicar("1.10.43", "SELECIONADAS", "7").andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.41")
                        .header("Authorization", "Bearer " + estacao(9L)))
                .andExpect(status().isNoContent());

        // Estação 9 não está conectada no teste: o comando falha, mas ela entra no piloto.
        mockMvc.perform(post("/api/v1/estacoes/9/atualizar-agora").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false));
        mockMvc.perform(get("/api/v1/estacoes/atualizacao").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(jsonPath("$.estacoes.length()").value(2));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.41")
                        .header("Authorization", "Bearer " + estacao(9L)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/estacoes/atualizacao").contentType("application/json")
                        .content("{\"alcance\":\"TODAS\"}").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alcance").value("TODAS"))
                .andExpect(jsonPath("$.versao").value("1.10.43"));
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.10.41")
                        .header("Authorization", "Bearer " + estacao(12L)))
                .andExpect(status().isOk());
        // O instalador continua o mesmo.
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao/arquivo")
                        .header("Authorization", "Bearer " + estacao(12L)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Piloto: só as estações escolhidas veem a versão e baixam o arquivo")
    void piloto() throws Exception {
        publicar("1.0.41", "SELECIONADAS", "7").andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.39")
                        .header("Authorization", "Bearer " + estacao(7L)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.39")
                        .header("Authorization", "Bearer " + estacao(8L)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao/arquivo")
                        .header("Authorization", "Bearer " + estacao(8L)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Recusa arquivo que não é .exe do Windows, versão inválida, sem permissão e estação sem token")
    void validacoes() throws Exception {
        mockMvc.perform(multipart("/api/v1/estacoes/atualizacao")
                        .file(new MockMultipartFile("arquivo", "SmartAcesso-Setup-1.0.40.exe", "application/octet-stream",
                                "nao e exe".getBytes()))
                        .param("versao", "1.0.40").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/v1/estacoes/atualizacao")
                        .file(new MockMultipartFile("arquivo", "x.exe", "application/octet-stream", instalador))
                        .param("versao", "versao-nova").header("Authorization", "Bearer " + tokenAdmin))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/v1/estacoes/atualizacao")
                        .file(new MockMultipartFile("arquivo", "x.exe", "application/octet-stream", instalador))
                        .param("versao", "1.0.40").header("Authorization", "Bearer " + tokenSemPermissao))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/restful-services/access/atualizacao-estacao").param("versao", "1.0.1"))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions publicar(String versao, String alcance, String estacoes)
            throws Exception {
        var req = multipart("/api/v1/estacoes/atualizacao")
                .file(new MockMultipartFile("arquivo", "SmartAcesso-Setup-" + versao + ".exe",
                        "application/octet-stream", instalador))
                .param("versao", versao).param("alcance", alcance)
                .header("Authorization", "Bearer " + tokenAdmin);
        if (estacoes != null) {
            req.param("estacoes", estacoes);
        }
        return mockMvc.perform(req);
    }

    private String estacao(Long id) {
        return jwtService.generateEstacaoToken(id, cliente.getId(), "Portaria " + id, "portaria" + id);
    }

    private UsuarioEntity usuario(PerfilAcesso perfil) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(perfil.name());
        u.setLogin(perfil.name().toLowerCase() + "." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(perfil);
        u.setCliente(cliente);
        em.persist(u);
        return u;
    }

    private String token(UsuarioEntity u) {
        return jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), u.getPerfil().name());
    }
}
