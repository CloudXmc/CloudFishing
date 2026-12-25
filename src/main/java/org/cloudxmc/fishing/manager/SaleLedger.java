package org.cloudxmc.fishing.manager;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 仅供异步工作队列调用。同一服务端所有玩家共用编号唯一索引，不能按玩家分库。 */
public final class SaleLedger {
    public enum Outcome { PAID, RELEASE, UNKNOWN }

    public record Batch(UUID transaction, UUID player, List<UUID> serials, long cents) {
        public Batch {
            serials = List.copyOf(serials);
            if (transaction == null || player == null || serials.isEmpty() || serials.size() > 36
                    || new HashSet<>(serials).size() != serials.size()
                    || cents < 1 || cents > serials.size() * 50_000_000L)
                throw new IllegalArgumentException("sale batch");
        }
    }

    // 建表只在每个账本第一次异步访问时执行。不同队列并发打开同一个新文件也不能同时改文件头。
    private static final Object INITIALIZE = new Object();
    private final String jdbc;
    private volatile boolean initialized;
    public SaleLedger(Path file) { jdbc = "jdbc:sqlite:" + file.toAbsolutePath(); }

    private static byte[] bytes(UUID serial) {
        return java.nio.ByteBuffer.allocate(16).putLong(serial.getMostSignificantBits())
                .putLong(serial.getLeastSignificantBits()).array();
    }

    private Connection open() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbc);
        try (var stmt = conn.createStatement()) {
            stmt.execute("PRAGMA busy_timeout=3000");
            stmt.execute("PRAGMA synchronous=FULL");
            stmt.execute("PRAGMA cache_size=-1024");
            if (!initialized) initialize(stmt);
            return conn;
        } catch (SQLException error) {
            conn.close();
            throw error;
        }
    }

    private void initialize(java.sql.Statement stmt) throws SQLException {
        synchronized (INITIALIZE) {
            if (initialized) return;
            boolean needsMode;
            try (var mode = stmt.executeQuery("PRAGMA auto_vacuum")) {
                needsMode = mode.next() && mode.getInt(1) != 2;
            }
            if (needsMode) stmt.execute("PRAGMA auto_vacuum=INCREMENTAL");
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS fish_sales (
                        serial BLOB PRIMARY KEY CHECK(length(serial)=16), transaction_id TEXT, player_id TEXT,
                        batch_cents INTEGER, created_at INTEGER,
                        status TEXT NOT NULL CHECK (status IN ('RESERVED','PAID','UNKNOWN'))
                    ) WITHOUT ROWID
                    """);
            stmt.execute("CREATE INDEX IF NOT EXISTS sale_batch ON fish_sales(transaction_id) WHERE transaction_id IS NOT NULL");
            // 仅付款成功才顺序写入明细表。清理时按日期读取连续页，避免随机改写永久编号。
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS fish_sale_receipts (
                        serial BLOB NOT NULL CHECK(length(serial)=16),
                        transaction_id TEXT NOT NULL, player_id TEXT NOT NULL,
                        batch_cents INTEGER NOT NULL, created_at INTEGER NOT NULL
                    )
                    """);
            stmt.execute("CREATE INDEX IF NOT EXISTS receipt_time ON fish_sale_receipts(created_at)");
            initialized = true;
        }
    }

    /** 按付款时间清除旧成功明细。清理语句不触碰编号表或待核账记录。 */
    public int compact(long cutoff, int limit) throws SQLException {
        if (limit < 1 || limit > 10000) throw new IllegalArgumentException("limit");
        try (var conn = open(); var clean = conn.prepareStatement("""
                DELETE FROM fish_sale_receipts WHERE rowid IN (
                    SELECT rowid FROM fish_sale_receipts WHERE created_at < ? ORDER BY created_at LIMIT ?
                )
                """)) {
            clean.setLong(1,cutoff);
            clean.setInt(2,limit);
            int count = clean.executeUpdate();
            releasePages(conn);
            return count;
        }
    }

    /** 使用 SQLite JDBC 的完整语句执行路径，单次最多归还 128 个空闲页。 */
    private void releasePages(Connection conn) throws SQLException {
        try (var stmt = conn.createStatement()) {
            try (var result = stmt.executeQuery("PRAGMA freelist_count")) {
                if (!result.next() || result.getInt(1) == 0) return;
            }
            // executeUpdate 通过 sqlite3_exec 跑完整条 PRAGMA，结束游标后再返回。
            stmt.executeUpdate("PRAGMA incremental_vacuum(128)");
        }
    }

    /** 预览只读。即使查询后另一个玩家先成交，最终提交仍由唯一索引挡住。 */
    public Set<UUID> taken(List<UUID> serials) throws SQLException {
        var taken = new HashSet<UUID>();
        try (var conn = open(); var find = conn.prepareStatement("SELECT 1 FROM fish_sales WHERE serial=?")) {
            for (var serial : serials) {
                find.setBytes(1,bytes(serial));
                try (var rows = find.executeQuery()) { if (rows.next()) taken.add(serial); }
            }
        }
        return Set.copyOf(taken);
    }

    public boolean reserve(Batch batch) throws SQLException {
        try (var conn = open()) {
            conn.setAutoCommit(false);
            try (var insert = conn.prepareStatement("""
                    INSERT INTO fish_sales (serial,transaction_id,player_id,batch_cents,created_at,status)
                    VALUES (?,?,?,?,?,'RESERVED') ON CONFLICT(serial) DO NOTHING
                    """)) {
                insert.setString(2,batch.transaction().toString());
                insert.setString(3,batch.player().toString());
                insert.setLong(4,batch.cents());
                insert.setLong(5,System.currentTimeMillis());
                for (var serial : batch.serials()) {
                    insert.setBytes(1,bytes(serial));
                    if (insert.executeUpdate() != 1) {
                        conn.rollback();
                        return false;
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException error) {
                conn.rollback();
                throw error;
            }
        }
    }

    /** 只允许从本单 RESERVED 转换，不能释放已支付记录和其他批次的预约。 */
    public void finish(Batch batch, Outcome result) throws SQLException {
        String sql = switch (result) {
            case RELEASE -> "DELETE FROM fish_sales";
            case PAID -> "UPDATE fish_sales SET status='PAID',transaction_id=NULL,player_id=NULL,batch_cents=NULL,created_at=NULL";
            case UNKNOWN -> "UPDATE fish_sales SET status='UNKNOWN'";
        };
        try (var conn = open()) {
            conn.setAutoCommit(false);
            try (var update = conn.prepareStatement(sql +
                    " WHERE transaction_id=? AND player_id=? AND status='RESERVED'")) {
                // 明细复制与清空预约字段必须同一事务提交，写入失败时继续锁定原预约。
                if (result == Outcome.PAID) archive(conn,batch);
                update.setString(1,batch.transaction().toString());
                update.setString(2,batch.player().toString());
                if (update.executeUpdate() != batch.serials().size()) throw new SQLException("sale reservation changed");
                conn.commit();
            } catch (SQLException error) {
                conn.rollback();
                throw error;
            }
        }
    }

    private void archive(Connection conn, Batch batch) throws SQLException {
        try (var insert = conn.prepareStatement("""
                INSERT INTO fish_sale_receipts(serial,transaction_id,player_id,batch_cents,created_at)
                SELECT serial,transaction_id,player_id,batch_cents,? FROM fish_sales
                WHERE transaction_id=? AND player_id=? AND status='RESERVED'
                """)) {
            insert.setLong(1,System.currentTimeMillis());
            insert.setString(2,batch.transaction().toString());
            insert.setString(3,batch.player().toString());
            if (insert.executeUpdate() != batch.serials().size()) throw new SQLException("sale archive changed");
        }
    }
}
