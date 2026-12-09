package br.com.startjob.acesso.core.usecase.salesiano;

import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.TotvsConsultaGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "smartacesso.salesiano.url=https://totvs.exemplo/wsConsultaSQL",
        "smartacesso.salesiano.usuario=u",
        "smartacesso.salesiano.senha=s"})
class ImportarSalesianoIntegrationTest {

    @Autowired
    private ImportarSalesianoUseCase useCase;
    @Autowired
    private EntityManager em;
    @MockitoBean
    private TotvsConsultaGateway totvs;

    private static String linha(String origem, String nome, String matricula, String cpf, String status) {
        return "&lt;Resultado&gt;&lt;CODCOLIGADA&gt;9&lt;/CODCOLIGADA&gt;&lt;CODFILIAL&gt;41&lt;/CODFILIAL&gt;"
                + "&lt;ORIGEM&gt;" + origem + "&lt;/ORIGEM&gt;&lt;NOMECOLIGADA&gt;Inspetoria Teste&lt;/NOMECOLIGADA&gt;"
                + "&lt;CNPJFILIAL&gt;00111222000133&lt;/CNPJFILIAL&gt;"
                + "&lt;NOMEFILIAL&gt;Colegio - Teste Norte&lt;/NOMEFILIAL&gt;&lt;NOME&gt;" + nome + "&lt;/NOME&gt;"
                + "&lt;GENERO&gt;Feminino&lt;/GENERO&gt;&lt;MATRICULA&gt;" + matricula + "&lt;/MATRICULA&gt;"
                + "&lt;CODTURMA&gt;3A&lt;/CODTURMA&gt;&lt;CURSO&gt;Fundamental&lt;/CURSO&gt;"
                + "&lt;CPF&gt;" + cpf + "&lt;/CPF&gt;&lt;CODSTATUS&gt;" + status + "&lt;/CODSTATUS&gt;&lt;/Resultado&gt;";
    }

    private static String soap(String... linhas) {
        return "<Envelope><Body><R>&lt;NewDataSet&gt;" + String.join("", linhas) + "&lt;/NewDataSet&gt;</R></Body></Envelope>";
    }

    @Test
    void primeiraImportacaoCriaClientePessoasEVinculaResponsavel() {
        when(totvs.consultar(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(soap(
                        linha("ALUNO", "Bia Aluna", "777", "111.444.777-35", "177"),
                        linha("RESPONSAVEL_MAE", "Mae Da Bia", "777", "529.982.247-25", "A"),
                        linha("FOLHA", "Prof Bloqueado", "F1", "390.533.447-05", "174")));

        ImportarSalesianoUseCase.Resultado r = useCase.importar();

        assertThat(r.completa()).isTrue();
        assertThat(r.gravados()).isEqualTo(3);
        verify(totvs).consultar(eq("https://totvs.exemplo/wsConsultaSQL"), eq("u"), eq("s"), eq("0"),
                eq("RDC.API.002"), eq("S"), contains("$DATAALTERACAO=2020-01-01T00:00:00;$FILTRAR_STATUS=1"));
        em.flush();
        em.clear();

        ClienteEntity cliente = em.createQuery("select c from ClienteEntity c where c.codigoColigadaTotvs = '9' "
                + "and c.codigoFilialTotvs = '41'", ClienteEntity.class).getSingleResult();
        assertThat(cliente.getNomeUnidadeOrganizacional()).isEqualTo("Inspetoria Testetestenorte");
        List<PedestreEntity> pessoas = em.createQuery("select p from PedestreEntity p left join fetch p.responsaveis "
                + "where p.cliente.id = :c order by p.nome", PedestreEntity.class)
                .setParameter("c", cliente.getId()).getResultList();
        assertThat(pessoas).extracting(PedestreEntity::getNome)
                .containsExactly("BIA ALUNA", "MAE DA BIA", "PROF BLOQUEADO");
        PedestreEntity aluna = pessoas.get(0);
        PedestreEntity mae = pessoas.get(1);
        assertThat(aluna.getMatricula()).isEqualTo("777");
        assertThat(aluna.getCodigoCartaoAcesso()).isEqualTo("777");
        assertThat(aluna.getCargo().getNome()).isEqualTo("3A");
        assertThat(aluna.getDepartamento().getNome()).isEqualTo("ALUNO");
        assertThat(aluna.getImportadoEducacional()).isTrue();
        assertThat(aluna.getResponsaveis()).extracting(PedestreEntity::getId).containsExactly(mae.getId());
        assertThat(mae.getMatricula()).isEqualTo("7773");
        assertThat(mae.getCodigoCartaoAcesso()).isEqualTo("52998224725");
        assertThat(mae.getLogin()).isEqualTo("52998224725");
        assertThat(mae.getPerfilApp()).isEqualTo(PerfilAcessoApp.RESPONSAVEL);
        assertThat(pessoas.get(2).getStatus()).isEqualTo(Status.INATIVO);

        // Segunda rodada: incremental a partir da última importação, atualiza sem duplicar.
        when(totvs.consultar(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(soap(linha("ALUNO", "Bia Aluna", "777", "11144477735", "174")));
        ImportarSalesianoUseCase.Resultado r2 = useCase.importar();
        em.flush();
        em.clear();
        assertThat(r2.completa()).isFalse();
        assertThat(em.createQuery("select p from PedestreEntity p where p.cliente.id = :c and p.nome = 'BIA ALUNA'",
                        PedestreEntity.class).setParameter("c", cliente.getId()).getResultList())
                .singleElement().extracting(PedestreEntity::getStatus).isEqualTo(Status.INATIVO);
    }
}
