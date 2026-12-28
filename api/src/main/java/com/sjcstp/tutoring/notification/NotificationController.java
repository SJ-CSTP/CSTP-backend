package com.sjcstp.tutoring.notification;

import com.sjcstp.tutoring.common.LoginUser;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {
    public record NotificationResponse(long id, String message, @Nullable String link, boolean read, Instant createdAt) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getMessage(), n.getLink(), n.isRead(), n.getCreatedAt());
        }
    }

    private final NotificationRepository notifications;

    /** 최근 100개 */
    @GetMapping
    public List<NotificationResponse> list(@LoginUser long userId) {
        return notifications.findTop100ByUserIdOrderByCreatedAtDescIdDesc(userId).stream().map(NotificationResponse::from).toList();
    }

    @PostMapping("/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void read(@LoginUser long userId, @PathVariable long id) {
        notifications.markRead(id, userId);
    }
}
