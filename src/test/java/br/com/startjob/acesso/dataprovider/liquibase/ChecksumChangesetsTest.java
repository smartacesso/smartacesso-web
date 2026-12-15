package br.com.startjob.acesso.dataprovider.liquibase;

import liquibase.ChecksumVersion;
import liquibase.changelog.ChangeLogParameters;
import liquibase.changelog.ChangeSet;
import liquibase.changelog.DatabaseChangeLog;
import liquibase.parser.ChangeLogParserFactory;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Os changesets já publicados estão registrados nos bancos em produção com o checksum de cada um. Se um deles
 * mudar, o Liquibase recusa subir a web ("checksum changed"). Este teste compara cada changeset com o
 * checksum gravado em {@code db/checksums-changesets.txt}; changesets novos são aceitos.
 * <p>
 * Para incluir changesets novos na lista: {@code ./mvnw test -Dtest=ChecksumChangesetsTest -Dchecksums.gravar=true}.
 * Nunca regravar para "consertar" um changeset antigo que mudou: desfaça a mudança.
 */
class ChecksumChangesetsTest {

    private static final String MASTER = "db/changelog/db.changelog-master.xml";
    private static final String ARQUIVO = "db/checksums-changesets.txt";

    @Test
    @DisplayName("Changesets já publicados mantêm o mesmo checksum")
    void checksumsNaoMudam() throws Exception {
        Map<String, String> atuais = checksumsAtuais();
        if (Boolean.getBoolean("checksums.gravar")) {
            Map<String, String> gravados = gravados();
            gravados.putAll(atuais.entrySet().stream()
                    .filter(e -> !gravados.containsKey(e.getKey()))
                    .collect(LinkedHashMap::new, (m, e) -> m.put(e.getKey(), e.getValue()), Map::putAll));
            List<String> linhas = new ArrayList<>();
            gravados.forEach((k, v) -> linhas.add(k + "=" + v));
            Files.write(Path.of("src/test/resources", ARQUIVO), linhas, StandardCharsets.UTF_8);
        }
        Map<String, String> gravados = gravados();
        assertThat(gravados).as("lista de checksums em " + ARQUIVO).isNotEmpty();
        gravados.forEach((changeset, checksum) -> {
            assertThat(atuais).as("changeset publicado sumiu do changelog: " + changeset).containsKey(changeset);
            assertThat(atuais.get(changeset)).as("checksum do changeset publicado " + changeset).isEqualTo(checksum);
        });
    }

    private static Map<String, String> checksumsAtuais() throws Exception {
        ClassLoaderResourceAccessor acesso = new ClassLoaderResourceAccessor();
        DatabaseChangeLog log = ChangeLogParserFactory.getInstance().getParser(MASTER, acesso)
                .parse(MASTER, new ChangeLogParameters(), acesso);
        Map<String, String> r = new LinkedHashMap<>();
        for (ChangeSet cs : log.getChangeSets()) {
            r.put(cs.getId() + "::" + cs.getAuthor(), cs.generateCheckSum(ChecksumVersion.latest()).toString());
        }
        return r;
    }

    private static Map<String, String> gravados() throws IOException {
        Map<String, String> r = new LinkedHashMap<>();
        try (InputStream in = ChecksumChangesetsTest.class.getClassLoader().getResourceAsStream(ARQUIVO)) {
            if (in == null) {
                return r;
            }
            for (String linha : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                int i = linha.lastIndexOf('=');
                if (!linha.isBlank() && i > 0) {
                    r.put(linha.substring(0, i), linha.substring(i + 1));
                }
            }
        }
        return r;
    }
}
