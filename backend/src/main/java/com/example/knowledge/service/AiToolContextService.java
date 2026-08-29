package com.example.knowledge.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class AiToolContextService {
    private final RestClient restClient = RestClient.create();
    private final ObjectMapper objectMapper;

    public AiToolContextService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String build(String question) {
        StringBuilder context = new StringBuilder();
        context.append("当前时间：")
                .append(ZonedDateTime.now(ZoneId.of("Asia/Shanghai"))
                        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z")))
                .append("\n");

        if (needsWeather(question)) {
            context.append("天气信息：").append(weather(question)).append("\n");
        }
        return context.toString();
    }

    private boolean needsWeather(String question) {
        String lower = question == null ? "" : question.toLowerCase(Locale.ROOT);
        return lower.contains("天气") || lower.contains("气温") || lower.contains("下雨") || lower.contains("weather");
    }

    private String weather(String question) {
        String location = extractLocation(question);
        try {
            String encoded = URLEncoder.encode(location, StandardCharsets.UTF_8);
            String body = restClient.get()
                    .uri("https://wttr.in/" + encoded + "?format=j1")
                    .retrieve()
                    .body(String.class);
            if (body == null || body.isBlank()) return location + "天气查询失败";
            JsonNode root = objectMapper.readTree(body);
            JsonNode current = root.path("current_condition").isArray() ? root.path("current_condition").get(0) : null;
            if (current == null) return location + "天气查询失败";
            String temperature = current.path("temp_C").asText("-");
            String feelsLike = current.path("FeelsLikeC").asText("-");
            String humidity = current.path("humidity").asText("-");
            String wind = current.path("windspeedKmph").asText("-");
            String description = current.path("weatherDesc").isArray() && !current.path("weatherDesc").isEmpty()
                    ? current.path("weatherDesc").get(0).path("value").asText("")
                    : "";
            return "%s，%s，气温 %s°C，体感 %s°C，湿度 %s%%，风速 %s km/h"
                    .formatted(location, description, temperature, feelsLike, humidity, wind);
        } catch (RuntimeException | java.io.IOException ex) {
            return location + "天气查询失败，回答时请说明天气数据暂不可用";
        }
    }

    private String extractLocation(String question) {
        if (question == null || question.isBlank()) return "北京";
        List<String> knownCities = List.of("北京", "上海", "广州", "深圳", "杭州", "南京", "成都", "重庆", "武汉", "西安", "苏州", "天津");
        for (String city : knownCities) {
            if (question.contains(city)) return city;
        }
        return "北京";
    }
}
