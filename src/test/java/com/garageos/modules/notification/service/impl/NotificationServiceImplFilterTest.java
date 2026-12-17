package com.garageos.modules.notification.service.impl;

import com.garageos.core.enums.notification.NotificationCategory;
import com.garageos.core.enums.notification.NotificationEventType;
import com.garageos.core.enums.notification.NotificationPriority;
import com.garageos.core.exception.BusinessException;
import com.garageos.modules.notification.dto.NotificationResponse;
import com.garageos.modules.notification.entity.Notification;
import com.garageos.modules.notification.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** GET /notifications?category=...&unreadOnly=... : filtering is server-side and always scoped to the caller. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceImplFilterTest {

    private static final long ME = 7L;

    @Mock private NotificationRepository repository;

    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(repository);
        Page<Notification> one = new PageImpl<>(List.of(row(1L, NotificationCategory.ESTIMATE, false)));
        when(repository.findByUserIdOrderByCreatedAtDescIdDesc(anyLong(), any())).thenReturn(one);
        when(repository.findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(anyLong(), any())).thenReturn(one);
        when(repository.findByUserIdAndCategoryInOrderByCreatedAtDescIdDesc(anyLong(), anyCollection(), any())).thenReturn(one);
        when(repository.findByUserIdAndCategoryInAndIsReadFalseOrderByCreatedAtDescIdDesc(anyLong(), anyCollection(), any()))
                .thenReturn(one);
    }

    @Test
    void withoutFiltersReturnsTheWholeInboxAsBefore() {
        Page<NotificationResponse> page = service.list(ME, 0, 20, null, false);

        verify(repository).findByUserIdOrderByCreatedAtDescIdDesc(eq(ME), any(Pageable.class));
        assertThat(page.getContent()).extracting(NotificationResponse::category).containsExactly("ESTIMATE");
    }

    @Test
    void theOldThreeArgumentListIsTheUnfilteredInbox() {
        service.list(ME, 0, 20);

        verify(repository).findByUserIdOrderByCreatedAtDescIdDesc(eq(ME), any(Pageable.class));
    }

    @Test
    void blankCategoryMeansNoCategoryFilter() {
        service.list(ME, 0, 20, "  ", false);

        verify(repository).findByUserIdOrderByCreatedAtDescIdDesc(eq(ME), any(Pageable.class));
        verify(repository, never()).findByUserIdAndCategoryInOrderByCreatedAtDescIdDesc(anyLong(), anyCollection(), any());
    }

    @Test
    void unreadOnlyUsesTheUnreadQueryForTheCaller() {
        service.list(ME, 0, 20, null, true);

        verify(repository).findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(eq(ME), any(Pageable.class));
        verify(repository, never()).findByUserIdOrderByCreatedAtDescIdDesc(anyLong(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void commaSeparatedCategoriesAreParsedCaseInsensitivelyAndTrimmed() {
        service.list(ME, 1, 15, "estimate, INVOICE,,", false);

        ArgumentCaptor<Collection<NotificationCategory>> categories = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUserIdAndCategoryInOrderByCreatedAtDescIdDesc(eq(ME), categories.capture(), pageable.capture());

        assertThat(categories.getValue()).containsExactlyInAnyOrder(NotificationCategory.ESTIMATE, NotificationCategory.INVOICE);
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(15);
    }

    @Test
    @SuppressWarnings("unchecked")
    void categoriesAndUnreadOnlyCombine() {
        service.list(ME, 0, 20, "BOOKING,TRIP", true);

        ArgumentCaptor<Collection<NotificationCategory>> categories = ArgumentCaptor.forClass(Collection.class);
        verify(repository).findByUserIdAndCategoryInAndIsReadFalseOrderByCreatedAtDescIdDesc(eq(ME), categories.capture(), any());
        assertThat(categories.getValue()).containsExactlyInAnyOrder(NotificationCategory.BOOKING, NotificationCategory.TRIP);
    }

    @Test
    void anUnknownCategoryIsRejectedNotIgnored() {
        assertThatThrownBy(() -> service.list(ME, 0, 20, "JOB_CARD,INVENTORY", false))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("INVENTORY");
    }

    @Test
    void pageSizeIsStillClamped() {
        service.list(ME, -3, 500, "CHAT", false);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUserIdAndCategoryInOrderByCreatedAtDescIdDesc(eq(ME), anyCollection(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(NotificationServiceImpl.MAX_PAGE_SIZE);
    }

    @Test
    void parseCategoriesCoversEveryEnumValue() {
        String all = String.join(",", EnumSet.allOf(NotificationCategory.class).stream().map(Enum::name).toList());
        assertThat(NotificationServiceImpl.parseCategories(all)).isEqualTo(EnumSet.allOf(NotificationCategory.class));
    }

    private static Notification row(long id, NotificationCategory category, boolean read) {
        Notification n = Notification.builder()
                .userId(ME)
                .type(NotificationEventType.values()[0])
                .category(category)
                .priority(NotificationPriority.NORMAL)
                .title("t")
                .message("m")
                .eventKey("k" + id)
                .isRead(read)
                .build();
        n.setId(id);
        n.setCreatedAt(LocalDateTime.now());
        return n;
    }
}
