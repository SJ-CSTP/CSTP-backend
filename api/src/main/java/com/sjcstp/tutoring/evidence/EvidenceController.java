package com.sjcstp.tutoring.evidence;

import com.sjcstp.tutoring.common.LoginUser;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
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
    EvidenceResponse add(@LoginUser long userId, @PathVariable long sessionId, @Valid @ModelAttribute EvidenceRequest request) {
        return evidences.add(sessionId, request.kind(), request.source(), request.image(), userId);
    }

    /** 사진이 없으면 NO_IMAGE 로 알리려고 image 는 여기서 검사하지 않는다. */
    record EvidenceRequest(
            @NotNull(message = "사진 종류를 보내 주세요.") EvidenceKind kind,
            @NotNull(message = "촬영 방법을 보내 주세요.") EvidenceSource source,
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED) MultipartFile image) {}

    @DeleteMapping("/{evidenceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@LoginUser long userId, @PathVariable long sessionId, @PathVariable long evidenceId) {
        evidences.remove(sessionId, evidenceId, userId);
    }
}
