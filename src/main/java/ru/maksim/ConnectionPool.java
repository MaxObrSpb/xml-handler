package ru.maksim;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

public class ConnectionPool {
    private static final HikariDataSource dataSource;
    private static final String PROPERTIES_FILE = "database.properties";

    static {
        try {
            Properties properties = loadProperties();

            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(properties.getProperty("db.url"));
            config.setUsername(properties.getProperty("db.username"));
            config.setPassword(properties.getProperty("db.password"));

            // Настройки пула
            config.setMaximumPoolSize(getIntProperty(properties, "db.pool.maximumPoolSize", 10));
            config.setMinimumIdle(getIntProperty(properties, "db.pool.minimumIdle", 5));
            config.setConnectionTimeout(getLongProperty(properties, "db.pool.connectionTimeout", 30000L));
            config.setIdleTimeout(getLongProperty(properties, "db.pool.idleTimeout", 600000L));
            config.setMaxLifetime(getLongProperty(properties, "db.pool.maxLifetime", 1800000L));
            config.setConnectionTestQuery(properties.getProperty("db.pool.connectionTestQuery", "SELECT 1"));

            // Дополнительные настройки
            config.addDataSourceProperty("cachePrepStmts",
                    getBooleanProperty(properties));
            config.addDataSourceProperty("prepStmtCacheSize",
                    getIntProperty(properties, "db.dataSource.prepStmtCacheSize", 250));
            config.addDataSourceProperty("prepStmtCacheSqlLimit",
                    getIntProperty(properties, "db.dataSource.prepStmtCacheSqlLimit", 2048));

            dataSource = new HikariDataSource(config);

        } catch (IOException e) {
            throw new ExceptionInInitializerError("Failed to load database properties: " + e.getMessage());
        }
    }

    private static Properties loadProperties() throws IOException {
        Properties properties = new Properties();

        try (InputStream input = ConnectionPool.class.getClassLoader()
                .getResourceAsStream(PROPERTIES_FILE)) {

            if (input == null) {
                throw new IOException("Properties file not found: " + PROPERTIES_FILE);
            }

            properties.load(input);
        }

        return properties;
    }

    private static int getIntProperty(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        return value != null ? Integer.parseInt(value) : defaultValue;
    }

    private static long getLongProperty(Properties properties, String key, long defaultValue) {
        String value = properties.getProperty(key);
        return value != null ? Long.parseLong(value) : defaultValue;
    }

    private static boolean getBooleanProperty(Properties properties) {
        String value = properties.getProperty("db.dataSource.cachePrepStmts");
        return value != null ? Boolean.parseBoolean(value) : true;
    }

    public static Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public static void closePool() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            System.out.println("Пул соединений закрыт");
        }
    }

}