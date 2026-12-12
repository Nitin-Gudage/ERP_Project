package com.erp.common.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DocumentSequenceService {

    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String nextNumber(String prefix) {
        String cleanPrefix = prefix.trim().toUpperCase();
        List<Long> rows = jdbcTemplate.queryForList(
                "SELECT next_value FROM document_sequences WHERE prefix = ? FOR UPDATE",
                Long.class,
                cleanPrefix
        );

        long current;
        if (rows.isEmpty()) {
            current = 1L;
            jdbcTemplate.update(
                    "INSERT INTO document_sequences (prefix, next_value) VALUES (?, ?)",
                    cleanPrefix,
                    2L
            );
        } else {
            current = rows.get(0);
            jdbcTemplate.update(
                    "UPDATE document_sequences SET next_value = ? WHERE prefix = ?",
                    current + 1L,
                    cleanPrefix
            );
        }

        int digits = "BOM".equals(cleanPrefix) ? 3 : 4;
        return String.format("%s-%0" + digits + "d", cleanPrefix, current);
    }
}
