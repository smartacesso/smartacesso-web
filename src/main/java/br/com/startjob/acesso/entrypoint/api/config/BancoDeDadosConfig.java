package br.com.startjob.acesso.entrypoint.api.config;

import br.com.startjob.acesso.dataprovider.dialeto.TipoBanco;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * O banco (MySQL, SQL Server ou Oracle) sai da URL em {@code DB_URL}. No MySQL continua o {@code MySQLDialect},
 * como antes; no SQL Server e no Oracle, os dialetos deste projeto, que aceitam os tipos do banco do legado.
 * Um dialeto informado por configuração ({@code spring.jpa.properties.hibernate.dialect} ou
 * {@code spring.jpa.database-platform}) sempre prevalece.
 */
@Slf4j
@Configuration
public class BancoDeDadosConfig {

    @Bean
    public HibernatePropertiesCustomizer dialetoPorBanco(Environment env) {
        return propriedades -> {
            if (propriedades.containsKey(AvailableSettings.DIALECT)
                    || StringUtils.hasText(env.getProperty("spring.jpa.database-platform"))) {
                return;
            }
            TipoBanco banco = TipoBanco.porUrl(env.getProperty("spring.datasource.url"));
            if (banco.getDialeto() != null) {
                propriedades.put(AvailableSettings.DIALECT, banco.getDialeto());
                log.info("Banco {}: dialeto {}", banco, banco.getDialeto());
            }
        };
    }
}
