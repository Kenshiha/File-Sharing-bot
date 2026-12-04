package org.example;

import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.CopyMessage;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.MessageId;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.*;
import java.util.concurrent.*;

public class BotHandler implements LongPollingSingleThreadUpdateConsumer {
    private final TelegramClient client;
    private final String storageChannelId;
    private static final List<Integer> CHANNEL_MESSAGE_IDS = List.of(2,3,4,5);
    private static final int RANDOM_COUNT = 3;
    private final String botUsername;
    private final Map<String, Integer> singleLinks = new ConcurrentHashMap<>();
    private final Set<Long> waitingForGenLink = ConcurrentHashMap.newKeySet();
    private final Map<Long, BatchDraft> batchDrafts = new ConcurrentHashMap<>();
    private final Map<String, List<Integer>> batchLinks = new ConcurrentHashMap<>();
    private final ScheduledExecutorService deleteSchedular = Executors.newScheduledThreadPool(2);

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
        long userId = update.getMessage().getFrom().getId();

        //Create link for a single post or message.
        if (waitingForGenLink.remove(userId)){
            int slash = text.lastIndexOf('/');
            String numStr = slash >= 0 ? text.substring(slash + 1).trim() : text;
            try {
                int msgId = Integer.parseInt(numStr);
                String code = "s_" + UUID.randomUUID().toString().substring(0, 6);
                singleLinks.put(code, msgId);
                sendtext(chatId,"https://t.me/" + botUsername + "?start=" + code);
            } catch (NumberFormatException e){
                sendtext(chatId, "Invalid Id or link send /genlink and try again");
            }
            return;
        }
        //Generate link for multiple msg or media.
        BatchDraft draft = batchDrafts.get(userId);
        if (draft != null && draft.step == BatchStep.WAITING_START){
            int slash = text.lastIndexOf('/');
            String numStr = slash >= 0 ? text.substring(slash + 1).trim() : text;
            try {
                int startId = Integer.parseInt(numStr);
                draft.startId = startId;
                draft.step = BatchStep.WAITING_END;
                sendtext(chatId, "Send the last message id or link");
            }catch (NumberFormatException e){
                batchDrafts.remove(userId);
                sendtext(chatId, "Invalid Id or Link.send /batch to start again");
            }
            return;
        } else if (draft != null && draft.step == BatchStep.WAITING_END) {
            int slash = text.lastIndexOf('/');
            String numStr = slash >= 0 ? text.substring(slash + 1).trim() : text;
            try {
                int endId = Integer.parseInt(numStr);
                int startId = draft.startId;
                batchDrafts.remove(userId);
                if(endId < startId){
                    sendtext(chatId, "End Id musst be greater or equal to start ID. Send /batch to try again.");
                    return;
                }
                List<Integer> ids = new ArrayList<>();
                for (int id = startId; id <= endId; id++){
                    ids.add(id);
                }
                String code = "b_" + UUID.randomUUID().toString().substring(0,6);
                batchLinks.put(code, ids);
                sendtext(chatId, "https://t.me/" + botUsername + "?start=" + code);
            }catch (NumberFormatException e){
                batchDrafts.remove(userId);
                sendtext(chatId, "Invalid ID or Link. Send /batch to try again 2.");
            }
            return;
        }
        //genlink cmd is triggered, link will be generate for next message.
        if (text.equalsIgnoreCase("/genlink")){
            waitingForGenLink.add(userId);
            sendtext(chatId, "Send the Message id or post.");
            return;
        }
        //
        if (text.equalsIgnoreCase("/batch")){
            batchDrafts.put(userId, new BatchDraft(BatchStep.WAITING_START));
            sendtext(chatId, "Send the first message id or link.");
            return;
        }
        // Send post or message by it's Link.
        if (text.startsWith("/start ")){
            String code = text.substring("/start ".length()).trim();

            Integer msgId = singleLinks.get(code);
            if(msgId != null){
                copyMessageToChat(chatId, msgId);
                sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
                return;
            }
            List<Integer> batchIds =  batchLinks.get(code);
            if (batchIds != null){
                for (int msgIds : batchIds){
                    copyMessageToChat(chatId, msgIds);
                }
                sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
                return;
            }
            sendtext(chatId, "Invalid linkor expired.");
        }
        // Send random media or message from storage channel.
        if (text.equalsIgnoreCase("/random")){
            sendRandomFile(chatId);
            sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
            return;
        }
        //Send only single media or message from storage channel
        if (text.equalsIgnoreCase("/single")){
            sendSingleFile(chatId);
            sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
            return;
        }

        String responseText = handleText(text);
        if (responseText != null){
            sendtext(chatId, responseText);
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
            MessageId sent = client.execute(copy);
            if (sent != null && sent.getMessageId() != null){
                int sentMsgId = Math.toIntExact(sent.getMessageId());
                scheduleDelete(chatId, sentMsgId, 5);
            }
        }catch (TelegramApiException e){
            e.printStackTrace();
        }
    }

    private void scheduleDelete(String chatId, int messageId, long delayMinutes){
        deleteSchedular.schedule(() -> {
            try {
                DeleteMessage deleteMessage = DeleteMessage.builder()
                        .chatId(chatId)
                        .messageId(messageId)
                        .build();
                client.execute(deleteMessage);
            }catch (Exception e){

            }
        },delayMinutes, TimeUnit.MINUTES);
    }

    private enum BatchStep{
        WAITING_START,
        WAITING_END;
    }
    private static class BatchDraft{
        BatchStep step;
        Integer startId;

        BatchDraft(BatchStep step){
            this.step = step;
        }
    }


}
