package org.buzizi.deepseekpet.cognition;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.buzizi.deepseekpet.platform.util.Http;

import java.net.http.HttpClient;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地 RAG 检索服务（rag-bridge）客户端。
 *
 * <p>rag-bridge 由 local_rag_qa 思路改写而来，提供 {@code /chat} 接口：
 * 本地检索 + 云端生成，并且始终以鲸鱼娘角色卡作为 system prompt 回答。</p>
 */
public final class RagClient {

    private final String baseUrl;
    private final String apiKey;
    private final int timeoutSeconds;
    private final HttpClient http;
    private final Gson gson = new Gson();

    public RagClient(String baseUrl, String apiKey, int timeoutSeconds) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.timeoutSeconds = timeoutSeconds;
        this.http = Http.client();
    }

    /** 探测服务是否在线。 */
    public boolean isHealthy() {
        try {
            HttpResponse<String> resp = Http.get(http, baseUrl + "/health", apiKey, 3);
            return resp.statusCode() == 200;
        } catch (Exception e) {
            return false;
        }
    }

    /** 只检索不生成（用于主动反馈按触发类型过滤检索知识片段）。 */
    public List<String> search(String question, int topK) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("question", question);
        body.addProperty("top_k", Math.max(1, Math.min(10, topK)));
        HttpResponse<String> resp = Http.postJson(http, baseUrl + "/search", apiKey, gson.toJson(body), timeoutSeconds);
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("RAG 检索接口返回 HTTP " + resp.statusCode());
        }
        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
        if (!root.has("ok") || !root.get("ok").getAsBoolean()) {
            String err = root.has("error") ? root.get("error").getAsString() : "检索失败";
            throw new IllegalStateException(err);
        }
        List<String> out = new ArrayList<>();
        if (root.has("data") && root.get("data").isJsonObject()) {
            JsonObject data = root.getAsJsonObject("data");
            if (data.has("sources") && data.get("sources").isJsonArray()) {
                for (var el : data.getAsJsonArray("sources")) {
                    String s = el.toString();
                    if (s.length() > 300) {
                        s = s.substring(0, 300) + "…";
                    }
                    out.add(s);
                }
            }
        }
        int limit = Math.max(0, Math.min(topK, out.size()));
        return out.subList(0, limit);
    }

    /**
     * 提问并获取鲸鱼娘风格的回复。
     *
     * @param system 已拼接好的完整 system prompt（可空，空则用 rag-bridge 默认角色卡）
     * @throws Exception 网络异常 / 服务返回错误
     */
    public ChatResult chat(String question, List<Message> history, String system) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("question", question);
        JsonArray historyArr = new JsonArray();
        for (Message m : history) {
            JsonObject turn = new JsonObject();
            turn.addProperty("role", m.getRole());
            turn.addProperty("content", m.getContent());
            historyArr.add(turn);
        }
        body.add("history", historyArr);
        if (system != null && !system.isBlank()) {
            body.addProperty("system", system);
        }

        HttpResponse<String> resp = Http.postJson(http, baseUrl + "/chat", apiKey, gson.toJson(body), timeoutSeconds);
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("RAG 服务返回 HTTP " + resp.statusCode());
        }

        JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
        if (!root.has("ok") || !root.get("ok").getAsBoolean()) {
            String err = root.has("error") ? root.get("error").getAsString() : "未知错误";
            throw new IllegalStateException(err);
        }

        JsonObject data = root.getAsJsonObject("data");
        String answer = data.has("answer") ? data.get("answer").getAsString() : "";
        boolean fromKb = data.has("from_knowledge_base") && data.get("from_knowledge_base").getAsBoolean();
        String mode = data.has("mode") ? data.get("mode").getAsString() : "free";

        List<String> sources = new ArrayList<>();
        if (data.has("sources") && data.get("sources").isJsonArray()) {
            data.getAsJsonArray("sources").forEach(e -> sources.add(e.toString()));
        }
        return new ChatResult(answer, fromKb, sources, mode);
    }
}
