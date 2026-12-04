package org.example;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

public class BotConfig {
    private final Properties props = new Properties();

    public BotConfig(){
        Path configPath = Paths.get("config.properties");

        if (!Files.exists(configPath)){
            throw new IllegalStateException("config.properties not found at " + configPath.toFile().getAbsolutePath());
        }
        try(InputStream input = Files.newInputStream(configPath)) {
            props.load(input);
        }catch (IOException e){
            throw new IllegalStateException("Failed to load config.properties ", e);
        }
    }

    public String getBotToken(){
        String token = props.getProperty("bot.token");
        if(token == null || token.isBlank()){
            throw new IllegalStateException("bot.token is missing from config.properits");
        }
        return token.trim();
    }

    public String getStorageChannelId(){
        String channelId = props.getProperty("storage.channel.id");
        if (channelId == null || channelId.isBlank()){
            throw new IllegalStateException("storage.channel.id not found");
        }
        return channelId.trim();
    }

    public String getBotUsername(){
        String botUsername = props.getProperty("bot.username");
        if (botUsername == null || botUsername.isBlank()){
            throw new IllegalStateException("bot.username is not found");
        }
        return botUsername.trim();
    }
}
