package br.com.startjob.acesso.dataprovider.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.util.UUID;

/**
 * Entidades que têm UNIQUE_ID no legado: TB_PEDESTRE, TB_REGRA e TB_HORARIO.
 *
 * <p>O unique id é a identidade usada pelas estações no sincronismo. Uma vez gravado, não muda.
 */
@Setter
@Getter
@MappedSuperclass
public class BaseEntityComUniqueId extends BaseEntity {

    @JdbcTypeCode(Types.VARCHAR)
    @Column(name = "UNIQUE_ID")
    private UUID uniqueId;

    @PrePersist
    public void gerarUniqueId() {
        if (this.uniqueId == null) {
            this.uniqueId = UUID.randomUUID();
        }
    }
}
