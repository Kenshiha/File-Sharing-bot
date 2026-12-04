package org.example;

import org.telegram.telegrambots.longpolling.TelegramBotsLongPollingApplication;

//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
public class Main {
    public static void main(String[] args) throws Exception {
        String token = new BotConfig().getBotToken();
        String storageChannelId = new BotConfig().getStorageChannelId();
        String botUsername = new BotConfig().getBotUsername();

        TelegramBotsLongPollingApplication botsApplication = new TelegramBotsLongPollingApplication();
        botsApplication.registerBot(token, new BotHandler(token, storageChannelId, botUsername));

        System.out.println("Bot started yo. send Hi");
        Thread.currentThread().join();

    }
}