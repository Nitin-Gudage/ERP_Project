package com.erp.common.utils;

import com.erp.common.service.DocumentSequenceService;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class DocumentNumberGenerator {

    private static volatile DocumentSequenceService sequenceService;
    private static final Map<String, AtomicLong> FALLBACK_COUNTERS = new ConcurrentHashMap<>();

    public DocumentNumberGenerator(DocumentSequenceService documentSequenceService) {
        DocumentNumberGenerator.sequenceService = documentSequenceService;
    }

    public static String generate(String prefix) {
        DocumentSequenceService svc = DocumentNumberGenerator.sequenceService;
        if (svc != null) {
            return svc.nextNumber(prefix);
        }
        String cleanPrefix = prefix.trim().toUpperCase();
        long next = FALLBACK_COUNTERS.computeIfAbsent(cleanPrefix, k -> new AtomicLong(0)).incrementAndGet();
        int digits = "BOM".equals(cleanPrefix) ? 3 : 4;
        return String.format("%s-%0" + digits + "d", cleanPrefix, next);
    }
}
