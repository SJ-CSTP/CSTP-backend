package com.sjcstp.tutoring.evidence;

import com.sjcstp.tutoring.common.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/sessions/{sessionId}/evidences")
@RequiredArgsConstructor
class EvidenceController {
    private final EvidenceService evidences;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    EvidenceResponse add(@LoginUser long userId, @PathVariable long sessionId, @RequestParam EvidenceKind kind,
            @RequestParam EvidenceSource source, @RequestPart(required = false) MultipartFile image) {
        return evidences.add(sessionId, kind, source, image, userId);
    }

    @DeleteMapping("/{evidenceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@LoginUser long userId, @PathVariable long sessionId, @PathVariable long evidenceId) {
        evidences.remove(sessionId, evidenceId, userId);
    }
}
