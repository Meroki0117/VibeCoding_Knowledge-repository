package com.example.knowledge.service;

import com.example.knowledge.dto.AiAnswer;
import com.example.knowledge.dto.AiStreamAnswer;
import com.example.knowledge.dto.ChatHistoryItem;
import com.example.knowledge.dto.RetrievedChunk;
import com.example.knowledge.entity.DocumentChunk;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

@Service
public class AIService {
    private final RestClient restClient;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String modelName;
    private final String baseUrl;

    public AIService(@Value("${app.ai.deepseek.api-key}") String apiKey,
              @Value("${app.ai.deepseek.base-url}") String baseUrl,
              @Value("${app.ai.model}") String modelName,
              ObjectMapper objectMapper) {
        this.apiKey = apiKey;
        this.modelName = modelName;
        this.baseUrl = baseUrl;
        this.objectMapper = objectMapper;
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public AiAnswer answer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase) {
        return answer(question, citations, useKnowledgeBase, "", List.of());
    }

    public AiAnswer answer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase, String toolContext) {
        return answer(question, citations, useKnowledgeBase, toolContext, List.of());
    }

    public AiAnswer answer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase, String toolContext,
                    List<ChatHistoryItem> history) {
        return answer(question, citations, useKnowledgeBase, toolContext, history, "", false);
    }

    public AiAnswer answer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase, String toolContext,
                    List<ChatHistoryItem> history, String conversationSummary, boolean summaryRequest) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("DeepSeek API Key 未配置");
        }

        boolean knowledgeBased = useKnowledgeBase && !citations.isEmpty();
        DeepSeekChatRequest request = new DeepSeekChatRequest(
                modelName,
                knowledgeBased ? knowledgeMessages(question, citations, toolContext, history, conversationSummary, summaryRequest) :
                        generalMessages(question, useKnowledgeBase, toolContext, history, conversationSummary, summaryRequest),
                0.2
        );

        DeepSeekChatResponse response = restClient.post()
                .uri("/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .body(request)
                .retrieve()
                .body(DeepSeekChatResponse.class);

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new IllegalArgumentException("DeepSeek 未返回有效回答");
        }
        String content = formatAnswer(response.choices().getFirst().message().content(), knowledgeBased, useKnowledgeBase);
        int tokens = response.usage() == null ? 0 : response.usage().total_tokens();
        return new AiAnswer(content, tokens, modelName, knowledgeBased);
    }

    public AiStreamAnswer streamAnswer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase,
                                String toolContext, Consumer<String> onToken) {
        return streamAnswer(question, citations, useKnowledgeBase, toolContext, List.of(), onToken);
    }

    public AiStreamAnswer streamAnswer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase,
                                String toolContext, List<ChatHistoryItem> history, Consumer<String> onToken) {
        return streamAnswer(question, citations, useKnowledgeBase, toolContext, history, "", false, onToken);
    }

    public AiStreamAnswer streamAnswer(String question, List<RetrievedChunk> citations, boolean useKnowledgeBase,
                                String toolContext, List<ChatHistoryItem> history, String conversationSummary,
                                boolean summaryRequest, Consumer<String> onToken) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("DeepSeek API Key 未配置");
        }

        boolean knowledgeBased = useKnowledgeBase && !citations.isEmpty();
        DeepSeekChatRequest request = new DeepSeekChatRequest(
                modelName,
                knowledgeBased ? knowledgeMessages(question, citations, toolContext, history, conversationSummary, summaryRequest) :
                        generalMessages(question, useKnowledgeBase, toolContext, history, conversationSummary, summaryRequest),
                0.2,
                true
        );

        HttpRequest httpRequest;
        try {
            httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(request)))
                    .build();
        } catch (IOException ex) {
            throw new IllegalArgumentException("DeepSeek 请求构建失败");
        }

        StringBuilder rawAnswer = new StringBuilder();
        PrefixSuppressor prefixSuppressor = new PrefixSuppressor(knowledgeBased);
        if (knowledgeBased) {
            String prefix = "结合知识库来看，";
            rawAnswer.append(prefix);
            onToken.accept(prefix);
        }
        int tokens = 0;
        try {
            HttpResponse<java.io.InputStream> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalArgumentException("DeepSeek 调用失败：" + response.statusCode());
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) continue;
                    String data = line.substring(5).trim();
                    if (data.isBlank() || "[DONE]".equals(data)) continue;
                    DeepSeekStreamResponse stream = objectMapper.readValue(data, DeepSeekStreamResponse.class);
                    if (stream.usage() != null) tokens = stream.usage().total_tokens();
                    if (stream.choices() == null || stream.choices().isEmpty()) continue;
                    DeepSeekStreamDelta delta = stream.choices().getFirst().delta();
                    if (delta == null || delta.content() == null || delta.content().isEmpty()) continue;
                    String token = prefixSuppressor.filter(delta.content());
                    if (token.isEmpty()) continue;
                    rawAnswer.append(token);
                    onToken.accept(token);
                }
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("DeepSeek 流式响应解析失败");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("DeepSeek 流式响应中断");
        }

        String formatted = formatAnswer(rawAnswer.toString(), knowledgeBased, useKnowledgeBase);
        String suffix = formatted.substring(Math.min(rawAnswer.length(), formatted.length()));
        if (!suffix.isBlank()) onToken.accept(suffix);
        return new AiStreamAnswer(formatted, tokens, modelName, knowledgeBased);
    }

    private List<DeepSeekMessage> knowledgeMessages(String question, List<RetrievedChunk> citations) {
        return knowledgeMessages(question, citations, "", List.of());
    }

    private List<DeepSeekMessage> knowledgeMessages(String question, List<RetrievedChunk> citations, String toolContext) {
        return knowledgeMessages(question, citations, toolContext, List.of());
    }

    private List<DeepSeekMessage> knowledgeMessages(String question, List<RetrievedChunk> citations, String toolContext,
                                                    List<ChatHistoryItem> history) {
        return knowledgeMessages(question, citations, toolContext, history, "", false);
    }

    private List<DeepSeekMessage> knowledgeMessages(String question, List<RetrievedChunk> citations, String toolContext,
                                                    List<ChatHistoryItem> history, String conversationSummary,
                                                    boolean summaryRequest) {
        String context = buildContext(citations);
        List<DeepSeekMessage> messages = new java.util.ArrayList<>();
        messages.add(new DeepSeekMessage("system", """
                        你是个人知识库问答助手。请优先基于用户提供的知识库片段回答。
                        如果片段能支持回答，普通回答必须以“结合知识库来看”开头；流式回答时系统会自动添加该开头，你不要重复输出。
                        不要把知识库中不存在的细节伪装成知识库内容；必要时说明哪些内容无法从片段确认。
                        如果知识库片段只能部分支持回答，或没有覆盖用户真正想了解的拓展内容，不要简单回答“知识库未提及”。你应先基于片段回答可确认部分，再明确说明知识库覆盖不足，并基于通用知识和推理能力补充拓展。
                        当前已提供可用知识库片段时，回答按知识库回答处理，只需遵循知识库开头提示规则，不要再输出“本次问答并不完全来源于知识库”之类的结尾警示。
                        每个片段都会提供“文档显示名”，这是用户在知识库页面看到的文件名。用户用该文件名提问时，应将其视为对应文档。
                        如果用户提到的文件名与片段的文档显示名一致或高度相似，即使片段正文标题不同，也必须认为用户指向的就是该文档，不要回答“该文章未出现”。
                        你可以参考系统提供的工具上下文，例如当前时间、天气等。
                        你必须结合同一会话的历史上下文回答连续追问。当前问题出现代词、省略主题、文件名省略或“为什么、还有呢、继续说明”等表达时，应从最近对话中恢复其指代，不得把它当成相互独立的新问题。
                        回答追问时应延续上一轮的主题、文档范围和已确认事实；除非用户明确切换话题，不要要求用户重复问题背景。
                        如果当前是总结请求，必须综合知识库原始片段、用户在后续对话中明确补充的信息以及历史问答。知识库和用户明确陈述的事实优先于历史 AI 回答；历史 AI 回答仅作为分析记录，不得把未经依据的内容当成知识库事实。
                        总结时应区分“知识库依据”“用户补充”“综合结论”和“待确认内容”，但没有内容的部分无需生硬输出。
                        当问题涉及统计、对比、分类汇总、优缺点比较、多个对象或多个维度时，优先使用 Markdown 表格输出，表格后只补充必要说明。
                        回答要简洁、准确，并提醒用户可查看引用来源。
                        """));
        messages.addAll(historyMessages(history));
        messages.add(new DeepSeekMessage("user", buildUserContext(toolContext, conversationSummary, context, question, summaryRequest)));
        return messages;
    }

    private List<DeepSeekMessage> generalMessages(String question, boolean useKnowledgeBase) {
        return generalMessages(question, useKnowledgeBase, "", List.of());
    }

    private List<DeepSeekMessage> generalMessages(String question, boolean useKnowledgeBase, String toolContext) {
        return generalMessages(question, useKnowledgeBase, toolContext, List.of());
    }

    private List<DeepSeekMessage> generalMessages(String question, boolean useKnowledgeBase, String toolContext,
                                                  List<ChatHistoryItem> history) {
        return generalMessages(question, useKnowledgeBase, toolContext, history, "", false);
    }

    private List<DeepSeekMessage> generalMessages(String question, boolean useKnowledgeBase, String toolContext,
                                                  List<ChatHistoryItem> history, String conversationSummary,
                                                  boolean summaryRequest) {
        String systemPrompt = useKnowledgeBase ? """
                你是通用问答助手。当前用户开启了知识库问答，但系统没有找到足够相关的文档切片。
                不要简单回答“知识库未提及”。请基于你的通用知识和推理能力回答用户问题，并在必要时说明知识库没有提供可引用依据。
                你可以参考系统提供的工具上下文，例如当前时间、天气等。
                你必须结合同一会话的历史上下文回答连续追问，并从最近对话中恢复代词、省略主题和隐含对象。除非用户明确切换话题，不要把追问当成相互独立的新问题。
                如果当前是总结请求，应综合用户后续补充与历史问答；历史 AI 回答仅作为分析记录，不能视为已验证事实。明确区分用户补充、综合结论和待确认内容。
                当问题涉及统计、对比、分类汇总、优缺点比较、多个对象或多个维度时，优先使用 Markdown 表格输出，表格后只补充必要说明。
                回答要清晰、克制，不要声称参考了用户知识库。
                """ : """
                你是通用问答助手。当前回答不使用知识库检索，可能是用户关闭了知识库，也可能是用户明确要求你的观点、判断或通用经验。
                请直接基于你的通用知识和推理能力回答用户问题。
                你可以参考系统提供的工具上下文，例如当前时间、天气等。
                你必须结合同一会话的历史上下文回答连续追问，并从最近对话中恢复代词、省略主题和隐含对象。除非用户明确切换话题，不要把追问当成相互独立的新问题。
                如果当前是总结请求，应综合用户后续补充与历史问答；历史 AI 回答仅作为分析记录，不能视为已验证事实。明确区分用户补充、综合结论和待确认内容。
                当问题涉及统计、对比、分类汇总、优缺点比较、多个对象或多个维度时，优先使用 Markdown 表格输出，表格后只补充必要说明。
                回答要清晰、克制，不要声称参考了用户知识库。
                """;
        List<DeepSeekMessage> messages = new java.util.ArrayList<>();
        messages.add(new DeepSeekMessage("system", systemPrompt));
        messages.addAll(historyMessages(history));
        messages.add(new DeepSeekMessage("user", buildUserContext(toolContext, conversationSummary, "无可用知识库片段。", question, summaryRequest)));
        return messages;
    }

    public String summarizeConversation(String existingSummary, List<ChatHistoryItem> history) {
        if (history == null || history.isEmpty()) return existingSummary == null ? "" : existingSummary;
        StringBuilder transcript = new StringBuilder();
        for (ChatHistoryItem item : history) {
            if (transcript.length() >= 12000) break;
            String content = item.content() == null ? "" : item.content().trim();
            if (content.length() > 1800) content = content.substring(0, 1800);
            transcript.append("user".equals(item.role()) ? "用户：" : "AI：")
                    .append(content).append('\n');
        }
        List<DeepSeekMessage> summaryMessages = List.of(
                new DeepSeekMessage("system", """
                        你负责维护问答会话的长期记忆。请将旧摘要与新增对话合并为简洁、准确的中文结构化摘要。
                        必须保留：讨论主题、用户明确补充的事实或偏好、提到的文件名、已形成的结论、仍待确认的问题。
                        必须区分知识库事实、用户陈述和 AI 推断；不要把 AI 推断改写成已验证事实。不要回答新问题。
                        """),
                new DeepSeekMessage("user", "旧摘要：\n" + normalizeSummary(existingSummary) + "\n\n新增历史：\n" + transcript)
        );
        DeepSeekChatResponse response = restClient.post()
                .uri("/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .body(new DeepSeekChatRequest(modelName, summaryMessages, 0.1))
                .retrieve()
                .body(DeepSeekChatResponse.class);
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            return existingSummary == null ? "" : existingSummary;
        }
        return response.choices().getFirst().message().content().trim();
    }

    private String buildUserContext(String toolContext, String conversationSummary, String knowledgeContext,
                                    String question, boolean summaryRequest) {
        return "工具上下文：\n" + normalizeToolContext(toolContext)
                + "\n\n长期会话摘要：\n" + normalizeSummary(conversationSummary)
                + "\n\n知识库依据：\n" + knowledgeContext
                + "\n\n任务类型：\n" + (summaryRequest ? "总结与综合" : "连续问答")
                + "\n\n用户当前要求：\n" + question;
    }

    private String normalizeSummary(String summary) {
        return summary == null || summary.isBlank() ? "暂无长期摘要。" : summary;
    }

    private List<DeepSeekMessage> historyMessages(List<ChatHistoryItem> history) {
        if (history == null || history.isEmpty()) return List.of();
        return history.stream()
                .filter(item -> "user".equals(item.role()) || "assistant".equals(item.role()))
                .map(item -> new DeepSeekMessage(item.role(), item.content()))
                .toList();
    }

    private String normalizeToolContext(String toolContext) {
        return toolContext == null || toolContext.isBlank() ? "无额外工具上下文。" : toolContext;
    }

    private String formatAnswer(String content, boolean knowledgeBased, boolean useKnowledgeBase) {
        String answer = content == null ? "" : content.trim();
        answer = stripGeneralKnowledgeWarning(answer);
        answer = stripKnowledgePrefix(answer);

        if (knowledgeBased) {
            return "结合知识库来看，" + answer;
        }
        return answer + "\n\n" + GENERAL_KNOWLEDGE_WARNING;
    }

    private String stripKnowledgePrefix(String answer) {
        return answer.replaceFirst("^(?:结合知识库来看[，。,,:：;；\\s]*)+", "").trim();
    }

    private String stripGeneralKnowledgeWarning(String answer) {
        return answer.replaceFirst("(?s)\\s*本次(?:回答|问答)(?:并不完全来源于|不完全来源于|并非完全来源于|并非基于)知识库，请用户谨慎判断，独立思考[。.\\s]*$", "").trim();
    }

    private static final String GENERAL_KNOWLEDGE_WARNING =
            "本次问答并不完全来源于知识库，请用户谨慎判断，独立思考。";

    private String buildContext(List<RetrievedChunk> citations) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < citations.size(); i++) {
            RetrievedChunk retrieved = citations.get(i);
            DocumentChunk chunk = retrieved.metadata();
            builder.append("[片段 ")
                    .append(i + 1)
                    .append("，document_title=")
                    .append(retrieved.documentTitle() == null || retrieved.documentTitle().isBlank() ? "未知文档" : retrieved.documentTitle())
                    .append("，document_id=")
                    .append(chunk.documentId)
                    .append("，chunk_id=")
                    .append(chunk.id)
                    .append("]\n")
                    .append(retrieved.text())
                    .append("\n\n");
        }
        return builder.toString();
    }
}

record DeepSeekChatRequest(String model, List<DeepSeekMessage> messages, double temperature, Boolean stream) {
    DeepSeekChatRequest(String model, List<DeepSeekMessage> messages, double temperature) {
        this(model, messages, temperature, false);
    }
}
record DeepSeekMessage(String role, String content) {}
record DeepSeekChatResponse(List<DeepSeekChoice> choices, DeepSeekUsage usage) {}
record DeepSeekChoice(DeepSeekMessage message) {}
record DeepSeekUsage(int total_tokens) {}
record DeepSeekStreamResponse(List<DeepSeekStreamChoice> choices, DeepSeekUsage usage) {}
record DeepSeekStreamChoice(DeepSeekStreamDelta delta) {}
record DeepSeekStreamDelta(String content) {}

class PrefixSuppressor {
    private static final String PREFIX = "结合知识库来看";
    private final boolean enabled;
    private final StringBuilder pending = new StringBuilder();
    private boolean decided;

    PrefixSuppressor(boolean enabled) {
        this.enabled = enabled;
        this.decided = !enabled;
    }

    String filter(String token) {
        if (decided) return token;
        pending.append(token);
        String normalized = pending.toString().replaceAll("^\\s+", "");
        String compact = normalized.replaceAll("\\s+", "");
        if (compact.equals(PREFIX) || PREFIX.startsWith(compact)) {
            return "";
        }
        if (compact.startsWith(PREFIX + "，") || compact.startsWith(PREFIX + "。") || compact.startsWith(PREFIX + ",")) {
            decided = true;
            int index = normalized.indexOf(PREFIX) + PREFIX.length();
            while (index < normalized.length() && "，。,. \n\t".indexOf(normalized.charAt(index)) >= 0) {
                index++;
            }
            return normalized.substring(index);
        }
        decided = true;
        return pending.toString();
    }
}
