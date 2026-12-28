package com.sjcstp.tutoring.evidence;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import com.sjcstp.tutoring.storage.StorageService;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EvidenceViews {
    private final EvidenceRepository evidences;
    private final StorageService storage;

    public Map<Long, List<EvidenceResponse>> bySession(Collection<Long> sessionIds) {
        return evidences.findBySessionIdInOrderById(sessionIds).stream()
                .collect(groupingBy(Evidence::getSessionId, mapping(this::view, toList())));
    }

    EvidenceResponse view(Evidence e) {
        return new EvidenceResponse(e.getId(), e.getKind(), e.getSource(), storage.viewUrl(e.getObjectKey()), e.getCapturedAt());
    }
}
