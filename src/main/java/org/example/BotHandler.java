package org.example;

import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.CopyMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

public class BotHandler implements LongPollingSingleThreadUpdateConsumer {
    private final TelegramClient client;
    private final String storageChannelId;

    public BotHandler(String token, String storageChannelId) {
        this.client = new OkHttpTelegramClient(token);
        this.storageChannelId = storageChannelId;
    }

    @Override
    public void consume(Update update){
        if (!update.hasMessage() || !update.getMessage().hasText()){
            return;
        }
        String chatId = String.valueOf(update.getMessage().getChatId());
        String text = update.getMessage().getText().trim();

        String responseText = handleText(text);
        if (responseText != null){
            sendtext(chatId, responseText);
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
}
