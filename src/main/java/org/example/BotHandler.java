package org.example;

import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.CopyMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class BotHandler implements LongPollingSingleThreadUpdateConsumer {
    private final TelegramClient client;
    private final String storageChannelId;
    private static final List<Integer> CHANNEL_MESSAGE_IDS = List.of(2,3,4,5);
    private static final int RANDOM_COUNT = 3;
    private final String botUsername;
    private final Map<String, Integer> singleLinks = new ConcurrentHashMap<>();


    public BotHandler(String token, String storageChannelId, String botUsername) {
        this.client = new OkHttpTelegramClient(token);
        this.storageChannelId = storageChannelId;
        this.botUsername = botUsername;
    }

    @Override
    public void consume(Update update){
        if (!update.hasMessage() || !update.getMessage().hasText()){
            return;
        }
        String chatId = String.valueOf(update.getMessage().getChatId());
        String text = update.getMessage().getText().trim();

        if (text.equalsIgnoreCase("/random")){
            sendRandomFile(chatId);
            return;
        }
        if (text.equalsIgnoreCase("/single")){
            sendSingleFile(chatId);
            return;
        }

        String responseText = handleText(text);
        if (responseText != null){
            sendtext(chatId, responseText);
        }

        if (text.toLowerCase().startsWith("/genlink")){
            String arg = text.substring("/genlink".length()).trim();
            if (arg.isEmpty()){
                sendtext(chatId, "Usages: /genlink <MessageId or post link>");
                return;
            }
            int slash = arg.lastIndexOf('/');
            String numStr = slash >= 0 ? arg.substring(slash + 1) : arg;
            try {
                int msgId = Integer.parseInt(numStr);
                String code = "s_" + UUID.randomUUID().toString().substring(0, 6);
                singleLinks.put(code, msgId);
                sendtext(chatId, "https://t.me/" + botUsername + "?start=" +code);
            }catch (NumberFormatException e){
                sendtext(chatId, "Invalid message ID or link");
            }
            return;
        }
        if (text.startsWith("/start ")){
            String code = text.substring("/start".length()).trim();
            Integer msgId = singleLinks.get(code);
            if(msgId == null){
                sendtext(chatId, "Invalid or expired link");
                return;
            }
            copyMessageToChat(chatId, msgId);
            return;
        }

    }

    private String handleText(String text){
        if(text.equalsIgnoreCase("Hi") || text.equalsIgnoreCase("/start")){
            return "Hey bot is up and Running";
        }
        if(text.equalsIgnoreCase("/help")){
            return "Available now: hi, /start, /help";
        }
        return "Send hi or /start";
    }

    private void sendtext(String chatId, String text){
        SendMessage message = SendMessage.builder()
                .chatId(chatId)
                .text(text)
                .build();
        try {
            client.execute(message);
        }catch (TelegramApiException e){
            e.printStackTrace();
        }
    }

    private void sendSingleFile(String chatId){
        if(CHANNEL_MESSAGE_IDS.isEmpty()){
            sendtext(chatId, "No channel message ID configured yet");
            return;
        }
        int randomIndex = ThreadLocalRandom.current().nextInt(CHANNEL_MESSAGE_IDS.size());
        int selectedId = CHANNEL_MESSAGE_IDS.get(randomIndex);
        copyMessageToChat(chatId, selectedId);
    }

    private void sendRandomFile(String chatId){
        if (CHANNEL_MESSAGE_IDS.isEmpty()){
            sendtext(chatId, "No channel's ID configure yet");
            return;
        }

        List<Integer> shuffled = new ArrayList<>(CHANNEL_MESSAGE_IDS);
        Collections.shuffle(shuffled);

        int limit = Math.min(RANDOM_COUNT, shuffled.size());
        for (int i = 0; i < limit; i++){
            copyMessageToChat(chatId, shuffled.get(i));
        }
    }

    private void copyMessageToChat(String chatId, int messageId){
        CopyMessage copy = CopyMessage.builder()
                .chatId(chatId)
                .fromChatId(storageChannelId)
                .messageId(messageId)
                .build();

        try {
            client.execute(copy);
        }catch (TelegramApiException e){
            e.printStackTrace();
        }
    }



}
