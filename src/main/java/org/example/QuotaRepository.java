package org.example;

import org.sqlite.core.DB;

import javax.swing.plaf.nimbus.State;
import java.sql.*;

public class QuotaRepository {
    private static final String DB_URL = "jdbc:sqlite:fileshare.db";
    private final int defaultLimit;
    private String USER_QUOTA  = "user_quotas";
    public record UserQuota(long userId, int usedCount, int maxLimit){
        public boolean hasRemaining(){
            return usedCount < maxLimit;
        }
    }
    public QuotaRepository(int defaultLimit){
        this.defaultLimit = defaultLimit;
        initTable();

    }


    private void initTable(){
        String sql = """
                CREATE TABLE IF NOT EXIST user_quotas (
                user_id INTEGER PRIMARY_KEY,
                used_count INTEGER NOT NULL DEFAULT 0,
                max_limit INTEGER NOT NULL
                )
                """;
        try(Connection conn = DriverManager.getConnection(DB_URL);
            Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        }catch (SQLException e){
            throw new RuntimeException("Failed to initialize user_quotas table", e);
        }
    }

    public UserQuota getOrCreate(long userId){
        String insertSql = "INSERT OR IGNORE user_quotas(user_id, used_count, max_limit) VALUES(?, 0, ?)";
        String selectSql = "SELECT user_id, used_count, max_limit FROM user_quotas WHERE user_id = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL)){
            try(PreparedStatement insert = conn.prepareStatement(insertSql)) {
                insert.setLong(1,userId);
                insert.setInt(2, defaultLimit);
                insert.executeUpdate();
            }
            try (PreparedStatement select = conn.prepareStatement(selectSql)){
                select.setLong(1, userId);
                try (ResultSet rs = select.executeQuery()){
                    if (rs.next()){
                      return new UserQuota(
                              rs.getLong("user_id"),
                              rs.getInt("used_count"),
                              rs.getInt("max_limit")
                      );
                    }
                }
            }
        }catch (SQLException e){
            throw new RuntimeException("Failed to load quota for user " + userId, e);
        }
        return new UserQuota(userId, 0, defaultLimit);
    }
    public void increamentUsed(long userId, int delta){
        String sql = "UPDATE user_quotas SET used_count = used_count + ? WHERE user_id = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
            PreparedStatement ps = conn.prepareStatement(sql)){
            ps.setInt(1, delta);
            ps.setLong(2, userId);
            ps.executeUpdate();
        }catch (SQLException e){
            throw new RuntimeException("Failed to increment used_count for user " + userId, e);
        }
    }
    public int addLimit(long userId, int bonusLimit){
        String updateSql = "UPDATE user_quotas SET max_limit + ? WHERE user_id = ?";
        String selectSql = "SELECT max_limit FROM user_quotas WHERE user_id = ?";
        try(Connection conn = DriverManager.getConnection(DB_URL)) {
            try(PreparedStatement ps = conn.prepareStatement(updateSql)) {
                ps.setInt(1, bonusLimit);
                ps.setLong(2, userId);
                ps.executeUpdate();
            }
            try (PreparedStatement select = conn.prepareStatement(updateSql)){
                select.setLong(1, userId);
                try(ResultSet rs = select.executeQuery()) {
                    if (rs.next()){
                        return rs.getInt("max_limit");
                    }
                }
            }
        }catch (SQLException e){
            throw new RuntimeException("Failed to increase max_limit for user = " + userId, e);
        }
        return defaultLimit;
    }
}

















