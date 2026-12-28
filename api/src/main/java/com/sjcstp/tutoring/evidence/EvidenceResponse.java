package com.sjcstp.tutoring.evidence;

import java.time.Instant;

public record EvidenceResponse(long id, EvidenceKind kind, EvidenceSource source, String imageUrl, Instant capturedAt) {}
