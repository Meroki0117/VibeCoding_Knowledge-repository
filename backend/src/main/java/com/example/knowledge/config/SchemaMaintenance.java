package com.example.knowledge.config;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
class SchemaMaintenance {
    @Bean
    ApplicationRunner widenTextColumns(JdbcTemplate jdbcTemplate) {
        return args -> {
            jdbcTemplate.execute("ALTER TABLE qa_messages MODIFY COLUMN content LONGTEXT NOT NULL");
            jdbcTemplate.execute("ALTER TABLE qa_messages MODIFY COLUMN cited_chunk_ids TEXT NULL");
        };
    }
}
