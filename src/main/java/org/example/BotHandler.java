package org.example;

import org.telegram.telegrambots.client.okhttp.OkHttpTelegramClient;
import org.telegram.telegrambots.longpolling.util.LongPollingSingleThreadUpdateConsumer;
import org.telegram.telegrambots.meta.api.methods.AnswerPreCheckoutQuery;
import org.telegram.telegrambots.meta.api.methods.CopyMessage;
import org.telegram.telegrambots.meta.api.methods.invoices.SendInvoice;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.DeleteMessage;
import org.telegram.telegrambots.meta.api.objects.MessageId;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.message.Message;
import org.telegram.telegrambots.meta.api.objects.payments.LabeledPrice;
import org.telegram.telegrambots.meta.api.objects.payments.PreCheckoutQuery;
import org.telegram.telegrambots.meta.api.objects.payments.SuccessfulPayment;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.*;
import java.util.List;
import java.util.concurrent.*;

public class BotHandler implements LongPollingSingleThreadUpdateConsumer {
    private final TelegramClient client;
    private final String storageChannelId;
    private final String botUsername;
    private final ScheduledExecutorService deleteSchedular = Executors.newScheduledThreadPool(2);
    private final QuotaRepository quotaRepository = new QuotaRepository(20);
    private final List<Integer> availablePostIds = Collections.synchronizedList(new ArrayList<>());

    private static final int INITIAL_SEED_MAX = 3011;
    private static final int RANDOM_COUNT = 10;

    private static final int STAR_QUOTA_BONUS = 20;
    private static final int STAR_QUOTA_PRICE = 1;
    private static final String QUOTA_PAYLOAD_PREFIX = "quota_plus_";

    private final Map<String, Integer> singleLinks = new ConcurrentHashMap<>();
    private final Set<Long> waitingForGenLink = ConcurrentHashMap.newKeySet();
    private final Map<Long, BatchDraft> batchDrafts = new ConcurrentHashMap<>();
    private final Map<String, List<Integer>> batchLinks = new ConcurrentHashMap<>();


    public BotHandler(String token, String storageChannelId, String botUsername) {
        this.client = new OkHttpTelegramClient(token);
        this.storageChannelId = storageChannelId;
        this.botUsername = botUsername;
        this.availablePostIds.addAll(quotaRepository.loadAllPostIds());
        if (this.availablePostIds.isEmpty()){
            for (int id = 1; id <= INITIAL_SEED_MAX; id++){
                if(quotaRepository.addPostId(id)){
                    this.availablePostIds.add(id);
                }
            }
        }
    }

    @Override
    public void consume(Update update){
        if (update.hasPreCheckoutQuery()){
            PreCheckoutQuery query = update.getPreCheckoutQuery();
            AnswerPreCheckoutQuery answer = AnswerPreCheckoutQuery.builder()
                    .preCheckoutQueryId(query.getId())
                    .ok(true)
                    .build();
            try {
                client.execute(answer);
            }catch (TelegramApiException e){

            }
            return;
        }

        if (update.hasChannelPost()){
            Message channelPost = update.getChannelPost();
            if (String.valueOf(channelPost.getChatId()).equals(storageChannelId) && channelPost.getMessageId() != null){
                int msgId = channelPost.getMessageId();
                if (quotaRepository.addPostId(msgId)){
                    availablePostIds.add(msgId);
                }
            }
            return;
        }

        if (!update.hasMessage()){
            return;
        }
            Message msg = update.getMessage();

            if (msg.hasSuccessfulPayment() && msg.getFrom() != null){
                SuccessfulPayment payment = msg.getSuccessfulPayment();
                String payload = payment.getInvoicePayload();
                long buyerId = msg.getFrom().getId();
                String buyerChatId = String.valueOf(msg.getChatId());

                if (payload != null && payload.startsWith(QUOTA_PAYLOAD_PREFIX)){
                    int bonus = Integer.parseInt(payload.substring(QUOTA_PAYLOAD_PREFIX.length()));
                    int updatedLimit = quotaRepository.addLimit(buyerId, bonus);
                    QuotaRepository.UserQuota updated = quotaRepository.getOrCreate(buyerId);
                    sendtext(buyerChatId, "Congrats!! You Unlock more media.");
                }
                return;
            }
        if (!msg.hasText() || msg.getFrom() == null){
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
                QuotaRepository.UserQuota quota = quotaRepository.getOrCreate(userId);
                int remaining = quota.maxLimit() - quota.usedCount();
                if (remaining <= 0){
                    sendQuotaExhaustedInvoice(chatId, userId, quota);
                    return;
                }

                if(copyMessageToChat(chatId, msgId)) {
                    quotaRepository.incrementUsed(userId, 1);
                    sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
                }
                return;
            }

            List<Integer> batchIds =  batchLinks.get(code);
            if (batchIds != null){
                QuotaRepository.UserQuota quota = quotaRepository.getOrCreate(userId);
                int remaining = quota.maxLimit() - quota.usedCount();
                if (remaining <= 0){
                    sendQuotaExhaustedInvoice(chatId,userId, quota);
                    return;
                }
                int sentCount = 0;
                for (int batchMsgId : batchIds){
                    if (sentCount >= remaining){
                        break;
                    }
                    if(copyMessageToChat(chatId, batchMsgId)){
                        sentCount++;
                    }
                }
                if (sentCount > 0){
                    quotaRepository.incrementUsed(userId, sentCount);
                    sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
                }
                if (sentCount < batchIds.size() && quotaRepository.getOrCreate(userId).usedCount() >= quotaRepository.getOrCreate(userId).maxLimit()){
                    sendQuotaExhaustedInvoice(chatId, userId, quotaRepository.getOrCreate(userId));
                }
                return;
            }
            sendtext(chatId, "Invalid linkor expired.");
            return;
        }

        // Send random media or message from storage channel.
        if (text.equalsIgnoreCase("/random")){
            if(sendRandomFile(chatId, userId)) {
                sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");

            }
            return;
        }
        //Send only single media or message from storage channel
        if (text.equalsIgnoreCase("/single")){
            if(sendSingleFile(chatId, userId)) {
                sendtext(chatId, "This post will be deleted in 5 min. Take backup!.");
            }
            return;
        }

        String responseText = handleText(text);
        if (responseText != null){
            sendtext(chatId, responseText);
        }
    }

    private String handleText(String text){
        if(text.equalsIgnoreCase("Hi") || text.equalsIgnoreCase("/start")){
            return "Hello!. use /single or /random to get content.";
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
//Send only one file
    private boolean sendSingleFile(String chatId, long userId){
        QuotaRepository.UserQuota quota = quotaRepository.getOrCreate(userId);
        int remaining = quota.maxLimit() - quota.usedCount();
        if (remaining <= 0){
            sendQuotaExhaustedInvoice(chatId, userId, quota);
            return false;
        }

        List<Integer> snapshot;
        synchronized (availablePostIds){
            if (availablePostIds.isEmpty()){
                sendtext(chatId, "No channel id configured yet");
                return false;
            }
            snapshot = new ArrayList<>(availablePostIds);
        }

        Collections.shuffle(snapshot, ThreadLocalRandom.current());
        for(int candidateId : snapshot){
            if (copyMessageToChat(chatId, candidateId)){
                quotaRepository.incrementUsed(userId, 1);
                return true;
            }
        }
        sendtext(chatId, "Could not deliver a post right now.");
        return false;
    }
// Send random files up to limit
    private boolean sendRandomFile(String chatId, long userId){
        QuotaRepository.UserQuota quota = quotaRepository.getOrCreate(userId);
        int remaining = quota.maxLimit() - quota.usedCount();
        if (remaining <= 0){
            sendQuotaExhaustedInvoice(chatId, userId, quota);
            return false;
        }

        List<Integer> snapshot;
        synchronized (availablePostIds){
            if (availablePostIds.isEmpty()){
                sendtext(chatId, "No Post available right now.");
                return false;
            }
            snapshot = new ArrayList<>(availablePostIds);
        }
       // List<Integer> shuffled = new ArrayList<>(availablePostIds);
        Collections.shuffle(snapshot, ThreadLocalRandom.current());

        int targetCount = Math.min(RANDOM_COUNT, remaining);
        int sentCount = 0;
        for (int postId : snapshot){
            if (sentCount >= targetCount){
                break;
            }
            if (copyMessageSafely(chatId, postId)){
                sentCount++;
            }
        }
        if (sentCount > 0){
            quotaRepository.incrementUsed(userId, sentCount);
            return true;
        }
        sendtext(chatId,"Could not deliver post right now.");
        return false;
    }
    //Send message and delete it.
    private boolean copyMessageToChat(String chatId, int messageId){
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
                return true;
            }
            return false;
        }catch (TelegramApiException e){
            e.printStackTrace();
            return false;
        }
    }
    // Delete msg after certain time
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
    // if any message is deleted it will ignore it.
    private boolean copyMessageSafely(String chatId, int messageId){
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
                return true;
            }
            return false;
        }catch (TelegramApiException e){
            return false;
        }
    }
    // Using stars for limit extension invoice.
    private void sendQuotaExhaustedInvoice(String chatId, long userId, QuotaRepository.UserQuota quota){
        SendInvoice invoice = SendInvoice.builder()
                .chatId(chatId)
                .title("Unlock More Media Quota")
                .description("You Used "+ quota.usedCount() + " of " + quota.maxLimit() + "Just Pay 1 ⭐ to get more.")
                .payload(QUOTA_PAYLOAD_PREFIX + STAR_QUOTA_BONUS)
                .providerToken("")
                .currency("XTR")
                .prices(List.of(new LabeledPrice("+" + STAR_QUOTA_BONUS + " Media Quota", STAR_QUOTA_PRICE)))
                .build();

        try {
            client.execute(invoice);
        }catch (TelegramApiException e){
            sendtext(chatId, "Quota reached (" + quota.usedCount() + "/" + quota.maxLimit() + "). Could not send star invoice right now");
        }
    }

}
