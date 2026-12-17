package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Visão só da tabela comum, usada na linha do tempo e na verificação. Assim o histórico completo é
 * paginado sem juntar as tabelas das categorias nem carregar laudos e documentos. Nunca é inserida por aqui.
 */
@Entity
@Table(name = "health_records")
public class HealthRecordEntry extends RecordData {

    protected HealthRecordEntry() {
    }
}
