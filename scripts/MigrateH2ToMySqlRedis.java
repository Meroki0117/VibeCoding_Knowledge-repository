import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

public class MigrateH2ToMySqlRedis {
    private static final String H2_URL = "jdbc:h2:file:E:/Project-AI GPT/backend/data/knowledge-community-isolated-db;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;IFEXISTS=TRUE";
    private static final String MYSQL_URL = "jdbc:mysql://localhost:3306/knowledge_community?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai";
    private static final String MYSQL_USER = "root";
    private static final String MYSQL_PASSWORD = "123456";
    private static final String REDIS_HOST = "127.0.0.1";
    private static final int REDIS_PORT = 6379;
    private static final int REDIS_DB = 3;

    public static void main(String[] args) throws Exception {
        Class.forName("org.h2.Driver");
        Class.forName("com.mysql.cj.jdbc.Driver");

        try (Connection h2 = DriverManager.getConnection(H2_URL, "sa", "");
             Connection mysql = DriverManager.getConnection(MYSQL_URL, MYSQL_USER, MYSQL_PASSWORD);
             RedisClient redis = new RedisClient(REDIS_HOST, REDIS_PORT)) {
            mysql.setAutoCommit(false);
            redis.command("SELECT", String.valueOf(REDIS_DB));

            clearMySql(mysql);
            redis.deleteByPattern("kb:chunk:*");

            copyTable(h2, mysql, "users");
            copyTable(h2, mysql, "documents");
            migrateChunks(h2, mysql, redis);
            copyTable(h2, mysql, "qa_sessions");
            copyTable(h2, mysql, "qa_messages");
            copyTable(h2, mysql, "community_posts");
            copyTable(h2, mysql, "post_likes");
            copyTable(h2, mysql, "post_comments");

            mysql.commit();
            printCounts(mysql, redis);
        }
    }

    private static void clearMySql(Connection mysql) throws SQLException {
        List<String> tables = List.of(
                "post_likes", "post_comments", "community_posts",
                "qa_messages", "qa_sessions", "document_chunks", "documents", "users"
        );
        try (Statement statement = mysql.createStatement()) {
            statement.execute("SET FOREIGN_KEY_CHECKS=0");
            for (String table : tables) {
                statement.executeUpdate("DELETE FROM " + table);
                statement.execute("ALTER TABLE " + table + " AUTO_INCREMENT = 1");
            }
            statement.execute("SET FOREIGN_KEY_CHECKS=1");
        }
    }

    private static void copyTable(Connection h2, Connection mysql, String table) throws SQLException {
        Set<String> mysqlColumns = columns(mysql, table);
        try (Statement read = h2.createStatement();
             ResultSet rows = read.executeQuery("SELECT * FROM " + table)) {
            ResultSetMetaData meta = rows.getMetaData();
            List<String> commonColumns = new ArrayList<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                String column = meta.getColumnName(i).toLowerCase(Locale.ROOT);
                if (mysqlColumns.contains(column)) commonColumns.add(column);
            }
            if (commonColumns.isEmpty()) return;
            String placeholders = String.join(",", Collections.nCopies(commonColumns.size(), "?"));
            String sql = "INSERT INTO " + table + " (" + String.join(",", commonColumns) + ") VALUES (" + placeholders + ")";
            int count = 0;
            try (PreparedStatement insert = mysql.prepareStatement(sql)) {
                while (rows.next()) {
                    for (int i = 0; i < commonColumns.size(); i++) {
                        insert.setObject(i + 1, rows.getObject(commonColumns.get(i)));
                    }
                    insert.addBatch();
                    count++;
                }
                insert.executeBatch();
            }
            System.out.println("Migrated " + table + ": " + count);
        }
    }

    private static void migrateChunks(Connection h2, Connection mysql, RedisClient redis) throws Exception {
        String sql = """
                INSERT INTO document_chunks
                (id, user_id, document_id, chunk_index, redis_key, char_count, byte_count, preview, embedding_json)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        int count = 0;
        try (Statement read = h2.createStatement();
             ResultSet rows = read.executeQuery("SELECT * FROM document_chunks ORDER BY id");
             PreparedStatement insert = mysql.prepareStatement(sql)) {
            while (rows.next()) {
                long id = rows.getLong("id");
                long userId = rows.getLong("user_id");
                long documentId = rows.getLong("document_id");
                int chunkIndex = rows.getInt("chunk_index");
                String text = rows.getString("text");
                if (text == null) text = "";
                String redisKey = "kb:chunk:" + userId + ":" + documentId + ":" + chunkIndex;
                redis.command("SET", redisKey, text);

                insert.setLong(1, id);
                insert.setLong(2, userId);
                insert.setLong(3, documentId);
                insert.setInt(4, chunkIndex);
                insert.setString(5, redisKey);
                insert.setInt(6, text.length());
                insert.setInt(7, text.getBytes(StandardCharsets.UTF_8).length);
                insert.setString(8, preview(text));
                insert.setString(9, rows.getString("embedding_json"));
                insert.addBatch();
                count++;
            }
            insert.executeBatch();
        }
        System.out.println("Migrated document_chunks: " + count);
    }

    private static String preview(String text) {
        String clean = text.replace("\r", " ").replace("\n", " ").trim();
        return clean.length() > 120 ? clean.substring(0, 120) : clean;
    }

    private static Set<String> columns(Connection connection, String table) throws SQLException {
        Set<String> columns = new LinkedHashSet<>();
        try (ResultSet rs = connection.getMetaData().getColumns(null, null, table, null)) {
            while (rs.next()) columns.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
        }
        return columns;
    }

    private static void printCounts(Connection mysql, RedisClient redis) throws Exception {
        for (String table : List.of("users", "documents", "document_chunks", "qa_sessions", "qa_messages", "community_posts", "post_likes", "post_comments")) {
            try (Statement statement = mysql.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
                rs.next();
                System.out.println(table + "=" + rs.getLong(1));
            }
        }
        Object keys = redis.command("KEYS", "kb:chunk:*");
        System.out.println("redis_db3_chunk_keys=" + (keys instanceof List<?> list ? list.size() : keys));
    }

    private static class RedisClient implements AutoCloseable {
        private final Socket socket;

        RedisClient(String host, int port) throws Exception {
            this.socket = new Socket(host, port);
            this.socket.setSoTimeout(5000);
        }

        Object command(String... parts) throws Exception {
            StringBuilder header = new StringBuilder("*").append(parts.length).append("\r\n");
            byte[][] encoded = new byte[parts.length][];
            for (int i = 0; i < parts.length; i++) {
                encoded[i] = parts[i].getBytes(StandardCharsets.UTF_8);
                header.append("$").append(encoded[i].length).append("\r\n");
                header.append(parts[i]).append("\r\n");
            }
            socket.getOutputStream().write(header.toString().getBytes(StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
            return readResp();
        }

        void deleteByPattern(String pattern) throws Exception {
            Object response = command("KEYS", pattern);
            if (response instanceof List<?> keys) {
                for (Object key : keys) command("DEL", String.valueOf(key));
            }
        }

        private Object readResp() throws Exception {
            int type = socket.getInputStream().read();
            if (type == -1) throw new IllegalStateException("Redis closed connection");
            String line = readLine();
            return switch (type) {
                case '+' -> line;
                case '-' -> throw new IllegalStateException("Redis error: " + line);
                case ':' -> Long.parseLong(line);
                case '$' -> readBulk(Integer.parseInt(line));
                case '*' -> readArray(Integer.parseInt(line));
                default -> throw new IllegalStateException("Unknown Redis response type: " + (char) type);
            };
        }

        private List<Object> readArray(int size) throws Exception {
            List<Object> values = new ArrayList<>();
            for (int i = 0; i < size; i++) values.add(readResp());
            return values;
        }

        private String readBulk(int size) throws Exception {
            if (size < 0) return null;
            byte[] data = socket.getInputStream().readNBytes(size);
            socket.getInputStream().read();
            socket.getInputStream().read();
            return new String(data, StandardCharsets.UTF_8);
        }

        private String readLine() throws Exception {
            StringBuilder builder = new StringBuilder();
            int previous = -1;
            int current;
            while ((current = socket.getInputStream().read()) != -1) {
                if (previous == '\r' && current == '\n') {
                    builder.setLength(builder.length() - 1);
                    return builder.toString();
                }
                builder.append((char) current);
                previous = current;
            }
            throw new IllegalStateException("Unexpected Redis EOF");
        }

        @Override
        public void close() throws Exception {
            socket.close();
        }
    }
}
