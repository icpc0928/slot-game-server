package com.leos.slotgameserver.websocket;


import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class GameWebSocketHandler extends TextWebSocketHandler {

    private static final List<String> SYMBOLS = List.of("🍒", "🍋", "🍊", "🍇", "⭐", "💎", "7️⃣");
    private final ObjectMapper objectMapper;
    private final Random random = new Random();
    
    // 儲存玩家 session 和餘額
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, Integer> balances = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String sessionId = session.getId();
        sessions.put(sessionId, session);
        balances.put(sessionId, 1000);  // 初始餘額 1000
        
        log.info("玩家連線: {}", sessionId);
        
        // 發送歡迎訊息和初始餘額
        sendMessage(session, Map.of(
            "type", "connected",
            "sessionId", sessionId,
            "balance", 1000,
            "message", "歡迎來到 Slot Game！"
        ));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String sessionId = session.getId();
        JsonNode json = objectMapper.readTree(message.getPayload());
        String action = json.has("action") ? json.get("action").asText() : "";

        switch (action) {
            case "spin" -> handleSpin(session, sessionId, json);
            case "balance" -> handleBalance(session, sessionId);
            default -> sendMessage(session, Map.of(
                "type", "error",
                "message", "未知的操作: " + action
            ));
        }
    }

    private void handleSpin(WebSocketSession session, String sessionId, JsonNode json) throws IOException {
        int bet = json.has("bet") ? json.get("bet").asInt() : 10;
        int balance = balances.getOrDefault(sessionId, 0);

        // 檢查餘額
        if (bet > balance) {
            sendMessage(session, Map.of(
                "type", "error",
                "message", "餘額不足！"
            ));
            return;
        }

        // 扣除下注金額
        balance -= bet;

        // 隨機產生 3 個符號
        List<String> symbols = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            symbols.add(SYMBOLS.get(random.nextInt(SYMBOLS.size())));
        }

        // 判斷是否中獎
        boolean win = false;
        int winAmount = 0;
        String resultMessage;

        if (symbols.get(0).equals(symbols.get(1)) && symbols.get(1).equals(symbols.get(2))) {
            // 三個一樣 - 大獎
            win = true;
            winAmount = bet * getMultiplier(symbols.get(0));
            resultMessage = "🎉 JACKPOT! 三個 " + symbols.get(0);
        } else if (symbols.get(0).equals(symbols.get(1)) || symbols.get(1).equals(symbols.get(2))) {
            // 兩個一樣 - 小獎
            win = true;
            winAmount = bet * 2;
            resultMessage = "👍 Nice! 兩個一樣";
        } else {
            resultMessage = "再試一次！";
        }

        // 更新餘額
        balance += winAmount;
        balances.put(sessionId, balance);

        // 發送結果
        sendMessage(session, Map.of(
            "type", "spin_result",
            "symbols", symbols,
            "win", win,
            "winAmount", winAmount,
            "balance", balance,
            "bet", bet,
            "message", resultMessage
        ));
    }

    private void handleBalance(WebSocketSession session, String sessionId) throws IOException {
        sendMessage(session, Map.of(
            "type", "balance",
            "balance", balances.getOrDefault(sessionId, 0)
        ));
    }

    private int getMultiplier(String symbol) {
        return switch (symbol) {
            case "7️⃣" -> 100;
            case "💎" -> 50;
            case "⭐" -> 20;
            case "🍇" -> 15;
            case "🍊" -> 10;
            case "🍋" -> 8;
            case "🍒" -> 5;
            default -> 5;
        };
    }

    private void sendMessage(WebSocketSession session, Object data) throws IOException {
        if (session.isOpen()) {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(data)));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String sessionId = session.getId();
        sessions.remove(sessionId);
        balances.remove(sessionId);
        log.info("玩家離線: {}", sessionId);
    }
}
