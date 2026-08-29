package com.example.knowledge.controller;

import com.example.knowledge.dto.*;
import com.example.knowledge.entity.QaMessage;
import com.example.knowledge.entity.QaSession;
import com.example.knowledge.entity.QaSessionSummary;
import com.example.knowledge.repository.QaMessageRepository;
import com.example.knowledge.repository.QaSessionRepository;
import com.example.knowledge.repository.QaSessionSummaryRepository;
import com.example.knowledge.security.CurrentUser;
import com.example.knowledge.service.AIService;
import com.example.knowledge.service.AiToolContextService;
import com.example.knowledge.service.KnowledgeBaseService;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

@RestController
@RequestMapping("/api/kb/chat")
class ChatController {
    private final KnowledgeBaseService kb;
    private final QaSessionRepository sessions;
    private final QaMessageRepository messages;
    private final QaSessionSummaryRepository summaries;
    private final AIService aiService;
    private final AiToolContextService toolContextService;

    ChatController(KnowledgeBaseService kb, QaSessionRepository sessions, QaMessageRepository messages,
                   QaSessionSummaryRepository summaries, AIService aiService, AiToolContextService toolContextService) {
        this.kb = kb;
        this.sessions = sessions;
        this.messages = messages;
        this.summaries = summaries;
        this.aiService = aiService;
        this.toolContextService = toolContextService;
    }

    @PostMapping
    @Transactional
    ApiResponse<ChatResponse> chat(@AuthenticationPrincipal CurrentUser user, @RequestBody ChatRequest request) {
        QaSession session = request.sessionId() == null ? new QaSession() :
                sessions.findByIdAndUserId(request.sessionId(), user.id()).orElseThrow(() -> new SecurityException("无权访问该会话"));
        if (session.id == null) {
            session.userId = user.id();
            session.title = request.question().length() > 24 ? request.question().substring(0, 24) : request.question();
            sessions.save(session);
        }
        ConversationState conversation = prepareConversation(user.id(), session.id, request.question());
        List<ChatHistoryItem> history = conversation.history();

        QaMessage question = new QaMessage();
        question.userId = user.id();
        question.sessionId = session.id;
        question.role = "user";
        question.content = request.question();
        messages.save(question);

        boolean useKnowledgeBase = (request.useKnowledgeBase() == null || request.useKnowledgeBase())
                && !isAiPerspectiveRequest(request.question());
        String retrievalQuestion = conversationRetrievalQuestion(request.question(), conversation);
        List<RetrievedChunk> cited = useKnowledgeBase ? retrieveForConversation(user.id(), retrievalQuestion, conversation) : List.of();
        String toolContext = toolContextService.build(request.question());
        String answerQuestion = contextualAnswerQuestion(request.question(), conversation);
        AiAnswer answer = aiService.answer(answerQuestion, cited, useKnowledgeBase, toolContext, history,
                conversation.summary(), conversation.summaryRequest());
        List<RetrievedChunk> answerCitations = answer.knowledgeBased() ? cited : List.of();

        QaMessage assistant = new QaMessage();
        assistant.userId = user.id();
        assistant.sessionId = session.id;
        assistant.role = "assistant";
        assistant.content = answer.content();
        assistant.citedChunkIds = answerCitations.stream().map(c -> String.valueOf(c.metadata().id)).reduce((a, b) -> a + "," + b).orElse("");
        assistant.modelName = answer.modelName();
        assistant.tokenUsage = answer.tokenUsage();
        messages.save(assistant);

        return ApiResponse.ok(new ChatResponse(session.id, answer.content(),
                kb.citationsForRetrieved(user.id(), answerCitations)));
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    ResponseEntity<SseEmitter> stream(@AuthenticationPrincipal CurrentUser user, @RequestBody ChatRequest request) {
        SseEmitter emitter = new SseEmitter(180_000L);
        AtomicBoolean closed = new AtomicBoolean(false);
        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> closed.set(true));
        emitter.onError(error -> closed.set(true));
        CompletableFuture.runAsync(() -> {
            try {
                QaSession session = request.sessionId() == null ? new QaSession() :
                        sessions.findByIdAndUserId(request.sessionId(), user.id()).orElseThrow(() -> new SecurityException("无权访问该会话"));
                if (session.id == null) {
                    session.userId = user.id();
                    session.title = request.question().length() > 24 ? request.question().substring(0, 24) : request.question();
                    sessions.save(session);
                }
                ConversationState conversation = prepareConversation(user.id(), session.id, request.question());
                List<ChatHistoryItem> history = conversation.history();

                QaMessage question = new QaMessage();
                question.userId = user.id();
                question.sessionId = session.id;
                question.role = "user";
                question.content = request.question();
                messages.save(question);

                boolean useKnowledgeBase = (request.useKnowledgeBase() == null || request.useKnowledgeBase())
                        && !isAiPerspectiveRequest(request.question());
                String retrievalQuestion = conversationRetrievalQuestion(request.question(), conversation);
                List<RetrievedChunk> cited = useKnowledgeBase ? retrieveForConversation(user.id(), retrievalQuestion, conversation) : List.of();
                String toolContext = toolContextService.build(request.question());
                String answerQuestion = contextualAnswerQuestion(request.question(), conversation);
                AiStreamAnswer answer = aiService.streamAnswer(answerQuestion, cited, useKnowledgeBase, toolContext, history,
                        conversation.summary(), conversation.summaryRequest(), token -> {
                    sendOrStop(emitter, closed, "token", token);
                });
                if (closed.get()) return;
                List<RetrievedChunk> answerCitations = answer.knowledgeBased() ? cited : List.of();

                QaMessage assistant = new QaMessage();
                assistant.userId = user.id();
                assistant.sessionId = session.id;
                assistant.role = "assistant";
                assistant.content = answer.content();
                assistant.citedChunkIds = answerCitations.stream().map(c -> String.valueOf(c.metadata().id)).reduce((a, b) -> a + "," + b).orElse("");
                assistant.modelName = answer.modelName();
                assistant.tokenUsage = answer.tokenUsage();
                messages.save(assistant);

                if (sendOrStop(emitter, closed, "done", new ChatResponse(session.id, answer.content(),
                        kb.citationsForRetrieved(user.id(), answerCitations)))) {
                    emitter.complete();
                }
            } catch (Exception ex) {
                if (!closed.get()) {
                    sendOrStop(emitter, closed, "error", ex.getMessage() == null ? "问答失败" : ex.getMessage());
                    emitter.complete();
                }
            }
        });
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .header("X-Accel-Buffering", "no")
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(emitter);
    }

    private boolean sendOrStop(SseEmitter emitter, AtomicBoolean closed, String eventName, Object data) {
        if (closed.get()) return false;
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
            return true;
        } catch (IOException | IllegalStateException ex) {
            closed.set(true);
            return false;
        }
    }

    private ConversationState prepareConversation(Long userId, Long sessionId, String question) {
        List<QaMessage> all = messages.findBySessionIdAndUserIdOrderByCreatedAt(sessionId, userId);
        boolean summaryRequest = isSummaryRequest(question);
        QaSessionSummary stored = summaries.findBySessionIdAndUserId(sessionId, userId).orElse(null);
        String summary = stored == null ? "" : stored.summary;

        int keepRecent = summaryRequest ? 24 : 12;
        int compactUntil = Math.max(0, all.size() - keepRecent);
        if (compactUntil > 0) {
            long lastSummarizedId = stored == null || stored.lastMessageId == null ? 0L : stored.lastMessageId;
            List<QaMessage> unsummarized = all.subList(0, compactUntil).stream()
                    .filter(message -> message.id != null && message.id > lastSummarizedId)
                    .toList();
            if (!unsummarized.isEmpty()) {
                try {
                    summary = aiService.summarizeConversation(summary, toHistory(unsummarized));
                    if (stored == null) {
                        stored = new QaSessionSummary();
                        stored.userId = userId;
                        stored.sessionId = sessionId;
                    }
                    stored.summary = summary;
                    stored.lastMessageId = unsummarized.getLast().id;
                    stored.updatedAt = Instant.now();
                    summaries.save(stored);
                } catch (Exception ignored) {
                    // A memory refresh failure must not block the user's current question.
                }
            }
        }

        int from = Math.max(0, all.size() - keepRecent);
        return new ConversationState(toHistory(all.subList(from, all.size())), all, summary, summaryRequest);
    }

    private List<ChatHistoryItem> toHistory(List<QaMessage> source) {
        return source.stream()
                .map(message -> new ChatHistoryItem(message.role, message.content))
                .toList();
    }

    private String conversationRetrievalQuestion(String question, ConversationState conversation) {
        if (!conversation.summaryRequest()) {
            return contextualRetrievalQuestion(question, conversation.history());
        }
        StringBuilder query = new StringBuilder();
        if (conversation.summary() != null && !conversation.summary().isBlank()) {
            query.append(conversation.summary()).append('\n');
        }
        for (QaMessage message : conversation.allMessages()) {
            if (!"user".equals(message.role) || message.content == null || message.content.isBlank()) continue;
            if (query.length() >= 5000) break;
            query.append(message.content.trim()).append('\n');
        }
        query.append(question == null ? "" : question.trim());
        return query.toString();
    }

    private List<RetrievedChunk> retrieveForConversation(Long userId, String retrievalQuestion,
                                                          ConversationState conversation) {
        int freshLimit = conversation.summaryRequest() ? 8 : 5;
        List<RetrievedChunk> fresh = kb.retrieve(userId, retrievalQuestion, freshLimit);
        if (!conversation.summaryRequest()) return fresh;

        LinkedHashMap<Long, RetrievedChunk> merged = new LinkedHashMap<>();
        for (RetrievedChunk chunk : fresh) merged.put(chunk.metadata().id, chunk);
        for (RetrievedChunk chunk : kb.retrievedForMessages(userId, conversation.allMessages(), 10)) {
            merged.putIfAbsent(chunk.metadata().id, chunk);
        }
        return merged.values().stream().limit(10).toList();
    }

    private boolean isSummaryRequest(String question) {
        if (question == null || question.isBlank()) return false;
        String compact = question.replaceAll("\\s+", "");
        return List.of(
                "总结", "归纳", "概括", "梳理", "汇总", "整理", "回顾", "综述", "综合以上",
                "结合以上", "结合上述", "形成结论", "给出结论", "总结成", "整理成表格"
        ).stream().anyMatch(compact::contains);
    }

    private boolean isAiPerspectiveRequest(String question) {
        if (question == null || question.isBlank()) return false;
        String compact = question.replaceAll("\\s+", "");
        return List.of(
                "你认为", "你觉得", "你怎么看", "你的看法", "你的观点", "从你的角度",
                "以你的经验", "根据你的经验", "基于你的理解", "你个人认为", "自行判断",
                "不参考知识库", "不要参考知识库", "抛开知识库", "只根据你的经验"
        ).stream().anyMatch(compact::contains);
    }

    private String contextualRetrievalQuestion(String question, List<ChatHistoryItem> history) {
        String current = question == null ? "" : question.trim();
        if (current.isBlank() || history == null || history.isEmpty() || !isLikelyFollowUp(current)) {
            return current;
        }
        String previousUser = latestHistoryContent(history, "user", 1800);
        String previousAssistant = latestHistoryContent(history, "assistant", 2400);
        if (!previousUser.isBlank()) {
            return "上一轮问题：" + previousUser
                    + (previousAssistant.isBlank() ? "" : "\n上一轮回答：" + previousAssistant)
                    + "\n当前追问：" + current;
        }
        return current;
    }

    private String contextualAnswerQuestion(String question, ConversationState conversation) {
        String current = question == null ? "" : question.trim();
        if (isAiPerspectiveRequest(current)) {
            String previousUser = latestHistoryContent(conversation.history(), "user", 1200);
            return """
                    用户明确要求 AI 自身的观点、判断或通用经验。本轮不得以知识库内容作为回答依据，也不要使用“结合知识库来看”开头。
                    历史对话只用于确认当前讨论对象和问题背景，不应把上一轮知识库回答直接改写成本轮答案。
                    上一轮讨论：%s
                    用户当前问题：%s
                    请直接给出你的独立理解，并保持必要的审慎表达。
                    """.formatted(previousUser.isBlank() ? "未提供" : previousUser, current);
        }
        if (current.isBlank() || conversation.summaryRequest() || !isLikelyFollowUp(current)) return current;
        String previousUser = latestHistoryContent(conversation.history(), "user", 1600);
        String previousAssistant = latestHistoryContent(conversation.history(), "assistant", 3000);
        if (previousUser.isBlank()) return current;
        return """
                这是对上一轮问答的连续追问。请优先沿用上一轮语境中术语、对象和范围的含义，不要把同一术语改解释为其他领域概念。
                如果本轮询问某些对象的“调用链路、关系、作用或顺序”，对象应优先取上一轮回答中列出的内容。例如上一轮讨论数学工具时，“工具调用链路”是这些数学工具在文章分析或推导中的使用顺序与依赖关系，不是软件或 API 调用链。
                上一轮用户问题：%s
                上一轮 AI 回答：%s
                本轮追问：%s
                请直接回答本轮追问，不要复述以上上下文。
                """.formatted(previousUser, previousAssistant.isBlank() ? "暂无完整回答记录" : previousAssistant, current);
    }

    private String latestHistoryContent(List<ChatHistoryItem> history, String role, int maxLength) {
        for (int i = history.size() - 1; i >= 0; i--) {
            ChatHistoryItem item = history.get(i);
            if (!role.equals(item.role()) || item.content() == null || item.content().isBlank()) continue;
            String content = item.content().trim();
            return content.length() <= maxLength ? content : content.substring(0, maxLength);
        }
        return "";
    }

    private boolean isLikelyFollowUp(String question) {
        if (question.length() <= 28) return true;
        String compact = question.replaceAll("\\s+", "");
        return List.of(
                "它", "其", "该", "这", "那", "上述", "前面", "其中", "这个", "对此",
                "为什么", "还有", "继续", "进一步", "详细", "具体", "分别", "相比", "区别",
                "举例", "展开", "如何理解", "什么意思", "呢", "吗"
        ).stream().anyMatch(compact::contains);
    }

    @GetMapping("/sessions")
    ApiResponse<List<QaSession>> sessions(@AuthenticationPrincipal CurrentUser user) {
        return ApiResponse.ok(sessions.findByUserIdOrderByCreatedAtDesc(user.id()));
    }

    @GetMapping("/sessions/{id}")
    ApiResponse<ChatSessionDetail> session(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        sessions.findByIdAndUserId(id, user.id()).orElseThrow(() -> new SecurityException("无权访问该会话"));
        List<QaMessage> sessionMessages = messages.findBySessionIdAndUserIdOrderByCreatedAt(id, user.id());
        return ApiResponse.ok(new ChatSessionDetail(sessionMessages, kb.citationsForMessages(user.id(), sessionMessages)));
    }

    @DeleteMapping("/sessions/{id}")
    @Transactional
    ApiResponse<Void> deleteSession(@AuthenticationPrincipal CurrentUser user, @PathVariable Long id) {
        QaSession session = sessions.findByIdAndUserId(id, user.id()).orElseThrow(() -> new SecurityException("无权访问该会话"));
        messages.deleteBySessionIdAndUserId(id, user.id());
        summaries.deleteBySessionIdAndUserId(id, user.id());
        sessions.delete(session);
        return ApiResponse.ok(null);
    }
}

record ConversationState(List<ChatHistoryItem> history, List<QaMessage> allMessages, String summary,
                         boolean summaryRequest) {}

record ChatRequest(Long sessionId, String question, Boolean useKnowledgeBase) {}
record ChatResponse(Long sessionId, String answer, List<Citation> citations) {}
record ChatSessionDetail(List<QaMessage> messages, List<Citation> citations) {}
