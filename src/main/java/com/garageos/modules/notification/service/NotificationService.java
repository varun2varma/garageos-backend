package com.garageos.modules.notification.service;

import com.garageos.modules.notification.dto.NotificationResponse;
import org.springframework.data.domain.Page;

public interface NotificationService {

    /** The user's whole inbox, newest first. */
    default Page<NotificationResponse> list(Long userId, int page, int size) {
        return list(userId, page, size, null, false);
    }

    /**
     * The user's inbox, newest first, optionally narrowed to some categories and/or to unread notifications only.
     *
     * @param categories comma-separated {@code NotificationCategory} names (case-insensitive); null or blank = all.
     *                   An unknown name is rejected, never silently ignored.
     * @param unreadOnly true = only notifications the user has not read yet.
     */
    Page<NotificationResponse> list(Long userId, int page, int size, String categories, boolean unreadOnly);

    long unreadCount(Long userId);

    void markRead(Long userId, Long notificationId);

    int markAllRead(Long userId);
}
