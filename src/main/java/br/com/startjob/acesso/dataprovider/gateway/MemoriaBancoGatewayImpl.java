package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.gateway.MemoriaBancoGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;
import java.util.OptionalLong;

@Slf4j
@Component
@RequiredArgsConstructor
public class MemoriaBancoGatewayImpl implements MemoriaBancoGateway {

    private final DataSource dataSource;

    @Override
    public OptionalLong bufferPoolBytes() {
        try (Connection c = dataSource.getConnection()) {
            String produto = c.getMetaData().getDatabaseProductName();
            if (produto == null || !produto.toLowerCase(Locale.ROOT).contains("mysql")) {
                return OptionalLong.empty();
            }
            try (Statement s = c.createStatement();
                 ResultSet r = s.executeQuery("select @@innodb_buffer_pool_size")) {
                return r.next() ? OptionalLong.of(r.getLong(1)) : OptionalLong.empty();
            }
        } catch (Exception e) {
            log.debug("Não foi possível ler a memória do MySQL", e);
            return OptionalLong.empty();
        }
    }
}
