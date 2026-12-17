package com.garageos.modules.chat.service.impl;

import com.garageos.modules.chat.dto.ChatConversationResponse;
import com.garageos.modules.chat.entity.ChatConversation;
import com.garageos.modules.chat.entity.ChatConversation.ScopeType;
import com.garageos.modules.chat.entity.ChatMessage;
import com.garageos.modules.chat.entity.ChatReadState;
import com.garageos.modules.chat.repository.ChatConversationRepository;
import com.garageos.modules.chat.repository.ChatMessageRepository;
import com.garageos.modules.chat.repository.ChatReadStateRepository;
import com.garageos.modules.chat.service.ChatParticipantResolver;
import com.garageos.modules.chat.service.ChatParticipantResolver.Participant;
import com.garageos.modules.chat.service.ChatParticipantResolver.Scope;
import com.garageos.modules.identity.security.principal.GarageUserPrincipal;
import com.garageos.modules.notification.event.NotificationEventPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The conversation response carries the CALLER's own read cursor (for the app's "N new messages" divider). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChatServiceImplReadCursorTest {

    private static final long CONVERSATION = 3L;
    private static final long ME = 10L;
    private static final long OTHER = 2L;

    @Mock private ChatConversationRepository conversations;
    @Mock private ChatMessageRepository messages;
    @Mock private ChatReadStateRepository readStates;
    @Mock private ChatParticipantResolver resolver;
    @Mock private NotificationEventPublisher publisher;

    private ChatServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ChatServiceImpl(conversations, messages, readStates, resolver, publisher);

        GarageUserPrincipal me = mock(GarageUserPrincipal.class);
        when(me.getId()).thenReturn(ME);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(me, null, List.of()));

        ChatConversation conversation = ChatConversation.builder()
                .id(CONVERSATION).scopeType(ScopeType.JOB_CARD).scopeId(55L).garageId(1L).build();
        when(conversations.findById(CONVERSATION)).thenReturn(Optional.of(conversation));

        when(resolver.resolve(ScopeType.JOB_CARD, 55L)).thenReturn(Optional.of(new Scope(ScopeType.JOB_CARD, 55L, 1L, 55L,
                List.of(new Participant(ME, "CUSTOMER", "Ravi", null), new Participant(OTHER, "MANAGER", "Max", null)))));

        when(messages.findFirstByConversationIdOrderByIdDesc(CONVERSATION)).thenReturn(Optional.of(
                ChatMessage.builder().id(40L).conversationId(CONVERSATION).senderUserId(OTHER).body("hi")
                        .createdAt(LocalDateTime.now()).build()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void exposesTheCallersOwnLastReadMessageId() {
        when(readStates.findByConversationIdAndUserId(CONVERSATION, ME)).thenReturn(Optional.of(
                ChatReadState.builder().conversationId(CONVERSATION).userId(ME).lastReadMessageId(37L)
                        .updatedAt(LocalDateTime.now()).build()));
        // Another participant's cursor must never leak into the caller's response.
        when(readStates.findByConversationIdAndUserId(CONVERSATION, OTHER)).thenReturn(Optional.of(
                ChatReadState.builder().conversationId(CONVERSATION).userId(OTHER).lastReadMessageId(40L)
                        .updatedAt(LocalDateTime.now()).build()));
        when(messages.countUnread(CONVERSATION, 37L, ME)).thenReturn(3L);

        ChatConversationResponse response = service.get(CONVERSATION);

        assertThat(response.getLastReadMessageId()).isEqualTo(37L);
        assertThat(response.getUnreadCount()).isEqualTo(3L);
        assertThat(response.getLastMessageId()).isEqualTo(40L);
    }

    @Test
    void isNullWhenTheCallerHasNeverReadTheConversation() {
        when(readStates.findByConversationIdAndUserId(eq(CONVERSATION), anyLong())).thenReturn(Optional.empty());
        when(messages.countUnread(CONVERSATION, 0L, ME)).thenReturn(5L);

        ChatConversationResponse response = service.get(CONVERSATION);

        assertThat(response.getLastReadMessageId()).isNull();
        assertThat(response.getUnreadCount()).isEqualTo(5L);
    }

    @Test
    void aZeroCursorIsReportedAsNeverRead() {
        when(readStates.findByConversationIdAndUserId(CONVERSATION, ME)).thenReturn(Optional.of(
                ChatReadState.builder().conversationId(CONVERSATION).userId(ME).lastReadMessageId(0L)
                        .updatedAt(LocalDateTime.now()).build()));

        assertThat(service.get(CONVERSATION).getLastReadMessageId()).isNull();
    }
}
